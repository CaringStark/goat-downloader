use std::env;
use std::process::ExitCode;
use std::sync::atomic::{AtomicU64, Ordering};

use snag_core::DownloadObserver;

#[tokio::main]
async fn main() -> ExitCode {
    let args: Vec<String> = env::args().collect();
    match args.get(1).map(String::as_str) {
        Some("resolve") => {
            let Some(target) = args.get(2) else {
                eprintln!("usage: snag-cli resolve <url>");
                return ExitCode::from(2);
            };
            match snag_core::resolve(target).await {
                Ok(media) => {
                    match serde_json::to_string_pretty(&media) {
                        Ok(s) => println!("{s}"),
                        Err(e) => {
                            eprintln!("serialize error: {e}");
                            return ExitCode::FAILURE;
                        }
                    }
                    ExitCode::SUCCESS
                }
                Err(e) => {
                    eprintln!("error: {e}");
                    ExitCode::FAILURE
                }
            }
        }
        Some("detect") => {
            let Some(target) = args.get(2) else {
                eprintln!("usage: snag-cli detect <url>");
                return ExitCode::from(2);
            };
            match snag_core::detect_platform(target) {
                Some(p) => {
                    println!("{}", p.id());
                    ExitCode::SUCCESS
                }
                None => {
                    eprintln!("unsupported");
                    ExitCode::FAILURE
                }
            }
        }
        Some("download") => {
            let (Some(url), Some(dest)) = (args.get(2), args.get(3)) else {
                eprintln!("usage: snag-cli download <url> <dest>");
                return ExitCode::from(2);
            };
            let observer = Box::new(CliObserver { last: AtomicU64::new(0) });
            match snag_core::download_to_file(url.clone(), dest.clone(), observer).await {
                Ok(result) => {
                    println!(
                        "downloaded {} bytes to {} ({})",
                        result.bytes,
                        result.path,
                        result.content_type.as_deref().unwrap_or("unknown type")
                    );
                    ExitCode::SUCCESS
                }
                Err(e) => {
                    eprintln!("error: {e}");
                    ExitCode::FAILURE
                }
            }
        }
        Some("ig-parse") => {
            let Some(path) = args.get(2) else {
                eprintln!("usage: snag-cli ig-parse <html-file>");
                return ExitCode::from(2);
            };
            let html = match std::fs::read_to_string(path) {
                Ok(h) => h,
                Err(e) => {
                    eprintln!("error: {e}");
                    return ExitCode::FAILURE;
                }
            };
            match snag_core::ig::parse_instagram_html(html).await {
                Ok(media) => {
                    println!("{}", serde_json::to_string_pretty(&media).unwrap_or_default());
                    ExitCode::SUCCESS
                }
                Err(e) => {
                    eprintln!("error: {e}");
                    ExitCode::FAILURE
                }
            }
        }
        _ => {
            println!("{}", snag_core::core_version());
            println!("usage: snag-cli resolve <url> | detect <url> | download <url> <dest>");
            ExitCode::SUCCESS
        }
    }
}

struct CliObserver {
    last: AtomicU64,
}

impl DownloadObserver for CliObserver {
    fn on_progress(&self, downloaded: u64, total: Option<u64>) {
        let pct = total
            .filter(|t| *t > 0)
            .map(|t| downloaded.saturating_mul(100) / t)
            .unwrap_or(0);
        let last = self.last.load(Ordering::Relaxed);
        if pct >= last + 10 || (total.is_some() && downloaded == total.unwrap_or(0)) {
            self.last.store(pct, Ordering::Relaxed);
            match total {
                Some(t) => eprintln!("{pct}% ({downloaded}/{t})"),
                None => eprintln!("{downloaded} bytes"),
            }
        }
    }

    fn is_cancelled(&self) -> bool {
        false
    }
}
