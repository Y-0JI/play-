use egui::{Pos2, Rect};

#[derive(Debug, Clone, Copy, PartialEq)]
pub enum GestureMode {
    None,
    Brightness,
    Volume,
    Seek,
}

pub struct MxGestureController {
    pub locked: bool,
    pub brightness: f32,
    pub volume_boost: f32,
    pub zoom_scale: f32,
    pub active_mode: GestureMode,
    drag_start: Option<Pos2>,
    initial_val: f32,
    pub seek_preview_delta: f64,
}

impl Default for MxGestureController {
    fn default() -> Self {
        Self {
            locked: false,
            brightness: 1.0,
            volume_boost: 1.0,
            zoom_scale: 1.0,
            active_mode: GestureMode::None,
            drag_start: None,
            initial_val: 0.0,
            seek_preview_delta: 0.0,
        }
    }
}

impl MxGestureController {
    pub fn on_drag_start(&mut self, pos: Pos2) {
        if self.locked {
            return;
        }
        self.drag_start = Some(pos);
        self.active_mode = GestureMode::None;
        self.seek_preview_delta = 0.0;
    }

    pub fn on_drag_update(&mut self, current_pos: Pos2, viewport: Rect, duration_sec: f64) {
        if self.locked {
            return;
        }
        let Some(start) = self.drag_start else { return };
        let dx = current_pos.x - start.x;
        let dy = current_pos.y - start.y;

        if self.active_mode == GestureMode::None {
            if dx.abs() < 12.0 && dy.abs() < 12.0 {
                return;
            }
            if dx.abs() > dy.abs() {
                self.active_mode = GestureMode::Seek;
                self.initial_val = 0.0;
            } else if start.x < viewport.center().x {
                self.active_mode = GestureMode::Brightness;
                self.initial_val = self.brightness;
            } else {
                self.active_mode = GestureMode::Volume;
                self.initial_val = self.volume_boost;
            }
        }

        match self.active_mode {
            GestureMode::Brightness => {
                let delta = -dy / (viewport.height() * 0.65);
                self.brightness = (self.initial_val + delta).clamp(0.05, 1.0);
            }
            GestureMode::Volume => {
                let delta = (-dy / (viewport.height() * 0.65)) * 2.0;
                self.volume_boost = (self.initial_val + delta).clamp(0.0, 2.0);
            }
            GestureMode::Seek => {
                let max_seek = (duration_sec * 0.15).clamp(30.0, 120.0);
                self.seek_preview_delta = ((dx / viewport.width()) as f64) * max_seek;
            }
            GestureMode::None => {}
        }
    }

    pub fn on_drag_end(&mut self) -> Option<f64> {
        let committed_seek = if self.active_mode == GestureMode::Seek {
            Some(self.seek_preview_delta)
        } else {
            None
        };
        self.drag_start = None;
        self.active_mode = GestureMode::None;
        self.seek_preview_delta = 0.0;
        committed_seek
    }
}
