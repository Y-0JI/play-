use crate::api::CoreError;
use crate::domain::{MediaItem, MediaMetadataUpdate, PlaybackSnapshot};
use parking_lot::Mutex;
use rusqlite::{Connection, OptionalExtension, params};
use std::path::Path;
use std::time::{SystemTime, UNIX_EPOCH};

const SCHEMA: &str = r#"
CREATE TABLE IF NOT EXISTS media(
  id TEXT PRIMARY KEY, path TEXT UNIQUE NOT NULL, title TEXT NOT NULL,
  folder TEXT NOT NULL, duration_ms INTEGER NOT NULL DEFAULT 0,
  size_bytes INTEGER NOT NULL DEFAULT 0, mime TEXT NOT NULL DEFAULT '',
  width INTEGER NOT NULL DEFAULT 0, height INTEGER NOT NULL DEFAULT 0,
  added_at INTEGER NOT NULL DEFAULT 0,
  frame_rate REAL NOT NULL DEFAULT 0);
CREATE TABLE IF NOT EXISTS history(
  item_id TEXT PRIMARY KEY, position_ms INTEGER NOT NULL,
  duration_ms INTEGER NOT NULL, last_played_at INTEGER NOT NULL);
CREATE TABLE IF NOT EXISTS settings(
  key TEXT PRIMARY KEY, value TEXT NOT NULL);
CREATE INDEX IF NOT EXISTS media_folder_idx ON media(folder);
"#;

const UPSERT_SQL: &str = r#"
INSERT INTO media (id, path, title, folder, duration_ms, size_bytes, mime, width, height, added_at, frame_rate)
VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11)
ON CONFLICT(id) DO UPDATE SET
  path = excluded.path,
  title = excluded.title,
  folder = excluded.folder,
  duration_ms = excluded.duration_ms,
  size_bytes = excluded.size_bytes,
  mime = excluded.mime,
  width = CASE
    WHEN excluded.width > 0 THEN excluded.width
    WHEN excluded.size_bytes != media.size_bytes
      OR excluded.duration_ms != media.duration_ms
      OR excluded.mime != media.mime THEN 0
    ELSE media.width
  END,
  height = CASE
    WHEN excluded.height > 0 THEN excluded.height
    WHEN excluded.size_bytes != media.size_bytes
      OR excluded.duration_ms != media.duration_ms
      OR excluded.mime != media.mime THEN 0
    ELSE media.height
  END,
  frame_rate = CASE
    WHEN excluded.frame_rate > 0 THEN excluded.frame_rate
    WHEN excluded.size_bytes != media.size_bytes
      OR excluded.duration_ms != media.duration_ms
      OR excluded.mime != media.mime THEN 0.0
    ELSE media.frame_rate
  END,
  added_at = excluded.added_at
"#;

const MEDIA_COLUMNS: &str =
    "id, path, title, folder, duration_ms, size_bytes, mime, width, height, added_at, frame_rate";

fn db_err(e: rusqlite::Error) -> CoreError {
    CoreError::Database {
        detail: e.to_string(),
    }
}

fn row_to_item(row: &rusqlite::Row<'_>) -> rusqlite::Result<MediaItem> {
    Ok(MediaItem {
        id: row.get(0)?,
        path: row.get(1)?,
        title: row.get(2)?,
        folder: row.get(3)?,
        duration_ms: row.get(4)?,
        size_bytes: row.get(5)?,
        mime: row.get(6)?,
        width: row.get(7)?,
        height: row.get(8)?,
        added_at: row.get(9)?,
        frame_rate: row.get(10)?,
    })
}

pub struct Db {
    conn: Mutex<Connection>,
}

impl Db {
    pub fn open(path: impl AsRef<Path>) -> Result<Self, CoreError> {
        let conn = Connection::open(path).map_err(db_err)?;
        conn.pragma_update(None, "journal_mode", "WAL")
            .map_err(db_err)?;
        conn.execute_batch(SCHEMA).map_err(db_err)?;

        let columns: Vec<String> = {
            let mut stmt = conn.prepare("PRAGMA table_info(media)").map_err(db_err)?;
            let rows = stmt
                .query_map([], |row| row.get::<_, String>(1))
                .map_err(db_err)?;
            let mut names = Vec::new();
            for row in rows {
                names.push(row.map_err(db_err)?);
            }
            names
        };
        if !columns.iter().any(|name| name == "width") {
            conn.execute(
                "ALTER TABLE media ADD COLUMN width INTEGER NOT NULL DEFAULT 0",
                params![],
            )
            .map_err(db_err)?;
        }
        if !columns.iter().any(|name| name == "height") {
            conn.execute(
                "ALTER TABLE media ADD COLUMN height INTEGER NOT NULL DEFAULT 0",
                params![],
            )
            .map_err(db_err)?;
        }
        if !columns.iter().any(|name| name == "frame_rate") {
            conn.execute(
                "ALTER TABLE media ADD COLUMN frame_rate REAL NOT NULL DEFAULT 0",
                params![],
            )
            .map_err(db_err)?;
        }

        Ok(Self {
            conn: Mutex::new(conn),
        })
    }

    pub fn upsert_media(&self, item: &MediaItem) -> Result<(), CoreError> {
        let conn = self.conn.lock();
        let mut stmt = conn.prepare_cached(UPSERT_SQL).map_err(db_err)?;
        stmt.execute(params![
            item.id,
            item.path,
            item.title,
            item.folder,
            item.duration_ms,
            item.size_bytes,
            item.mime,
            item.width,
            item.height,
            item.added_at,
            item.frame_rate,
        ])
        .map_err(db_err)?;
        Ok(())
    }

    /// Returns `(added, updated)` for the batch.
    pub fn upsert_batch(&self, items: &[MediaItem]) -> Result<(u32, u32), CoreError> {
        let mut conn = self.conn.lock();
        let tx = conn.transaction().map_err(db_err)?;
        let before: i64 = tx
            .query_row("SELECT COUNT(*) FROM media", [], |row| row.get(0))
            .map_err(db_err)?;
        {
            let mut stmt = tx.prepare_cached(UPSERT_SQL).map_err(db_err)?;
            for item in items {
                stmt.execute(params![
                    item.id,
                    item.path,
                    item.title,
                    item.folder,
                    item.duration_ms,
                    item.size_bytes,
                    item.mime,
                    item.width,
                    item.height,
                    item.added_at,
                    item.frame_rate,
                ])
                .map_err(db_err)?;
            }
        }
        tx.commit().map_err(db_err)?;
        let after: i64 = conn
            .query_row("SELECT COUNT(*) FROM media", [], |row| row.get(0))
            .map_err(db_err)?;
        let added = (after - before).max(0) as u32;
        let updated = (items.len() as u32).saturating_sub(added);
        Ok((added, updated))
    }

    pub fn list_recent(&self, limit: u32) -> Result<Vec<MediaItem>, CoreError> {
        self.query_items(
            &format!("SELECT {MEDIA_COLUMNS} FROM media ORDER BY added_at DESC, title COLLATE NOCASE ASC LIMIT ?1"),
            params![limit],
        )
    }

    pub fn list_folder(&self, folder: &str) -> Result<Vec<MediaItem>, CoreError> {
        self.query_items(
            &format!("SELECT {MEDIA_COLUMNS} FROM media WHERE folder = ?1 ORDER BY title COLLATE NOCASE ASC"),
            params![folder],
        )
    }

    pub fn search(&self, query: &str) -> Result<Vec<MediaItem>, CoreError> {
        self.query_items(
            &format!(
                "SELECT {MEDIA_COLUMNS} FROM media \
                 WHERE title LIKE '%' || ?1 || '%' OR path LIKE '%' || ?1 || '%' \
                 ORDER BY title COLLATE NOCASE ASC LIMIT 500"
            ),
            params![query],
        )
    }

    pub fn get_item(&self, id: &str) -> Result<Option<MediaItem>, CoreError> {
        let conn = self.conn.lock();
        conn.query_row(
            &format!("SELECT {MEDIA_COLUMNS} FROM media WHERE id = ?1"),
            params![id],
            row_to_item,
        )
        .optional()
        .map_err(db_err)
    }

    pub fn set_setting(&self, key: &str, value: &str) -> Result<(), CoreError> {
        let conn = self.conn.lock();
        conn.execute(
            "INSERT INTO settings (key, value) VALUES (?1, ?2) \
             ON CONFLICT(key) DO UPDATE SET value = excluded.value",
            params![key, value],
        )
        .map_err(db_err)?;
        Ok(())
    }

    pub fn get_setting(&self, key: &str) -> Result<Option<String>, CoreError> {
        let conn = self.conn.lock();
        conn.query_row(
            "SELECT value FROM settings WHERE key = ?1",
            params![key],
            |row| row.get(0),
        )
        .optional()
        .map_err(db_err)
    }

    pub fn save_position(
        &self,
        item_id: &str,
        position_ms: i64,
        duration_ms: i64,
    ) -> Result<(), CoreError> {
        let now = SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .map(|d| d.as_secs() as i64)
            .unwrap_or(0);
        let conn = self.conn.lock();
        conn.execute(
            "INSERT INTO history (item_id, position_ms, duration_ms, last_played_at) \
             VALUES (?1, ?2, ?3, ?4) \
             ON CONFLICT(item_id) DO UPDATE SET \
               position_ms = excluded.position_ms, \
               duration_ms = excluded.duration_ms, \
               last_played_at = excluded.last_played_at",
            params![item_id, position_ms, duration_ms, now],
        )
        .map_err(db_err)?;
        Ok(())
    }

    pub fn resume_position(&self, item_id: &str) -> Result<i64, CoreError> {
        let conn = self.conn.lock();
        conn.query_row(
            "SELECT position_ms FROM history WHERE item_id = ?1",
            params![item_id],
            |row| row.get(0),
        )
        .optional()
        .map_err(db_err)
        .map(|r| r.unwrap_or(0))
    }

    pub fn list_history(&self, limit: u32) -> Result<Vec<PlaybackSnapshot>, CoreError> {
        let conn = self.conn.lock();
        let mut stmt = conn
            .prepare(
                "SELECT item_id, position_ms, duration_ms, last_played_at \
                 FROM history ORDER BY last_played_at DESC LIMIT ?1",
            )
            .map_err(db_err)?;
        let rows = stmt
            .query_map(params![limit], |row| {
                Ok(PlaybackSnapshot {
                    item_id: row.get(0)?,
                    position_ms: row.get(1)?,
                    duration_ms: row.get(2)?,
                    last_played_at: row.get(3)?,
                })
            })
            .map_err(db_err)?;
        rows.collect::<rusqlite::Result<Vec<_>>>().map_err(db_err)
    }

    pub fn update_media_metadata(&self, updates: &[MediaMetadataUpdate]) -> Result<(), CoreError> {
        let mut conn = self.conn.lock();
        let tx = conn.transaction().map_err(db_err)?;
        {
            let mut stmt = tx
                .prepare_cached(
                    "UPDATE media SET width = ?1, height = ?2, frame_rate = ?3 WHERE id = ?4",
                )
                .map_err(db_err)?;
            for update in updates {
                stmt.execute(params![
                    update.width,
                    update.height,
                    update.frame_rate,
                    update.id
                ])
                .map_err(db_err)?;
            }
        }
        tx.commit().map_err(db_err)?;
        Ok(())
    }

    pub fn delete_media_under_paths(&self, excluded_paths: &[String]) -> Result<u64, CoreError> {
        let to_delete: Vec<String> = {
            let conn = self.conn.lock();
            let mut stmt = conn
                .prepare_cached("SELECT id, path FROM media")
                .map_err(db_err)?;
            let rows = stmt
                .query_map([], |row| {
                    Ok((row.get::<_, String>(0)?, row.get::<_, String>(1)?))
                })
                .map_err(db_err)?;
            let mut ids = Vec::new();
            for row in rows {
                let (id, path) = row.map_err(db_err)?;
                let media_path = Path::new(&path);
                let excluded = excluded_paths.iter().any(|excluded| {
                    let excluded_path = Path::new(excluded);
                    media_path == excluded_path || media_path.starts_with(excluded_path)
                });
                if excluded {
                    ids.push(id);
                }
            }
            ids
        };

        let conn = self.conn.lock();
        let mut deleted = 0u64;
        let mut stmt = conn
            .prepare_cached("DELETE FROM media WHERE id = ?1")
            .map_err(db_err)?;
        for id in &to_delete {
            deleted += stmt.execute(params![id]).map_err(db_err)? as u64;
        }
        Ok(deleted)
    }

    fn query_items(
        &self,
        sql: &str,
        params: impl rusqlite::Params,
    ) -> Result<Vec<MediaItem>, CoreError> {
        let conn = self.conn.lock();
        let mut stmt = conn.prepare(sql).map_err(db_err)?;
        let rows = stmt.query_map(params, row_to_item).map_err(db_err)?;
        rows.collect::<rusqlite::Result<Vec<_>>>().map_err(db_err)
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn inserts_and_lists_media() {
        let dir = tempfile::tempdir().unwrap();
        let db = Db::open(dir.path().join("play.db")).unwrap();
        let item = MediaItem {
            id: "id1".into(),
            path: "/videos/a.mp4".into(),
            title: "a".into(),
            folder: "/videos".into(),
            duration_ms: 1000,
            size_bytes: 10,
            mime: "video/mp4".into(),
            width: 0,
            height: 0,
            added_at: 1,
            frame_rate: 0.0,
        };
        db.upsert_media(&item).unwrap();
        assert_eq!(db.list_recent(10).unwrap()[0].id, "id1");
        assert_eq!(db.list_folder("/videos").unwrap().len(), 1);
        assert_eq!(db.search("a.mp4").unwrap().len(), 1);
    }

    #[test]
    fn saves_and_reads_resume_position() {
        let dir = tempfile::tempdir().unwrap();
        let db = Db::open(dir.path().join("play.db")).unwrap();
        db.save_position("id1", 4200, 10000).unwrap();
        assert_eq!(db.resume_position("id1").unwrap(), 4200);
        assert_eq!(db.list_history(10).unwrap().len(), 1);
    }

    #[test]
    fn migrates_and_preserves_video_metadata() {
        let dir = tempfile::tempdir().unwrap();
        let db_path = dir.path().join("play.db");
        {
            let conn = Connection::open(&db_path).unwrap();
            conn.execute_batch(
                r#"
CREATE TABLE media(
  id TEXT PRIMARY KEY, path TEXT UNIQUE NOT NULL, title TEXT NOT NULL,
  folder TEXT NOT NULL, duration_ms INTEGER NOT NULL DEFAULT 0,
  size_bytes INTEGER NOT NULL DEFAULT 0, mime TEXT NOT NULL DEFAULT '',
  added_at INTEGER NOT NULL DEFAULT 0);
INSERT INTO media (id, path, title, folder, duration_ms, size_bytes, mime, added_at)
VALUES ('id1', '/videos/a.mp4', 'a', '/videos', 1000, 10, 'video/mp4', 1);
"#,
            )
            .unwrap();
        }

        let db = Db::open(&db_path).unwrap();
        let item = db.list_recent(10).unwrap().remove(0);
        assert_eq!(item.width, 0);
        assert_eq!(item.height, 0);
        assert_eq!(item.frame_rate, 0.0);

        db.update_media_metadata(&[MediaMetadataUpdate {
            id: "id1".into(),
            width: 1920,
            height: 1080,
            frame_rate: 30.0,
        }])
        .unwrap();
        let stored = db.list_recent(10).unwrap().remove(0);
        assert_eq!(
            (stored.width, stored.height, stored.frame_rate),
            (1920, 1080, 30.0)
        );

        let mut unchanged = MediaItem {
            id: "id1".into(),
            path: "/videos/a.mp4".into(),
            title: "a".into(),
            folder: "/videos".into(),
            duration_ms: 1000,
            size_bytes: 10,
            mime: "video/mp4".into(),
            width: 0,
            height: 0,
            added_at: 1,
            frame_rate: 0.0,
        };
        db.upsert_media(&unchanged).unwrap();
        let preserved = db.list_recent(10).unwrap().remove(0);
        assert_eq!(
            (preserved.width, preserved.height, preserved.frame_rate),
            (1920, 1080, 30.0)
        );

        unchanged.size_bytes += 1;
        db.upsert_media(&unchanged).unwrap();
        let reset = db.list_recent(10).unwrap().remove(0);
        assert_eq!((reset.width, reset.height, reset.frame_rate), (0, 0, 0.0));
    }

    #[test]
    fn delete_media_under_paths_respects_component_boundary() {
        let dir = tempfile::tempdir().unwrap();
        let db = Db::open(dir.path().join("play.db")).unwrap();
        db.upsert_media(&MediaItem {
            id: "id1".into(),
            path: "/movies/a.mp4".into(),
            title: "a".into(),
            folder: "/movies".into(),
            duration_ms: 1000,
            size_bytes: 10,
            mime: "video/mp4".into(),
            width: 0,
            height: 0,
            added_at: 1,
            frame_rate: 0.0,
        })
        .unwrap();
        db.upsert_media(&MediaItem {
            id: "id2".into(),
            path: "/movies2/b.mp4".into(),
            title: "b".into(),
            folder: "/movies2".into(),
            duration_ms: 1000,
            size_bytes: 10,
            mime: "video/mp4".into(),
            width: 0,
            height: 0,
            added_at: 2,
            frame_rate: 0.0,
        })
        .unwrap();

        let deleted = db
            .delete_media_under_paths(&["/movies".to_string()])
            .unwrap();
        assert_eq!(deleted, 1);
        let remaining: Vec<String> = db
            .list_recent(10)
            .unwrap()
            .into_iter()
            .map(|item| item.id)
            .collect();
        assert_eq!(remaining, vec!["id2".to_string()]);
    }
}
