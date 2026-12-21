use std::collections::HashMap;
use std::io::BufRead;
use std::path::Path;
use std::sync::OnceLock;

use regex::Regex;

use crate::date_parse::{normalize_timestamp, parse_to_epoch_millis, strip_invisible};
use crate::dedup::{is_consecutive_duplicate, MediaHashCache};
use crate::{
    NativeArchiveError, NativeDeltaConfig, NativeDeltaProbeResult, NativeDeltaStatus,
    NativeMediaType, NativeMessageAnchor, NativeParseSummary, NativeParsedMessage,
};

const PREVIEW_MAX_CHARS: usize = 140;

fn android_header_regex() -> &'static Regex {
    static RE: OnceLock<Regex> = OnceLock::new();
    RE.get_or_init(|| {
        Regex::new(
            r"(?i)^(\d{1,4}[./-]\d{1,2}[./-]\d{2,4}),?\s+(\d{1,2}[:.]\d{2}(?:[:.]\d{2})?(?:[\u{202F}\u{00A0}\s]*(?:am|pm|a\.m\.|p\.m\.))?)\s+-\s+(.*)$",
        )
        .unwrap()
    })
}

fn ios_header_regex() -> &'static Regex {
    static RE: OnceLock<Regex> = OnceLock::new();
    RE.get_or_init(|| {
        Regex::new(
            r"(?i)^\[(\d{1,4}[./-]\d{1,2}[./-]\d{2,4}),?\s+(\d{1,2}[:.]\d{2}(?:[:.]\d{2})?(?:[\u{202F}\u{00A0}\s]*(?:am|pm|a\.m\.|p\.m\.))?)]\s+(.*)$",
        )
        .unwrap()
    })
}

fn android_media_regex() -> &'static Regex {
    static RE: OnceLock<Regex> = OnceLock::new();
    RE.get_or_init(|| {
        Regex::new(r"(?i)^([^\r\n]+?)\s*\((?:file attached|file terlampir)\)(?:\r?\n([\s\S]*))?$")
            .unwrap()
    })
}

fn ios_media_regex() -> &'static Regex {
    static RE: OnceLock<Regex> = OnceLock::new();
    RE.get_or_init(|| {
        Regex::new(r"(?i)^<(?:attached|terlampir):\s*([^\r\n>]+)>(?:\r?\n([\s\S]*))?$").unwrap()
    })
}

struct PendingMessage {
    timestamp_raw: String,
    timestamp_epoch: i64,
    sender: Option<String>,
    content: String,
}

struct HeaderMatch {
    timestamp_raw: String,
    timestamp_epoch: i64,
    remainder: String,
}

#[cfg(test)]
pub fn parse_transcript_reader<R, F>(
    reader: R,
    media_dir: Option<&Path>,
    zone_id: &str,
    batch_size: usize,
    on_batch: F,
) -> Result<NativeParseSummary, NativeArchiveError>
where
    R: BufRead,
    F: FnMut(Vec<NativeParsedMessage>) -> Result<(), NativeArchiveError>,
{
    parse_transcript_reader_from(reader, media_dir, zone_id, 0, batch_size, on_batch)
}

pub fn parse_transcript_reader_from<R, F>(
    reader: R,
    media_dir: Option<&Path>,
    zone_id: &str,
    skip_emit_before: i32,
    batch_size: usize,
    mut on_batch: F,
) -> Result<NativeParseSummary, NativeArchiveError>
where
    R: BufRead,
    F: FnMut(Vec<NativeParsedMessage>) -> Result<(), NativeArchiveError>,
{
    let mut batch: Vec<NativeParsedMessage> = Vec::with_capacity(batch_size);
    let summary = stream_transcript(reader, media_dir, zone_id, |emitted| {
        if emitted.sequence_index >= skip_emit_before {
            batch.push(emitted.clone());
            if batch.len() >= batch_size {
                let to_emit = std::mem::take(&mut batch);
                batch.reserve(batch_size);
                on_batch(to_emit)?;
            }
        }
        Ok(true)
    })?;

    if !batch.is_empty() {
        let to_emit = std::mem::take(&mut batch);
        on_batch(to_emit)?;
    }

    Ok(summary)
}

pub fn probe_delta_reader<R: BufRead>(
    reader: R,
    media_dir: Option<&Path>,
    zone_id: &str,
    config: &NativeDeltaConfig,
) -> Result<NativeDeltaProbeResult, NativeArchiveError> {
    if config.existing_message_count <= 0 || config.tail_messages.is_empty() {
        return Ok(incompatible_result(0, 0));
    }

    let tail_map: HashMap<i32, &NativeMessageAnchor> = config
        .tail_messages
        .iter()
        .map(|anchor| (anchor.sequence_index, anchor))
        .collect();
    let expected_tail_count = tail_map.len();
    let mut matched_tail_count = 0usize;
    let mut prefix_media_count = 0i32;
    let mut aborted_incompatible = false;

    let summary = stream_transcript(reader, media_dir, zone_id, |emitted| {
        let seq = emitted.sequence_index;
        if seq == 0 && !anchor_matches(&config.first_message, emitted) {
            aborted_incompatible = true;
            return Ok(false);
        }
        if seq < config.existing_message_count {
            if emitted.media_type != NativeMediaType::None {
                prefix_media_count += 1;
            }
            if let Some(expected_tail) = tail_map.get(&seq) {
                if !anchor_matches(expected_tail, emitted) {
                    aborted_incompatible = true;
                    return Ok(false);
                }
                matched_tail_count += 1;
            }
        }
        Ok(true)
    })?;

    if aborted_incompatible
        || summary.parsed_messages < config.existing_message_count
        || matched_tail_count != expected_tail_count
        || prefix_media_count != config.existing_media_message_count
    {
        return Ok(incompatible_result(
            summary.processed_lines,
            summary.skipped_duplicates,
        ));
    }

    let new_messages = summary.parsed_messages - config.existing_message_count;
    let status = if new_messages == 0 {
        NativeDeltaStatus::UpToDate
    } else {
        NativeDeltaStatus::Compatible
    };

    Ok(NativeDeltaProbeResult {
        status,
        total_messages: summary.parsed_messages,
        new_messages,
        processed_lines: summary.processed_lines,
        last_message_preview: summary.last_message_preview,
        last_message_epoch: summary.last_message_epoch,
        skipped_duplicates: summary.skipped_duplicates,
    })
}

fn anchor_matches(expected: &NativeMessageAnchor, actual: &NativeParsedMessage) -> bool {
    expected.sequence_index == actual.sequence_index
        && expected.timestamp_epoch == actual.timestamp_epoch
        && expected.sender == actual.sender
        && expected.content == actual.content
        && expected.media_relative_path == actual.media_relative_path
        && expected.media_type == actual.media_type
}

fn incompatible_result(processed_lines: i32, skipped_duplicates: i32) -> NativeDeltaProbeResult {
    NativeDeltaProbeResult {
        status: NativeDeltaStatus::Incompatible,
        total_messages: 0,
        new_messages: 0,
        processed_lines,
        last_message_preview: None,
        last_message_epoch: 0,
        skipped_duplicates,
    }
}

fn stream_transcript<R, F>(
    mut reader: R,
    media_dir: Option<&Path>,
    zone_id: &str,
    mut on_message: F,
) -> Result<NativeParseSummary, NativeArchiveError>
where
    R: BufRead,
    F: FnMut(&NativeParsedMessage) -> Result<bool, NativeArchiveError>,
{
    let mut pending: Option<PendingMessage> = None;
    let mut last_emitted: Option<NativeParsedMessage> = None;
    let mut hash_cache = MediaHashCache::new(media_dir);
    let mut processed_lines: i32 = 0;
    let mut parsed_messages: i32 = 0;
    let mut skipped_duplicates: i32 = 0;
    let mut next_sequence_index: i32 = 0;
    let mut last_message_preview: Option<String> = None;
    let mut last_message_epoch: i64 = 0;

    let mut line_bytes: Vec<u8> = Vec::with_capacity(256);
    loop {
        line_bytes.clear();
        let bytes_read = reader
            .read_until(b'\n', &mut line_bytes)
            .map_err(|e| NativeArchiveError::IoError {
                reason: format!("Failed to read transcript line: {e}"),
            })?;
        if bytes_read == 0 {
            break;
        }
        if line_bytes.ends_with(b"\n") {
            line_bytes.pop();
        }
        if line_bytes.ends_with(b"\r") {
            line_bytes.pop();
        }

        let raw_line = String::from_utf8_lossy(&line_bytes);
        processed_lines += 1;
        let cleaned_line = strip_invisible(&raw_line);

        if let Some(header) = match_header(&cleaned_line, zone_id) {
            if let Some(current) = pending.take() {
                let keep_going = flush_pending(
                    current,
                    &mut last_emitted,
                    &mut hash_cache,
                    &mut next_sequence_index,
                    &mut parsed_messages,
                    &mut skipped_duplicates,
                    &mut last_message_preview,
                    &mut last_message_epoch,
                    &mut on_message,
                )?;
                if !keep_going {
                    return Ok(NativeParseSummary {
                        processed_lines,
                        parsed_messages,
                        last_message_preview,
                        last_message_epoch,
                        skipped_duplicates,
                    });
                }
            }
            let (sender, body) = split_sender_and_body(&header.remainder);
            pending = Some(PendingMessage {
                timestamp_raw: header.timestamp_raw,
                timestamp_epoch: header.timestamp_epoch,
                sender,
                content: body,
            });
        } else if let Some(current) = pending.as_mut() {
            current.content.push('\n');
            current.content.push_str(&cleaned_line);
        }
    }

    if let Some(current) = pending.take() {
        let _ = flush_pending(
            current,
            &mut last_emitted,
            &mut hash_cache,
            &mut next_sequence_index,
            &mut parsed_messages,
            &mut skipped_duplicates,
            &mut last_message_preview,
            &mut last_message_epoch,
            &mut on_message,
        )?;
    }

    Ok(NativeParseSummary {
        processed_lines,
        parsed_messages,
        last_message_preview,
        last_message_epoch,
        skipped_duplicates,
    })
}

#[allow(clippy::too_many_arguments)]
fn flush_pending<F>(
    current: PendingMessage,
    last_emitted: &mut Option<NativeParsedMessage>,
    hash_cache: &mut MediaHashCache,
    next_sequence_index: &mut i32,
    parsed_messages: &mut i32,
    skipped_duplicates: &mut i32,
    last_message_preview: &mut Option<String>,
    last_message_epoch: &mut i64,
    on_message: &mut F,
) -> Result<bool, NativeArchiveError>
where
    F: FnMut(&NativeParsedMessage) -> Result<bool, NativeArchiveError>,
{
    let finalized = finalize_message(current);
    if !should_emit(&finalized) {
        return Ok(true);
    }
    if is_consecutive_duplicate(last_emitted.as_ref(), &finalized, hash_cache) {
        *skipped_duplicates += 1;
        return Ok(true);
    }

    let mut emitted = finalized;
    emitted.sequence_index = *next_sequence_index;
    *next_sequence_index += 1;
    *last_message_preview = Some(preview_of(&emitted.content));
    *last_message_epoch = emitted.timestamp_epoch;
    *parsed_messages += 1;
    let keep_going = on_message(&emitted)?;
    *last_emitted = Some(emitted);
    Ok(keep_going)
}

fn preview_of(text: &str) -> String {
    text.chars().take(PREVIEW_MAX_CHARS).collect()
}

fn match_header(cleaned_line: &str, zone_id: &str) -> Option<HeaderMatch> {
    let caps = android_header_regex()
        .captures(cleaned_line)
        .or_else(|| ios_header_regex().captures(cleaned_line))?;

    let date_part = caps.get(1)?.as_str();
    let time_part = caps.get(2)?.as_str();
    let remainder = caps.get(3)?.as_str().to_string();
    let timestamp_raw = normalize_timestamp(&format!("{date_part}, {time_part}"));
    let timestamp_epoch = parse_to_epoch_millis(&timestamp_raw, zone_id, false)?;

    Some(HeaderMatch {
        timestamp_raw,
        timestamp_epoch,
        remainder,
    })
}

fn split_sender_and_body(remainder: &str) -> (Option<String>, String) {
    match remainder.find(": ") {
        Some(idx) if idx > 0 => (
            Some(remainder[..idx].to_string()),
            remainder[idx + 2..].to_string(),
        ),
        _ => (None, remainder.to_string()),
    }
}

fn should_emit(message: &NativeParsedMessage) -> bool {
    !(message.sender.is_none()
        && message.content.trim().is_empty()
        && message.media_type == NativeMediaType::None)
}

fn finalize_message(pending: PendingMessage) -> NativeParsedMessage {
    let (media_relative_path, media_type) = detect_media(&pending.content);
    NativeParsedMessage {
        sequence_index: 0,
        timestamp_raw: pending.timestamp_raw,
        timestamp_epoch: pending.timestamp_epoch,
        sender: pending.sender,
        content: pending.content,
        media_relative_path,
        media_type,
    }
}

fn detect_media(content: &str) -> (Option<String>, NativeMediaType) {
    if let Some(caps) = android_media_regex().captures(content) {
        let file_name = caps.get(1).unwrap().as_str().trim().to_string();
        let media_type = classify_media_type(&file_name);
        return (Some(file_name), media_type);
    }
    if let Some(caps) = ios_media_regex().captures(content) {
        let file_name = caps.get(1).unwrap().as_str().trim().to_string();
        let media_type = classify_media_type(&file_name);
        return (Some(file_name), media_type);
    }
    (None, NativeMediaType::None)
}

pub fn classify_media_type(file_name: &str) -> NativeMediaType {
    let ext = match file_name.rsplit_once('.') {
        Some((_, e)) => e.trim().to_ascii_lowercase(),
        None => return NativeMediaType::Other,
    };
    match ext.as_str() {
        "jpg" | "jpeg" | "png" | "gif" | "heic" | "bmp" => NativeMediaType::Image,
        "webp" => NativeMediaType::Sticker,
        "mp4" | "3gp" | "mkv" | "mov" | "avi" | "webm" => NativeMediaType::Video,
        "opus" | "ogg" | "mp3" | "m4a" | "aac" | "wav" | "amr" => NativeMediaType::Audio,
        "pdf" | "doc" | "docx" | "xls" | "xlsx" | "ppt" | "pptx" | "txt" | "csv" | "json"
        | "xml" | "md" | "log" | "vcf" | "kt" | "java" | "html" | "zip" | "rar" | "7z" | "apk" => {
            NativeMediaType::Document
        }
        _ => NativeMediaType::Other,
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::fs;
    use std::io::Cursor;

    #[test]
    fn parse_android_and_ios_messages_with_multiline_system_and_media() {
        let transcript = [
            "\u{FEFF}25/12/2024, 09:00 - Messages and calls are end-to-end encrypted.",
            "25/12/2024, 09:01 - Alice: First line",
            "Second line continuation",
            "25/12/2024, 09:02 - Bob: IMG-20241225-WA0001.jpg (file attached)",
            "Sunset photo caption",
            "25/12/2024, 09:03 - Alice: PTT-20241225-WA0002.opus (file terlampir)",
            "\u{200E}[25/12/24, 9:04:05\u{202F}AM] Bob: \u{200E}<attached: 00000010-VIDEO.mp4>",
            "[25/12/24, 09.05.00] Alice: <terlampir: report.pdf>",
            "[25/12/24, 09.06.00] Bob: <attached: STK-001.webp>",
            "[25/12/24, 09.07.00] Alice: <attached: archive.bin>",
            "[25/12/24, 09.08.00] \u{200E}Bob joined using this group's invite link",
        ]
        .join("\n");

        let mut collected = Vec::new();
        let summary = parse_transcript_reader(
            Cursor::new(transcript.as_bytes()),
            None,
            "UTC",
            500,
            |batch| {
                collected.extend(batch);
                Ok(())
            },
        )
        .unwrap();

        assert_eq!(summary.parsed_messages, 9);
        assert_eq!(collected.len(), 9);
        assert_eq!(collected[0].sender, None);
        assert_eq!(collected[0].media_type, NativeMediaType::None);
        assert_eq!(collected[0].content, "Messages and calls are end-to-end encrypted.");

        assert_eq!(collected[1].sender.as_deref(), Some("Alice"));
        assert_eq!(collected[1].content, "First line\nSecond line continuation");

        assert_eq!(collected[2].sender.as_deref(), Some("Bob"));
        assert_eq!(collected[2].media_relative_path.as_deref(), Some("IMG-20241225-WA0001.jpg"));
        assert_eq!(collected[2].media_type, NativeMediaType::Image);

        assert_eq!(collected[3].media_relative_path.as_deref(), Some("PTT-20241225-WA0002.opus"));
        assert_eq!(collected[3].media_type, NativeMediaType::Audio);

        assert_eq!(collected[4].sender.as_deref(), Some("Bob"));
        assert_eq!(collected[4].media_relative_path.as_deref(), Some("00000010-VIDEO.mp4"));
        assert_eq!(collected[4].media_type, NativeMediaType::Video);

        assert_eq!(collected[5].media_relative_path.as_deref(), Some("report.pdf"));
        assert_eq!(collected[5].media_type, NativeMediaType::Document);

        assert_eq!(collected[6].media_relative_path.as_deref(), Some("STK-001.webp"));
        assert_eq!(collected[6].media_type, NativeMediaType::Sticker);

        assert_eq!(collected[7].media_relative_path.as_deref(), Some("archive.bin"));
        assert_eq!(collected[7].media_type, NativeMediaType::Other);

        assert_eq!(collected[8].sender, None);
        assert_eq!(collected[8].content, "Bob joined using this group's invite link");
    }

    #[test]
    fn parse_emits_expected_batch_sizes_and_sequential_indices() {
        let lines = (1..=5)
            .map(|i| format!("25/12/2024, 10:0{i} - User: Message {i}"))
            .collect::<Vec<_>>()
            .join("\n");

        let mut batch_sizes = Vec::new();
        let mut all = Vec::new();
        let summary = parse_transcript_reader(
            Cursor::new(lines.as_bytes()),
            None,
            "UTC",
            2,
            |batch| {
                batch_sizes.push(batch.len());
                all.extend(batch);
                Ok(())
            },
        )
        .unwrap();

        assert_eq!(batch_sizes, vec![2, 2, 1]);
        assert_eq!(summary.parsed_messages, 5);
        assert_eq!(
            all.iter().map(|m| m.sequence_index).collect::<Vec<_>>(),
            vec![0, 1, 2, 3, 4]
        );
        assert_eq!(summary.last_message_preview.as_deref(), Some("Message 5"));
    }

    #[test]
    fn parse_skips_blank_system_messages_while_keeping_blank_sender_messages() {
        let transcript = [
            "03/11/25, 19.30 - \u{200E}",
            "03/11/25, 19.31 - Budi: ",
            "03/11/25, 19.32 - Ani: Halo",
        ]
        .join("\n");

        let mut collected = Vec::new();
        let summary = parse_transcript_reader(
            Cursor::new(transcript.as_bytes()),
            None,
            "UTC",
            500,
            |batch| {
                collected.extend(batch);
                Ok(())
            },
        )
        .unwrap();

        assert_eq!(summary.parsed_messages, 2);
        assert_eq!(collected.len(), 2);
        assert_eq!(collected[0].sequence_index, 0);
        assert_eq!(collected[0].sender.as_deref(), Some("Budi"));
        assert_eq!(collected[0].content, "");
        assert_eq!(collected[1].sequence_index, 1);
        assert_eq!(collected[1].sender.as_deref(), Some("Ani"));
        assert_eq!(collected[1].content, "Halo");
    }

    #[test]
    fn parse_deduplicates_consecutive_same_minute_media_by_name_or_sha256_and_omitted() {
        let nanos = std::time::SystemTime::now()
            .duration_since(std::time::UNIX_EPOCH)
            .unwrap()
            .as_nanos();
        let media_dir = std::env::temp_dir().join(format!("wavault_dedup_test_{nanos}"));
        fs::create_dir_all(&media_dir).unwrap();

        // Identical content for WA0002 & WA0003; identical content for WA0004 & WA0005.
        fs::write(media_dir.join("IMG-20241225-WA0001.jpg"), b"img-one").unwrap();
        fs::write(media_dir.join("IMG-20241225-WA0002.jpg"), b"same-bytes-a").unwrap();
        fs::write(media_dir.join("IMG-20241225-WA0003.jpg"), b"same-bytes-a").unwrap();
        fs::write(media_dir.join("IMG-20241225-WA0004.jpg"), b"same-bytes-cap").unwrap();
        fs::write(media_dir.join("IMG-20241225-WA0005.jpg"), b"same-bytes-cap").unwrap();

        let transcript = [
            "25/12/2024, 07:48 - Dilla: IMG-20241225-WA0001.jpg (file attached)",
            "25/12/2024, 07:48 - Dilla: IMG-20241225-WA0001.jpg (file attached)",
            "25/12/2024, 07:48 - Dilla: IMG-20241225-WA0002.jpg (file attached)",
            "25/12/2024, 07:48 - Dilla: IMG-20241225-WA0003.jpg (file attached)",
            "25/12/2024, 07:48 - Dilla: IMG-20241225-WA0004.jpg (file attached)",
            "Caption A",
            "25/12/2024, 07:48 - Dilla: IMG-20241225-WA0005.jpg (file attached)",
            "Caption B",
            "25/12/2024, 07:48 - Dilla: <Media tidak disertakan>",
            "bukanya jam 11",
            "25/12/2024, 07:48 - Dilla: <Media tidak disertakan>",
            "bukanya jam 11",
            "25/12/2024, 07:48 - Dilla: ok",
            "25/12/2024, 07:48 - Dilla: ok",
            "25/12/2024, 07:49 - Dilla: IMG-20241225-WA0001.jpg (file attached)",
        ]
        .join("\n");

        let mut collected = Vec::new();
        let summary = parse_transcript_reader(
            Cursor::new(transcript.as_bytes()),
            Some(&media_dir),
            "UTC",
            500,
            |batch| {
                collected.extend(batch);
                Ok(())
            },
        )
        .unwrap();

        let _ = fs::remove_dir_all(&media_dir);

        assert_eq!(summary.skipped_duplicates, 3);
        assert_eq!(summary.parsed_messages, 8);
        assert_eq!(
            collected
                .iter()
                .map(|m| m.media_relative_path.as_deref())
                .collect::<Vec<_>>(),
            vec![
                Some("IMG-20241225-WA0001.jpg"),
                Some("IMG-20241225-WA0002.jpg"),
                Some("IMG-20241225-WA0004.jpg"),
                Some("IMG-20241225-WA0005.jpg"),
                None,
                None,
                None,
                Some("IMG-20241225-WA0001.jpg"),
            ]
        );
        assert_eq!(
            collected.iter().map(|m| m.sequence_index).collect::<Vec<_>>(),
            vec![0, 1, 2, 3, 4, 5, 6, 7]
        );
        assert_eq!(collected[5].content, "ok");
        assert_eq!(collected[6].content, "ok");
    }

    #[test]
    fn parse_preview_caps_at_140_unicode_chars() {
        let long_msg = "😀".repeat(160);
        let transcript = format!("25/12/2024, 07:48 - Alice: {long_msg}");
        let summary = parse_transcript_reader(
            Cursor::new(transcript.as_bytes()),
            None,
            "UTC",
            500,
            |_| Ok(()),
        )
        .unwrap();
        assert_eq!(summary.last_message_preview.unwrap().chars().count(), 140);
    }

    fn to_anchor(msg: &NativeParsedMessage) -> NativeMessageAnchor {
        NativeMessageAnchor {
            sequence_index: msg.sequence_index,
            timestamp_epoch: msg.timestamp_epoch,
            sender: msg.sender.clone(),
            content: msg.content.clone(),
            media_relative_path: msg.media_relative_path.clone(),
            media_type: msg.media_type,
        }
    }

    #[test]
    fn probe_delta_reports_up_to_date_compatible_and_incompatible_cases() {
        let base = [
            "25/12/2024, 09:00 - Alice: Halo",
            "25/12/2024, 09:01 - Bob: IMG-1.jpg (file attached)",
            "25/12/2024, 09:02 - Alice: Apa kabar",
        ]
        .join("\n");

        let mut base_msgs = Vec::new();
        parse_transcript_reader(Cursor::new(base.as_bytes()), None, "UTC", 50, |b| {
            base_msgs.extend(b);
            Ok(())
        })
        .unwrap();

        let config = NativeDeltaConfig {
            existing_message_count: 3,
            existing_media_message_count: 1,
            first_message: to_anchor(&base_msgs[0]),
            tail_messages: vec![to_anchor(&base_msgs[1]), to_anchor(&base_msgs[2])],
        };

        // 1. Identical archive -> UpToDate
        let up_to_date =
            probe_delta_reader(Cursor::new(base.as_bytes()), None, "UTC", &config).unwrap();
        assert_eq!(up_to_date.status, NativeDeltaStatus::UpToDate);
        assert_eq!(up_to_date.new_messages, 0);

        // 2. Appended message -> Compatible (1 new message)
        let extended = format!("{base}\n25/12/2024, 09:03 - Bob: Baik!");
        let compatible =
            probe_delta_reader(Cursor::new(extended.as_bytes()), None, "UTC", &config).unwrap();
        assert_eq!(compatible.status, NativeDeltaStatus::Compatible);
        assert_eq!(compatible.total_messages, 4);
        assert_eq!(compatible.new_messages, 1);

        // 3. Head mismatch -> Incompatible
        let bad_head = base.replace("Halo", "Beda");
        assert_eq!(
            probe_delta_reader(Cursor::new(bad_head.as_bytes()), None, "UTC", &config)
                .unwrap()
                .status,
            NativeDeltaStatus::Incompatible
        );

        // 4. Tail edited -> Incompatible
        let bad_tail = base.replace("Apa kabar", "Sudah diedit");
        assert_eq!(
            probe_delta_reader(Cursor::new(bad_tail.as_bytes()), None, "UTC", &config)
                .unwrap()
                .status,
            NativeDeltaStatus::Incompatible
        );

        // 5. Truncated export -> Incompatible
        let truncated = "25/12/2024, 09:00 - Alice: Halo\n25/12/2024, 09:01 - Bob: IMG-1.jpg (file attached)";
        assert_eq!(
            probe_delta_reader(Cursor::new(truncated.as_bytes()), None, "UTC", &config)
                .unwrap()
                .status,
            NativeDeltaStatus::Incompatible
        );

        // 6. Media count mismatch (e.g. re-export without media) -> Incompatible
        let mut wrong_media_cfg = config.clone();
        wrong_media_cfg.existing_media_message_count = 2;
        assert_eq!(
            probe_delta_reader(Cursor::new(base.as_bytes()), None, "UTC", &wrong_media_cfg)
                .unwrap()
                .status,
            NativeDeltaStatus::Incompatible
        );
    }

    #[test]
    fn parse_transcript_reader_from_emits_only_new_messages_and_preserves_boundary_dedup() {
        let transcript = [
            "25/12/2024, 09:00 - Alice: Halo",
            "25/12/2024, 09:01 - Bob: IMG-1.jpg (file attached)",
            // Duplicate of seq 1 across the skip boundary -> MUST be skipped!
            "25/12/2024, 09:01 - Bob: IMG-1.jpg (file attached)",
            "25/12/2024, 09:02 - Bob: Pesan baru",
        ]
        .join("\n");

        let mut emitted = Vec::new();
        let summary = parse_transcript_reader_from(
            Cursor::new(transcript.as_bytes()),
            None,
            "UTC",
            2,
            50,
            |batch| {
                emitted.extend(batch);
                Ok(())
            },
        )
        .unwrap();

        assert_eq!(summary.parsed_messages, 3);
        assert_eq!(summary.skipped_duplicates, 1);
        assert_eq!(emitted.len(), 1);
        assert_eq!(emitted[0].sequence_index, 2);
        assert_eq!(emitted[0].content, "Pesan baru");
    }
}
