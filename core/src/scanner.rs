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

pub struct ScanOutcome {
    pub items: Vec<MediaItem>,
    pub skipped: u32,
}

pub fn scan_paths(roots: &[String]) -> Vec<MediaItem> {
    scan(roots).items
}

pub fn scan(roots: &[String]) -> ScanOutcome {
    let mut items = Vec::new();
    let mut skipped = 0u32;

    for root in roots {
        let root_path = Path::new(root);
        if !root_path.exists() {
            continue;
        }
        let walker = WalkDir::new(root_path)
            .follow_links(false)
            .into_iter()
            .filter_entry(|entry| {
                entry.depth() == 0 || !is_excluded_below(root_path, entry.path())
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
    }

    ScanOutcome { items, skipped }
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

fn is_excluded_below(root: &Path, path: &Path) -> bool {
    let relative = path.strip_prefix(root).unwrap_or(path);
    let parts: Vec<&str> = relative
        .components()
        .filter_map(|component| match component {
            Component::Normal(value) => value.to_str(),
            _ => None,
        })
        .collect();
    for (index, part) in parts.iter().enumerate() {
        if part.starts_with('.') {
            return true;
        }
        if *part == "Android" && matches!(parts.get(index + 1), Some(&"data") | Some(&"obb")) {
            return true;
        }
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
}
