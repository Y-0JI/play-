use crate::player::mpv_ffi::MpvLib;
use std::sync::Arc;

#[derive(Debug, thiserror::Error, uniffi::Error)]
pub enum CoreError {
    #[error("player: {detail}")]
    Player { detail: String },
    #[error("database: {detail}")]
    Database { detail: String },
}

#[derive(Debug, Default, uniffi::Object)]
pub struct PlayCore;

#[uniffi::export]
impl PlayCore {
    #[uniffi::constructor]
    pub fn new() -> Arc<Self> {
        Arc::new(Self)
    }

    pub fn mpv_api_version(&self) -> Result<u32, CoreError> {
        let lib = MpvLib::load()?;
        Ok(lib.api_version())
    }
}

#[uniffi::export]
pub fn core_version() -> String {
    format!("{}-{}", env!("CARGO_PKG_NAME"), env!("CARGO_PKG_VERSION"))
}

#[cfg(test)]
mod tests {
    #[test]
    fn core_version_is_not_empty() {
        assert!(!super::core_version().is_empty());
    }
}
