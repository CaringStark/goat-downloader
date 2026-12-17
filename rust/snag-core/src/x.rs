//! X (Twitter) extractor.
//!
//! Uses the public tweet-result endpoint that embedded tweets use. No login,
//! no per-app bearer. It is undocumented and can change at any time, which is
//! why it lives behind `PlatformExtractor`.

use async_trait::async_trait;
use regex::Regex;
use serde::Deserialize;
use std::sync::OnceLock;
use std::time::Duration;
use url::Url;

use crate::model::*;
use crate::platform::PlatformExtractor;

const USER_AGENT: &str = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36";

pub struct XExtractor {
    client: reqwest::Client,
}

impl XExtractor {
    pub fn new() -> Self {
        let client = reqwest::Client::builder()
            .user_agent(USER_AGENT)
            .timeout(Duration::from_secs(20))
            .build()
            .expect("reqwest client");
        Self { client }
    }

    pub fn extract_post_id(url: &Url) -> Option<String> {
        static RE: OnceLock<Regex> = OnceLock::new();
        let re = RE.get_or_init(|| Regex::new(r"/(?:status|statuses)/(\d{1,25})").unwrap());
        re.captures(url.path()).map(|c| c[1].to_string())
    }

    /// HEAD each progressive/photo URL for an exact Content-Length so the UI can
    /// show what a variant will cost before downloading. HLS is skipped (a
    /// playlist's size says nothing about the stream).
    async fn probe_sizes(&self, media: &mut ResolvedMedia) {
        crate::probe::probe_media_sizes(&self.client, media).await;
    }

    fn syndication_url(id: &str) -> String {
        format!("https://cdn.syndication.twimg.com/tweet-result?id={id}&lang=en&token=a")
    }

    pub fn parse_response(body: &str, requested_id: &str) -> Result<ResolvedMedia, ExtractError> {
        let tweet: TweetResult =
            serde_json::from_str(body).map_err(|_| ExtractError::UnexpectedResponse)?;

        if tweet.typename.as_deref() == Some("TweetTombstone") {
            return Err(ExtractError::NotFound);
        }

        let id = tweet
            .id_str
            .clone()
            .unwrap_or_else(|| requested_id.to_string());

        let mut items: Vec<MediaItem> = Vec::new();
        let mut thumbnail: Option<String> = None;
        let mut duration_ms: Option<u64> = None;

        for m in &tweet.media_details {
            let mtype = m.media_type.as_deref().unwrap_or("");
            let dims = m.original_info.as_ref().and_then(|o| o.width.zip(o.height));

            match mtype {
                "video" | "animated_gif" => {
                    let kind = if mtype == "animated_gif" {
                        MediaKind::Gif
                    } else {
                        MediaKind::Video
                    };
                    if thumbnail.is_none() {
                        thumbnail = m.media_url_https.clone();
                    }
                    let Some(vi) = &m.video_info else { continue };
                    if duration_ms.is_none() {
                        duration_ms = vi.duration_millis;
                    }
                    for v in &vi.variants {
                        let Some(u) = v.url.as_deref() else { continue };
                        let ctype = v.content_type.as_deref().unwrap_or("");
                        if ctype == "application/x-mpegURL" || u.contains(".m3u8") {
                            items.push(MediaItem {
                                url: u.to_string(),
                                kind: MediaKind::Hls,
                                width: dims.map(|d| d.0),
                                height: dims.map(|d| d.1),
                                bitrate: None,
                                size_bytes: None,
                                container: Some("m3u8".into()),
                                duration_ms: vi.duration_millis,
                                quality_label: None,
                            });
                        } else if ctype.starts_with("video/") {
                            let d = parse_dims_from_url(u).or(dims);
                            items.push(MediaItem {
                                url: u.to_string(),
                                kind,
                                width: d.map(|x| x.0),
                                height: d.map(|x| x.1),
                                bitrate: v.bitrate,
                                size_bytes: None,
                                container: Some("mp4".into()),
                                duration_ms: vi.duration_millis,
                                // Vertical video: the short side is the conventional "....p".
                                quality_label: d.map(|x| format!("{}p", x.1.min(x.0))),
                            });
                        }
                    }
                }
                "photo" => {
                    if let Some(u) = &m.media_url_https {
                        let full = upgrade_photo_url(u);
                        items.push(MediaItem {
                            url: full,
                            kind: MediaKind::Photo,
                            width: dims.map(|d| d.0),
                            height: dims.map(|d| d.1),
                            bitrate: None,
                            size_bytes: None,
                            container: Some("jpg".into()),
                            duration_ms: None,
                            quality_label: None,
                        });
                        if thumbnail.is_none() {
                            thumbnail = Some(u.clone());
                        }
                    }
                }
                _ => {}
            }
        }

        if items.is_empty() {
            return Err(ExtractError::NoMedia);
        }

        // Best quality first: videos/GIFs by bitrate desc, then HLS, then photos.
        items.sort_by_key(|it| {
            let rank = match it.kind {
                MediaKind::Video | MediaKind::Gif => 0u8,
                MediaKind::Hls => 1,
                MediaKind::Audio => 2,
                MediaKind::Photo => 3,
            };
            (rank, std::cmp::Reverse(it.bitrate.unwrap_or(0)))
        });

        let user = tweet.user.as_ref();
        let author_name = user.and_then(|u| u.name.clone()).unwrap_or_default();
        let author_handle = user.and_then(|u| u.screen_name.clone()).unwrap_or_default();
        let author_avatar = user.and_then(|u| u.profile_image_url_https.clone());
        let title = tweet
            .text
            .clone()
            .map(|t| t.trim().to_string())
            .filter(|t| !t.is_empty())
            .unwrap_or_else(|| format!("Post {id}"));

        Ok(ResolvedMedia {
            platform: Platform::X,
            source_url: format!("https://x.com/i/status/{id}"),
            id,
            title,
            author_name,
            author_handle,
            author_avatar,
            thumbnail,
            items,
            created_at: tweet.created_at,
            duration_ms,
        })
    }
}

impl Default for XExtractor {
    fn default() -> Self {
        Self::new()
    }
}

#[async_trait]
impl PlatformExtractor for XExtractor {
    fn platform(&self) -> Platform {
        Platform::X
    }

    fn matches(&self, url: &Url) -> bool {
        let host = url.host_str().unwrap_or("").to_ascii_lowercase();
        let host = host.strip_prefix("www.").unwrap_or(&host);
        matches!(
            host,
            "x.com" | "twitter.com" | "mobile.x.com" | "mobile.twitter.com" | "m.twitter.com"
        )
    }

    async fn resolve(&self, url: &Url) -> Result<ResolvedMedia, ExtractError> {
        let id = Self::extract_post_id(url).ok_or(ExtractError::NoPostId)?;
        let resp = self
            .client
            .get(Self::syndication_url(&id))
            .header("Accept", "application/json")
            .send()
            .await
            .map_err(|_| ExtractError::Network)?;

        let status = resp.status().as_u16();
        if status == 404 {
            return Err(ExtractError::NotFound);
        }
        if status == 429 {
            return Err(ExtractError::RateLimited);
        }
        if !resp.status().is_success() {
            return Err(ExtractError::UnexpectedResponse);
        }
        let body = resp.text().await.map_err(|_| ExtractError::Network)?;
        let mut media = Self::parse_response(&body, &id)?;
        self.probe_sizes(&mut media).await;
        Ok(media)
    }
}

fn parse_dims_from_url(u: &str) -> Option<(u32, u32)> {
    static RE: OnceLock<Regex> = OnceLock::new();
    let re = RE.get_or_init(|| Regex::new(r"/(\d{2,5})x(\d{2,5})/").unwrap());
    re.captures(u)
        .and_then(|c| Some((c[1].parse().ok()?, c[2].parse().ok()?)))
}

fn upgrade_photo_url(u: &str) -> String {
    match Url::parse(u) {
        Ok(mut p) => {
            p.set_query(Some("name=orig"));
            p.to_string()
        }
        Err(_) => u.to_string(),
    }
}

#[derive(Debug, Default, Deserialize)]
struct TweetResult {
    #[serde(rename = "__typename", default)]
    typename: Option<String>,
    #[serde(default)]
    id_str: Option<String>,
    #[serde(default)]
    text: Option<String>,
    #[serde(default)]
    created_at: Option<String>,
    #[serde(default)]
    user: Option<TwUser>,
    #[serde(rename = "mediaDetails", default)]
    media_details: Vec<TwMedia>,
}

#[derive(Debug, Default, Deserialize)]
struct TwUser {
    #[serde(default)]
    name: Option<String>,
    #[serde(default)]
    screen_name: Option<String>,
    #[serde(default)]
    profile_image_url_https: Option<String>,
}

#[derive(Debug, Default, Deserialize)]
struct TwMedia {
    #[serde(rename = "type", default)]
    media_type: Option<String>,
    #[serde(default)]
    media_url_https: Option<String>,
    #[serde(default)]
    original_info: Option<TwOriginalInfo>,
    #[serde(default)]
    video_info: Option<TwVideoInfo>,
}

#[derive(Debug, Default, Deserialize)]
struct TwOriginalInfo {
    #[serde(default)]
    width: Option<u32>,
    #[serde(default)]
    height: Option<u32>,
}

#[derive(Debug, Default, Deserialize)]
struct TwVideoInfo {
    #[serde(default)]
    duration_millis: Option<u64>,
    #[serde(default)]
    variants: Vec<TwVariant>,
}

#[derive(Debug, Default, Deserialize)]
struct TwVariant {
    #[serde(default)]
    bitrate: Option<u64>,
    #[serde(default)]
    content_type: Option<String>,
    #[serde(default)]
    url: Option<String>,
}

#[cfg(test)]
mod tests {
    use super::*;

    const FIXTURE: &str = include_str!("../tests/fixtures/x_video_1879171794495742015.json");
    const TWEET_ID: &str = "1879171794495742015";

    #[test]
    fn extracts_post_id_from_common_urls() {
        for (input, want) in [
            ("https://x.com/sibusawaeiiti/status/1879171794495742015", Some(TWEET_ID)),
            ("https://twitter.com/i/status/1879171794495742015", Some(TWEET_ID)),
            ("https://x.com/i/web/status/1879171794495742015/video/1", Some(TWEET_ID)),
            ("https://x.com/someone", None),
        ] {
            let url = Url::parse(input).unwrap();
            assert_eq!(
                XExtractor::extract_post_id(&url).as_deref(),
                want,
                "{input}"
            );
        }
    }

    #[test]
    fn parses_video_fixture() {
        let m = XExtractor::parse_response(FIXTURE, TWEET_ID).unwrap();
        assert_eq!(m.platform, Platform::X);
        assert_eq!(m.id, TWEET_ID);
        assert_eq!(m.author_handle, "sibusawaeiiti");
        assert_eq!(m.duration_ms, Some(58932));
        assert!(m
            .items
            .iter()
            .any(|i| i.kind == MediaKind::Hls && i.url.contains(".m3u8")));

        let mp4s: Vec<_> = m
            .items
            .iter()
            .filter(|i| i.kind == MediaKind::Video)
            .collect();
        assert_eq!(mp4s.len(), 3);
        assert_eq!(mp4s[0].bitrate, Some(2176000));
        assert_eq!(mp4s[0].height, Some(1066));
        assert_eq!(mp4s[0].quality_label.as_deref(), Some("720p"));
    }

    #[test]
    fn tombstone_is_not_found() {
        let body = r#"{"__typename":"TweetTombstone"}"#;
        assert_eq!(
            XExtractor::parse_response(body, "1"),
            Err(ExtractError::NotFound)
        );
    }

    #[test]
    fn no_media_is_an_error() {
        let body = r#"{"__typename":"Tweet","id_str":"42","text":"hi","mediaDetails":[]}"#;
        assert_eq!(
            XExtractor::parse_response(body, "42"),
            Err(ExtractError::NoMedia)
        );
    }
}
