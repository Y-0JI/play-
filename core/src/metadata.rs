use crate::scanner::id_for_path;
use lofty::file::{AudioFile, TaggedFileExt};
use lofty::picture::MimeType;
use lofty::tag::Accessor;
use std::fs;
use std::path::{Path, PathBuf};

#[derive(Debug, Default)]
pub struct FileMeta {
    pub duration_ms: i64,
    pub title: Option<String>,
}

pub fn read(path: &Path) -> FileMeta {
    let Ok(tagged) = lofty::read_from_path(path) else {
        return FileMeta::default();
    };
    let duration_ms = tagged.properties().duration().as_millis() as i64;
    let title = tagged
        .primary_tag()
        .or_else(|| tagged.first_tag())
        .and_then(|tag| tag.title())
        .map(|title| title.to_string())
        .filter(|title| !title.trim().is_empty());
    FileMeta { duration_ms, title }
}

const CACHE_EXTENSIONS: &[&str] = &["jpg", "png", "webp", "gif", "bmp", "tiff"];

/// Path of the embedded cover art for `path`, written into `cache_dir` on
/// first use.
///
/// Audio files (for example m4a with a `covr` atom) store their artwork as an
/// embedded picture, not as a video frame. Decoding a frame for them yields
/// nothing, so the library asks the core for the picture instead.
pub fn cover_art(path: &Path, cache_dir: &Path) -> Option<PathBuf> {
    let key = id_for_path(path);
    if let Some(cached) = cached_cover(&key, cache_dir) {
        return Some(cached);
    }
    let tagged = lofty::read_from_path(path).ok()?;
    let tag = tagged.primary_tag().or_else(|| tagged.first_tag())?;
    let picture = tag.pictures().first()?;
    let data = picture.data();
    if data.is_empty() {
        return None;
    }
    let extension = picture
        .mime_type()
        .map(extension_for)
        .unwrap_or_else(|| sniff_extension(data));
    fs::create_dir_all(cache_dir).ok()?;
    let out = cache_dir.join(format!("{key}.{extension}"));
    fs::write(&out, data).ok()?;
    Some(out)
}

fn cached_cover(key: &str, cache_dir: &Path) -> Option<PathBuf> {
    CACHE_EXTENSIONS
        .iter()
        .map(|extension| cache_dir.join(format!("{key}.{extension}")))
        .find(|candidate| candidate.is_file())
}

fn extension_for(mime: &MimeType) -> &'static str {
    match mime {
        MimeType::Png => "png",
        MimeType::Gif => "gif",
        MimeType::Bmp => "bmp",
        MimeType::Tiff => "tiff",
        MimeType::Unknown(other) if other.eq_ignore_ascii_case("image/webp") => "webp",
        _ => "jpg",
    }
}

fn sniff_extension(data: &[u8]) -> &'static str {
    if data.starts_with(&[0xFF, 0xD8, 0xFF]) {
        "jpg"
    } else if data.starts_with(&[0x89, b'P', b'N', b'G']) {
        "png"
    } else if data.starts_with(b"GIF8") {
        "gif"
    } else if data.len() > 12 && &data[0..4] == b"RIFF" && &data[8..12] == b"WEBP" {
        "webp"
    } else {
        "jpg"
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn reuses_cached_cover_art() {
        let dir = tempfile::tempdir().unwrap();
        let cache = dir.path().join("artwork");
        fs::create_dir_all(&cache).unwrap();
        let media = dir.path().join("lagu.m4a");
        fs::write(&media, b"bukan audio").unwrap();
        let key = id_for_path(&media);
        fs::write(cache.join(format!("{key}.jpg")), b"jpeg").unwrap();

        let found = cover_art(&media, &cache).expect("cache harus dipakai");
        assert_eq!(found, cache.join(format!("{key}.jpg")));
    }

    #[test]
    fn returns_none_without_embedded_picture() {
        let dir = tempfile::tempdir().unwrap();
        let media = dir.path().join("catatan.m4a");
        fs::write(&media, b"bukan audio").unwrap();
        assert!(cover_art(&media, &dir.path().join("artwork")).is_none());
    }

    #[test]
    fn maps_picture_mime_to_extension() {
        assert_eq!(extension_for(&MimeType::Png), "png");
        assert_eq!(extension_for(&MimeType::Jpeg), "jpg");
        assert_eq!(
            extension_for(&MimeType::Unknown("image/webp".into())),
            "webp"
        );
        assert_eq!(
            extension_for(&MimeType::Unknown("image/avif".into())),
            "jpg"
        );
    }

    #[test]
    fn sniffs_extension_from_magic_bytes() {
        assert_eq!(sniff_extension(&[0xFF, 0xD8, 0xFF, 0xE0]), "jpg");
        assert_eq!(sniff_extension(&[0x89, b'P', b'N', b'G', 0x0D]), "png");
    }
}
