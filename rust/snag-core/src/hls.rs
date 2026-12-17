//! Minimal HLS master playlist parsing. Video download uses this in Phase 3.

use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct HlsVariant {
    pub uri: String,
    pub bandwidth: Option<u64>,
    pub width: Option<u32>,
    pub height: Option<u32>,
    pub codecs: Option<String>,
}

pub fn is_master_playlist(text: &str) -> bool {
    text.contains("#EXT-X-STREAM-INF")
}

pub fn parse_master_playlist(text: &str) -> Vec<HlsVariant> {
    let mut out = Vec::new();
    let mut pending: Option<HlsVariant> = None;

    for raw in text.lines() {
        let line = raw.trim();
        if line.is_empty() {
            continue;
        }
        if let Some(rest) = line.strip_prefix("#EXT-X-STREAM-INF:") {
            let mut variant = HlsVariant {
                uri: String::new(),
                bandwidth: None,
                width: None,
                height: None,
                codecs: None,
            };
            for part in split_attrs(rest) {
                if let Some((key, value)) = part.split_once('=') {
                    let value = value.trim().trim_matches('"');
                    match key.trim() {
                        "BANDWIDTH" => variant.bandwidth = value.parse().ok(),
                        "RESOLUTION" => {
                            if let Some((w, h)) = value.split_once('x') {
                                variant.width = w.parse().ok();
                                variant.height = h.parse().ok();
                            }
                        }
                        "CODECS" => variant.codecs = Some(value.to_string()),
                        _ => {}
                    }
                }
            }
            pending = Some(variant);
        } else if line.starts_with('#') {
            continue;
        } else if let Some(mut variant) = pending.take() {
            variant.uri = line.to_string();
            out.push(variant);
        }
    }
    out
}

/// Resolve relative rendition URIs against the playlist's own URL.
pub fn resolve_against(base: &str, variants: &[HlsVariant]) -> Vec<HlsVariant> {
    let Ok(base_url) = url::Url::parse(base) else {
        return variants.to_vec();
    };
    variants
        .iter()
        .map(|v| {
            let uri = base_url
                .join(&v.uri)
                .map(|u| u.to_string())
                .unwrap_or_else(|_| v.uri.clone());
            HlsVariant { uri, ..v.clone() }
        })
        .collect()
}

fn split_attrs(s: &str) -> Vec<&str> {
    let mut parts = Vec::new();
    let mut start = 0;
    let mut in_quotes = false;
    for (i, b) in s.bytes().enumerate() {
        match b {
            b'"' => in_quotes = !in_quotes,
            b',' if !in_quotes => {
                parts.push(&s[start..i]);
                start = i + 1;
            }
            _ => {}
        }
    }
    parts.push(&s[start..]);
    parts
}

#[cfg(test)]
mod tests {
    use super::*;

    const FIXTURE: &str = include_str!("../tests/fixtures/x_video_1879171794495742015.m3u8");

    #[test]
    fn parses_master_playlist() {
        assert!(is_master_playlist(FIXTURE));
        let v = parse_master_playlist(FIXTURE);
        assert_eq!(v.len(), 3);
        assert_eq!((v[0].width, v[0].height), (Some(320), Some(472)));
        assert_eq!(v[0].bandwidth, Some(287457));
        assert_eq!((v[2].width, v[2].height), (Some(720), Some(1066)));
        // CODECS contains a comma inside quotes — must stay intact.
        assert_eq!(v[2].codecs.as_deref(), Some("mp4a.40.2,avc1.640020"));
        assert!(v[0].uri.ends_with(".m3u8"));
    }

    #[test]
    fn resolves_relative_uris() {
        let v = parse_master_playlist(FIXTURE);
        let r = resolve_against(
            "https://video.twimg.com/ext_tw_video/1879171688824528896/pu/pl/pkVuEGYdviXpWM1K.m3u8",
            &v,
        );
        assert!(r[0].uri.starts_with("https://video.twimg.com/ext_tw_video/"));
    }
}
