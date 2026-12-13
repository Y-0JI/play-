use crate::db::Db;
use crate::domain::{MediaItem, ScanSummary};
use crate::player::mpv_ffi::MpvLib;
use crate::player::state::{Event, PlaybackState, PlayerListener, PlayerStateMachine, TrackInfo};
use crate::scanner;
use crate::settings::{self, Settings};
use crate::subtitle::SubtitleFile;
use parking_lot::Mutex;
use std::sync::Arc;

#[derive(Debug, thiserror::Error, uniffi::Error)]
pub enum CoreError {
    #[error("player: {detail}")]
    Player { detail: String },
    #[error("database: {detail}")]
    Database { detail: String },
}

#[derive(uniffi::Object)]
pub struct Player {
    inner: Mutex<PlayerInner>,
}

struct PlayerInner {
    machine: PlayerStateMachine,
    listener: Option<Arc<dyn PlayerListener>>,
}

impl Player {
    pub(crate) fn new(item_id: String) -> Self {
        Self {
            inner: Mutex::new(PlayerInner {
                machine: PlayerStateMachine::new(item_id),
                listener: None,
            }),
        }
    }

    pub fn apply_event(&self, event: Event) -> PlaybackState {
        let (state, listener) = {
            let mut inner = self.inner.lock();
            let state = inner.machine.apply(event);
            (state, inner.listener.clone())
        };
        if let Some(listener) = listener {
            listener.on_state(state.clone());
        }
        state
    }
}

#[uniffi::export]
impl Player {
    pub fn set_listener(&self, listener: Option<Arc<dyn PlayerListener>>) {
        self.inner.lock().listener = listener;
    }

    pub fn state(&self) -> PlaybackState {
        self.inner.lock().machine.state().clone()
    }

    pub fn tracks(&self) -> Vec<TrackInfo> {
        self.inner.lock().machine.tracks()
    }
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

    pub fn player(&self, item_id: String) -> Arc<Player> {
        Arc::new(Player::new(item_id))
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
    fn player_notifies_listener_of_state_changes() {
        use crate::player::state::{Event, PlaybackState, PlayerListener};
        use parking_lot::Mutex as ParkingMutex;
        use std::sync::Arc;

        struct Recorder {
            states: ParkingMutex<Vec<PlaybackState>>,
        }

        impl PlayerListener for Recorder {
            fn on_state(&self, state: PlaybackState) {
                self.states.lock().push(state);
            }
        }

        let player = super::Player::new("id1".into());
        let recorder = Arc::new(Recorder {
            states: ParkingMutex::new(Vec::new()),
        });
        player.set_listener(Some(recorder.clone()));
        player.apply_event(Event::Duration(12.5));

        let states = recorder.states.lock();
        assert_eq!(states.len(), 1);
        assert_eq!(states[0].duration_ms, 12_500);
        drop(states);
        assert_eq!(player.state().duration_ms, 12_500);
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
