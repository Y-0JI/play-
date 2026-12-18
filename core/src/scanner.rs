use crate::domain::MediaItem;
use crate::metadata;
use sha2::{Digest, Sha256};
use std::fs;
use std::path::{Component, Path};
use std::time::UNIX_EPOCH;
use walkdir::WalkDir;

const VIDEO_EXTENSIONS: &[&str] = &[
    "mp4", "mkv", "avi", "mov", "webm", "ts", "m2ts", "mts", "flv", "wmv", "asf", "3gp", "ogv",
    "m4v", "mpg", "mpeg", "vob", "divx", "rmvb",
];

const AUDIO_EXTENSIONS: &[&str] = &[
    "mp3", "flac", "aac", "m4a", "ogg", "opus", "wav", "wma", "amr", "ape",
];

pub struct ScanOptions {
    pub show_hidden_files: bool,
    pub recognize_nomedia: bool,
}

impl Default for ScanOptions {
    fn default() -> Self {
        Self {
            show_hidden_files: false,
            recognize_nomedia: true,
        }
    }
}

pub struct ScanOutcome {
    pub items: Vec<MediaItem>,
    pub skipped: u32,
    pub excluded_paths: Vec<String>,
}

pub fn scan_paths(roots: &[String]) -> Vec<MediaItem> {
    scan(roots, &ScanOptions::default()).items
}

pub fn scan(roots: &[String], options: &ScanOptions) -> ScanOutcome {
    let mut items = Vec::new();
    let mut skipped = 0u32;
    let mut excluded_paths = Vec::new();

    for root in roots {
        let root_path = Path::new(root);
        if !root_path.exists() {
            continue;
        }
        if options.recognize_nomedia && root_path.join(".nomedia").is_file() {
            excluded_paths.push(root_path.to_string_lossy().into_owned());
            continue;
        }
        if is_android_restricted(root_path) {
            excluded_paths.push(root_path.to_string_lossy().into_owned());
            continue;
        }

        let mut root_excluded = Vec::new();
        let walker = WalkDir::new(root_path)
            .follow_links(false)
            .into_iter()
            .filter_entry(|entry| {
                if entry.depth() == 0 {
                    return true;
                }
                let path = entry.path();
                let excluded =
                    is_excluded_below(root_path, path, entry.file_type().is_dir(), options);
                if excluded {
                    root_excluded.push(path.to_string_lossy().into_owned());
                }
                !excluded
            });

        for entry in walker {
            let entry = match entry {
                Ok(entry) => entry,
                Err(_) => {
                    skipped += 1;
                    continue;
                }
            };
            if !entry.file_type().is_file() {
                continue;
            }
            let path = entry.path();
            let Some(ext) = supported_extension(path) else {
                continue;
            };
            match item_from_path(path, ext) {
                Ok(item) => items.push(item),
                Err(_) => skipped += 1,
            }
        }
        excluded_paths.append(&mut root_excluded);
    }

    ScanOutcome {
        items,
        skipped,
        excluded_paths,
    }
}

fn supported_extension(path: &Path) -> Option<&'static str> {
    let lower = path.extension()?.to_str()?.to_ascii_lowercase();
    VIDEO_EXTENSIONS
        .iter()
        .chain(AUDIO_EXTENSIONS)
        .copied()
        .find(|candidate| *candidate == lower.as_str())
}

fn item_from_path(path: &Path, ext: &str) -> Result<MediaItem, std::io::Error> {
    let file_meta = fs::metadata(path)?;
    let folder = path
        .parent()
        .map(|parent| parent.to_string_lossy().into_owned())
        .unwrap_or_default();
    let stem = path
        .file_stem()
        .map(|stem| stem.to_string_lossy().into_owned())
        .unwrap_or_default();
    let tag_meta = metadata::read(path);
    let title = tag_meta.title.unwrap_or_else(|| stem.clone());
    let added_at = file_meta
        .modified()
        .ok()
        .and_then(|modified| modified.duration_since(UNIX_EPOCH).ok())
        .map(|duration| duration.as_secs() as i64)
        .unwrap_or(0);

    Ok(MediaItem {
        id: id_for_path(path),
        path: path.to_string_lossy().into_owned(),
        title,
        folder,
        duration_ms: tag_meta.duration_ms,
        size_bytes: file_meta.len() as i64,
        mime: mime_for(ext).to_string(),
        width: 0,
        height: 0,
        added_at,
        frame_rate: 0.0,
    })
}

pub(crate) fn id_for_path(path: &Path) -> String {
    let digest = Sha256::digest(path.to_string_lossy().as_bytes());
    let mut hex = String::with_capacity(digest.len() * 2);
    for byte in digest {
        use std::fmt::Write;
        let _ = write!(hex, "{byte:02x}");
    }
    hex
}

fn is_android_restricted(path: &Path) -> bool {
    let parts: Vec<&str> = path
        .components()
        .filter_map(|component| match component {
            Component::Normal(value) => value.to_str(),
            _ => None,
        })
        .collect();
    parts
        .windows(2)
        .any(|pair| pair[0] == "Android" && matches!(pair[1], "data" | "obb"))
}

fn is_excluded_below(root: &Path, path: &Path, is_dir: bool, options: &ScanOptions) -> bool {
    let relative = path.strip_prefix(root).unwrap_or(path);
    let parts: Vec<&str> = relative
        .components()
        .filter_map(|component| match component {
            Component::Normal(value) => value.to_str(),
            _ => None,
        })
        .collect();
    for (index, part) in parts.iter().enumerate() {
        if !options.show_hidden_files && part.starts_with('.') {
            return true;
        }
        if *part == "Android" && matches!(parts.get(index + 1), Some(&"data") | Some(&"obb")) {
            return true;
        }
    }
    if options.recognize_nomedia && is_dir && path.join(".nomedia").is_file() {
        return true;
    }
    false
}

pub fn mime_for(ext: &str) -> &'static str {
    match ext {
        "mp4" | "m4v" => "video/mp4",
        "mkv" => "video/x-matroska",
        "avi" => "video/x-msvideo",
        "mov" => "video/quicktime",
        "webm" => "video/webm",
        "ts" | "m2ts" | "mts" => "video/mp2t",
        "flv" => "video/x-flv",
        "wmv" | "asf" => "video/x-ms-wmv",
        "3gp" => "video/3gpp",
        "ogv" => "video/ogg",
        "mpg" | "mpeg" | "vob" => "video/mpeg",
        "divx" => "video/divx",
        "rmvb" => "application/vnd.rn-realmedia-vbr",
        "mp3" => "audio/mpeg",
        "flac" => "audio/flac",
        "aac" => "audio/aac",
        "m4a" => "audio/mp4",
        "ogg" => "audio/ogg",
        "opus" => "audio/opus",
        "wav" => "audio/wav",
        "wma" => "audio/x-ms-wma",
        "amr" => "audio/amr",
        "ape" => "audio/x-ape",
        _ => "application/octet-stream",
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::path::Path;

    fn touch(root: &Path, relative: &str) {
        let path = root.join(relative);
        if let Some(parent) = path.parent() {
            std::fs::create_dir_all(parent).unwrap();
        }
        std::fs::write(path, b"").unwrap();
    }

    #[test]
    fn scans_supported_files_and_skips_hidden_dirs() {
        let dir = tempfile::tempdir().unwrap();
        std::fs::write(dir.path().join("film.mkv"), b"").unwrap();
        std::fs::write(dir.path().join("lagu.flac"), b"").unwrap();
        std::fs::write(dir.path().join("catatan.txt"), b"").unwrap();
        std::fs::create_dir(dir.path().join(".hidden")).unwrap();
        std::fs::write(dir.path().join(".hidden/x.mp4"), b"").unwrap();
        let roots = vec![dir.path().to_string_lossy().to_string()];
        let scan = super::scan_paths(&roots);
        let names: Vec<_> = scan.iter().map(|i| i.title.clone()).collect();
        assert!(names.contains(&"film".to_string()));
        assert!(names.contains(&"lagu".to_string()));
        assert!(!names.contains(&"catatan".to_string()));
        assert!(!names.iter().any(|n| n == "x"));
    }

    #[test]
    fn handles_non_ascii_and_spaces() {
        let dir = tempfile::tempdir().unwrap();
        let name = "Film Spésial #1 (2024).mp4";
        std::fs::write(dir.path().join(name), b"").unwrap();
        let items = super::scan_paths(&[dir.path().to_string_lossy().to_string()]);
        assert_eq!(items[0].title, "Film Spésial #1 (2024)");
    }

    #[test]
    fn hidden_files_are_skipped_by_default() {
        let dir = tempfile::tempdir().unwrap();
        let root = dir.path();
        touch(root, ".hidden/x.mp4");
        touch(root, ".secret.mp4");
        touch(root, "visible.mp4");

        let outcome = scan(
            &[root.to_string_lossy().to_string()],
            &ScanOptions::default(),
        );
        let titles: Vec<_> = outcome
            .items
            .iter()
            .map(|item| item.title.clone())
            .collect();
        assert!(titles.contains(&"visible".to_string()));
        assert!(!titles.contains(&"x".to_string()));
        assert!(!titles.contains(&"secret".to_string()));
        assert!(
            outcome
                .excluded_paths
                .iter()
                .any(|path| path.ends_with(".hidden"))
        );
        assert!(
            outcome
                .excluded_paths
                .iter()
                .any(|path| path.ends_with(".secret.mp4"))
        );
    }

    #[test]
    fn hidden_files_are_scanned_when_enabled() {
        let dir = tempfile::tempdir().unwrap();
        let root = dir.path();
        touch(root, ".hidden/x.mp4");

        let outcome = scan(
            &[root.to_string_lossy().to_string()],
            &ScanOptions {
                show_hidden_files: true,
                recognize_nomedia: true,
            },
        );
        let titles: Vec<_> = outcome
            .items
            .iter()
            .map(|item| item.title.clone())
            .collect();
        assert!(titles.contains(&"x".to_string()));
        assert!(outcome.excluded_paths.is_empty());
    }

    #[test]
    fn nomedia_is_recognized_by_default() {
        let dir = tempfile::tempdir().unwrap();
        let root = dir.path();
        touch(root, "movies/.nomedia");
        touch(root, "movies/a.mp4");
        touch(root, "other/b.mp4");

        let outcome = scan(
            &[root.to_string_lossy().to_string()],
            &ScanOptions::default(),
        );
        let titles: Vec<_> = outcome
            .items
            .iter()
            .map(|item| item.title.clone())
            .collect();
        assert_eq!(titles, vec!["b".to_string()]);
        assert!(
            outcome
                .excluded_paths
                .iter()
                .any(|path| path == &root.join("movies").to_string_lossy().to_string())
        );
    }

    #[test]
    fn nomedia_can_be_ignored() {
        let dir = tempfile::tempdir().unwrap();
        let root = dir.path();
        touch(root, "movies/.nomedia");
        touch(root, "movies/a.mp4");

        let outcome = scan(
            &[root.to_string_lossy().to_string()],
            &ScanOptions {
                show_hidden_files: true,
                recognize_nomedia: false,
            },
        );
        let titles: Vec<_> = outcome
            .items
            .iter()
            .map(|item| item.title.clone())
            .collect();
        assert!(titles.contains(&"a".to_string()));
    }

    #[test]
    fn nomedia_at_root_excludes_root() {
        let dir = tempfile::tempdir().unwrap();
        let root = dir.path();
        touch(root, ".nomedia");
        touch(root, "a.mp4");
        let root_string = root.to_string_lossy().to_string();

        let outcome = scan(&[root_string.clone()], &ScanOptions::default());
        assert!(outcome.items.is_empty());
        assert_eq!(outcome.excluded_paths, vec![root_string]);
    }

    #[test]
    fn android_data_is_always_excluded() {
        let dir = tempfile::tempdir().unwrap();
        let root = dir.path();
        touch(root, "Android/data/com.example/x.mp4");

        let outcome = scan(
            &[root.to_string_lossy().to_string()],
            &ScanOptions {
                show_hidden_files: true,
                recognize_nomedia: false,
            },
        );
        assert!(outcome.items.is_empty());
        assert!(
            outcome
                .excluded_paths
                .iter()
                .any(|path| path.ends_with("Android/data"))
        );
    }
}
