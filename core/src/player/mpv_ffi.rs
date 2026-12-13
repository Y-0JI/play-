use crate::api::CoreError;
use std::ffi::c_ulong;

pub struct MpvLib {
    _lib: libloading::Library,
    pub client_api_version: unsafe extern "C" fn() -> c_ulong,
}

impl MpvLib {
    pub fn load() -> Result<Self, CoreError> {
        unsafe {
            let lib = libloading::Library::new("libmpv.so").map_err(|e| CoreError::Player {
                detail: format!("libmpv.so: {e}"),
            })?;
            let client_api_version =
                *lib.get(b"mpv_client_api_version\0")
                    .map_err(|e| CoreError::Player {
                        detail: format!("simbol mpv: {e}"),
                    })?;
            Ok(Self {
                _lib: lib,
                client_api_version,
            })
        }
    }

    pub fn api_version(&self) -> u32 {
        let v = unsafe { (self.client_api_version)() } as u64;
        ((v >> 16) as u32) * 1000 + (v & 0xFFFF) as u32
    }
}

#[cfg(test)]
mod tests {
    #[test]
    fn mpv_load_reports_missing_library_on_host() {
        let result = super::MpvLib::load();
        assert!(result.is_err(), "host test tidak punya libmpv.so");
    }
}
