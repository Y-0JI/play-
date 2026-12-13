use crate::api::{CoreError, current_player};
use crate::player::state::Event;
use jni::errors::LogContextErrorAndDefault;
use jni::objects::{Global, JObject};
use jni::{Env, EnvUnowned};
use std::ffi::c_void;
use std::sync::OnceLock;

type AvJniSetJavaVmFn = unsafe extern "C" fn(*mut c_void, *mut c_void) -> i32;

static AVCODEC: OnceLock<libloading::Library> = OnceLock::new();
static CURRENT_SURFACE: parking_lot::Mutex<Option<Global<JObject<'static>>>> =
    parking_lot::Mutex::new(None);

#[unsafe(no_mangle)]
pub extern "system" fn Java_io_github_y0ji_play_playback_NativeSurfaceBridge_attach(
    mut unowned_env: EnvUnowned<'_>,
    _this: JObject<'_>,
    surface: JObject<'_>,
    width: i32,
    height: i32,
) {
    unowned_env
        .with_env(|env| -> Result<(), CoreError> {
            let result = attach(env, surface, width, height);
            if let Err(error) = &result {
                if let Some(player) = current_player() {
                    player.apply_event(Event::Error(error.to_string()));
                }
            }
            result
        })
        .resolve_with::<LogContextErrorAndDefault, _>(|| "NativeSurfaceBridge.attach".to_string());
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_io_github_y0ji_play_playback_NativeSurfaceBridge_detach(
    mut unowned_env: EnvUnowned<'_>,
    _this: JObject<'_>,
) {
    unowned_env
        .with_env(|_env| -> Result<(), CoreError> {
            if let Some(player) = current_player() {
                player.detach_surface();
            }
            *CURRENT_SURFACE.lock() = None;
            Ok(())
        })
        .resolve_with::<LogContextErrorAndDefault, _>(|| "NativeSurfaceBridge.detach".to_string());
}

fn attach(
    env: &mut Env<'_>,
    surface: JObject<'_>,
    width: i32,
    height: i32,
) -> Result<(), CoreError> {
    register_java_vm(env)?;

    // mpv's Android video output treats `wid` as the Java Surface object
    // pointer and converts it with ANativeWindow_fromSurface itself. Keep the
    // global reference alive until mpv is destroyed.
    let surface = env.new_global_ref(surface)?;
    let window_id = surface.as_obj().as_raw() as i64;
    let player = current_player().ok_or_else(|| CoreError::Player {
        detail: "tidak ada player aktif".into(),
    })?;
    player.attach_surface(window_id, width as i64, height as i64)?;
    *CURRENT_SURFACE.lock() = Some(surface);
    Ok(())
}

fn register_java_vm(env: &Env<'_>) -> Result<(), CoreError> {
    let vm = env.get_java_vm()?;
    let lib = avcodec_library()?;
    let set_java_vm: libloading::Symbol<'_, AvJniSetJavaVmFn> =
        unsafe { lib.get(b"av_jni_set_java_vm\0") }.map_err(|error| CoreError::Player {
            detail: format!("av_jni_set_java_vm: {error}"),
        })?;
    let result = unsafe { set_java_vm(vm.get_raw() as *mut c_void, std::ptr::null_mut()) };
    if result < 0 {
        return Err(CoreError::Player {
            detail: format!("av_jni_set_java_vm gagal: {result}"),
        });
    }
    Ok(())
}

fn avcodec_library() -> Result<&'static libloading::Library, CoreError> {
    if let Some(lib) = AVCODEC.get() {
        return Ok(lib);
    }
    let lib = unsafe { libloading::Library::new("libavcodec.so") }.map_err(|error| {
        CoreError::Player {
            detail: format!("libavcodec.so: {error}"),
        }
    })?;
    let _ = AVCODEC.set(lib);
    AVCODEC.get().ok_or_else(|| CoreError::Player {
        detail: "libavcodec.so tidak tersedia".into(),
    })
}
