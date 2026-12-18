use crate::api::CoreError;
use crate::db::Db;
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize, uniffi::Record)]
#[serde(default)]
pub struct Settings {
    pub decoder_mode: String,
    pub theme: String,
    pub subtitle_size: u32,
    pub resume_enabled: bool,
    pub extra_roots: Vec<String>,
    pub show_hidden_files: bool,
    pub recognize_nomedia: bool,
    pub library_view_mode: String,
    pub library_layout: String,
    pub library_sort: String,
    pub library_sort_ascending: Option<bool>,
    pub field_thumbnail: bool,
    pub field_length: bool,
    pub field_file_extension: bool,
    pub field_played_time: bool,
    pub field_resolution: bool,
    pub field_frame_rate: bool,
    pub field_path: bool,
    pub field_size: bool,
    pub field_date: bool,
    pub display_length_over_thumbnail: bool,
}

impl Default for Settings {
    fn default() -> Self {
        Self {
            decoder_mode: "hw".into(),
            theme: "system".into(),
            subtitle_size: 18,
            resume_enabled: true,
            extra_roots: Vec::new(),
            show_hidden_files: false,
            recognize_nomedia: true,
            library_view_mode: "FILES".into(),
            library_layout: "GRID".into(),
            library_sort: "DEFAULT".into(),
            library_sort_ascending: None,
            field_thumbnail: true,
            field_length: true,
            field_file_extension: false,
            field_played_time: false,
            field_resolution: false,
            field_frame_rate: false,
            field_path: false,
            field_size: true,
            field_date: false,
            display_length_over_thumbnail: true,
        }
    }
}

const SETTINGS_KEY: &str = "settings";

pub fn save_settings(db: &Db, settings: &Settings) -> Result<(), CoreError> {
    let json = serde_json::to_string(settings).map_err(|error| CoreError::Database {
        detail: error.to_string(),
    })?;
    db.set_setting(SETTINGS_KEY, &json)
}

pub fn load_settings(db: &Db) -> Result<Settings, CoreError> {
    let stored = db.get_setting(SETTINGS_KEY)?;
    Ok(stored
        .and_then(|json| serde_json::from_str(&json).ok())
        .unwrap_or_default())
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::db::Db;

    #[test]
    fn settings_roundtrip() {
        let dir = tempfile::tempdir().unwrap();
        let db = Db::open(dir.path().join("play.db")).unwrap();
        let s = Settings {
            decoder_mode: "hw".into(),
            theme: "dark".into(),
            subtitle_size: 18,
            resume_enabled: true,
            extra_roots: vec!["/storage/emulated/0/Film".into()],
            ..Settings::default()
        };
        save_settings(&db, &s).unwrap();
        assert_eq!(load_settings(&db).unwrap(), s);
    }

    #[test]
    fn old_settings_json_gets_library_defaults() {
        let dir = tempfile::tempdir().unwrap();
        let db = Db::open(dir.path().join("play.db")).unwrap();
        let old = r#"{
  "decoder_mode":"hw","theme":"dark","subtitle_size":22,
  "resume_enabled":false,"extra_roots":["/Film"]
}"#;
        db.set_setting(SETTINGS_KEY, old).unwrap();
        let s = load_settings(&db).unwrap();
        assert_eq!(s.theme, "dark");
        assert_eq!(s.subtitle_size, 22);
        assert_eq!(s.extra_roots, vec!["/Film".to_string()]);
        assert!(!s.show_hidden_files);
        assert!(s.recognize_nomedia);
        assert_eq!(s.library_view_mode, "FILES");
        assert_eq!(s.library_layout, "GRID");
        assert_eq!(s.library_sort, "DEFAULT");
        assert_eq!(s.library_sort_ascending, None);
        assert!(s.field_thumbnail && s.field_length && s.field_size);
        assert!(!s.field_file_extension && !s.field_played_time);
        assert!(!s.field_resolution && !s.field_frame_rate && !s.field_path && !s.field_date);
        assert!(s.display_length_over_thumbnail);
    }
}
