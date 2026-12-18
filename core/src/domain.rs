#[derive(Debug, Clone, uniffi::Record)]
pub struct MediaItem {
    pub id: String,
    pub path: String,
    pub title: String,
    pub folder: String,
    pub duration_ms: i64,
    pub size_bytes: i64,
    pub mime: String,
    pub width: i64,
    pub height: i64,
    pub added_at: i64,
    pub frame_rate: f64,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct MediaMetadataUpdate {
    pub id: String,
    pub width: i64,
    pub height: i64,
    pub frame_rate: f64,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct PlaybackSnapshot {
    pub item_id: String,
    pub position_ms: i64,
    pub duration_ms: i64,
    pub last_played_at: i64,
}

#[derive(Debug, Clone, Default, uniffi::Record)]
pub struct ScanSummary {
    pub scanned: u32,
    pub added: u32,
    pub updated: u32,
    pub skipped: u32,
}
