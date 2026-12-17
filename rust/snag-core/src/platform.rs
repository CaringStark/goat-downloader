//! Extractor interface and platform registry.

use async_trait::async_trait;
use url::Url;

use crate::model::{ExtractError, Platform, ResolvedMedia};
use crate::x::XExtractor;

#[async_trait]
pub trait PlatformExtractor: Send + Sync {
    fn platform(&self) -> Platform;
    fn matches(&self, url: &Url) -> bool;
    async fn resolve(&self, url: &Url) -> Result<ResolvedMedia, ExtractError>;
}

/// Ordered set of known extractors. Add new platforms here (Phase 5).
pub struct Registry {
    extractors: Vec<Box<dyn PlatformExtractor>>,
}

impl Registry {
    pub fn new() -> Self {
        Self {
            extractors: vec![
                Box::new(XExtractor::new()),
                Box::new(crate::ig::InstagramExtractor),
            ],
        }
    }

    pub fn detect(&self, url: &Url) -> Option<Platform> {
        self.extractors
            .iter()
            .find(|e| e.matches(url))
            .map(|e| e.platform())
    }

    pub async fn resolve(&self, input: &str) -> Result<ResolvedMedia, ExtractError> {
        let url = normalize_url(input)?;
        let extractor = self
            .extractors
            .iter()
            .find(|e| e.matches(&url))
            .ok_or(ExtractError::UnsupportedLink)?;
        extractor.resolve(&url).await
    }
}

impl Default for Registry {
    fn default() -> Self {
        Self::new()
    }
}

/// Accept a bare share link ("x.com/a/status/1") or a full URL.
pub fn normalize_url(input: &str) -> Result<Url, ExtractError> {
    let trimmed = input.trim();
    if trimmed.is_empty() {
        return Err(ExtractError::UnsupportedLink);
    }
    let candidate = if trimmed.starts_with("http://") || trimmed.starts_with("https://") {
        trimmed.to_string()
    } else {
        format!("https://{trimmed}")
    };
    Url::parse(&candidate).map_err(|_| ExtractError::UnsupportedLink)
}

pub fn detect_platform(input: &str) -> Option<Platform> {
    let url = normalize_url(input).ok()?;
    Registry::new().detect(&url)
}

pub async fn resolve(input: &str) -> Result<ResolvedMedia, ExtractError> {
    Registry::new().resolve(input).await
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn detects_x_links() {
        for s in [
            "https://x.com/foo/status/1",
            "twitter.com/foo/status/1",
            "https://mobile.twitter.com/foo/status/1",
            "  https://x.com/i/status/1879171794495742015?t=abc  ",
        ] {
            assert_eq!(detect_platform(s), Some(Platform::X), "{s}");
        }
        assert_eq!(detect_platform("https://example.com/foo"), None);
        assert_eq!(detect_platform("not a url"), None);
        assert_eq!(detect_platform(""), None);
        assert_eq!(
            detect_platform("https://www.instagram.com/reel/DVNLU52gCAP/"),
            Some(Platform::Instagram)
        );
        assert_eq!(
            detect_platform("instagram.com/p/DVNLU52gCAP/"),
            Some(Platform::Instagram)
        );
    }
}
