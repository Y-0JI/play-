use crate::db::Db;
use crate::domain::ScanSummary;
use crate::player::mpv_ffi::MpvLib;
use crate::scanner;
use crate::subtitle::SubtitleFile;
use std::sync::Arc;

#[derive(Debug, thiserror::Error, uniffi::Error)]
pub enum CoreError {
    #[error("player: {detail}")]
    Player { detail: String },
    #[error("database: {detail}")]
    Database { detail: String },
}

#[derive(uniffi::Object)]
pub struct PlayCore {
    db: Db,
}

#[uniffi::export]
impl PlayCore {
    #[uniffi::constructor]
    pub fn new(db_path: String) -> Result<Arc<Self>, CoreError> {
        let db = Db::open(db_path)?;
        Ok(Arc::new(Self { db }))
    }

    pub fn mpv_api_version(&self) -> Result<u32, CoreError> {
        let lib = MpvLib::load()?;
        Ok(lib.api_version())
    }

    pub fn scan_roots(&self, roots: Vec<String>) -> Result<ScanSummary, CoreError> {
        let outcome = scanner::scan(&roots);
        let (added, updated) = self.db.upsert_batch(&outcome.items)?;
        Ok(ScanSummary {
            scanned: outcome.items.len() as u32 + outcome.skipped,
            added,
            updated,
            skipped: outcome.skipped,
        })
    }
}

#[uniffi::export]
pub fn core_version() -> String {
    format!("{}-{}", env!("CARGO_PKG_NAME"), env!("CARGO_PKG_VERSION"))
}

#[uniffi::export]
pub fn find_subtitles(video_path: String) -> Vec<SubtitleFile> {
    crate::subtitle::find_subtitles(&video_path)
}

#[cfg(test)]
mod tests {
    #[test]
    fn core_version_is_not_empty() {
        assert!(!super::core_version().is_empty());
    }
}
