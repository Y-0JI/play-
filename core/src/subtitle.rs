use std::fs;
use std::path::Path;

const SUBTITLE_EXTENSIONS: &[&str] = &["srt", "ass", "ssa", "vtt", "smi", "sami", "sub", "txt"];
const SUBTITLE_FOLDERS: &[&str] = &["subtitle", "subtitles", "subs", "sub"];
const MAX_SUBTITLES: usize = 200;

#[derive(Debug, Clone, uniffi::Record)]
pub struct SubtitleFile {
    pub path: String,
    pub lang: String,
    pub title: String,
}

/// Lists the subtitle files a user may pick for a video: every subtitle in the
/// video's folder plus the ones in a `subtitle`/`subs` folder next to it.
/// Files whose name matches the video name come first.
pub fn find_subtitles(video_path: &str) -> Vec<SubtitleFile> {
    let video = Path::new(video_path);
    let Some(parent) = video.parent() else {
        return Vec::new();
    };
    let Some(video_stem) = video.file_stem().and_then(|stem| stem.to_str()) else {
        return Vec::new();
    };

    let mut candidates: Vec<(u8, SubtitleFile)> = Vec::new();
    collect_dir(parent, video_stem, 2, &mut candidates);
    if let Ok(entries) = fs::read_dir(parent) {
        for entry in entries.flatten() {
            let Ok(file_type) = entry.file_type() else {
                continue;
            };
            if !file_type.is_dir() {
                continue;
            }
            let name = entry.file_name().to_string_lossy().to_ascii_lowercase();
            if SUBTITLE_FOLDERS.contains(&name.as_str()) {
                collect_dir(&entry.path(), video_stem, 3, &mut candidates);
            }
        }
    }

    candidates.sort_by(|a, b| a.0.cmp(&b.0).then_with(|| a.1.title.cmp(&b.1.title)));
    candidates
        .into_iter()
        .take(MAX_SUBTITLES)
        .map(|(_, file)| file)
        .collect()
}

fn collect_dir(dir: &Path, video_stem: &str, base_rank: u8, out: &mut Vec<(u8, SubtitleFile)>) {
    let Ok(entries) = fs::read_dir(dir) else {
        return;
    };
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

        let (rank, lang) = if stem == video_stem {
            (0, String::new())
        } else if let Some(rest) = stem.strip_prefix(video_stem) {
            let rest = rest.trim_start_matches(['.', ' ', '-', '_']);
            if rest.is_empty() {
                (0, String::new())
            } else {
                (1, parse_language(rest))
            }
        } else {
            (base_rank, parse_extension_language(stem))
        };

        out.push((
            rank,
            SubtitleFile {
                path: path.to_string_lossy().into_owned(),
                lang,
                title: stem.to_string(),
            },
        ));
    }
}

fn parse_language(remainder: &str) -> String {
    remainder
        .split(['.', ' ', '-', '_'])
        .map(|token| token.to_ascii_lowercase())
        .find(|token| is_language_token(token))
        .unwrap_or_default()
}

/// Language of a file that does not share the video name, e.g. `Film.2001.id`.
fn parse_extension_language(stem: &str) -> String {
    let token = stem
        .rsplit(['.', ' ', '-', '_'])
        .next()
        .unwrap_or_default()
        .to_ascii_lowercase();
    if is_language_token(&token) {
        token
    } else {
        String::new()
    }
}

fn is_language_token(token: &str) -> bool {
    (2..=3).contains(&token.len())
        && token.bytes().all(|byte| byte.is_ascii_alphabetic())
        && !matches!(token, "sdh" | "cc")
}

#[cfg(test)]
mod tests {
    #[test]
    fn finds_subtitles_next_to_video_and_in_subtitle_folder() {
        let dir = tempfile::tempdir().unwrap();
        std::fs::write(dir.path().join("Movie.mkv"), b"").unwrap();
        std::fs::write(dir.path().join("Movie.srt"), b"").unwrap();
        std::fs::write(dir.path().join("Movie.id.srt"), b"").unwrap();
        std::fs::write(dir.path().join("Movie.en.forced.ass"), b"").unwrap();
        std::fs::write(dir.path().join("Other.srt"), b"").unwrap();
        let extra = dir.path().join("Subs");
        std::fs::create_dir(&extra).unwrap();
        std::fs::write(extra.join("Extra.srt"), b"").unwrap();

        let subs = super::find_subtitles(dir.path().join("Movie.mkv").to_str().unwrap());
        assert_eq!(subs.len(), 5);
        assert_eq!(subs[0].title, "Movie");
        assert!(subs.iter().any(|s| s.lang == "id"));
        assert!(
            subs.iter()
                .any(|s| s.lang == "en" && s.title.contains("forced"))
        );
        assert!(subs.iter().any(|s| s.title == "Other"));
        assert!(subs.iter().any(|s| s.title == "Extra"));
    }

    #[test]
    fn ignores_files_that_are_not_subtitles() {
        let dir = tempfile::tempdir().unwrap();
        std::fs::write(dir.path().join("Movie.mkv"), b"").unwrap();
        std::fs::write(dir.path().join("poster.jpg"), b"").unwrap();
        let subs = super::find_subtitles(dir.path().join("Movie.mkv").to_str().unwrap());
        assert!(subs.is_empty());
    }
}
