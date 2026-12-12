use crate::engine::{spawn_player, PlayerCommand, PlayerHandle};
use crate::gesture::{GestureMode, MxGestureController};
use crate::subtitle::SubtitleTrack;
use egui::{Color32, ColorImage, CornerRadius, FontId, Pos2, Rect, Sense, TextureHandle, TextureOptions, Vec2};
use std::path::PathBuf;
use std::sync::atomic::Ordering;
use walkdir::WalkDir;

#[derive(Clone, Copy, PartialEq)]
pub enum AspectMode {
    Fit,
    Fill,
    Stretch,
}

pub struct FerroApp {
    scan_dirs: Vec<PathBuf>,
    video_files: Vec<PathBuf>,
    player: Option<PlayerHandle>,
    current_texture: Option<TextureHandle>,
    current_pts: f64,
    subtitles: SubtitleTrack,
    gestures: MxGestureController,
    aspect_mode: AspectMode,
    playback_speed: f32,
    show_controls: bool,
}

impl FerroApp {
    pub fn new(scan_dirs: Vec<PathBuf>) -> Self {
        let mut app = Self {
            scan_dirs,
            video_files: Vec::new(),
            player: None,
            current_texture: None,
            current_pts: 0.0,
            subtitles: SubtitleTrack::empty(),
            gestures: MxGestureController::default(),
            aspect_mode: AspectMode::Fit,
            playback_speed: 1.0,
            show_controls: true,
        };
        app.rescan();
        app
    }

    pub fn rescan(&mut self) {
        self.video_files.clear();
        let valid_ext = ["mp4", "mkv", "avi", "webm", "mov", "flv", "ts"];
        for dir in &self.scan_dirs {
            for entry in WalkDir::new(dir).max_depth(4).into_iter().flatten() {
                if entry.file_type().is_file() {
                    if let Some(ext) = entry.path().extension().and_then(|s| s.to_str()) {
                        if valid_ext.contains(&ext.to_lowercase().as_str()) {
                            self.video_files.push(entry.path().to_path_buf());
                        }
                    }
                }
            }
        }
    }

    fn open_video(&mut self, path: PathBuf) {
        if let Some(old) = self.player.take() {
            let _ = old.cmd_tx.send(PlayerCommand::Stop);
        }
        self.subtitles = SubtitleTrack::auto_load_for_video(&path);
        self.current_pts = 0.0;
        self.gestures.zoom_scale = 1.0;

        if let Ok(handle) = spawn_player(path) {
            self.player = Some(handle);
        }
    }
}

impl eframe::App for FerroApp {
    fn update(&mut self, ctx: &egui::Context, _frame: &mut eframe::Frame) {
        if self.player.is_none() {
            egui::CentralPanel::default().show(ctx, |ui| {
                ui.add_space(16.0);
                ui.horizontal(|ui| {
                    ui.heading("play — Pemutar Video Tanpa Iklan");
                    if ui.button("🔄 Scan Ulang").clicked() {
                        self.rescan();
                    }
                });
                ui.separator();
                if self.video_files.is_empty() {
                    ui.label("Belum ada video ditemukan di /sdcard/Movies, /sdcard/Download, atau /sdcard/DCIM.");
                    ui.label("Pastikan izin akses penyimpanan sudah diberikan pada Pengaturan Android.");
                }
                egui::ScrollArea::vertical().show(ui, |ui| {
                    for path in self.video_files.clone() {
                        let name = path
                            .file_name()
                            .and_then(|n| n.to_str())
                            .unwrap_or("Video");
                        if ui
                            .add_sized([ui.available_width(), 44.0], egui::Button::new(format!("🎬  {name}")))
                            .clicked()
                        {
                            self.open_video(path);
                        }
                    }
                });
            });
            return;
        }

        if let Some(player) = &self.player {
            while let Ok(frame) = player.frame_rx.try_recv() {
                self.current_pts = frame.pts_sec;
                let image = ColorImage::from_rgba_unmultiplied(
                    [frame.width, frame.height],
                    &frame.rgba,
                );
                match &mut self.current_texture {
                    Some(tex) => tex.set(image, TextureOptions::LINEAR),
                    None => {
                        self.current_texture = Some(ctx.load_texture(
                            "video_frame",
                            image,
                            TextureOptions::LINEAR,
                        ));
                    }
                }
            }
        }

        egui::CentralPanel::default()
            .frame(egui::Frame::none().fill(Color32::BLACK))
            .show(ctx, |ui| {
                let viewport = ui.max_rect();
                let response = ui.allocate_rect(viewport, Sense::click_and_drag());

                if response.double_clicked() && !self.gestures.locked {
                    if let Some(player) = &self.player {
                        let _ = player.cmd_tx.send(PlayerCommand::TogglePause);
                    }
                } else if response.clicked() {
                    self.show_controls = !self.show_controls;
                }

                let duration = self.player.as_ref().map(|p| p.duration_sec).unwrap_or(0.0);
                if response.drag_started() {
                    if let Some(pos) = response.interact_pointer_pos() {
                        self.gestures.on_drag_start(pos);
                    }
                }
                if response.dragged() {
                    if let Some(pos) = response.interact_pointer_pos() {
                        self.gestures.on_drag_update(pos, viewport, duration);
                        if let Some(player) = &self.player {
                            player.volume_bits.store(self.gestures.volume_boost.to_bits(), Ordering::Relaxed);
                        }
                    }
                }
                if response.drag_stopped() {
                    if let Some(delta_sec) = self.gestures.on_drag_end() {
                        if let Some(player) = &self.player {
                            let target = (self.current_pts + delta_sec).clamp(0.0, duration);
                            let _ = player.cmd_tx.send(PlayerCommand::SeekTo(target));
                        }
                    }
                }

                let zoom_delta = ctx.input(|i| i.zoom_delta());
                if (zoom_delta - 1.0).abs() > 0.001 && !self.gestures.locked {
                    self.gestures.zoom_scale = (self.gestures.zoom_scale * zoom_delta).clamp(0.5, 3.0);
                }

                let painter = ui.painter();
                if let Some(tex) = &self.current_texture {
                    let tex_size = tex.size_vec2();
                    let base_size = match self.aspect_mode {
                        AspectMode::Fit => {
                            let scale = (viewport.width() / tex_size.x)
                                .min(viewport.height() / tex_size.y);
                            tex_size * scale
                        }
                        AspectMode::Fill => {
                            let scale = (viewport.width() / tex_size.x)
                                .max(viewport.height() / tex_size.y);
                            tex_size * scale
                        }
                        AspectMode::Stretch => viewport.size(),
                    };
                    let final_size = base_size * self.gestures.zoom_scale;
                    let video_rect = Rect::from_center_size(viewport.center(), final_size);
                    painter.image(
                        tex.id(),
                        video_rect,
                        Rect::from_min_max(Pos2::ZERO, Pos2::new(1.0, 1.0)),
                        Color32::WHITE,
                    );
                }

                if self.gestures.brightness < 0.99 {
                    let alpha = ((1.0 - self.gestures.brightness) * 210.0) as u8;
                    painter.rect_filled(viewport, 0.0, Color32::from_black_alpha(alpha));
                }

                if let Some(sub_text) = self.subtitles.active_text(self.current_pts) {
                    let sub_pos = Pos2::new(viewport.center().x, viewport.max.y - 75.0);
                    painter.text(
                        sub_pos + Vec2::new(1.5, 1.5),
                        egui::Align2::CENTER_BOTTOM,
                        sub_text,
                        FontId::proportional(24.0),
                        Color32::BLACK,
                    );
                    painter.text(
                        sub_pos,
                        egui::Align2::CENTER_BOTTOM,
                        sub_text,
                        FontId::proportional(24.0),
                        Color32::WHITE,
                    );
                }

                if self.gestures.active_mode != GestureMode::None {
                    let label = match self.gestures.active_mode {
                        GestureMode::Brightness => {
                            format!("☀ Kecerahan: {:.0}%", self.gestures.brightness * 100.0)
                        }
                        GestureMode::Volume => {
                            format!("🔊 Volume: {:.0}%", self.gestures.volume_boost * 100.0)
                        }
                        GestureMode::Seek => {
                            let target = (self.current_pts + self.gestures.seek_preview_delta)
                                .clamp(0.0, duration);
                            format!(
                                "⏩ {:+.1}s  ({:.0}s / {:.0}s)",
                                self.gestures.seek_preview_delta, target, duration
                            )
                        }
                        GestureMode::None => String::new(),
                    };
                    let osd_rect = Rect::from_center_size(viewport.center(), Vec2::new(260.0, 56.0));
                    painter.rect_filled(
                        osd_rect,
                        CornerRadius::same(12),
                        Color32::from_black_alpha(185),
                    );
                    painter.text(
                        osd_rect.center(),
                        egui::Align2::CENTER_CENTER,
                        label,
                        FontId::proportional(20.0),
                        Color32::WHITE,
                    );
                }

                if self.show_controls {
                    egui::TopBottomPanel::top("top_bar").show_inside(ui, |ui| {
                        ui.horizontal(|ui| {
                            if ui.button("⬅ Kembali").clicked() {
                                if let Some(p) = self.player.take() {
                                    let _ = p.cmd_tx.send(PlayerCommand::Stop);
                                }
                            }
                            if ui
                                .button(if self.gestures.locked { "🔒 Terkunci" } else { "🔓 Kunci" })
                                .clicked()
                            {
                                self.gestures.locked = !self.gestures.locked;
                            }
                            if ui.button(format!("⚡ {:.2}x", self.playback_speed)).clicked() {
                                self.playback_speed = if self.playback_speed >= 2.0 {
                                    0.5
                                } else {
                                    self.playback_speed + 0.25
                                };
                                if let Some(p) = &self.player {
                                    let _ = p.cmd_tx.send(PlayerCommand::SetSpeed(self.playback_speed as f64));
                                }
                            }
                            if ui.button("Sub -0.5s").clicked() {
                                self.subtitles.delay_sec -= 0.5;
                            }
                            if ui.button("Sub +0.5s").clicked() {
                                self.subtitles.delay_sec += 0.5;
                            }
                        });
                    });

                    if !self.gestures.locked {
                        egui::TopBottomPanel::bottom("bottom_bar").show_inside(ui, |ui| {
                            ui.horizontal(|ui| {
                                let paused = self
                                    .player
                                    .as_ref()
                                    .map(|p| p.is_paused.load(Ordering::Relaxed))
                                    .unwrap_or(false);
                                if ui.button(if paused { "▶ Play" } else { "⏸ Pause" }).clicked() {
                                    if let Some(p) = &self.player {
                                        let _ = p.cmd_tx.send(PlayerCommand::TogglePause);
                                    }
                                }

                                let mut seek_pos = self.current_pts;
                                if ui
                                    .add(egui::Slider::new(&mut seek_pos, 0.0..=duration.max(1.0)).show_value(false))
                                    .changed()
                                {
                                    if let Some(p) = &self.player {
                                        let _ = p.cmd_tx.send(PlayerCommand::SeekTo(seek_pos));
                                    }
                                }

                                if ui.button("Aspect").clicked() {
                                    self.aspect_mode = match self.aspect_mode {
                                        AspectMode::Fit => AspectMode::Fill,
                                        AspectMode::Fill => AspectMode::Stretch,
                                        AspectMode::Stretch => AspectMode::Fit,
                                    };
                                }
                            });
                        });
                    }
                }
            });

        ctx.request_repaint();
    }
}
