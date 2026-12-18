use crate::db::Db;
use crate::domain::{MediaItem, MediaMetadataUpdate, PlaybackSnapshot, ScanSummary};
use crate::player::mpv_ffi::{MpvEvent, MpvHandle, MpvLib, mpv_error_message, tracks_from_node};
use crate::player::state::{Event, PlaybackState, PlayerListener, PlayerStateMachine, TrackInfo};
use crate::scanner;
use crate::settings::{self, Settings};
use crate::subtitle::SubtitleFile;
use parking_lot::Mutex;
use std::collections::VecDeque;
use std::path::Path;
use std::sync::Arc;
use std::sync::atomic::{AtomicBool, Ordering};
use std::thread::{JoinHandle, ThreadId};
use std::time::{Duration as StdDuration, Instant};

#[cfg_attr(not(target_os = "android"), allow(dead_code))]
const MPV_OPTIONS: &[(&str, &str)] = &[
    ("vo", "gpu"),
    ("gpu-context", "android"),
    ("hwdec", "auto-safe"),
    ("tone-mapping", "auto"),
    ("hdr-compute-peak", "yes"),
    ("audio-channels", "stereo"),
    ("audio-normalize-downmix", "yes"),
    ("idle", "yes"),
    ("keep-open", "yes"),
    ("force-window", "yes"),
    ("config", "no"),
    ("osc", "no"),
    ("sub-visibility", "yes"),
];

const LOG_LIMIT: usize = 300;

#[cfg_attr(not(target_os = "android"), allow(dead_code))]
const OBSERVED_PROPERTIES: &[(&str, u64)] = &[
    ("time-pos", 1),
    ("duration", 2),
    ("pause", 3),
    ("eof-reached", 4),
    ("paused-for-cache", 5),
    ("speed", 6),
    ("track-list", 7),
];

#[derive(Debug, thiserror::Error, uniffi::Error)]
pub enum CoreError {
    #[error("player: {detail}")]
    Player { detail: String },
    #[error("database: {detail}")]
    Database { detail: String },
}

static CURRENT_PLAYER: Mutex<Option<Arc<Player>>> = Mutex::new(None);

// The Android libmpv build has no fontconfig, so libass cannot find a system
// font by itself. The app copies one font into its own folder and hands the
// folder plus the font family to mpv before initialization.
static SUBTITLE_FONTS: Mutex<Option<(String, String)>> = Mutex::new(None);

fn subtitle_fonts() -> Option<(String, String)> {
    SUBTITLE_FONTS.lock().clone()
}

#[cfg(target_os = "android")]
pub(crate) fn current_player() -> Option<Arc<Player>> {
    CURRENT_PLAYER.lock().clone()
}

#[derive(uniffi::Object)]
pub struct Player {
    inner: Mutex<PlayerInner>,
}

struct PlayerInner {
    machine: PlayerStateMachine,
    listener: Option<Arc<dyn PlayerListener>>,
    mpv: Option<Arc<MpvHandle>>,
    event_thread: Option<JoinHandle<()>>,
    event_thread_id: Option<ThreadId>,
    running: Arc<AtomicBool>,
    pending_load: Option<String>,
    pending_resume_ms: i64,
    zoom: f64,
    last_position_emit: Option<Instant>,
    logs: VecDeque<String>,
}

fn mpv_video_zoom(zoom: f64) -> f64 {
    // mpv's video-zoom is log2 of the scale: 0 is 1x, 1 is 2x.
    zoom.max(0.01).log2()
}

#[cfg_attr(not(target_os = "android"), allow(dead_code))]
impl Player {
    pub(crate) fn new(item_id: String) -> Self {
        Self {
            inner: Mutex::new(PlayerInner {
                machine: PlayerStateMachine::new(item_id),
                listener: None,
                mpv: None,
                event_thread: None,
                event_thread_id: None,
                running: Arc::new(AtomicBool::new(false)),
                pending_load: None,
                pending_resume_ms: 0,
                zoom: 1.0,
                last_position_emit: None,
                logs: VecDeque::new(),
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

    fn publish_state(&self) {
        let (state, listener) = {
            let inner = self.inner.lock();
            (inner.machine.state().clone(), inner.listener.clone())
        };
        if let Some(listener) = listener {
            listener.on_state(state);
        }
    }

    pub(crate) fn attach_surface(
        self: &Arc<Self>,
        window_id: i64,
        width: i64,
        height: i64,
    ) -> Result<(), CoreError> {
        self.detach_mpv();
        self.log_line(format!(
            "attach surface wid={window_id} size={width}x{height}"
        ));

        let mpv = Arc::new(MpvHandle::create()?);
        mpv.request_log_messages("info")?;
        for (name, value) in MPV_OPTIONS {
            mpv.set_option_string(name, value)?;
        }
        if let Some((dir, family)) = subtitle_fonts() {
            // Subtitle rendering must not stop playback, so failures only log.
            let result = mpv
                .set_option_string("sub-fonts-dir", &dir)
                .and_then(|_| mpv.set_option_string("sub-font", &family))
                .and_then(|_| mpv.set_option_string("sub-ass-override", "force"));
            match result {
                Ok(()) => self.log_line(format!("subtitle font: {family} dari {dir}")),
                Err(error) => self.log_line(format!("subtitle font gagal: {error}")),
            }
        } else {
            self.log_line("subtitle font: tidak ada".to_string());
        }
        if cfg!(target_os = "android") && width > 0 && height > 0 {
            mpv.set_option_string("android-surface-size", &format!("{width}x{height}"))?;
        }
        mpv.set_option_int64("wid", window_id)?;
        mpv.initialize()?;
        let zoom = self.inner.lock().zoom;
        if zoom != 1.0 {
            mpv.set_property_f64("video-zoom", mpv_video_zoom(zoom))?;
        }
        self.log_line("mpv initialized".to_string());
        for (name, id) in OBSERVED_PROPERTIES {
            mpv.observe(name, *id)?;
        }

        let running = Arc::new(AtomicBool::new(true));
        let thread_running = running.clone();
        let thread_mpv = mpv.clone();
        let weak = Arc::downgrade(self);
        let (id_tx, id_rx) = std::sync::mpsc::channel();
        let thread = std::thread::Builder::new()
            .name("mpv-events".into())
            .spawn(move || {
                let _ = id_tx.send(std::thread::current().id());
                while thread_running.load(Ordering::SeqCst) {
                    let Some(player) = weak.upgrade() else { break };
                    if let Some(event) = thread_mpv.wait_event(0.2) {
                        player.handle_mpv_event(&thread_mpv, event);
                    }
                }
            })
            .map_err(|error| CoreError::Player {
                detail: format!("thread event mpv: {error}"),
            })?;
        let thread_id = id_rx.recv().ok();

        let pending_load = {
            let mut inner = self.inner.lock();
            inner.mpv = Some(mpv);
            inner.event_thread = Some(thread);
            inner.event_thread_id = thread_id;
            inner.running = running;
            inner.last_position_emit = None;
            inner.pending_load.take()
        };
        if let Some(path) = pending_load {
            self.start_load(&path)?;
        }
        self.log_line("mpv event thread started".to_string());
        Ok(())
    }

    pub(crate) fn detach_surface(&self) {
        self.detach_mpv();
    }

    fn detach_mpv(&self) {
        let (thread, mpv, thread_id) = {
            let mut inner = self.inner.lock();
            inner.running.store(false, Ordering::SeqCst);
            inner.pending_load = None;
            (
                inner.event_thread.take(),
                inner.mpv.take(),
                inner.event_thread_id.take(),
            )
        };
        if let Some(thread) = thread {
            if thread_id != Some(std::thread::current().id()) {
                let _ = thread.join();
            }
        }
        drop(mpv);
    }

    fn handle_mpv_event(&self, mpv: &MpvHandle, event: MpvEvent) {
        match event {
            MpvEvent::PropertyChange { name } => self.handle_property(mpv, &name),
            MpvEvent::FileLoaded => {
                self.apply_event(Event::FileLoaded);
                self.reload_tracks(mpv);
                self.apply_pending_resume(mpv);
            }
            MpvEvent::EndFile { reason, error } => {
                if error < 0 {
                    self.apply_event(Event::Error(mpv_error_message(error).to_string()));
                } else if reason == 0 {
                    self.apply_event(Event::Eof);
                }
            }
            MpvEvent::LogMessage {
                prefix,
                level,
                text,
            } => {
                let line = format!("mpv {level}: {prefix}{text}");
                if level == "error" || level == "fatal" {
                    eprintln!("{line}");
                }
                self.log_line(line);
            }
            MpvEvent::Shutdown => {
                self.inner.lock().running.store(false, Ordering::SeqCst);
            }
            MpvEvent::Other(_) => {}
        }
    }

    fn handle_property(&self, mpv: &MpvHandle, name: &str) {
        match name {
            "time-pos" => {
                if let Ok(position) = mpv.get_property_f64("time-pos") {
                    if self.should_emit_position() {
                        self.apply_event(Event::Position(position));
                    }
                }
            }
            "duration" => {
                if let Ok(duration) = mpv.get_property_f64("duration") {
                    self.apply_event(Event::Duration(duration));
                }
            }
            "pause" => {
                if let Ok(paused) = mpv.get_property_flag("pause") {
                    self.apply_event(Event::Pause(paused));
                }
            }
            "eof-reached" => {
                if let Ok(eof) = mpv.get_property_flag("eof-reached") {
                    if eof {
                        self.apply_event(Event::Eof);
                    }
                }
            }
            "paused-for-cache" => {
                if let Ok(buffering) = mpv.get_property_flag("paused-for-cache") {
                    self.apply_event(Event::Buffering(buffering));
                }
            }
            "speed" => {
                if let Ok(speed) = mpv.get_property_f64("speed") {
                    self.apply_event(Event::Speed(speed));
                }
            }
            "track-list" => self.reload_tracks(mpv),
            _ => {}
        }
    }

    fn should_emit_position(&self) -> bool {
        let mut inner = self.inner.lock();
        let now = Instant::now();
        if let Some(last) = inner.last_position_emit {
            if now.duration_since(last) < StdDuration::from_millis(200) {
                return false;
            }
        }
        inner.last_position_emit = Some(now);
        true
    }

    fn reload_tracks(&self, mpv: &MpvHandle) {
        if let Ok(node) = mpv.get_property_node("track-list") {
            self.apply_event(Event::Tracks(tracks_from_node(&node)));
        }
    }

    fn select_track(&self, property: &str, track_id: i64) -> Result<(), CoreError> {
        self.with_mpv(|mpv| {
            if track_id < 0 {
                mpv.set_property_string(property, "no")
            } else {
                mpv.set_property_int64(property, track_id)
            }
        })
    }

    fn apply_pending_resume(&self, mpv: &MpvHandle) {
        let resume_ms = {
            let mut inner = self.inner.lock();
            std::mem::take(&mut inner.pending_resume_ms)
        };
        if resume_ms > 5_000 {
            let seconds = resume_ms as f64 / 1000.0;
            if let Err(error) = mpv.command(&["seek", &format!("{seconds:.3}"), "absolute"]) {
                self.apply_event(Event::Error(error.to_string()));
            }
        }
    }

    fn start_load(&self, path: &str) -> Result<(), CoreError> {
        self.log_line(format!("load {path}"));
        self.command(&["loadfile", path, "replace"])
    }

    fn log_line(&self, line: String) {
        let mut inner = self.inner.lock();
        if inner.logs.len() >= LOG_LIMIT {
            inner.logs.pop_front();
        }
        inner.logs.push_back(line);
    }

    // The stored handle is removed under this lock and destroyed only after
    // the event thread has been joined, so no UI command can race with
    // `mpv_terminate_destroy` (the one libmpv function that is not
    // thread-safe).
    fn with_mpv<T>(
        &self,
        action: impl FnOnce(&MpvHandle) -> Result<T, CoreError>,
    ) -> Result<T, CoreError> {
        let inner = self.inner.lock();
        let mpv = inner.mpv.as_ref().ok_or_else(|| CoreError::Player {
            detail: "pemutar belum siap".into(),
        })?;
        action(mpv)
    }

    fn command(&self, args: &[&str]) -> Result<(), CoreError> {
        self.with_mpv(|mpv| mpv.command(args))
    }
}

impl Drop for Player {
    fn drop(&mut self) {
        let (thread, mpv, thread_id) = {
            let inner = self.inner.get_mut();
            inner.running.store(false, Ordering::SeqCst);
            (
                inner.event_thread.take(),
                inner.mpv.take(),
                inner.event_thread_id.take(),
            )
        };
        if let Some(thread) = thread {
            if thread_id != Some(std::thread::current().id()) {
                let _ = thread.join();
            }
        }
        drop(mpv);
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

    pub fn debug_logs(&self) -> Vec<String> {
        self.inner.lock().logs.iter().cloned().collect()
    }

    pub fn load(&self, path: String, resume_ms: i64) -> Result<(), CoreError> {
        {
            let mut inner = self.inner.lock();
            let item_id = inner.machine.state().item_id.clone();
            inner.machine = PlayerStateMachine::new(item_id);
            inner.pending_resume_ms = resume_ms.max(0);
            inner.last_position_emit = None;
            if inner.mpv.is_none() {
                inner.pending_load = Some(path);
                drop(inner);
                self.publish_state();
                return Ok(());
            }
        }
        self.publish_state();
        let result = self.start_load(&path);
        if let Err(error) = &result {
            self.apply_event(Event::Error(error.to_string()));
        }
        result
    }

    pub fn play_pause(&self) -> Result<(), CoreError> {
        self.command(&["cycle", "pause"])
    }

    pub fn seek(&self, position_ms: i64) -> Result<(), CoreError> {
        self.inner.lock().last_position_emit = None;
        let seconds = position_ms.max(0) as f64 / 1000.0;
        self.command(&["seek", &format!("{seconds:.3}"), "absolute"])
    }

    pub fn set_speed(&self, speed: f64) -> Result<(), CoreError> {
        if !speed.is_finite() {
            return Err(CoreError::Player {
                detail: "kecepatan tidak valid".into(),
            });
        }
        self.with_mpv(|mpv| mpv.set_property_f64("speed", speed.clamp(0.25, 4.0)))
    }

    /// Scales the video output around the screen center. 1.0 is the normal
    /// fitted size; values below 1 shrink it and values above 1 enlarge it.
    pub fn set_zoom(&self, zoom: f64) -> Result<(), CoreError> {
        if !zoom.is_finite() {
            return Err(CoreError::Player {
                detail: "zoom tidak valid".into(),
            });
        }
        let zoom = zoom.clamp(0.5, 5.0);
        let mut inner = self.inner.lock();
        inner.zoom = zoom;
        if let Some(mpv) = inner.mpv.as_ref() {
            mpv.set_property_f64("video-zoom", mpv_video_zoom(zoom))?;
        }
        Ok(())
    }

    pub fn set_audio_track(&self, track_id: i64) -> Result<(), CoreError> {
        self.select_track("aid", track_id)
    }

    pub fn set_subtitle_track(&self, track_id: i64) -> Result<(), CoreError> {
        self.with_mpv(|mpv| {
            if track_id >= 0 {
                mpv.set_property_flag("sub-visibility", true)?;
            }
            if track_id < 0 {
                mpv.set_property_string("sid", "no")
            } else {
                mpv.set_property_int64("sid", track_id)
            }
        })
    }

    pub fn add_subtitle(&self, path: String) -> Result<(), CoreError> {
        self.with_mpv(|mpv| {
            mpv.command(&["sub-add", &path, "select"])?;
            mpv.set_property_flag("sub-visibility", true)
        })
    }

    /// Reads `track-list` again and returns the fresh list.
    pub fn refresh_tracks(&self) -> Vec<TrackInfo> {
        let mpv = self.inner.lock().mpv.clone();
        if let Some(mpv) = mpv {
            self.reload_tracks(&mpv);
        }
        self.tracks()
    }

    /// Switches video output off (audio only) or back on, e.g. when the screen
    /// turns off or the app goes to the background while playing.
    pub fn set_audio_only(&self, enabled: bool) -> Result<(), CoreError> {
        self.with_mpv(|mpv| mpv.set_property_string("vo", if enabled { "null" } else { "gpu" }))
    }

    pub fn set_surface_size(&self, width: i64, height: i64) {
        if width <= 0 || height <= 0 {
            return;
        }
        if cfg!(target_os = "android") {
            let size = format!("{width}x{height}");
            let _ = self.with_mpv(|mpv| mpv.set_property_string("android-surface-size", &size));
        }
    }

    pub fn stop(&self) {
        self.detach_mpv();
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
        let settings = settings::load_settings(&self.db)?;
        let options = scanner::ScanOptions {
            show_hidden_files: settings.show_hidden_files,
            recognize_nomedia: settings.recognize_nomedia,
        };
        let outcome = scanner::scan(&roots, &options);
        let (added, updated) = self.db.upsert_batch(&outcome.items)?;
        self.db.delete_media_under_paths(&outcome.excluded_paths)?;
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

    pub fn list_history(&self, limit: u32) -> Result<Vec<PlaybackSnapshot>, CoreError> {
        self.db.list_history(limit)
    }

    pub fn update_media_metadata(
        &self,
        updates: Vec<MediaMetadataUpdate>,
    ) -> Result<(), CoreError> {
        self.db.update_media_metadata(&updates)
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

    /// Embedded cover art for audio files, cached under `cache_dir`.
    pub fn cover_art(&self, path: String, cache_dir: String) -> Option<String> {
        crate::metadata::cover_art(Path::new(&path), Path::new(&cache_dir))
            .map(|cover| cover.to_string_lossy().into_owned())
    }

    pub fn settings(&self) -> Result<Settings, CoreError> {
        settings::load_settings(&self.db)
    }

    pub fn save_settings(&self, settings: Settings) -> Result<(), CoreError> {
        settings::save_settings(&self.db, &settings)
    }

    /// Stores the watched position. A position within 3 s of the end is saved as 0.
    pub fn save_position(
        &self,
        item_id: String,
        position_ms: i64,
        duration_ms: i64,
    ) -> Result<(), CoreError> {
        let near_end = duration_ms > 0 && position_ms >= duration_ms - 3_000;
        let position = if near_end { 0 } else { position_ms.max(0) };
        self.db
            .save_position(&item_id, position, duration_ms.max(0))
    }

    pub fn resume_position(&self, item_id: String) -> Result<i64, CoreError> {
        self.db.resume_position(&item_id)
    }

    pub fn player(&self, item_id: String) -> Arc<Player> {
        let player = Arc::new(Player::new(item_id));
        *CURRENT_PLAYER.lock() = Some(player.clone());
        player
    }
}

#[cfg(target_os = "android")]
impl From<jni::errors::Error> for CoreError {
    fn from(error: jni::errors::Error) -> Self {
        CoreError::Player {
            detail: format!("jni: {error}"),
        }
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

/// Points subtitle rendering at a font the app keeps in its own storage.
#[uniffi::export]
pub fn set_subtitle_fonts(dir: String, family: String) {
    *SUBTITLE_FONTS.lock() = Some((dir, family));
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
    fn load_without_mpv_is_deferred() {
        let player = super::Player::new("id1".into());
        player.load("/tmp/film.mp4".into(), 0).expect("load");
        assert_eq!(player.state().item_id, "id1");
    }

    #[test]
    fn maps_zoom_to_mpv_log2_scale() {
        assert!((super::mpv_video_zoom(1.0) - 0.0).abs() < 1e-9);
        assert!((super::mpv_video_zoom(2.0) - 1.0).abs() < 1e-9);
        assert!((super::mpv_video_zoom(0.5) + 1.0).abs() < 1e-9);
    }

    #[test]
    fn stores_clamped_zoom_without_mpv() {
        let player = super::Player::new("id1".into());
        player.set_zoom(2.5).expect("zoom");
        assert!((player.inner.lock().zoom - 2.5).abs() < 1e-9);
        player.set_zoom(9.0).expect("clamp");
        assert!((player.inner.lock().zoom - 5.0).abs() < 1e-9);
        player.set_zoom(0.01).expect("clamp");
        assert!((player.inner.lock().zoom - 0.5).abs() < 1e-9);
        assert!(player.set_zoom(f64::NAN).is_err());
        assert!((player.inner.lock().zoom - 0.5).abs() < 1e-9);
    }

    #[test]
    fn commands_without_mpv_report_not_ready() {
        let player = super::Player::new("id1".into());
        let error = player.play_pause().expect_err("belum ada mpv");
        assert!(error.to_string().contains("pemutar belum siap"));
        let error = player.set_speed(1.5).expect_err("belum ada mpv");
        assert!(error.to_string().contains("pemutar belum siap"));
    }

    #[test]
    fn load_resets_published_state() {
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
        player.apply_event(Event::Duration(90.0));
        player.load("/tmp/film.mp4".into(), 30_000).expect("load");

        let states = recorder.states.lock();
        let last = states.last().expect("state terakhir");
        assert_eq!(last.duration_ms, 0);
        assert!(!last.file_loaded);
    }

    #[test]
    fn track_selection_without_mpv_reports_not_ready() {
        let player = super::Player::new("id1".into());
        let error = player.set_audio_track(2).expect_err("belum ada mpv");
        assert!(error.to_string().contains("pemutar belum siap"));
        let error = player.set_subtitle_track(-1).expect_err("belum ada mpv");
        assert!(error.to_string().contains("pemutar belum siap"));
        let error = player
            .add_subtitle("/tmp/film.id.srt".into())
            .expect_err("belum ada mpv");
        assert!(error.to_string().contains("pemutar belum siap"));
        assert!(player.refresh_tracks().is_empty());
        let error = player.set_audio_only(true).expect_err("belum ada mpv");
        assert!(error.to_string().contains("pemutar belum siap"));
    }

    #[test]
    fn subtitle_fonts_are_stored() {
        super::set_subtitle_fonts("/tmp/fonts".into(), "Roboto".into());
        assert_eq!(
            super::subtitle_fonts(),
            Some(("/tmp/fonts".to_string(), "Roboto".to_string()))
        );
    }

    #[test]
    fn saves_and_resumes_position() {
        let dir = tempfile::tempdir().unwrap();
        let db_path = dir.path().join("play.db");
        let core = super::PlayCore::new(db_path.to_string_lossy().into_owned()).expect("open core");
        assert_eq!(core.resume_position("id1".into()).expect("resume"), 0);
        core.save_position("id1".into(), 42_000, 600_000)
            .expect("save");
        assert_eq!(core.resume_position("id1".into()).expect("resume"), 42_000);
        core.save_position("id1".into(), 599_000, 600_000)
            .expect("save near end");
        assert_eq!(core.resume_position("id1".into()).expect("resume"), 0);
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

    #[test]
    fn list_history_and_update_media_metadata_are_exported() {
        use crate::domain::MediaMetadataUpdate;

        let dir = tempfile::tempdir().unwrap();
        std::fs::write(dir.path().join("film.mp4"), b"").unwrap();
        let db_path = dir.path().join("play.db");
        let core = super::PlayCore::new(db_path.to_string_lossy().into_owned()).expect("open core");
        let roots = vec![dir.path().to_string_lossy().into_owned()];
        core.scan_roots(roots).expect("scan");
        let item = core.list_recent(10).expect("recent").remove(0);

        core.save_position(item.id.clone(), 42_000, 600_000)
            .expect("save position");
        let history = core.list_history(10).expect("history");
        assert_eq!(history.len(), 1);
        assert_eq!(history[0].item_id, item.id);
        assert_eq!(history[0].position_ms, 42_000);

        core.update_media_metadata(vec![MediaMetadataUpdate {
            id: item.id.clone(),
            width: 1920,
            height: 1080,
            frame_rate: 30.0,
        }])
        .expect("metadata update");
        let updated = core.list_recent(10).expect("recent").remove(0);
        assert_eq!(
            (updated.width, updated.height, updated.frame_rate),
            (1920, 1080, 30.0)
        );
    }

    #[test]
    fn scan_applies_nomedia_cleanup_and_keeps_history() {
        let dir = tempfile::tempdir().unwrap();
        let root = dir.path();
        let db_path = root.join("play.db");
        let core = super::PlayCore::new(db_path.to_string_lossy().into_owned()).expect("open core");
        let roots = vec![root.to_string_lossy().to_string()];

        core.save_settings(crate::settings::Settings {
            recognize_nomedia: false,
            ..crate::settings::Settings::default()
        })
        .expect("save settings");
        std::fs::create_dir_all(root.join("movies")).unwrap();
        std::fs::write(root.join("movies/b.mp4"), b"").unwrap();
        std::fs::write(root.join("root-a.mp4"), b"").unwrap();

        let first = core.scan_roots(roots.clone()).expect("first scan");
        assert_eq!(first.added, 2);
        let items = core.list_recent(10).expect("recent");
        let b = items
            .iter()
            .find(|item| item.title == "b")
            .expect("b item")
            .clone();
        core.save_position(b.id.clone(), 5_000, 100_000)
            .expect("save position");

        std::fs::write(root.join("movies/.nomedia"), b"").unwrap();
        core.save_settings(crate::settings::Settings::default())
            .expect("restore settings");
        core.scan_roots(roots).expect("second scan");

        let remaining = core.list_recent(10).expect("recent");
        assert!(remaining.iter().any(|item| item.title == "root-a"));
        assert!(!remaining.iter().any(|item| item.id == b.id));

        let history = core.list_history(10).expect("history");
        assert_eq!(history.len(), 1);
        assert_eq!(history[0].item_id, b.id);
    }
}
