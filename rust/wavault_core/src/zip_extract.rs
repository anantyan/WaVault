use std::fs::{self, File};
use std::io::{self, Read, Write};
use std::path::{Component, Path, PathBuf};

use zip::ZipArchive;

use crate::{NativeArchiveError, NativeExtractedArchive};

const COPY_BUFFER_SIZE: usize = 64 * 1024;
const UNIX_FILE_TYPE_MASK: u32 = 0o170000;
const UNIX_SYMLINK_TYPE: u32 = 0o120000;

pub fn extract_zip_file(
    zip_path: &Path,
    dest_dir: &Path,
) -> Result<NativeExtractedArchive, NativeArchiveError> {
    let file = File::open(zip_path).map_err(|e| NativeArchiveError::IoError {
        reason: format!("Failed to open ZIP '{}': {e}", zip_path.display()),
    })?;
    extract_zip_reader_with_mode(io::BufReader::new(file), dest_dir, false)
}

pub fn extract_zip_file_incremental(
    zip_path: &Path,
    dest_dir: &Path,
) -> Result<NativeExtractedArchive, NativeArchiveError> {
    let file = File::open(zip_path).map_err(|e| NativeArchiveError::IoError {
        reason: format!("Failed to open ZIP '{}': {e}", zip_path.display()),
    })?;
    extract_zip_reader_with_mode(io::BufReader::new(file), dest_dir, true)
}

pub fn extract_transcript_only_file(
    zip_path: &Path,
    dest_dir: &Path,
) -> Result<String, NativeArchiveError> {
    let file = File::open(zip_path).map_err(|e| NativeArchiveError::IoError {
        reason: format!("Failed to open ZIP '{}': {e}", zip_path.display()),
    })?;
    extract_transcript_only_reader(io::BufReader::new(file), dest_dir)
}

#[cfg(test)]
pub fn extract_zip_reader<R: Read + io::Seek>(
    reader: R,
    dest_dir: &Path,
) -> Result<NativeExtractedArchive, NativeArchiveError> {
    extract_zip_reader_with_mode(reader, dest_dir, false)
}

pub fn extract_zip_reader_with_mode<R: Read + io::Seek>(
    reader: R,
    dest_dir: &Path,
    skip_unchanged_media: bool,
) -> Result<NativeExtractedArchive, NativeArchiveError> {
    fs::create_dir_all(dest_dir).map_err(|e| NativeArchiveError::IoError {
        reason: format!("Failed to create destination directory '{}': {e}", dest_dir.display()),
    })?;
    let canonical_dest_dir = fs::canonicalize(dest_dir).map_err(|e| NativeArchiveError::IoError {
        reason: format!("Failed to canonicalize '{}': {e}", dest_dir.display()),
    })?;

    let mut archive = ZipArchive::new(reader).map_err(|e| NativeArchiveError::ZipError {
        reason: format!("Invalid ZIP archive: {e}"),
    })?;

    let mut txt_candidates: Vec<PathBuf> = Vec::new();
    let mut media_files: Vec<PathBuf> = Vec::new();
    let mut buffer = vec![0u8; COPY_BUFFER_SIZE];

    for idx in 0..archive.len() {
        let mut entry = archive.by_index(idx).map_err(|e| NativeArchiveError::ZipError {
            reason: format!("Failed to read ZIP entry #{idx}: {e}"),
        })?;
        let raw_name = entry
            .name()
            .map_err(|e| NativeArchiveError::ZipError {
                reason: format!("Invalid ZIP entry name at #{idx}: {e}"),
            })?
            .into_owned();

        // Validate raw entry name before normalizing or skipping __MACOSX.
        let relative_path = validate_and_resolve_relative(&raw_name)?;
        if entry
            .unix_mode()
            .is_some_and(|mode| (mode & UNIX_FILE_TYPE_MASK) == UNIX_SYMLINK_TYPE)
        {
            return Err(NativeArchiveError::ZipSlip {
                entry_name: raw_name,
            });
        }

        let is_dir = entry.is_dir() || raw_name.ends_with('/') || raw_name.ends_with('\\');
        if !is_dir && relative_path.as_os_str().is_empty() {
            return Err(NativeArchiveError::ZipSlip {
                entry_name: raw_name,
            });
        }

        let has_macosx = raw_name
            .replace('\\', "/")
            .split('/')
            .any(|seg| seg == "__MACOSX");
        if has_macosx {
            continue;
        }

        let out_path = canonical_dest_dir.join(&relative_path);
        if !out_path.starts_with(&canonical_dest_dir) {
            return Err(NativeArchiveError::ZipSlip {
                entry_name: raw_name,
            });
        }

        if is_dir {
            fs::create_dir_all(&out_path).map_err(|e| NativeArchiveError::IoError {
                reason: format!("Failed to create directory '{}': {e}", out_path.display()),
            })?;
            let canonical_out = fs::canonicalize(&out_path).map_err(|e| NativeArchiveError::IoError {
                reason: format!("Failed to verify directory '{}': {e}", out_path.display()),
            })?;
            if !canonical_out.starts_with(&canonical_dest_dir) {
                return Err(NativeArchiveError::ZipSlip {
                    entry_name: raw_name,
                });
            }
            continue;
        }

        if let Some(parent) = out_path.parent() {
            fs::create_dir_all(parent).map_err(|e| NativeArchiveError::IoError {
                reason: format!("Failed to create parent dir '{}': {e}", parent.display()),
            })?;
            let canonical_parent = fs::canonicalize(parent).map_err(|e| NativeArchiveError::IoError {
                reason: format!("Failed to verify parent dir '{}': {e}", parent.display()),
            })?;
            if !canonical_parent.starts_with(&canonical_dest_dir) {
                return Err(NativeArchiveError::ZipSlip {
                    entry_name: raw_name,
                });
            }
        }

        let is_txt_entry = relative_path
            .extension()
            .and_then(|ext| ext.to_str())
            .is_some_and(|ext| ext.eq_ignore_ascii_case("txt"));

        // Incremental replace skips decompressing existing media files whose byte size is unchanged.
        if skip_unchanged_media && !is_txt_entry && out_path.is_file() {
            let expected_size = entry.size();
            if fs::metadata(&out_path).ok().map(|m| m.len()) == Some(expected_size) {
                let canonical_out = fs::canonicalize(&out_path).map_err(|e| NativeArchiveError::IoError {
                    reason: format!("Failed to canonicalize '{}': {e}", out_path.display()),
                })?;
                if !canonical_out.starts_with(&canonical_dest_dir)
                    || canonical_out == canonical_dest_dir
                {
                    return Err(NativeArchiveError::ZipSlip {
                        entry_name: raw_name,
                    });
                }
                media_files.push(canonical_out);
                continue;
            }
        }

        let mut out_file = File::create(&out_path).map_err(|e| NativeArchiveError::IoError {
            reason: format!("Failed to create file '{}': {e}", out_path.display()),
        })?;
        loop {
            let read = entry.read(&mut buffer).map_err(|e| NativeArchiveError::ZipError {
                reason: format!("Failed to read entry '{raw_name}': {e}"),
            })?;
            if read == 0 {
                break;
            }
            out_file
                .write_all(&buffer[..read])
                .map_err(|e| NativeArchiveError::IoError {
                    reason: format!("Failed to write '{}': {e}", out_path.display()),
                })?;
        }

        let canonical_out = fs::canonicalize(&out_path).map_err(|e| NativeArchiveError::IoError {
            reason: format!("Failed to canonicalize '{}': {e}", out_path.display()),
        })?;
        if !canonical_out.starts_with(&canonical_dest_dir) || canonical_out == canonical_dest_dir {
            let _ = fs::remove_file(&out_path);
            return Err(NativeArchiveError::ZipSlip {
                entry_name: raw_name,
            });
        }

        let is_txt = canonical_out
            .extension()
            .and_then(|ext| ext.to_str())
            .is_some_and(|ext| ext.eq_ignore_ascii_case("txt"));
        if is_txt {
            txt_candidates.push(canonical_out);
        } else {
            media_files.push(canonical_out);
        }
    }

    let chat_txt_file = select_primary_chat_file(&txt_candidates)
        .ok_or(NativeArchiveError::NoTranscriptFound)?;

    let mut media_paths: Vec<String> = media_files
        .into_iter()
        .map(|p| p.to_string_lossy().into_owned())
        .collect();
    for txt in txt_candidates {
        if txt != chat_txt_file {
            media_paths.push(txt.to_string_lossy().into_owned());
        }
    }

    Ok(NativeExtractedArchive {
        chat_txt_path: chat_txt_file.to_string_lossy().into_owned(),
        media_paths,
    })
}

pub fn extract_transcript_only_reader<R: Read + io::Seek>(
    reader: R,
    dest_dir: &Path,
) -> Result<String, NativeArchiveError> {
    fs::create_dir_all(dest_dir).map_err(|e| NativeArchiveError::IoError {
        reason: format!("Failed to create destination directory '{}': {e}", dest_dir.display()),
    })?;
    let canonical_dest_dir = fs::canonicalize(dest_dir).map_err(|e| NativeArchiveError::IoError {
        reason: format!("Failed to canonicalize '{}': {e}", dest_dir.display()),
    })?;

    let mut archive = ZipArchive::new(reader).map_err(|e| NativeArchiveError::ZipError {
        reason: format!("Invalid ZIP archive: {e}"),
    })?;

    let mut txt_entries: Vec<(usize, PathBuf, u64)> = Vec::new();
    for idx in 0..archive.len() {
        let entry = archive.by_index(idx).map_err(|e| NativeArchiveError::ZipError {
            reason: format!("Failed to read ZIP entry #{idx}: {e}"),
        })?;
        let raw_name = entry
            .name()
            .map_err(|e| NativeArchiveError::ZipError {
                reason: format!("Invalid ZIP entry name at #{idx}: {e}"),
            })?
            .into_owned();

        let relative_path = validate_and_resolve_relative(&raw_name)?;
        if entry
            .unix_mode()
            .is_some_and(|mode| (mode & UNIX_FILE_TYPE_MASK) == UNIX_SYMLINK_TYPE)
        {
            return Err(NativeArchiveError::ZipSlip {
                entry_name: raw_name,
            });
        }

        let is_dir = entry.is_dir() || raw_name.ends_with('/') || raw_name.ends_with('\\');
        if !is_dir && relative_path.as_os_str().is_empty() {
            return Err(NativeArchiveError::ZipSlip {
                entry_name: raw_name,
            });
        }

        let has_macosx = raw_name
            .replace('\\', "/")
            .split('/')
            .any(|seg| seg == "__MACOSX");
        if has_macosx || is_dir {
            continue;
        }

        let is_txt = relative_path
            .extension()
            .and_then(|ext| ext.to_str())
            .is_some_and(|ext| ext.eq_ignore_ascii_case("txt"));
        if is_txt {
            txt_entries.push((idx, relative_path, entry.size()));
        }
    }

    let (chosen_idx, chosen_rel, _) = select_primary_txt_entry(&txt_entries)
        .ok_or(NativeArchiveError::NoTranscriptFound)?;

    let out_path = canonical_dest_dir.join(&chosen_rel);
    if !out_path.starts_with(&canonical_dest_dir) {
        return Err(NativeArchiveError::ZipSlip {
            entry_name: chosen_rel.to_string_lossy().into_owned(),
        });
    }
    if let Some(parent) = out_path.parent() {
        fs::create_dir_all(parent).map_err(|e| NativeArchiveError::IoError {
            reason: format!("Failed to create parent dir '{}': {e}", parent.display()),
        })?;
        let canonical_parent = fs::canonicalize(parent).map_err(|e| NativeArchiveError::IoError {
            reason: format!("Failed to verify parent dir '{}': {e}", parent.display()),
        })?;
        if !canonical_parent.starts_with(&canonical_dest_dir) {
            return Err(NativeArchiveError::ZipSlip {
                entry_name: chosen_rel.to_string_lossy().into_owned(),
            });
        }
    }

    let mut entry = archive.by_index(chosen_idx).map_err(|e| NativeArchiveError::ZipError {
        reason: format!("Failed to reopen ZIP transcript entry #{chosen_idx}: {e}"),
    })?;
    let mut out_file = File::create(&out_path).map_err(|e| NativeArchiveError::IoError {
        reason: format!("Failed to create file '{}': {e}", out_path.display()),
    })?;
    let mut buffer = vec![0u8; COPY_BUFFER_SIZE];
    loop {
        let read = entry.read(&mut buffer).map_err(|e| NativeArchiveError::ZipError {
            reason: format!("Failed to read transcript entry: {e}"),
        })?;
        if read == 0 {
            break;
        }
        out_file
            .write_all(&buffer[..read])
            .map_err(|e| NativeArchiveError::IoError {
                reason: format!("Failed to write '{}': {e}", out_path.display()),
            })?;
    }

    let canonical_out = fs::canonicalize(&out_path).map_err(|e| NativeArchiveError::IoError {
        reason: format!("Failed to canonicalize '{}': {e}", out_path.display()),
    })?;
    if !canonical_out.starts_with(&canonical_dest_dir) || canonical_out == canonical_dest_dir {
        let _ = fs::remove_file(&out_path);
        return Err(NativeArchiveError::ZipSlip {
            entry_name: chosen_rel.to_string_lossy().into_owned(),
        });
    }

    Ok(canonical_out.to_string_lossy().into_owned())
}

fn select_primary_txt_entry(entries: &[(usize, PathBuf, u64)]) -> Option<(usize, PathBuf, u64)> {
    if entries.is_empty() {
        return None;
    }
    if let Some(found) = entries.iter().find(|(_, p, _)| {
        p.file_name()
            .and_then(|n| n.to_str())
            .is_some_and(|n| n.eq_ignore_ascii_case("_chat.txt"))
    }) {
        return Some(found.clone());
    }
    if let Some(found) = entries.iter().find(|(_, p, _)| {
        p.file_name()
            .and_then(|n| n.to_str())
            .is_some_and(|n| {
                let lower = n.to_ascii_lowercase();
                lower.starts_with("whatsapp chat") || lower.starts_with("chat whatsapp")
            })
    }) {
        return Some(found.clone());
    }
    entries.iter().max_by_key(|(_, _, size)| *size).cloned()
}

fn validate_and_resolve_relative(entry_name: &str) -> Result<PathBuf, NativeArchiveError> {
    if entry_name.trim().is_empty()
        || entry_name.starts_with('/')
        || entry_name.starts_with('\\')
        || (entry_name.len() >= 2 && entry_name.as_bytes()[1] == b':')
        || entry_name.contains('\0')
    {
        return Err(NativeArchiveError::ZipSlip {
            entry_name: entry_name.to_string(),
        });
    }

    let mut normalized: Vec<&str> = Vec::new();
    for segment in entry_name.split(['/', '\\']) {
        match segment {
            "" | "." => {}
            ".." => {
                if normalized.pop().is_none() {
                    return Err(NativeArchiveError::ZipSlip {
                        entry_name: entry_name.to_string(),
                    });
                }
            }
            other => {
                if other.len() >= 2 && other.as_bytes()[1] == b':' {
                    return Err(NativeArchiveError::ZipSlip {
                        entry_name: entry_name.to_string(),
                    });
                }
                normalized.push(other);
            }
        }
    }

    let mut rel = PathBuf::new();
    for seg in normalized {
        rel.push(seg);
    }

    for comp in rel.components() {
        match comp {
            Component::Normal(_) => {}
            Component::CurDir | Component::ParentDir | Component::RootDir | Component::Prefix(_) => {
                return Err(NativeArchiveError::ZipSlip {
                    entry_name: entry_name.to_string(),
                });
            }
        }
    }

    Ok(rel)
}

fn select_primary_chat_file(candidates: &[PathBuf]) -> Option<PathBuf> {
    if candidates.is_empty() {
        return None;
    }

    if let Some(chat) = candidates.iter().find(|p| {
        p.file_name()
            .and_then(|n| n.to_str())
            .is_some_and(|n| n.eq_ignore_ascii_case("_chat.txt"))
    }) {
        return Some(chat.clone());
    }

    if let Some(chat) = candidates.iter().find(|p| {
        p.file_name()
            .and_then(|n| n.to_str())
            .is_some_and(|n| {
                let lower = n.to_ascii_lowercase();
                lower.starts_with("whatsapp chat") || lower.starts_with("chat whatsapp")
            })
    }) {
        return Some(chat.clone());
    }

    candidates
        .iter()
        .max_by_key(|p| fs::metadata(p).map(|m| m.len()).unwrap_or(0))
        .cloned()
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::io::Cursor;
    use zip::write::SimpleFileOptions;
    use zip::ZipWriter;

    fn build_zip_bytes(entries: &[(&str, &str)]) -> Vec<u8> {
        let mut cursor = Cursor::new(Vec::new());
        {
            let mut writer = ZipWriter::new(&mut cursor);
            let options = SimpleFileOptions::default();
            for (name, body) in entries {
                writer.start_file(*name, options).unwrap();
                writer.write_all(body.as_bytes()).unwrap();
            }
            writer.finish().unwrap();
        }
        cursor.into_inner()
    }

    fn unique_temp_dir(label: &str) -> PathBuf {
        let nanos = std::time::SystemTime::now()
            .duration_since(std::time::UNIX_EPOCH)
            .unwrap()
            .as_nanos();
        let dir = std::env::temp_dir().join(format!("wavault_zip_test_{label}_{nanos}"));
        fs::create_dir_all(&dir).unwrap();
        dir
    }

    #[test]
    fn extract_valid_zip_selects_primary_chat_and_extracts_media() {
        let dest = unique_temp_dir("valid");
        let zip_bytes = build_zip_bytes(&[
            ("__MACOSX/._chat.txt", "apple metadata"),
            ("_chat.txt", "[25/12/24, 10:00:00] Alice: Hello"),
            ("notes.txt", "secondary text file"),
            ("IMG-001.jpg", "fake-jpeg-bytes"),
        ]);

        let result = extract_zip_reader(Cursor::new(zip_bytes), &dest).unwrap();
        let chat_path = PathBuf::from(&result.chat_txt_path);

        assert_eq!(chat_path.file_name().unwrap().to_str().unwrap(), "_chat.txt");
        assert!(chat_path.exists());
        assert_eq!(result.media_paths.len(), 2);
        assert!(result
            .media_paths
            .iter()
            .any(|p| Path::new(p).file_name().and_then(|n| n.to_str()) == Some("IMG-001.jpg")));
        assert!(!dest.join("__MACOSX/._chat.txt").exists());

        let _ = fs::remove_dir_all(&dest);
    }

    #[test]
    fn extract_rejects_parent_traversal_zip_slip_without_writing_outside_dest_dir() {
        let parent = unique_temp_dir("slip_parent");
        let dest = parent.join("extracted");
        fs::create_dir_all(&dest).unwrap();
        let evil_target = parent.join("evil_pwned.txt");

        let malicious = build_zip_bytes(&[("../evil_pwned.txt", "malicious payload")]);
        let err = extract_zip_reader(Cursor::new(malicious), &dest).unwrap_err();
        assert!(matches!(err, NativeArchiveError::ZipSlip { .. }));
        assert!(!evil_target.exists());

        let _ = fs::remove_dir_all(&parent);
    }

    #[test]
    fn extract_rejects_nested_traversal_absolute_and_drive_paths() {
        let parent = unique_temp_dir("slip_nested");
        let dest = parent.join("extracted");
        fs::create_dir_all(&dest).unwrap();
        let escaped = parent.join("escaped.txt");

        for malicious_name in [
            "sub/../../escaped.txt",
            "/tmp/evil.txt",
            "\\\\evil\\share.txt",
            "C:evil.txt",
        ] {
            let malicious = build_zip_bytes(&[(malicious_name, "bad")]);
            let err = extract_zip_reader(Cursor::new(malicious), &dest).unwrap_err();
            assert!(
                matches!(err, NativeArchiveError::ZipSlip { .. }),
                "Expected ZipSlip for '{malicious_name}', got {err:?}"
            );
            assert!(!escaped.exists());
        }

        let _ = fs::remove_dir_all(&parent);
    }

    #[test]
    fn extract_transcript_only_validates_all_entries_and_skips_media() {
        let dest = unique_temp_dir("probe_only");
        let zip_bytes = build_zip_bytes(&[
            ("__MACOSX/._chat.txt", "junk"),
            ("notes.txt", "small"),
            ("Chat WhatsApp dengan Budi.txt", "[25/12/24, 10:00:00] Budi: Halo"),
            ("IMG-001.jpg", "fake-jpeg-bytes"),
        ]);

        let txt_path = extract_transcript_only_reader(Cursor::new(zip_bytes), &dest).unwrap();
        assert_eq!(
            Path::new(&txt_path).file_name().and_then(|n| n.to_str()),
            Some("Chat WhatsApp dengan Budi.txt")
        );
        assert!(Path::new(&txt_path).exists());
        assert!(!dest.join("notes.txt").exists());
        assert!(!dest.join("IMG-001.jpg").exists());

        let malicious = build_zip_bytes(&[
            ("_chat.txt", "ok"),
            ("../evil.jpg", "slip"),
        ]);
        let err = extract_transcript_only_reader(Cursor::new(malicious), &dest).unwrap_err();
        assert!(matches!(err, NativeArchiveError::ZipSlip { .. }));

        let _ = fs::remove_dir_all(&dest);
    }

    #[test]
    fn extract_zip_incremental_skips_same_size_media_and_updates_changed_or_new() {
        let dest = unique_temp_dir("incremental");
        let existing_same = dest.join("same.jpg");
        let existing_changed = dest.join("changed.jpg");
        fs::write(&existing_same, b"12345").unwrap();
        fs::write(&existing_changed, b"old").unwrap();

        let zip_bytes = build_zip_bytes(&[
            ("_chat.txt", "[25/12/24, 10:00:00] Alice: Updated"),
            ("same.jpg", "abcde"),
            ("changed.jpg", "new-longer"),
            ("added.jpg", "fresh"),
        ]);

        let result = extract_zip_reader_with_mode(Cursor::new(zip_bytes), &dest, true).unwrap();
        assert_eq!(fs::read(&existing_same).unwrap(), b"12345");
        assert_eq!(fs::read(&existing_changed).unwrap(), b"new-longer");
        assert_eq!(fs::read(dest.join("added.jpg")).unwrap(), b"fresh");
        assert_eq!(result.media_paths.len(), 3);

        let _ = fs::remove_dir_all(&dest);
    }
}
