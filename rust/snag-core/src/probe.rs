//! Content-Length probing for media URLs (used to show download sizes).

use reqwest::header::{CONTENT_LENGTH, CONTENT_RANGE};
use std::time::Duration;

use crate::model::{MediaKind, ResolvedMedia};

pub async fn probe_size(client: &reqwest::Client, url: &str) -> Option<u64> {
    let head = client
        .head(url)
        .timeout(Duration::from_secs(8))
        .send()
        .await
        .ok()?;
    if head.status().is_success() {
        if let Some(len) = head
            .headers()
            .get(CONTENT_LENGTH)
            .and_then(|v| v.to_str().ok())
            .and_then(|s| s.parse::<u64>().ok())
        {
            return Some(len);
        }
    }
    // Fallback for servers that don't answer HEAD.
    let resp = client
        .get(url)
        .header("Range", "bytes=0-0")
        .timeout(Duration::from_secs(8))
        .send()
        .await
        .ok()?;
    let range = resp.headers().get(CONTENT_RANGE)?.to_str().ok()?;
    let (_, total) = range.rsplit_once('/')?;
    total.trim().parse::<u64>().ok()
}

/// Probe sizes for all progressive/photo items concurrently (HLS is skipped).
pub async fn probe_media_sizes(client: &reqwest::Client, media: &mut ResolvedMedia) {
    let jobs = media.items.iter_mut().map(|item| {
        let client = client.clone();
        async move {
            if item.kind == MediaKind::Hls || item.size_bytes.is_some() {
                return;
            }
            item.size_bytes = probe_size(&client, &item.url).await;
        }
    });
    futures_util::future::join_all(jobs).await;
}
