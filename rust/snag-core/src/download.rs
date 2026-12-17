//! Streaming file download with resume, retry and progress/cancel callbacks.
//!
//! Phase 3 handles progressive MP4/photo URLs. HLS (m3u8) downloads need segment
//! fetching + muxing and are deferred to a follow-up.

use std::path::Path;
use std::time::{Duration, Instant};

use futures_util::StreamExt;
use reqwest::header::{CONTENT_LENGTH, CONTENT_RANGE, CONTENT_TYPE};
use tokio::fs::OpenOptions;
use tokio::io::AsyncWriteExt;

const USER_AGENT: &str = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36";
const MAX_ATTEMPTS: u32 = 5;

#[derive(Debug, Clone, PartialEq, Eq, thiserror::Error, uniffi::Error)]
pub enum DownloadError {
    #[error("invalid url")]
    InvalidUrl,
    #[error("network error")]
    Network,
    #[error("http error")]
    Http,
    #[error("could not write file")]
    Io,
    #[error("cancelled")]
    Cancelled,
}

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct DownloadResult {
    pub path: String,
    pub bytes: u64,
    pub content_type: Option<String>,
}

#[uniffi::export(callback_interface)]
pub trait DownloadObserver: Send + Sync {
    fn on_progress(&self, downloaded: u64, total: Option<u64>);
    fn is_cancelled(&self) -> bool;
}

/// Download `url` into `dest_path`, resuming an existing partial file when possible.
#[uniffi::export(async_runtime = "tokio")]
pub async fn download_to_file(
    url: String,
    dest_path: String,
    observer: Box<dyn DownloadObserver>,
) -> Result<DownloadResult, DownloadError> {
    if reqwest::Url::parse(&url).is_err() {
        return Err(DownloadError::InvalidUrl);
    }
    let client = reqwest::Client::builder()
        .user_agent(USER_AGENT)
        .connect_timeout(Duration::from_secs(20))
        .build()
        .map_err(|_| DownloadError::Network)?;

    let path = Path::new(&dest_path);
    if let Some(parent) = path.parent() {
        tokio::fs::create_dir_all(parent)
            .await
            .map_err(|_| DownloadError::Io)?;
    }

    let mut attempt = 0u32;
    loop {
        if observer.is_cancelled() {
            return Err(DownloadError::Cancelled);
        }
        attempt += 1;

        let existing = tokio::fs::metadata(path)
            .await
            .map(|m| m.len())
            .unwrap_or(0);
        let mut request = client.get(&url);
        if existing > 0 {
            request = request.header("Range", format!("bytes={existing}-"));
        }

        let response = match request.send().await {
            Ok(r) => r,
            Err(_) => {
                if attempt >= MAX_ATTEMPTS {
                    return Err(DownloadError::Network);
                }
                tokio::time::sleep(retry_delay(attempt)).await;
                continue;
            }
        };

        let status = response.status();
        if status.as_u16() == 416 {
            // Range not satisfiable — assume the range is already complete; start over.
            if attempt == 1 {
                let _ = tokio::fs::remove_file(path).await;
                continue;
            }
            return Err(DownloadError::Http);
        }
        if status.as_u16() == 429 || status.is_server_error() {
            if attempt < MAX_ATTEMPTS {
                tokio::time::sleep(retry_delay(attempt)).await;
                continue;
            }
            return Err(DownloadError::Http);
        }
        if !status.is_success() {
            return Err(DownloadError::Http);
        }

        let resumed = status.as_u16() == 206 && existing > 0;
        let total = if resumed {
            parse_total(
                response
                    .headers()
                    .get(CONTENT_RANGE)
                    .and_then(|v| v.to_str().ok()),
            )
        } else {
            response
                .headers()
                .get(CONTENT_LENGTH)
                .and_then(|v| v.to_str().ok())
                .and_then(|s| s.parse::<u64>().ok())
        };
        let content_type = response
            .headers()
            .get(CONTENT_TYPE)
            .and_then(|v| v.to_str().ok())
            .map(|s| s.to_string());

        let mut file = if resumed {
            OpenOptions::new()
                .create(true)
                .append(true)
                .open(path)
                .await
                .map_err(|_| DownloadError::Io)?
        } else {
            OpenOptions::new()
                .create(true)
                .write(true)
                .truncate(true)
                .open(path)
                .await
                .map_err(|_| DownloadError::Io)?
        };

        let mut downloaded = if resumed { existing } else { 0 };
        observer.on_progress(downloaded, total);
        let mut last_emit = Instant::now();
        let mut stream = response.bytes_stream();
        let mut stream_error = false;

        while let Some(chunk) = stream.next().await {
            if observer.is_cancelled() {
                let _ = file.flush().await;
                return Err(DownloadError::Cancelled);
            }
            match chunk {
                Ok(bytes) => {
                    file.write_all(&bytes).await.map_err(|_| DownloadError::Io)?;
                    downloaded += bytes.len() as u64;
                    if last_emit.elapsed() >= Duration::from_millis(120) {
                        observer.on_progress(downloaded, total);
                        last_emit = Instant::now();
                    }
                }
                Err(_) => {
                    stream_error = true;
                    break;
                }
            }
        }
        let _ = file.flush().await;
        drop(file);

        if !stream_error {
            let complete = match total {
                Some(t) => downloaded >= t,
                None => true,
            };
            if complete {
                observer.on_progress(downloaded, Some(total.unwrap_or(downloaded)));
                return Ok(DownloadResult {
                    path: dest_path,
                    bytes: downloaded,
                    content_type,
                });
            }
        }
        if attempt >= MAX_ATTEMPTS {
            return Err(DownloadError::Network);
        }
        tokio::time::sleep(retry_delay(attempt)).await;
    }
}

fn retry_delay(attempt: u32) -> Duration {
    Duration::from_millis(500 * u64::from(attempt.min(4)))
}

fn parse_total(value: Option<&str>) -> Option<u64> {
    let v = value?;
    let (_, total) = v.rsplit_once('/')?;
    if total.trim() == "*" {
        None
    } else {
        total.trim().parse().ok()
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_content_range_total() {
        assert_eq!(parse_total(Some("bytes 100-199/1000")), Some(1000));
        assert_eq!(parse_total(Some("bytes 0-9/*")), None);
        assert_eq!(parse_total(None), None);
    }
}
