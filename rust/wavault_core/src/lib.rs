use std::fmt;

mod date_parse;
mod dedup;
mod parser;
mod zip_extract;

uniffi::setup_scaffolding!();

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Error)]
pub enum NativeArchiveError {
    ZipSlip { entry_name: String },
    NoTranscriptFound,
    InvalidArgument { reason: String },
    IoError { reason: String },
    ZipError { reason: String },
    CallbackCancelled { reason: String },
}

impl fmt::Display for NativeArchiveError {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        match self {
            NativeArchiveError::ZipSlip { entry_name } => {
                write!(f, "Zip Slip entry rejected: {entry_name}")
            }
            NativeArchiveError::NoTranscriptFound => {
                write!(f, "No WhatsApp .txt transcript found in ZIP archive.")
            }
            NativeArchiveError::InvalidArgument { reason } => write!(f, "{reason}"),
            NativeArchiveError::IoError { reason } => write!(f, "{reason}"),
            NativeArchiveError::ZipError { reason } => write!(f, "{reason}"),
            NativeArchiveError::CallbackCancelled { reason } => write!(f, "{reason}"),
        }
    }
}

impl std::error::Error for NativeArchiveError {}

impl From<uniffi::UnexpectedUniFFICallbackError> for NativeArchiveError {
    fn from(err: uniffi::UnexpectedUniFFICallbackError) -> Self {
        NativeArchiveError::CallbackCancelled {
            reason: err.reason,
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum NativeMediaType {
    None,
    Image,
    Video,
    Audio,
    Sticker,
    Document,
    Other,
}

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct NativeExtractedArchive {
    pub chat_txt_path: String,
    pub media_paths: Vec<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct NativeParsedMessage {
    pub sequence_index: i32,
    pub timestamp_raw: String,
    pub timestamp_epoch: i64,
    pub sender: Option<String>,
    pub content: String,
    pub media_relative_path: Option<String>,
    pub media_type: NativeMediaType,
}

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct NativeParseSummary {
    pub processed_lines: i32,
    pub parsed_messages: i32,
    pub last_message_preview: Option<String>,
    pub last_message_epoch: i64,
    pub skipped_duplicates: i32,
}

#[uniffi::export(callback_interface)]
pub trait NativeMessageBatchCallback: Send + Sync {
    fn on_batch(&self, messages: Vec<NativeParsedMessage>) -> Result<(), NativeArchiveError>;
}

#[uniffi::export]
pub fn extract_whatsapp_zip(
    zip_path: String,
    dest_dir: String,
) -> Result<NativeExtractedArchive, NativeArchiveError> {
    if zip_path.trim().is_empty() || dest_dir.trim().is_empty() {
        return Err(NativeArchiveError::InvalidArgument {
            reason: "zip_path and dest_dir must not be blank".to_string(),
        });
    }
    zip_extract::extract_zip_file(std::path::Path::new(&zip_path), std::path::Path::new(&dest_dir))
}

#[uniffi::export]
pub fn parse_whatsapp_transcript(
    transcript_path: String,
    media_dir: Option<String>,
    zone_id: String,
    batch_size: u32,
    callback: Box<dyn NativeMessageBatchCallback>,
) -> Result<NativeParseSummary, NativeArchiveError> {
    if transcript_path.trim().is_empty() {
        return Err(NativeArchiveError::InvalidArgument {
            reason: "transcript_path must not be blank".to_string(),
        });
    }
    if batch_size == 0 {
        return Err(NativeArchiveError::InvalidArgument {
            reason: "batch_size must be positive".to_string(),
        });
    }
    let file = std::fs::File::open(&transcript_path).map_err(|e| NativeArchiveError::IoError {
        reason: format!("Failed to open transcript '{transcript_path}': {e}"),
    })?;
    let reader = std::io::BufReader::with_capacity(64 * 1024, file);
    let media_path = media_dir
        .as_deref()
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(std::path::Path::new);
    parser::parse_transcript_reader(
        reader,
        media_path,
        &zone_id,
        batch_size as usize,
        |batch| callback.on_batch(batch),
    )
}

#[uniffi::export]
pub fn parse_whatsapp_timestamp_millis(
    raw: String,
    zone_id: String,
    prefer_month_first: bool,
) -> Option<i64> {
    date_parse::parse_to_epoch_millis(&raw, &zone_id, prefer_month_first)
}
