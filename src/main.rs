mod app;
mod engine;
mod gesture;
mod subtitle;

use app::FerroApp;
use std::path::PathBuf;

#[cfg(not(target_os = "android"))]
fn main() -> eframe::Result<()> {
    let media_dir = std::env::args()
        .nth(1)
        .map(PathBuf::from)
        .unwrap_or_else(|| PathBuf::from("."));

    let options = eframe::NativeOptions::default();
    eframe::run_native(
        "play",
        options,
        Box::new(move |_cc| Ok(Box::new(FerroApp::new(vec![media_dir])))),
    )
}

#[cfg(target_os = "android")]
#[no_mangle]
fn android_main(app: android_activity::AndroidApp) {
    let mut options = eframe::NativeOptions::default();
    options.android_app = Some(app);
    let media_dirs = vec![
        PathBuf::from("/sdcard/Movies"),
        PathBuf::from("/sdcard/Download"),
        PathBuf::from("/sdcard/DCIM"),
    ];

    let _ = eframe::run_native(
        "play",
        options,
        Box::new(move |_cc| Ok(Box::new(FerroApp::new(media_dirs)))),
    );
}
