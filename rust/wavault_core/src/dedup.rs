use std::collections::HashMap;
use std::fs::{self, File};
use std::io::Read;
use std::path::{Component, Path, PathBuf};
use std::sync::OnceLock;

use regex::Regex;
use sha2::{Digest, Sha256};

use crate::date_parse::strip_invisible;
use crate::{NativeMediaType, NativeParsedMessage};

const HASH_BUFFER_SIZE: usize = 64 * 1024;

const OMITTED_PHRASES: &[&str] = &[
    "media tidak disertakan",
    "media omitted",
    "image omitted",
    "video omitted",
    "audio omitted",
    "sticker omitted",
    "document omitted",
    "gif omitted",
];

fn any_edited_regex() -> &'static Regex {
    static RE: OnceLock<Regex> = OnceLock::new();
    RE.get_or_init(|| {
        Regex::new(r"(?i)<(?:pesan(?:\s+ini)?\s+diedit|this\s+message\s+was\s+edited)>").unwrap()
    })
}

fn android_media_regex() -> &'static Regex {
    static RE: OnceLock<Regex> = OnceLock::new();
    RE.get_or_init(|| {
        Regex::new(r"(?i)^[^\r\n]+?\s*\((?:file attached|file terlampir)\)(?:\r?\n([\s\S]*))?$")
            .unwrap()
    })
}

fn ios_media_regex() -> &'static Regex {
    static RE: OnceLock<Regex> = OnceLock::new();
    RE.get_or_init(|| {
        Regex::new(r"(?i)^<(?:attached|terlampir):\s*[^\r\n>]+>(?:\r?\n([\s\S]*))?$").unwrap()
    })
}

fn omitted_bracketed_regex() -> &'static Regex {
    static RE: OnceLock<Regex> = OnceLock::new();
    RE.get_or_init(|| {
        Regex::new(
            r"(?i)(?:<\s*(?:media\s+tidak\s+disertakan|media\s+omitted|(?:image|video|audio|sticker|document|gif)\s+omitted)\s*>|\[\s*(?:media\s+tidak\s+disertakan|media\s+omitted|(?:image|video|audio|sticker|document|gif)\s+omitted)\s*\])",
        )
        .unwrap()
    })
}

fn multi_space_regex() -> &'static Regex {
    static RE: OnceLock<Regex> = OnceLock::new();
    RE.get_or_init(|| Regex::new(r" {2,}").unwrap())
}

pub struct MediaHashCache {
    canonical_base: Option<PathBuf>,
    cache: HashMap<String, Option<String>>,
}

impl MediaHashCache {
    pub fn new(media_dir: Option<&Path>) -> Self {
        let canonical_base = media_dir.and_then(|dir| fs::canonicalize(dir).ok());
        Self {
            canonical_base,
            cache: HashMap::new(),
        }
    }

    pub fn hash_of(&mut self, relative_path: &str) -> Option<String> {
        if let Some(cached) = self.cache.get(relative_path) {
            return cached.clone();
        }
        let computed = self.compute_sha256(relative_path);
        self.cache
            .insert(relative_path.to_string(), computed.clone());
        computed
    }

    fn compute_sha256(&self, relative_path: &str) -> Option<String> {
        let base = self.canonical_base.as_ref()?;
        let rel = Path::new(relative_path);
        if rel.is_absolute()
            || rel
                .components()
                .any(|c| matches!(c, Component::ParentDir | Component::RootDir | Component::Prefix(_)))
        {
            return None;
        }
        let target = fs::canonicalize(base.join(rel)).ok()?;
        if !target.is_file() || !target.starts_with(base) {
            return None;
        }

        let mut file = File::open(&target).ok()?;
        let mut hasher = Sha256::new();
        let mut buf = vec![0u8; HASH_BUFFER_SIZE];
        loop {
            let read = file.read(&mut buf).ok()?;
            if read == 0 {
                break;
            }
            hasher.update(&buf[..read]);
        }
        let digest = hasher.finalize();
        let mut hex = String::with_capacity(digest.len() * 2);
        for b in digest {
            use std::fmt::Write;
            let _ = write!(&mut hex, "{b:02x}");
        }
        Some(hex)
    }
}

struct FormattedForDedup {
    display_text: String,
    has_omitted_media: bool,
}

pub fn is_consecutive_duplicate(
    previous: Option<&NativeParsedMessage>,
    current: &NativeParsedMessage,
    hash_cache: &mut MediaHashCache,
) -> bool {
    let Some(prev) = previous else {
        return false;
    };
    if prev.sender.is_none() || prev.sender != current.sender {
        return false;
    }
    if prev.timestamp_epoch / 60_000 != current.timestamp_epoch / 60_000 {
        return false;
    }

    if prev.media_type != NativeMediaType::None && current.media_type != NativeMediaType::None {
        let prev_path = match prev.media_relative_path.as_deref() {
            Some(p) if !p.trim().is_empty() => p,
            _ => return false,
        };
        let cur_path = match current.media_relative_path.as_deref() {
            Some(p) if !p.trim().is_empty() => p,
            _ => return false,
        };
        let prev_caption = format_for_dedup(&prev.content, prev.media_type).display_text;
        let cur_caption = format_for_dedup(&current.content, current.media_type).display_text;
        if prev_caption != cur_caption {
            return false;
        }
        if prev_path.to_lowercase() == cur_path.to_lowercase() {
            return true;
        }
        if let (Some(prev_hash), Some(cur_hash)) =
            (hash_cache.hash_of(prev_path), hash_cache.hash_of(cur_path))
        {
            if prev_hash == cur_hash {
                return true;
            }
        }
        return false;
    }

    if prev.media_type == NativeMediaType::None && current.media_type == NativeMediaType::None {
        let prev_fmt = format_for_dedup(&prev.content, NativeMediaType::None);
        let cur_fmt = format_for_dedup(&current.content, NativeMediaType::None);
        return prev_fmt.has_omitted_media
            && cur_fmt.has_omitted_media
            && prev_fmt.display_text == cur_fmt.display_text;
    }

    false
}

fn format_for_dedup(raw_content: &str, media_type: NativeMediaType) -> FormattedForDedup {
    let mut working = strip_invisible(raw_content);
    if media_type != NativeMediaType::None {
        working = strip_media_marker(&working);
    }
    if any_edited_regex().is_match(&working) {
        working = strip_edited_markers(&working);
    }

    if media_type == NativeMediaType::None {
        let (without_omitted, has_omitted_media) = strip_omitted_media_markers(&working);
        let omitted_trimmed = without_omitted.trim();
        if has_omitted_media {
            return if omitted_trimmed.is_empty() {
                FormattedForDedup {
                    display_text: "Media tidak disertakan".to_string(),
                    has_omitted_media: true,
                }
            } else {
                FormattedForDedup {
                    display_text: omitted_trimmed.to_string(),
                    has_omitted_media: true,
                }
            };
        }
        return FormattedForDedup {
            display_text: working.trim().to_string(),
            has_omitted_media: false,
        };
    }

    FormattedForDedup {
        display_text: working.trim().to_string(),
        has_omitted_media: false,
    }
}

fn strip_media_marker(text: &str) -> String {
    let trimmed_start = text.trim_start();
    if let Some(caps) = android_media_regex().captures(trimmed_start) {
        return caps
            .get(1)
            .map(|m| m.as_str().to_string())
            .unwrap_or_default();
    }
    if let Some(caps) = ios_media_regex().captures(trimmed_start) {
        return caps
            .get(1)
            .map(|m| m.as_str().to_string())
            .unwrap_or_default();
    }
    text.to_string()
}

fn strip_edited_markers(text: &str) -> String {
    let edited_re = any_edited_regex();
    let space_re = multi_space_regex();
    let mut cleaned: Vec<String> = Vec::new();
    for line in text.split('\n') {
        let without_cr = line.trim_end_matches('\r');
        if !edited_re.is_match(without_cr) {
            cleaned.push(without_cr.to_string());
        } else {
            let replaced = edited_re.replace_all(without_cr, " ");
            let collapsed = space_re.replace_all(&replaced, " ");
            let stripped = collapsed.trim();
            if !stripped.is_empty() {
                cleaned.push(stripped.to_string());
            }
        }
    }
    cleaned.join("\n").trim().to_string()
}

fn strip_omitted_media_markers(text: &str) -> (String, bool) {
    let omitted_re = omitted_bracketed_regex();
    let space_re = multi_space_regex();
    let mut found = false;
    let mut cleaned: Vec<String> = Vec::new();
    for line in text.split('\n') {
        let without_cr = line.trim_end_matches('\r');
        let line_normalized = unwrap_brackets(without_cr.trim())
            .trim_end_matches('.')
            .to_lowercase();
        if OMITTED_PHRASES.contains(&line_normalized.as_str()) {
            found = true;
        } else if omitted_re.is_match(without_cr) {
            found = true;
            let replaced = omitted_re.replace_all(without_cr, " ");
            let collapsed = space_re.replace_all(&replaced, " ");
            let stripped = collapsed.trim();
            if !stripped.is_empty() {
                cleaned.push(stripped.to_string());
            }
        } else {
            cleaned.push(without_cr.to_string());
        }
    }
    (cleaned.join("\n").trim().to_string(), found)
}

fn unwrap_brackets(value: &str) -> &str {
    let s = value
        .strip_prefix('<')
        .and_then(|v| v.strip_suffix('>'))
        .unwrap_or(value);
    let s = s
        .strip_prefix('[')
        .and_then(|v| v.strip_suffix(']'))
        .unwrap_or(s);
    s.trim()
}
