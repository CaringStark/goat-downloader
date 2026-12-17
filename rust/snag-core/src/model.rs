//! Shared data model for resolved media.

use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Serialize, Deserialize, uniffi::Enum)]
pub enum Platform {
    X,
    Instagram,
    Tiktok,
    Pinterest,
    Facebook,
    Threads,
    Bluesky,
}

impl Platform {
    pub fn id(self) -> &'static str {
        match self {
            Platform::X => "x",
            Platform::Instagram => "instagram",
            Platform::Tiktok => "tiktok",
            Platform::Pinterest => "pinterest",
            Platform::Facebook => "facebook",
            Platform::Threads => "threads",
            Platform::Bluesky => "bluesky",
        }
    }

    pub fn display_name(self) -> &'static str {
        match self {
            Platform::X => "X",
            Platform::Instagram => "Instagram",
            Platform::Tiktok => "TikTok",
            Platform::Pinterest => "Pinterest",
            Platform::Facebook => "Facebook",
            Platform::Threads => "Threads",
            Platform::Bluesky => "Bluesky",
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Serialize, Deserialize, uniffi::Enum)]
pub enum MediaKind {
    Video,
    Gif,
    Hls,
    Photo,
    Audio,
}

impl MediaKind {
    pub fn id(self) -> &'static str {
        match self {
            MediaKind::Video => "video",
            MediaKind::Gif => "gif",
            MediaKind::Hls => "hls",
            MediaKind::Photo => "photo",
            MediaKind::Audio => "audio",
        }
    }
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct MediaItem {
    pub url: String,
    pub kind: MediaKind,
    pub width: Option<u32>,
    pub height: Option<u32>,
    pub bitrate: Option<u64>,
    pub size_bytes: Option<u64>,
    pub container: Option<String>,
    pub duration_ms: Option<u64>,
    pub quality_label: Option<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct ResolvedMedia {
    pub platform: Platform,
    pub id: String,
    pub title: String,
    pub author_name: String,
    pub author_handle: String,
    pub author_avatar: Option<String>,
    pub thumbnail: Option<String>,
    pub items: Vec<MediaItem>,
    pub source_url: String,
    pub created_at: Option<String>,
    pub duration_ms: Option<u64>,
}

#[derive(Debug, Clone, PartialEq, Eq, thiserror::Error, uniffi::Error)]
pub enum ExtractError {
    #[error("unsupported link")]
    UnsupportedLink,
    #[error("no post found in that link")]
    NoPostId,
    #[error("post not found or deleted")]
    NotFound,
    #[error("post has no downloadable media")]
    NoMedia,
    #[error("rate limited - try again later")]
    RateLimited,
    #[error("network error")]
    Network,
    #[error("unexpected response")]
    UnexpectedResponse,
    #[error("this platform needs the in-app browser")]
    BrowserRequired,
    #[error("login required or post unavailable")]
    LoginRequired,
}
