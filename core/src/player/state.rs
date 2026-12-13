/// Snapshot of live playback state exposed to the UI.
///
/// Event values that represent time are in seconds (mpv's native unit); the
/// state machine converts them to milliseconds for the UI.
#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct PlaybackState {
    pub item_id: String,
    pub position_ms: i64,
    pub duration_ms: i64,
    pub paused: bool,
    pub eof: bool,
    pub buffering: bool,
    pub speed: f64,
    pub file_loaded: bool,
    pub error: Option<String>,
}

#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct TrackInfo {
    pub id: i64,
    pub kind: String,
    pub title: String,
    pub lang: String,
    pub external: bool,
    pub selected: bool,
}

pub enum Event {
    Position(f64),
    Duration(f64),
    Pause(bool),
    Eof,
    Buffering(bool),
    Speed(f64),
    Error(String),
    FileLoaded,
    Tracks(Vec<TrackInfo>),
}

#[uniffi::export(foreign)]
pub trait PlayerListener: Send + Sync {
    fn on_state(&self, state: PlaybackState);
}

pub struct PlayerStateMachine {
    state: PlaybackState,
    tracks: Vec<TrackInfo>,
}

impl PlayerStateMachine {
    pub fn new(item_id: impl Into<String>) -> Self {
        Self {
            state: PlaybackState {
                item_id: item_id.into(),
                position_ms: 0,
                duration_ms: 0,
                paused: false,
                eof: false,
                buffering: false,
                speed: 1.0,
                file_loaded: false,
                error: None,
            },
            tracks: Vec::new(),
        }
    }

    pub fn state(&self) -> &PlaybackState {
        &self.state
    }

    pub fn tracks(&self) -> Vec<TrackInfo> {
        self.tracks.clone()
    }

    pub fn apply(&mut self, event: Event) -> PlaybackState {
        match event {
            Event::Position(seconds) => {
                let mut position = seconds_to_ms(seconds);
                if self.state.duration_ms > 0 {
                    position = position.min(self.state.duration_ms);
                }
                self.state.position_ms = position;
                if self.state.duration_ms > 0 && position < self.state.duration_ms {
                    self.state.eof = false;
                }
            }
            Event::Duration(seconds) => {
                self.state.duration_ms = seconds_to_ms(seconds);
                self.state.position_ms = self.state.position_ms.min(self.state.duration_ms);
            }
            Event::Pause(paused) => self.state.paused = paused,
            Event::Eof => {
                self.state.eof = true;
                self.state.buffering = false;
            }
            Event::Buffering(buffering) => self.state.buffering = buffering,
            Event::Speed(speed) => {
                if speed.is_finite() {
                    self.state.speed = speed.clamp(0.25, 4.0);
                }
            }
            Event::Error(message) => {
                self.state.error = Some(message);
                self.state.buffering = false;
            }
            Event::FileLoaded => {
                self.state.file_loaded = true;
                self.state.eof = false;
                self.state.error = None;
                self.state.buffering = false;
            }
            Event::Tracks(tracks) => self.tracks = tracks,
        }
        self.state.clone()
    }
}

fn seconds_to_ms(seconds: f64) -> i64 {
    if !seconds.is_finite() || seconds <= 0.0 {
        0
    } else {
        (seconds * 1000.0).round() as i64
    }
}

#[cfg(test)]
mod tests {
    use super::{Event, PlayerStateMachine, TrackInfo};

    #[test]
    fn pause_seek_and_eof_update_state() {
        let mut sm = PlayerStateMachine::new("id1");
        sm.apply(Event::Duration(100.0));
        assert_eq!(sm.state().duration_ms, 100_000);
        sm.apply(Event::Pause(true));
        assert!(sm.state().paused);
        sm.apply(Event::Position(150.0));
        assert_eq!(sm.state().position_ms, 100_000); // clamp ke durasi
        sm.apply(Event::Eof);
        assert!(sm.state().eof);
    }

    #[test]
    fn speed_is_clamped() {
        let mut sm = PlayerStateMachine::new("id1");
        sm.apply(Event::Speed(10.0));
        assert_eq!(sm.state().speed, 4.0);
        sm.apply(Event::Speed(0.01));
        assert_eq!(sm.state().speed, 0.25);
    }

    #[test]
    fn positions_are_non_negative_and_clamped() {
        let mut sm = PlayerStateMachine::new("id1");
        sm.apply(Event::Position(-5.0));
        assert_eq!(sm.state().position_ms, 0);
        sm.apply(Event::Duration(2.0));
        sm.apply(Event::Position(1.5));
        assert_eq!(sm.state().position_ms, 1_500);
        sm.apply(Event::Duration(1.0));
        assert_eq!(sm.state().position_ms, 1_000);
    }

    #[test]
    fn file_loaded_clears_error_and_eof() {
        let mut sm = PlayerStateMachine::new("id1");
        sm.apply(Event::Error("rusak".into()));
        sm.apply(Event::Eof);
        assert!(sm.state().error.is_some());
        sm.apply(Event::FileLoaded);
        assert!(sm.state().file_loaded);
        assert!(!sm.state().eof);
        assert!(sm.state().error.is_none());
    }

    #[test]
    fn tracks_are_stored() {
        let mut sm = PlayerStateMachine::new("id1");
        let tracks = vec![TrackInfo {
            id: 1,
            kind: "audio".into(),
            title: "AC3 5.1".into(),
            lang: "en".into(),
            external: false,
            selected: true,
        }];
        sm.apply(Event::Tracks(tracks.clone()));
        assert_eq!(sm.tracks(), tracks);
    }

    #[test]
    fn item_id_is_preserved() {
        let sm = PlayerStateMachine::new("film-1");
        assert_eq!(sm.state().item_id, "film-1");
    }
}
