use std::fs;
use std::path::Path;

const SUBTITLE_EXTENSIONS: &[&str] = &["srt", "ass", "ssa", "vtt", "smi", "sami", "sub", "txt"];

#[derive(Debug, Clone, uniffi::Record)]
pub struct SubtitleFile {
    pub path: String,
    pub lang: String,
    pub title: String,
}

pub fn find_subtitles(video_path: &str) -> Vec<SubtitleFile> {
    let video = Path::new(video_path);
    let Some(parent) = video.parent() else {
        return Vec::new();
    };
    let Some(video_stem) = video.file_stem().and_then(|stem| stem.to_str()) else {
        return Vec::new();
    };
    let Ok(entries) = fs::read_dir(parent) else {
        return Vec::new();
    };

    let mut subtitles = Vec::new();
    for entry in entries.flatten() {
        let Ok(file_type) = entry.file_type() else {
            continue;
        };
        if !file_type.is_file() {
            continue;
        }
        let path = entry.path();
        let Some(ext) = path
            .extension()
            .and_then(|ext| ext.to_str())
            .map(|ext| ext.to_ascii_lowercase())
        else {
            continue;
        };
        if !SUBTITLE_EXTENSIONS.contains(&ext.as_str()) {
            continue;
        }
        let Some(stem) = path.file_stem().and_then(|stem| stem.to_str()) else {
            continue;
        };

        let remainder = if stem == video_stem {
            ""
        } else if let Some(remainder) = stem
            .strip_prefix(video_stem)
            .and_then(|rest| rest.strip_prefix('.'))
        {
            remainder
        } else {
            continue;
        };

        let lang = parse_language(remainder);
        subtitles.push(SubtitleFile {
            path: path.to_string_lossy().into_owned(),
            lang,
            title: stem.to_string(),
        });
    }

    subtitles.sort_by(|a, b| a.lang.cmp(&b.lang).then_with(|| a.title.cmp(&b.title)));
    subtitles
}

fn parse_language(remainder: &str) -> String {
    remainder
        .split('.')
        .map(|token| token.to_ascii_lowercase())
        .find(|token| is_language_token(token))
        .unwrap_or_default()
}

fn is_language_token(token: &str) -> bool {
    (2..=3).contains(&token.len())
        && token.bytes().all(|byte| byte.is_ascii_alphabetic())
        && !matches!(token, "sdh" | "cc")
}

#[cfg(test)]
mod tests {
    #[test]
    fn finds_language_suffixed_subtitles() {
        let dir = tempfile::tempdir().unwrap();
        std::fs::write(dir.path().join("Movie.mkv"), b"").unwrap();
        std::fs::write(dir.path().join("Movie.id.srt"), b"").unwrap();
        std::fs::write(dir.path().join("Movie.en.forced.ass"), b"").unwrap();
        std::fs::write(dir.path().join("Other.srt"), b"").unwrap();
        let subs = super::find_subtitles(dir.path().join("Movie.mkv").to_str().unwrap());
        assert_eq!(subs.len(), 2);
        assert!(subs.iter().any(|s| s.lang == "id"));
        assert!(
            subs.iter()
                .any(|s| s.lang == "en" && s.title.contains("forced"))
        );
    }
}
