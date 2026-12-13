use crate::api::CoreError;
use crate::player::state::TrackInfo;
use libloading::Library;
use std::ffi::{CStr, CString, c_char, c_int, c_ulong, c_void};
use std::ptr;

const MPV_FORMAT_NONE: c_int = 0;
const MPV_FORMAT_STRING: c_int = 1;
const MPV_FORMAT_OSD_STRING: c_int = 2;
const MPV_FORMAT_FLAG: c_int = 3;
const MPV_FORMAT_INT64: c_int = 4;
const MPV_FORMAT_DOUBLE: c_int = 5;
const MPV_FORMAT_NODE: c_int = 6;
const MPV_FORMAT_NODE_ARRAY: c_int = 7;
const MPV_FORMAT_NODE_MAP: c_int = 8;
const MPV_FORMAT_BYTE_ARRAY: c_int = 9;

const MPV_EVENT_NONE: c_int = 0;
const MPV_EVENT_SHUTDOWN: c_int = 1;
const MPV_EVENT_LOG_MESSAGE: c_int = 2;
const MPV_EVENT_END_FILE: c_int = 7;
const MPV_EVENT_FILE_LOADED: c_int = 8;
#[cfg(test)]
const MPV_EVENT_TICK: c_int = 14;
const MPV_EVENT_PROPERTY_CHANGE: c_int = 22;

type MpvCreateFn = unsafe extern "C" fn() -> *mut c_void;
type MpvInitializeFn = unsafe extern "C" fn(*mut c_void) -> c_int;
type MpvSetOptionStringFn =
    unsafe extern "C" fn(*mut c_void, *const c_char, *const c_char) -> c_int;
type MpvSetOptionFn = unsafe extern "C" fn(*mut c_void, *const c_char, c_int, *mut c_void) -> c_int;
type MpvSetPropertyFn =
    unsafe extern "C" fn(*mut c_void, *const c_char, c_int, *mut c_void) -> c_int;
type MpvSetPropertyStringFn =
    unsafe extern "C" fn(*mut c_void, *const c_char, *const c_char) -> c_int;
type MpvGetPropertyFn =
    unsafe extern "C" fn(*mut c_void, *const c_char, c_int, *mut c_void) -> c_int;
type MpvFreeFn = unsafe extern "C" fn(*mut c_void);
type MpvCommandFn = unsafe extern "C" fn(*mut c_void, *const *const c_char) -> c_int;
type MpvCommandStringFn = unsafe extern "C" fn(*mut c_void, *const c_char) -> c_int;
type MpvObservePropertyFn = unsafe extern "C" fn(*mut c_void, u64, *const c_char, c_int) -> c_int;
type MpvWaitEventFn = unsafe extern "C" fn(*mut c_void, f64) -> *mut MpvEventRaw;
type MpvTerminateDestroyFn = unsafe extern "C" fn(*mut c_void);
type MpvErrorStringFn = unsafe extern "C" fn(c_int) -> *const c_char;
type MpvRequestLogMessagesFn = unsafe extern "C" fn(*mut c_void, *const c_char) -> c_int;
type MpvFreeNodeContentsFn = unsafe extern "C" fn(*mut MpvNodeRaw);
type MpvClientApiVersionFn = unsafe extern "C" fn() -> c_ulong;

struct MpvFns {
    create: MpvCreateFn,
    initialize: MpvInitializeFn,
    set_option_string: MpvSetOptionStringFn,
    set_option: MpvSetOptionFn,
    set_property: MpvSetPropertyFn,
    set_property_string: MpvSetPropertyStringFn,
    get_property: MpvGetPropertyFn,
    free: MpvFreeFn,
    command: MpvCommandFn,
    command_string: MpvCommandStringFn,
    observe_property: MpvObservePropertyFn,
    wait_event: MpvWaitEventFn,
    terminate_destroy: MpvTerminateDestroyFn,
    error_string: MpvErrorStringFn,
    request_log_messages: MpvRequestLogMessagesFn,
    free_node_contents: MpvFreeNodeContentsFn,
    client_api_version: MpvClientApiVersionFn,
}

pub struct MpvLib {
    _lib: Library,
    fns: MpvFns,
}

impl MpvLib {
    pub fn load() -> Result<Self, CoreError> {
        unsafe {
            let lib = Library::new("libmpv.so").map_err(|e| CoreError::Player {
                detail: format!("libmpv.so: {e}"),
            })?;
            let fns = MpvFns {
                create: load_symbol(&lib, b"mpv_create\0")?,
                initialize: load_symbol(&lib, b"mpv_initialize\0")?,
                set_option_string: load_symbol(&lib, b"mpv_set_option_string\0")?,
                set_option: load_symbol(&lib, b"mpv_set_option\0")?,
                set_property: load_symbol(&lib, b"mpv_set_property\0")?,
                set_property_string: load_symbol(&lib, b"mpv_set_property_string\0")?,
                get_property: load_symbol(&lib, b"mpv_get_property\0")?,
                free: load_symbol(&lib, b"mpv_free\0")?,
                command: load_symbol(&lib, b"mpv_command\0")?,
                command_string: load_symbol(&lib, b"mpv_command_string\0")?,
                observe_property: load_symbol(&lib, b"mpv_observe_property\0")?,
                wait_event: load_symbol(&lib, b"mpv_wait_event\0")?,
                terminate_destroy: load_symbol(&lib, b"mpv_terminate_destroy\0")?,
                error_string: load_symbol(&lib, b"mpv_error_string\0")?,
                request_log_messages: load_symbol(&lib, b"mpv_request_log_messages\0")?,
                free_node_contents: load_symbol(&lib, b"mpv_free_node_contents\0")?,
                client_api_version: load_symbol(&lib, b"mpv_client_api_version\0")?,
            };
            Ok(Self { _lib: lib, fns })
        }
    }

    pub fn api_version(&self) -> u32 {
        let v = unsafe { (self.fns.client_api_version)() } as u64;
        ((v >> 16) as u32) * 1000 + (v & 0xFFFF) as u32
    }
}

unsafe fn load_symbol<T: Copy>(lib: &Library, name: &[u8]) -> Result<T, CoreError> {
    let label = std::str::from_utf8(&name[..name.len().saturating_sub(1)])
        .unwrap_or("simbol tidak dikenal");
    let symbol = unsafe { lib.get::<T>(name) }.map_err(|e| CoreError::Player {
        detail: format!("libmpv.so: simbol {label} tidak ditemukan: {e}"),
    })?;
    Ok(*symbol)
}

pub struct MpvHandle {
    lib: MpvLib,
    handle: *mut c_void,
}

// libmpv's client API is documented as fully thread-safe. Access to the raw
// handle is serialized in mpv itself, and the library stays loaded for the
// lifetime of this object.
unsafe impl Send for MpvHandle {}
unsafe impl Sync for MpvHandle {}

impl MpvHandle {
    pub fn create() -> Result<Self, CoreError> {
        let lib = MpvLib::load()?;
        let handle = unsafe { (lib.fns.create)() };
        if handle.is_null() {
            return Err(CoreError::Player {
                detail: "mpv_create gagal mengembalikan handle".into(),
            });
        }
        Ok(Self { lib, handle })
    }

    pub fn set_option_string(&self, name: &str, value: &str) -> Result<(), CoreError> {
        let name_c = to_cstring(name, "nama opsi")?;
        let value_c = to_cstring(value, "nilai opsi")?;
        let code = unsafe {
            (self.lib.fns.set_option_string)(self.handle, name_c.as_ptr(), value_c.as_ptr())
        };
        self.check(code, "set_option_string")
    }

    pub fn set_option_int64(&self, name: &str, value: i64) -> Result<(), CoreError> {
        let name_c = to_cstring(name, "nama opsi")?;
        let mut value = value;
        let code = unsafe {
            (self.lib.fns.set_option)(
                self.handle,
                name_c.as_ptr(),
                MPV_FORMAT_INT64,
                &mut value as *mut i64 as *mut c_void,
            )
        };
        self.check(code, "set_option_int64")
    }

    pub fn initialize(&self) -> Result<(), CoreError> {
        let code = unsafe { (self.lib.fns.initialize)(self.handle) };
        self.check(code, "mpv_initialize")
    }

    pub fn command(&self, args: &[&str]) -> Result<(), CoreError> {
        let strings = args
            .iter()
            .map(|arg| to_cstring(arg, "argumen perintah"))
            .collect::<Result<Vec<_>, _>>()?;
        let mut argv = strings.iter().map(|arg| arg.as_ptr()).collect::<Vec<_>>();
        argv.push(ptr::null());
        let code = unsafe { (self.lib.fns.command)(self.handle, argv.as_ptr()) };
        self.check(code, "mpv_command")
    }

    pub fn command_string(&self, command: &str) -> Result<(), CoreError> {
        let command_c = to_cstring(command, "perintah")?;
        let code = unsafe { (self.lib.fns.command_string)(self.handle, command_c.as_ptr()) };
        self.check(code, "mpv_command_string")
    }

    pub fn set_property_string(&self, name: &str, value: &str) -> Result<(), CoreError> {
        let name_c = to_cstring(name, "nama properti")?;
        let value_c = to_cstring(value, "nilai properti")?;
        let code = unsafe {
            (self.lib.fns.set_property_string)(self.handle, name_c.as_ptr(), value_c.as_ptr())
        };
        self.check(code, "set_property_string")
    }

    pub fn set_property_f64(&self, name: &str, value: f64) -> Result<(), CoreError> {
        let mut value = value;
        self.set_property_raw(
            name,
            MPV_FORMAT_DOUBLE,
            &mut value as *mut f64 as *mut c_void,
        )
    }

    pub fn set_property_int64(&self, name: &str, value: i64) -> Result<(), CoreError> {
        let mut value = value;
        self.set_property_raw(
            name,
            MPV_FORMAT_INT64,
            &mut value as *mut i64 as *mut c_void,
        )
    }

    pub fn set_property_flag(&self, name: &str, value: bool) -> Result<(), CoreError> {
        let mut flag = if value { 1 } else { 0 };
        self.set_property_raw(
            name,
            MPV_FORMAT_FLAG,
            &mut flag as *mut c_int as *mut c_void,
        )
    }

    fn set_property_raw(
        &self,
        name: &str,
        format: c_int,
        value: *mut c_void,
    ) -> Result<(), CoreError> {
        let name_c = to_cstring(name, "nama properti")?;
        let code =
            unsafe { (self.lib.fns.set_property)(self.handle, name_c.as_ptr(), format, value) };
        self.check(code, "set_property")
    }

    pub fn get_property_f64(&self, name: &str) -> Result<f64, CoreError> {
        let name_c = to_cstring(name, "nama properti")?;
        let mut value = 0.0f64;
        let code = unsafe {
            (self.lib.fns.get_property)(
                self.handle,
                name_c.as_ptr(),
                MPV_FORMAT_DOUBLE,
                &mut value as *mut f64 as *mut c_void,
            )
        };
        self.check(code, "get_property_f64")?;
        Ok(value)
    }

    pub fn get_property_i64(&self, name: &str) -> Result<i64, CoreError> {
        let name_c = to_cstring(name, "nama properti")?;
        let mut value = 0i64;
        let code = unsafe {
            (self.lib.fns.get_property)(
                self.handle,
                name_c.as_ptr(),
                MPV_FORMAT_INT64,
                &mut value as *mut i64 as *mut c_void,
            )
        };
        self.check(code, "get_property_i64")?;
        Ok(value)
    }

    pub fn get_property_flag(&self, name: &str) -> Result<bool, CoreError> {
        let name_c = to_cstring(name, "nama properti")?;
        let mut value = 0i32;
        let code = unsafe {
            (self.lib.fns.get_property)(
                self.handle,
                name_c.as_ptr(),
                MPV_FORMAT_FLAG,
                &mut value as *mut c_int as *mut c_void,
            )
        };
        self.check(code, "get_property_flag")?;
        Ok(value != 0)
    }

    pub fn get_property_string(&self, name: &str) -> Result<String, CoreError> {
        let name_c = to_cstring(name, "nama properti")?;
        let mut value: *mut c_char = ptr::null_mut();
        let code = unsafe {
            (self.lib.fns.get_property)(
                self.handle,
                name_c.as_ptr(),
                MPV_FORMAT_STRING,
                &mut value as *mut *mut c_char as *mut c_void,
            )
        };
        self.check(code, "get_property_string")?;
        let result = unsafe { cstr_to_string(value) };
        if !value.is_null() {
            unsafe { (self.lib.fns.free)(value as *mut c_void) };
        }
        Ok(result)
    }

    pub fn get_property_node(&self, name: &str) -> Result<MpvNode, CoreError> {
        let name_c = to_cstring(name, "nama properti")?;
        let mut raw = MpvNodeRaw::default();
        let code = unsafe {
            (self.lib.fns.get_property)(
                self.handle,
                name_c.as_ptr(),
                MPV_FORMAT_NODE,
                &mut raw as *mut MpvNodeRaw as *mut c_void,
            )
        };
        self.check(code, "get_property_node")?;
        let node = unsafe { convert_node(&raw) };
        unsafe { (self.lib.fns.free_node_contents)(&mut raw) };
        Ok(node)
    }

    pub fn observe(&self, name: &str, id: u64) -> Result<(), CoreError> {
        let name_c = to_cstring(name, "nama properti")?;
        let code = unsafe {
            (self.lib.fns.observe_property)(self.handle, id, name_c.as_ptr(), MPV_FORMAT_NONE)
        };
        self.check(code, "mpv_observe_property")
    }

    pub fn request_log_messages(&self, level: &str) -> Result<(), CoreError> {
        let level_c = to_cstring(level, "level log")?;
        let code = unsafe { (self.lib.fns.request_log_messages)(self.handle, level_c.as_ptr()) };
        self.check(code, "mpv_request_log_messages")
    }

    pub fn wait_event(&self, timeout: f64) -> Option<MpvEvent> {
        let raw = unsafe { (self.lib.fns.wait_event)(self.handle, timeout) };
        if raw.is_null() {
            None
        } else {
            unsafe { map_event(&*raw) }
        }
    }

    pub fn destroy(mut self) {
        self.terminate();
    }

    fn terminate(&mut self) {
        if !self.handle.is_null() {
            let handle = std::mem::replace(&mut self.handle, ptr::null_mut());
            unsafe { (self.lib.fns.terminate_destroy)(handle) };
        }
    }

    fn check(&self, code: c_int, context: &str) -> Result<(), CoreError> {
        if code >= 0 {
            return Ok(());
        }
        let message = unsafe {
            let ptr = (self.lib.fns.error_string)(code);
            if ptr.is_null() {
                mpv_error_message(code).to_string()
            } else {
                CStr::from_ptr(ptr).to_string_lossy().into_owned()
            }
        };
        Err(CoreError::Player {
            detail: format!("{context}: {message} (kode {code})"),
        })
    }
}

impl Drop for MpvHandle {
    fn drop(&mut self) {
        self.terminate();
    }
}

#[derive(Debug, Clone, PartialEq)]
pub enum MpvEvent {
    PropertyChange {
        name: String,
    },
    FileLoaded,
    EndFile {
        reason: c_int,
        error: c_int,
    },
    LogMessage {
        prefix: String,
        level: String,
        text: String,
    },
    Shutdown,
    Other(c_int),
}

#[derive(Debug, Clone, PartialEq)]
pub enum MpvNode {
    None,
    String(String),
    Flag(bool),
    Int64(i64),
    Double(f64),
    Array(Vec<MpvNode>),
    Map(Vec<(String, MpvNode)>),
    ByteArray(Vec<u8>),
    Unknown(c_int),
}

#[repr(C)]
#[derive(Clone, Copy)]
union MpvNodeUnion {
    string: *mut c_char,
    flag: c_int,
    int64: i64,
    double_: f64,
    list: *mut MpvNodeListRaw,
    ba: *mut MpvByteArrayRaw,
}

#[repr(C)]
struct MpvNodeRaw {
    u: MpvNodeUnion,
    format: c_int,
}

impl Default for MpvNodeRaw {
    fn default() -> Self {
        Self {
            u: MpvNodeUnion { int64: 0 },
            format: MPV_FORMAT_NONE,
        }
    }
}

#[repr(C)]
struct MpvNodeListRaw {
    num: c_int,
    values: *mut MpvNodeRaw,
    keys: *mut *mut c_char,
}

#[repr(C)]
struct MpvByteArrayRaw {
    data: *mut c_void,
    size: usize,
}

#[repr(C)]
struct MpvEventRaw {
    event_id: c_int,
    error: c_int,
    reply_userdata: u64,
    data: *mut c_void,
}

#[repr(C)]
struct MpvEventPropertyRaw {
    name: *const c_char,
    format: c_int,
    data: *mut c_void,
}

#[repr(C)]
struct MpvEventLogMessageRaw {
    prefix: *const c_char,
    level: *const c_char,
    text: *const c_char,
    log_level: c_int,
}

#[repr(C)]
struct MpvEventEndFileRaw {
    reason: c_int,
    error: c_int,
    playlist_entry_id: i64,
    playlist_insert_id: i64,
    playlist_insert_num_entries: c_int,
}

unsafe fn map_event(raw: &MpvEventRaw) -> Option<MpvEvent> {
    match raw.event_id {
        MPV_EVENT_NONE => None,
        MPV_EVENT_SHUTDOWN => Some(MpvEvent::Shutdown),
        MPV_EVENT_FILE_LOADED => Some(MpvEvent::FileLoaded),
        MPV_EVENT_PROPERTY_CHANGE => {
            let data = raw.data as *const MpvEventPropertyRaw;
            let name = if data.is_null() {
                String::new()
            } else {
                unsafe { cstr_to_string((*data).name) }
            };
            Some(MpvEvent::PropertyChange { name })
        }
        MPV_EVENT_END_FILE => {
            let (reason, error) = if raw.data.is_null() {
                (0, raw.error)
            } else {
                let data = raw.data as *const MpvEventEndFileRaw;
                unsafe { ((*data).reason, (*data).error) }
            };
            Some(MpvEvent::EndFile { reason, error })
        }
        MPV_EVENT_LOG_MESSAGE => {
            let data = raw.data as *const MpvEventLogMessageRaw;
            if data.is_null() {
                Some(MpvEvent::LogMessage {
                    prefix: String::new(),
                    level: String::new(),
                    text: String::new(),
                })
            } else {
                let (prefix, level, text) =
                    unsafe { ((*data).prefix, (*data).level, (*data).text) };
                Some(MpvEvent::LogMessage {
                    prefix: unsafe { cstr_to_string(prefix) },
                    level: unsafe { cstr_to_string(level) },
                    text: unsafe { cstr_to_string(text) },
                })
            }
        }
        other => Some(MpvEvent::Other(other)),
    }
}

unsafe fn convert_node(raw: &MpvNodeRaw) -> MpvNode {
    match raw.format {
        MPV_FORMAT_NONE => MpvNode::None,
        MPV_FORMAT_STRING | MPV_FORMAT_OSD_STRING => {
            MpvNode::String(unsafe { cstr_to_string(raw.u.string) })
        }
        MPV_FORMAT_FLAG => MpvNode::Flag(unsafe { raw.u.flag } != 0),
        MPV_FORMAT_INT64 => MpvNode::Int64(unsafe { raw.u.int64 }),
        MPV_FORMAT_DOUBLE => MpvNode::Double(unsafe { raw.u.double_ }),
        MPV_FORMAT_NODE_ARRAY => {
            let list = unsafe { raw.u.list };
            if list.is_null() {
                return MpvNode::Array(Vec::new());
            }
            let num = unsafe { (*list).num }.max(0) as usize;
            let values = unsafe { (*list).values };
            if num == 0 || values.is_null() {
                return MpvNode::Array(Vec::new());
            }
            let mut out = Vec::with_capacity(num);
            for index in 0..num {
                let value = unsafe { &*values.add(index) };
                out.push(unsafe { convert_node(value) });
            }
            MpvNode::Array(out)
        }
        MPV_FORMAT_NODE_MAP => {
            let list = unsafe { raw.u.list };
            if list.is_null() {
                return MpvNode::Map(Vec::new());
            }
            let num = unsafe { (*list).num }.max(0) as usize;
            let values = unsafe { (*list).values };
            let keys = unsafe { (*list).keys };
            if num == 0 || values.is_null() {
                return MpvNode::Map(Vec::new());
            }
            let mut out = Vec::with_capacity(num);
            for index in 0..num {
                let key = if keys.is_null() {
                    String::new()
                } else {
                    unsafe { cstr_to_string(*keys.add(index)) }
                };
                let value = unsafe { &*values.add(index) };
                out.push((key, unsafe { convert_node(value) }));
            }
            MpvNode::Map(out)
        }
        MPV_FORMAT_BYTE_ARRAY => {
            let array = unsafe { raw.u.ba };
            if array.is_null() {
                return MpvNode::ByteArray(Vec::new());
            }
            let size = unsafe { (*array).size };
            let data = unsafe { (*array).data };
            if size == 0 || data.is_null() {
                return MpvNode::ByteArray(Vec::new());
            }
            let bytes = unsafe { std::slice::from_raw_parts(data as *const u8, size) };
            MpvNode::ByteArray(bytes.to_vec())
        }
        other => MpvNode::Unknown(other),
    }
}

unsafe fn cstr_to_string(value: *const c_char) -> String {
    if value.is_null() {
        String::new()
    } else {
        unsafe { CStr::from_ptr(value).to_string_lossy().into_owned() }
    }
}

pub fn tracks_from_node(node: &MpvNode) -> Vec<TrackInfo> {
    let MpvNode::Array(items) = node else {
        return Vec::new();
    };
    items.iter().filter_map(track_from_node).collect()
}

fn track_from_node(node: &MpvNode) -> Option<TrackInfo> {
    let MpvNode::Map(fields) = node else {
        return None;
    };
    let field = |name: &str| {
        fields
            .iter()
            .find(|(key, _)| key == name)
            .map(|(_, value)| value)
    };
    let id = match field("id")? {
        MpvNode::Int64(id) => *id,
        _ => return None,
    };
    Some(TrackInfo {
        id,
        kind: node_string(field("type")),
        title: node_string(field("title")),
        lang: node_string(field("lang")),
        external: matches!(field("external"), Some(MpvNode::Flag(true))),
        selected: matches!(field("selected"), Some(MpvNode::Flag(true))),
    })
}

fn node_string(node: Option<&MpvNode>) -> String {
    match node {
        Some(MpvNode::String(value)) => value.clone(),
        _ => String::new(),
    }
}

fn to_cstring(value: &str, label: &str) -> Result<CString, CoreError> {
    CString::new(value).map_err(|_| CoreError::Player {
        detail: format!("{label} mengandung karakter NUL"),
    })
}

pub(crate) fn mpv_error_message(code: c_int) -> &'static str {
    match code {
        0 => "success",
        -1 => "event queue full",
        -2 => "memory allocation failed",
        -3 => "core not uninitialized",
        -4 => "invalid parameter",
        -5 => "option not found",
        -6 => "unsupported format for accessing option",
        -7 => "error setting option",
        -8 => "property not found",
        -9 => "unsupported format for accessing property",
        -10 => "property unavailable",
        -11 => "error accessing property",
        -12 => "error running command",
        -13 => "loading failed",
        -14 => "audio output initialization failed",
        -15 => "video output initialization failed",
        -16 => "no audio or video data played",
        -17 => "unrecognized file format",
        -18 => "not supported",
        -19 => "operation not implemented",
        -20 => "something happened",
        _ => "unknown error",
    }
}

#[cfg(test)]
mod tests {
    #[test]
    fn mpv_load_reports_missing_library_on_host() {
        let result = super::MpvLib::load();
        assert!(result.is_err(), "host test tidak punya libmpv.so");
    }

    #[test]
    fn maps_mpv_error_codes_to_messages() {
        assert_eq!(super::mpv_error_message(0), "success");
        assert_eq!(super::mpv_error_message(-12), "error running command");
        assert_eq!(super::mpv_error_message(-13), "loading failed");
    }

    #[test]
    fn matches_mpv_format_abi() {
        assert_eq!(super::MPV_FORMAT_FLAG, 3);
        assert_eq!(super::MPV_FORMAT_INT64, 4);
        assert_eq!(super::MPV_FORMAT_DOUBLE, 5);
        assert_eq!(super::MPV_FORMAT_NODE, 6);
        assert_eq!(super::MPV_FORMAT_NODE_ARRAY, 7);
        assert_eq!(super::MPV_FORMAT_NODE_MAP, 8);
    }

    #[test]
    fn maps_events() {
        let raw = |event_id| super::MpvEventRaw {
            event_id,
            error: 0,
            reply_userdata: 0,
            data: std::ptr::null_mut(),
        };
        assert_eq!(
            unsafe { super::map_event(&raw(super::MPV_EVENT_FILE_LOADED)) },
            Some(super::MpvEvent::FileLoaded)
        );
        assert_eq!(
            unsafe { super::map_event(&raw(super::MPV_EVENT_SHUTDOWN)) },
            Some(super::MpvEvent::Shutdown)
        );
        assert_eq!(
            unsafe { super::map_event(&raw(super::MPV_EVENT_TICK)) },
            Some(super::MpvEvent::Other(super::MPV_EVENT_TICK))
        );
    }

    #[test]
    fn parses_track_list_node() {
        let node = super::MpvNode::Array(vec![
            super::MpvNode::Map(vec![
                ("id".into(), super::MpvNode::Int64(1)),
                ("type".into(), super::MpvNode::String("video".into())),
                ("title".into(), super::MpvNode::String("1080p".into())),
                ("external".into(), super::MpvNode::Flag(false)),
                ("selected".into(), super::MpvNode::Flag(true)),
            ]),
            super::MpvNode::Map(vec![
                ("id".into(), super::MpvNode::Int64(2)),
                ("type".into(), super::MpvNode::String("sub".into())),
                ("title".into(), super::MpvNode::String("Indonesia".into())),
                ("lang".into(), super::MpvNode::String("id".into())),
                ("external".into(), super::MpvNode::Flag(true)),
                ("selected".into(), super::MpvNode::Flag(false)),
            ]),
        ]);
        let tracks = super::tracks_from_node(&node);
        assert_eq!(tracks.len(), 2);
        assert_eq!(tracks[1].lang, "id");
        assert!(tracks[1].external);
        assert!(!tracks[1].selected);
    }

    #[test]
    fn converts_mpv_node_map() {
        use std::ffi::CString;

        let key = CString::new("title").unwrap();
        let value = CString::new("1080p").unwrap();
        let mut keys = [key.as_ptr() as *mut std::ffi::c_char];
        let mut values = [super::MpvNodeRaw {
            u: super::MpvNodeUnion {
                string: value.as_ptr() as *mut std::ffi::c_char,
            },
            format: super::MPV_FORMAT_STRING,
        }];
        let mut list = super::MpvNodeListRaw {
            num: 1,
            values: values.as_mut_ptr(),
            keys: keys.as_mut_ptr(),
        };
        let raw = super::MpvNodeRaw {
            u: super::MpvNodeUnion { list: &mut list },
            format: super::MPV_FORMAT_NODE_MAP,
        };
        assert_eq!(
            unsafe { super::convert_node(&raw) },
            super::MpvNode::Map(vec![(
                "title".into(),
                super::MpvNode::String("1080p".into())
            )])
        );
    }
}
