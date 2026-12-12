use std::fs;
use std::path::Path;

#[derive(Debug, Clone)]
pub struct SubtitleCue {
    pub start_sec: f64,
    pub end_sec: f64,
    pub text: String,
}

pub struct SubtitleTrack {
    pub cues: Vec<SubtitleCue>,
    pub delay_sec: f64,
}

impl SubtitleTrack {
    pub fn empty() -> Self {
        Self {
            cues: Vec::new(),
            delay_sec: 0.0,
        }
    }

    pub fn auto_load_for_video(video_path: &Path) -> Self {
        let srt_path = video_path.with_extension("srt");
        if srt_path.exists() {
            if let Ok(content) = fs::read_to_string(&srt_path) {
                return Self {
                    cues: parse_srt(&content),
                    delay_sec: 0.0,
                };
            }
        }
        Self::empty()
    }

    pub fn active_text(&self, current_pts: f64) -> Option<&str> {
        let adjusted_time = current_pts - self.delay_sec;
        let idx = self
            .cues
            .binary_search_by(|cue| {
                if adjusted_time < cue.start_sec {
                    std::cmp::Ordering::Greater
                } else if adjusted_time > cue.end_sec {
                    std::cmp::Ordering::Less
                } else {
                    std::cmp::Ordering::Equal
                }
            })
            .ok()?;

        Some(self.cues[idx].text.as_str())
    }
}

fn parse_srt(raw: &str) -> Vec<SubtitleCue> {
    let mut cues = Vec::new();
    let normalized = raw.replace("\r\n", "\n");

    for block in normalized.split("\n\n") {
        let lines: Vec<&str> = block.lines().collect();
        if lines.len() < 3 {
            continue;
        }
        if let Some((start_str, end_str)) = lines[1].split_once("-->") {
            if let (Some(start_sec), Some(end_sec)) = (
                parse_srt_timestamp(start_str.trim()),
                parse_srt_timestamp(end_str.trim()),
            ) {
                let text = lines[2..].join("\n");
                cues.push(SubtitleCue {
                    start_sec,
                    end_sec,
                    text,
                });
            }
        }
    }
    cues
}

fn parse_srt_timestamp(ts: &str) -> Option<f64> {
    let (hms, ms_str) = ts.split_once(',')?;
    let parts: Vec<&str> = hms.split(':').collect();
    if parts.len() != 3 {
        return None;
    }
    let h: f64 = parts[0].parse().ok()?;
    let m: f64 = parts[1].parse().ok()?;
    let s: f64 = parts[2].parse().ok()?;
    let ms: f64 = ms_str.parse().ok()?;
    Some(h * 3600.0 + m * 60.0 + s + ms / 1000.0)
}
