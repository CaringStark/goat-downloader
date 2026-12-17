//! Instagram extractor.
//!
//! Instagram serves media only to browser-fingerprinted requests: a plain HTTP
//! client gets a JS shell / login wall. The Android shell therefore loads the
//! permalink in a WebView and hands the resulting HTML to `parse_instagram_html`.
//! This module owns URL detection and parsing of the page's embedded JSON.

use async_trait::async_trait;
use serde_json::Value;
use url::Url;

use crate::model::*;
use crate::platform::PlatformExtractor;

pub struct InstagramExtractor;

#[async_trait]
impl PlatformExtractor for InstagramExtractor {
    fn platform(&self) -> Platform {
        Platform::Instagram
    }

    fn matches(&self, url: &Url) -> bool {
        let host = url.host_str().unwrap_or("").to_ascii_lowercase();
        let host = host.strip_prefix("www.").unwrap_or(&host);
        matches!(
            host,
            "instagram.com" | "m.instagram.com" | "instagr.am" | "www.instagr.am" | "l.instagram.com"
        )
    }

    async fn resolve(&self, _url: &Url) -> Result<ResolvedMedia, ExtractError> {
        Err(ExtractError::BrowserRequired)
    }
}

/// Parse the HTML of a logged-out Instagram permalink page.
pub fn parse_html(html: &str) -> Result<ResolvedMedia, ExtractError> {
    let node = find_polaris(html).ok_or(ExtractError::LoginRequired)?;
    let product = node
        .get("if_not_gated_logged_out")
        .or_else(|| node.get("if_not_gated_logged_in"))
        .unwrap_or(&node);
    if product.get("media_type").is_none()
        && product.get("video_versions").is_none()
        && product.get("image_versions2").is_none()
    {
        return Err(ExtractError::LoginRequired);
    }

    let code = product
        .get("code")
        .and_then(Value::as_str)
        .or_else(|| node.get("code").and_then(Value::as_str))
        .unwrap_or("")
        .to_string();

    let user = product.get("user");
    let author_handle = user
        .and_then(|u| u.get("username"))
        .and_then(Value::as_str)
        .unwrap_or("")
        .to_string();
    let author_name = user
        .and_then(|u| u.get("full_name"))
        .and_then(Value::as_str)
        .unwrap_or("")
        .to_string();
    let author_avatar = user
        .and_then(|u| u.get("profile_pic_url"))
        .and_then(Value::as_str)
        .map(str::to_string);

    let caption = product
        .get("caption")
        .and_then(|c| c.get("text"))
        .and_then(Value::as_str)
        .unwrap_or("")
        .to_string();
    let title = if caption.trim().is_empty() {
        format!("Instagram post {code}")
    } else {
        caption
    };

    let thumbnail = best_image(product).map(|(url, _, _)| url);

    let mut items = Vec::new();
    let media_type = product.get("media_type").and_then(Value::as_u64).unwrap_or(0);
    if media_type == 8 {
        if let Some(arr) = product.get("carousel_media").and_then(Value::as_array) {
            for node in arr {
                collect_items(node, &mut items);
            }
        }
    } else {
        collect_items(product, &mut items);
    }
    // Instagram repeats the same URL under several type codes; keep one.
    let mut seen = std::collections::HashSet::new();
    items.retain(|it| seen.insert(it.url.clone()));
    if items.is_empty() {
        return Err(ExtractError::NoMedia);
    }
    items.sort_by_key(|it| {
        let rank = match it.kind {
            MediaKind::Video | MediaKind::Gif => 0u8,
            MediaKind::Hls => 1,
            MediaKind::Audio => 2,
            MediaKind::Photo => 3,
        };
        (
            rank,
            std::cmp::Reverse(
                u64::from(it.width.unwrap_or(0)) * u64::from(it.height.unwrap_or(0)),
            ),
        )
    });

    let id = if code.is_empty() {
        product
            .get("pk")
            .and_then(Value::as_u64)
            .map(|n| n.to_string())
            .unwrap_or_default()
    } else {
        code.clone()
    };

    Ok(ResolvedMedia {
        platform: Platform::Instagram,
        id,
        title,
        author_name,
        author_handle,
        author_avatar,
        thumbnail,
        items,
        source_url: format!("https://www.instagram.com/reel/{code}/"),
        created_at: product
            .get("taken_at")
            .and_then(Value::as_u64)
            .map(|n| n.to_string()),
        duration_ms: duration_ms(product),
    })
}

/// Async UniFFI entry: parse WebView HTML, then probe item sizes.
#[uniffi::export(async_runtime = "tokio")]
pub async fn parse_instagram_html(html: String) -> Result<ResolvedMedia, ExtractError> {
    let mut media = parse_html(&html)?;
    let client = reqwest::Client::builder()
        .user_agent(
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36",
        )
        .connect_timeout(std::time::Duration::from_secs(15))
        .build()
        .map_err(|_| ExtractError::Network)?;
    crate::probe::probe_media_sizes(&client, &mut media).await;
    Ok(media)
}

fn collect_items(node: &Value, out: &mut Vec<MediaItem>) {
    let mut videos: Vec<((u64, i64), MediaItem)> = Vec::new();
    if let Some(arr) = node.get("video_versions").and_then(Value::as_array) {
        for v in arr {
            let Some(url) = v.get("url").and_then(Value::as_str) else {
                continue;
            };
            let rank = v.get("type").and_then(Value::as_i64).unwrap_or(0);
            let width = v.get("width").and_then(Value::as_u64).map(|x| x as u32);
            let height = v.get("height").and_then(Value::as_u64).map(|x| x as u32);
            videos.push((
                (u64::from(width.unwrap_or(0)) * u64::from(height.unwrap_or(0)), rank),
                MediaItem {
                    url: url.to_string(),
                    kind: MediaKind::Video,
                    width,
                    height,
                    bitrate: None,
                    size_bytes: None,
                    container: Some("mp4".into()),
                    duration_ms: duration_ms(node),
                    quality_label: width.zip(height).map(|(w, h)| format!("{}p", w.min(h))),
                },
            ));
        }
    }
    // Higher type codes are the better renditions.
    videos.sort_by_key(|(rank, _)| std::cmp::Reverse(*rank));
    out.extend(videos.into_iter().map(|(_, item)| item));

    let has_video = node
        .get("video_versions")
        .and_then(Value::as_array)
        .map(|a| !a.is_empty())
        .unwrap_or(false);
    if !has_video {
        if let Some((url, width, height)) = best_image(node) {
            out.push(MediaItem {
                url,
                kind: MediaKind::Photo,
                width,
                height,
                bitrate: None,
                size_bytes: None,
                container: Some("jpg".into()),
                duration_ms: None,
                quality_label: None,
            });
        }
    }
}

fn best_image(node: &Value) -> Option<(String, Option<u32>, Option<u32>)> {
    let cands = node
        .pointer("/image_versions2/candidates")
        .and_then(Value::as_array)?;
    let best = cands
        .iter()
        .max_by_key(|c| c.get("width").and_then(Value::as_u64).unwrap_or(0))?;
    let url = best.get("url").and_then(Value::as_str)?.to_string();
    Some((
        url,
        best.get("width").and_then(Value::as_u64).map(|v| v as u32),
        best.get("height").and_then(Value::as_u64).map(|v| v as u32),
    ))
}

fn duration_ms(node: &Value) -> Option<u64> {
    let secs = node
        .pointer("/clips_metadata/video_duration")
        .and_then(Value::as_f64)
        .or_else(|| node.get("video_duration").and_then(Value::as_f64));
    secs.map(|s| (s * 1000.0).round() as u64)
}

fn find_polaris(html: &str) -> Option<Value> {
    for body in script_bodies(html) {
        if !body.contains("xig_polaris_media")
            && !body.contains("xig_fetch_media")
            && !body.contains("xdt_api__v1__media__shortcode__web_info")
        {
            continue;
        }
        let trimmed = body.trim();
        if !(trimmed.starts_with('{') || trimmed.starts_with('[')) {
            continue;
        }
        if let Ok(value) = serde_json::from_str::<Value>(trimmed) {
            for key in [
                "xig_polaris_media",
                "xig_fetch_media",
                "xdt_api__v1__media__shortcode__web_info",
            ] {
                if let Some(found) = find_key(&value, key) {
                    return Some(found.clone());
                }
            }
        }
    }
    None
}

fn find_key<'a>(value: &'a Value, key: &str) -> Option<&'a Value> {
    match value {
        Value::Object(map) => {
            if let Some(found) = map.get(key) {
                return Some(found);
            }
            for v in map.values() {
                if let Some(found) = find_key(v, key) {
                    return Some(found);
                }
            }
            None
        }
        Value::Array(arr) => {
            for v in arr {
                if let Some(found) = find_key(v, key) {
                    return Some(found);
                }
            }
            None
        }
        _ => None,
    }
}

fn script_bodies(html: &str) -> Vec<&str> {
    let mut out = Vec::new();
    let mut rest = html;
    while let Some(idx) = rest.find("<script") {
        let after = &rest[idx..];
        let Some(gt) = after.find('>') else { break };
        let body_start = gt + 1;
        let after_start = &after[body_start..];
        let Some(end) = after_start.find("</script>") else {
            break;
        };
        out.push(&after_start[..end]);
        rest = &after_start[end + 9..];
    }
    out
}

#[cfg(test)]
mod tests {
    use super::*;

    const FIXTURE: &str = include_str!("../tests/fixtures/ig_reel_DVNLU52gCAP.html");

    #[test]
    fn parses_video_reel_fixture() {
        let m = parse_html(FIXTURE).unwrap();
        assert_eq!(m.platform, Platform::Instagram);
        assert_eq!(m.id, "DVNLU52gCAP");
        assert_eq!(m.author_handle, "lanceoca");
        assert_eq!(m.author_name, "Lance Oca");
        let videos: Vec<_> = m.items.iter().filter(|i| i.kind == MediaKind::Video).collect();
        assert_eq!(videos.len(), 1);
        assert!(videos.iter().all(|v| v.url.starts_with("https://") && v.container.as_deref() == Some("mp4")));
        assert!(m.thumbnail.is_some());
    }

    #[test]
    fn missing_data_is_login_required() {
        assert_eq!(parse_html("<html><body>nope</body></html>"), Err(ExtractError::LoginRequired));
    }

    #[test]
    fn parses_logged_in_fetch_media_shape() {
        let html = r#"<html><body><script>{"data":{"xig_fetch_media":{"code":"ABC123","media_type":2,"user":{"username":"u","full_name":"U"},"caption":{"text":"t"},"video_versions":[{"type":101,"url":"https://cdn/a.mp4","width":720,"height":1280},{"type":103,"url":"https://cdn/b.mp4","width":1080,"height":1920}],"image_versions2":{"candidates":[{"url":"https://cdn/t.jpg","width":640,"height":1136}]}}}}</script></body></html>"#;
        let m = parse_html(html).unwrap();
        assert_eq!(m.id, "ABC123");
        let ids: Vec<_> = m.items.iter().map(|i| i.url.clone()).collect();
        assert_eq!(ids, vec!["https://cdn/b.mp4", "https://cdn/a.mp4"]);
        assert_eq!(m.items[0].quality_label.as_deref(), Some("1080p"));
    }
}
