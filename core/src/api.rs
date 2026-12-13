use crate::db::Db;
use crate::domain::{MediaItem, ScanSummary};
use crate::player::mpv_ffi::MpvLib;
use crate::scanner;
use crate::settings::{self, Settings};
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

    pub fn list_recent(&self, limit: u32) -> Result<Vec<MediaItem>, CoreError> {
        self.db.list_recent(limit)
    }

    pub fn list_folder(&self, folder: String) -> Result<Vec<MediaItem>, CoreError> {
        self.db.list_folder(&folder)
    }

    pub fn search(&self, query: String) -> Result<Vec<MediaItem>, CoreError> {
        self.db.search(&query)
    }

    pub fn get_item(&self, id: String) -> Result<Option<MediaItem>, CoreError> {
        self.db.get_item(&id)
    }

    pub fn settings(&self) -> Result<Settings, CoreError> {
        settings::load_settings(&self.db)
    }

    pub fn save_settings(&self, settings: Settings) -> Result<(), CoreError> {
        settings::save_settings(&self.db, &settings)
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

    #[test]
    fn scans_and_lists_media() {
        let dir = tempfile::tempdir().unwrap();
        std::fs::write(dir.path().join("film.mp4"), b"").unwrap();
        let db_path = dir.path().join("play.db");
        let core = super::PlayCore::new(db_path.to_string_lossy().into_owned()).expect("open core");
        let roots = vec![dir.path().to_string_lossy().into_owned()];
        let summary = core.scan_roots(roots).expect("scan");
        assert_eq!(summary.added, 1);

        let items = core.list_recent(10).expect("recent");
        assert_eq!(items.len(), 1);
        let folder = items[0].folder.clone();
        assert_eq!(core.list_folder(folder).expect("folder").len(), 1);
        assert_eq!(core.search("film".into()).expect("search").len(), 1);
        assert!(
            core.get_item(items[0].id.clone())
                .expect("get_item")
                .is_some()
        );
    }
}
