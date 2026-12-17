//! Snag core engine.
//!
//! Phase 1: data model, extractor interface + registry, X extractor, HLS parsing.
//! The UniFFI surface is deliberately small until Phase 2 wires async resolve.

pub mod download;
pub mod hls;
pub mod ig;
pub mod model;
pub mod platform;
pub mod probe;
pub mod x;

pub use model::*;
pub use platform::{detect_platform, normalize_url, resolve, PlatformExtractor, Registry};
pub use download::{download_to_file, DownloadError, DownloadObserver, DownloadResult};

uniffi::setup_scaffolding!();

/// Human-readable identity of the core library, produced by Rust.
#[uniffi::export]
pub fn core_version() -> String {
    format!("snag-core {}", env!("CARGO_PKG_VERSION"))
}

/// Platform name for a link, or None when nothing claims it.
#[uniffi::export]
pub fn platform_for(input: String) -> Option<Platform> {
    detect_platform(&input)
}

/// Resolve a link into metadata + downloadable variants. Async on the Kotlin side.
#[uniffi::export(async_runtime = "tokio")]
pub async fn resolve_url(input: String) -> Result<ResolvedMedia, ExtractError> {
    resolve(&input).await
}
