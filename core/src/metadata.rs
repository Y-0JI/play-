use lofty::file::{AudioFile, TaggedFileExt};
use lofty::tag::Accessor;
use std::path::Path;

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
