use crate::api::CoreError;
use crate::db::Db;
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize, uniffi::Record)]
pub struct Settings {
    pub decoder_mode: String,
    pub theme: String,
    pub subtitle_size: u32,
    pub resume_enabled: bool,
    pub extra_roots: Vec<String>,
}

impl Default for Settings {
    fn default() -> Self {
        Self {
            decoder_mode: "hw".into(),
            theme: "system".into(),
            subtitle_size: 18,
            resume_enabled: true,
            extra_roots: Vec::new(),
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
        };
        save_settings(&db, &s).unwrap();
        assert_eq!(load_settings(&db).unwrap(), s);
    }
}
