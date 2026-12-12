use anyhow::Result;
use crossbeam_channel::{bounded, Receiver, Sender};
use std::path::PathBuf;
use std::sync::{
    atomic::{AtomicBool, AtomicU32, Ordering},
    Arc,
};
use std::thread;
use std::time::{Duration, Instant};

pub struct VideoFrame {
    pub width: usize,
    pub height: usize,
    pub rgba: Vec<u8>,
    pub pts_sec: f64,
}

pub enum PlayerCommand {
    TogglePause,
    SeekTo(f64),
    SetSpeed(f64),
    Stop,
}

pub struct PlayerHandle {
    pub frame_rx: Receiver<VideoFrame>,
    pub cmd_tx: Sender<PlayerCommand>,
    pub is_paused: Arc<AtomicBool>,
    pub volume_bits: Arc<AtomicU32>,
    pub duration_sec: f64,
}

#[cfg(target_os = "android")]
pub fn spawn_player(path: PathBuf) -> Result<PlayerHandle> {
    use std::ffi::{CStr, CString};
    use std::fs::File;
    use std::os::unix::io::AsRawFd;
    use std::ptr;

    let file = File::open(&path)?;
    let len = file.metadata()?.len() as i64;
    let fd = file.as_raw_fd();

    let (frame_tx, frame_rx) = bounded::<VideoFrame>(4);
    let (cmd_tx, cmd_rx) = bounded::<PlayerCommand>(16);
    let is_paused = Arc::new(AtomicBool::new(false));
    let volume_bits = Arc::new(AtomicU32::new(1.0f32.to_bits()));

    let mut duration_sec = 0.0_f64;

    unsafe {
        let extractor = ndk_sys::AMediaExtractor_new();
        if !extractor.is_null() {
            if ndk_sys::AMediaExtractor_setDataSourceFd(extractor, fd, 0, len) == 0 {
                let track_count = ndk_sys::AMediaExtractor_getTrackCount(extractor);
                for i in 0..track_count {
                    let fmt = ndk_sys::AMediaExtractor_getTrackFormat(extractor, i);
                    let mut mime_ptr: *const std::os::raw::c_char = ptr::null();
                    let mime_key = CString::new("mime").unwrap();
                    if ndk_sys::AMediaFormat_getString(fmt, mime_key.as_ptr(), &mut mime_ptr)
                        && !mime_ptr.is_null()
                    {
                        let mime = CStr::from_ptr(mime_ptr).to_string_lossy();
                        if mime.starts_with("video/") {
                            let mut dur_us: i64 = 0;
                            let dur_key = CString::new("durationUs").unwrap();
                            if ndk_sys::AMediaFormat_getInt64(fmt, dur_key.as_ptr(), &mut dur_us) {
                                duration_sec = dur_us as f64 / 1_000_000.0;
                            }
                            ndk_sys::AMediaFormat_delete(fmt);
                            break;
                        }
                    }
                    ndk_sys::AMediaFormat_delete(fmt);
                }
            }
            ndk_sys::AMediaExtractor_delete(extractor);
        }
    }

    let paused_clone = Arc::clone(&is_paused);
    thread::spawn(move || {
        let _keep_file_alive = file;
        let _ = android_ndk_decode_loop(fd, len, frame_tx, cmd_rx, paused_clone);
    });

    Ok(PlayerHandle {
        frame_rx,
        cmd_tx,
        is_paused,
        volume_bits,
        duration_sec,
    })
}

#[cfg(target_os = "android")]
fn android_ndk_decode_loop(
    fd: i32,
    len: i64,
    frame_tx: Sender<VideoFrame>,
    cmd_rx: Receiver<PlayerCommand>,
    is_paused: Arc<AtomicBool>,
) -> Result<()> {
    use std::ffi::{CStr, CString};
    use std::ptr;

    unsafe {
        let extractor = ndk_sys::AMediaExtractor_new();
        anyhow::ensure!(!extractor.is_null(), "Gagal membuat AMediaExtractor");
        anyhow::ensure!(
            ndk_sys::AMediaExtractor_setDataSourceFd(extractor, fd, 0, len) == 0,
            "Gagal membuka sumber video FD"
        );

        let track_count = ndk_sys::AMediaExtractor_getTrackCount(extractor);
        let mut video_track = None;
        let mut mime_cstring = None;
        let mut width = 1280usize;
        let mut height = 720usize;

        let mime_key = CString::new("mime")?;
        let width_key = CString::new("width")?;
        let height_key = CString::new("height")?;
        let color_key = CString::new("color-format")?;

        for i in 0..track_count {
            let fmt = ndk_sys::AMediaExtractor_getTrackFormat(extractor, i);
            let mut mime_ptr: *const std::os::raw::c_char = ptr::null();
            if ndk_sys::AMediaFormat_getString(fmt, mime_key.as_ptr(), &mut mime_ptr)
                && !mime_ptr.is_null()
            {
                let mime = CStr::from_ptr(mime_ptr).to_string_lossy().into_owned();
                if mime.starts_with("video/") {
                    let mut w: i32 = 1280;
                    let mut h: i32 = 720;
                    ndk_sys::AMediaFormat_getInt32(fmt, width_key.as_ptr(), &mut w);
                    ndk_sys::AMediaFormat_getInt32(fmt, height_key.as_ptr(), &mut h);
                    width = w.max(1) as usize;
                    height = h.max(1) as usize;
                    video_track = Some((i, fmt));
                    mime_cstring = Some(CString::new(mime)?);
                    break;
                }
            }
            ndk_sys::AMediaFormat_delete(fmt);
        }

        let Some((track_idx, format)) = video_track else {
            ndk_sys::AMediaExtractor_delete(extractor);
            anyhow::bail!("Track video tidak ditemukan");
        };
        let mime_c = mime_cstring.unwrap();

        ndk_sys::AMediaExtractor_selectTrack(extractor, track_idx);
        // Request YUV420Flexible (2135033992)
        ndk_sys::AMediaFormat_setInt32(format, color_key.as_ptr(), 0x7F420888);

        let codec = ndk_sys::AMediaCodec_createDecoderByType(mime_c.as_ptr());
        ndk_sys::AMediaCodec_configure(codec, format, ptr::null_mut(), ptr::null_mut(), 0);
        ndk_sys::AMediaCodec_start(codec);

        let mut playback_speed = 1.0_f64;
        let mut base_wall = Instant::now();
        let mut base_pts = 0.0_f64;
        let mut saw_eos = false;

        loop {
            while let Ok(cmd) = cmd_rx.try_recv() {
                match cmd {
                    PlayerCommand::TogglePause => {
                        let next = !is_paused.load(Ordering::Relaxed);
                        is_paused.store(next, Ordering::Relaxed);
                        if !next {
                            base_wall = Instant::now();
                        }
                    }
                    PlayerCommand::SeekTo(sec) => {
                        let target_us = (sec * 1_000_000.0) as i64;
                        ndk_sys::AMediaExtractor_seekTo(
                            extractor,
                            target_us,
                            ndk_sys::SeekMode::AMEDIAEXTRACTOR_SEEK_PREVIOUS_SYNC,
                        );
                        ndk_sys::AMediaCodec_flush(codec);
                        saw_eos = false;
                        base_pts = sec;
                        base_wall = Instant::now();
                    }
                    PlayerCommand::SetSpeed(sp) => {
                        playback_speed = sp.clamp(0.25, 4.0);
                        base_wall = Instant::now();
                    }
                    PlayerCommand::Stop => {
                        ndk_sys::AMediaCodec_stop(codec);
                        ndk_sys::AMediaCodec_delete(codec);
                        ndk_sys::AMediaFormat_delete(format);
                        ndk_sys::AMediaExtractor_delete(extractor);
                        return Ok(());
                    }
                }
            }

            if is_paused.load(Ordering::Relaxed) {
                thread::sleep(Duration::from_millis(16));
                continue;
            }

            if !saw_eos {
                let in_idx = ndk_sys::AMediaCodec_dequeueInputBuffer(codec, 5_000);
                if in_idx >= 0 {
                    let mut buf_size: usize = 0;
                    let buf = ndk_sys::AMediaCodec_getInputBuffer(
                        codec,
                        in_idx as usize,
                        &mut buf_size,
                    );
                    if !buf.is_null() {
                        let sample_size =
                            ndk_sys::AMediaExtractor_readSampleData(extractor, buf, buf_size);
                        if sample_size < 0 {
                            ndk_sys::AMediaCodec_queueInputBuffer(
                                codec,
                                in_idx as usize,
                                0,
                                0,
                                0,
                                ndk_sys::AMEDIACODEC_BUFFER_FLAG_END_OF_STREAM,
                            );
                            saw_eos = true;
                        } else {
                            let pts_us = ndk_sys::AMediaExtractor_getSampleTime(extractor);
                            ndk_sys::AMediaCodec_queueInputBuffer(
                                codec,
                                in_idx as usize,
                                0,
                                sample_size as usize,
                                pts_us.max(0) as u64,
                                0,
                            );
                            ndk_sys::AMediaExtractor_advance(extractor);
                        }
                    }
                }
            }

            let mut info = std::mem::zeroed::<ndk_sys::AMediaCodecBufferInfo>();
            let out_idx = ndk_sys::AMediaCodec_dequeueOutputBuffer(codec, &mut info, 5_000);
            if out_idx >= 0 {
                let pts_sec = info.presentationTimeUs as f64 / 1_000_000.0;
                if base_pts == 0.0 {
                    base_pts = pts_sec;
                }
                let target_elapsed = (pts_sec - base_pts) / playback_speed;
                if target_elapsed > 0.0 {
                    let actual = base_wall.elapsed().as_secs_f64();
                    if target_elapsed > actual {
                        thread::sleep(Duration::from_secs_f64(target_elapsed - actual));
                    }
                }

                let mut out_size: usize = 0;
                let out_buf = ndk_sys::AMediaCodec_getOutputBuffer(
                    codec,
                    out_idx as usize,
                    &mut out_size,
                );

                if !out_buf.is_null() && info.size > 0 {
                    let raw = std::slice::from_raw_parts(
                        out_buf.add(info.offset as usize),
                        info.size as usize,
                    );
                    let rgba = yuv420_to_rgba(raw, width, height);
                    if frame_tx
                        .send(VideoFrame {
                            width,
                            height,
                            rgba,
                            pts_sec,
                        })
                        .is_err()
                    {
                        ndk_sys::AMediaCodec_releaseOutputBuffer(codec, out_idx as usize, false);
                        break;
                    }
                }
                ndk_sys::AMediaCodec_releaseOutputBuffer(codec, out_idx as usize, false);
            }
        }

        ndk_sys::AMediaCodec_stop(codec);
        ndk_sys::AMediaCodec_delete(codec);
        ndk_sys::AMediaFormat_delete(format);
        ndk_sys::AMediaExtractor_delete(extractor);
    }

    Ok(())
}

#[cfg(target_os = "android")]
fn yuv420_to_rgba(yuv: &[u8], width: usize, height: usize) -> Vec<u8> {
    let frame_size = width * height;
    let mut rgba = vec![255u8; frame_size * 4];
    if yuv.len() < frame_size + frame_size / 2 {
        return rgba;
    }

    let y_plane = &yuv[0..frame_size];
    let uv_plane = &yuv[frame_size..];

    for j in 0..height {
        for i in 0..width {
            let y_val = y_plane[j * width + i] as i32;
            let uv_idx = (j / 2) * width + (i & !1);
            let u_val = uv_plane.get(uv_idx).copied().unwrap_or(128) as i32 - 128;
            let v_val = uv_plane.get(uv_idx + 1).copied().unwrap_or(128) as i32 - 128;

            let r = (y_val + ((359 * v_val) >> 8)).clamp(0, 255) as u8;
            let g = (y_val - ((88 * u_val + 183 * v_val) >> 8)).clamp(0, 255) as u8;
            let b = (y_val + ((454 * u_val) >> 8)).clamp(0, 255) as u8;

            let idx = (j * width + i) * 4;
            rgba[idx] = r;
            rgba[idx + 1] = g;
            rgba[idx + 2] = b;
        }
    }
    rgba
}

#[cfg(not(target_os = "android"))]
pub fn spawn_player(path: PathBuf) -> Result<PlayerHandle> {
    use anyhow::Context;
    use ffmpeg_next as ffmpeg;

    ffmpeg::init().context("Gagal inisialisasi FFmpeg")?;
    let ictx = ffmpeg::format::input(&path).context("Gagal membuka file media")?;
    let duration_sec = if ictx.duration() > 0 {
        ictx.duration() as f64 / f64::from(ffmpeg::ffi::AV_TIME_BASE)
    } else {
        0.0
    };
    drop(ictx);

    let (frame_tx, frame_rx) = bounded::<VideoFrame>(4);
    let (cmd_tx, cmd_rx) = bounded::<PlayerCommand>(16);
    let is_paused = Arc::new(AtomicBool::new(false));
    let volume_bits = Arc::new(AtomicU32::new(1.0f32.to_bits()));

    let paused_clone = Arc::clone(&is_paused);
    thread::spawn(move || {
        let mut ictx = ffmpeg::format::input(&path).unwrap();
        let stream = ictx.streams().best(ffmpeg::media::Type::Video).unwrap();
        let stream_idx = stream.index();
        let time_base = f64::from(stream.time_base());
        let mut ctx = ffmpeg::codec::context::Context::from_parameters(stream.parameters()).unwrap();
        ctx.set_threading(ffmpeg::threading::Config {
            kind: ffmpeg::threading::Type::Frame,
            count: 0,
        });
        let mut decoder = ctx.decoder().video().unwrap();
        let mut scaler = ffmpeg::software::scaling::Context::get(
            decoder.format(),
            decoder.width(),
            decoder.height(),
            ffmpeg::format::Pixel::RGBA,
            decoder.width(),
            decoder.height(),
            ffmpeg::software::scaling::Flags::BILINEAR,
        )
        .unwrap();

        let mut speed = 1.0_f64;
        let mut base_wall = Instant::now();
        let mut base_pts = 0.0_f64;

        loop {
            while let Ok(cmd) = cmd_rx.try_recv() {
                match cmd {
                    PlayerCommand::TogglePause => {
                        let next = !paused_clone.load(Ordering::Relaxed);
                        paused_clone.store(next, Ordering::Relaxed);
                        if !next {
                            base_wall = Instant::now();
                        }
                    }
                    PlayerCommand::SeekTo(sec) => {
                        let ts = (sec / time_base) as i64;
                        let _ = ictx.seek(ts, ..ts);
                        decoder.flush();
                        base_pts = sec;
                        base_wall = Instant::now();
                    }
                    PlayerCommand::SetSpeed(sp) => {
                        speed = sp.clamp(0.25, 4.0);
                        base_wall = Instant::now();
                    }
                    PlayerCommand::Stop => return,
                }
            }
            if paused_clone.load(Ordering::Relaxed) {
                thread::sleep(Duration::from_millis(16));
                continue;
            }
            let Some((st, pkt)) = ictx.packets().next() else {
                thread::sleep(Duration::from_millis(50));
                continue;
            };
            if st.index() != stream_idx {
                continue;
            }
            let _ = decoder.send_packet(&pkt);
            let mut decoded = ffmpeg::frame::Video::empty();
            while decoder.receive_frame(&mut decoded).is_ok() {
                let pts_sec = decoded.timestamp().unwrap_or(0) as f64 * time_base;
                if base_pts == 0.0 {
                    base_pts = pts_sec;
                }
                let target_elapsed = (pts_sec - base_pts) / speed;
                if target_elapsed > 0.0 {
                    let actual = base_wall.elapsed().as_secs_f64();
                    if target_elapsed > actual {
                        thread::sleep(Duration::from_secs_f64(target_elapsed - actual));
                    }
                }
                let mut rgba_frame = ffmpeg::frame::Video::empty();
                let _ = scaler.run(&decoded, &mut rgba_frame);
                let width = rgba_frame.width() as usize;
                let height = rgba_frame.height() as usize;
                let stride = rgba_frame.stride(0);
                let data = rgba_frame.data(0);
                let mut rgba = Vec::with_capacity(width * height * 4);
                for y in 0..height {
                    rgba.extend_from_slice(&data[y * stride..y * stride + width * 4]);
                }
                if frame_tx
                    .send(VideoFrame {
                        width,
                        height,
                        rgba,
                        pts_sec,
                    })
                    .is_err()
                {
                    return;
                }
            }
        }
    });

    Ok(PlayerHandle {
        frame_rx,
        cmd_tx,
        is_paused,
        volume_bits,
        duration_sec,
    })
}
