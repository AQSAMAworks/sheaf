//! Where notes live on disk.
//!
//! One SQLite database holds every note as a snapshot plus the updates saved after it (the op log). Saving a
//! note appends only what changed since the last save, so a keystroke costs a few bytes. After
//! [`COMPACT_AFTER`] updates the log is folded into a new snapshot. The same transaction keeps a trigram FTS5
//! index of folded text (see [`crate::search`]), so search finds substrings in Arabic and English alike.
//!
//! Attachments are files named by the BLAKE3 hash of their bytes, so the same picture is stored once. The
//! database records which notes use which attachment, and unused files can be removed.

use std::fs;
use std::path::PathBuf;
use std::sync::{Arc, Mutex, MutexGuard};
use std::time::{SystemTime, UNIX_EPOCH};

use loro::VersionVector;
use rusqlite::{Connection, OptionalExtension, Transaction, params};

use crate::search::{self, Highlight};
use crate::{NoteDoc, SheafError};

/// Updates kept in the log before they are folded into a snapshot.
pub const COMPACT_AFTER: i64 = 32;

/// Unused attachments younger than this are kept: a picture is stored before the block that shows it.
const ATTACHMENT_GRACE_MS: i64 = 24 * 60 * 60 * 1000;

const PREVIEW_CHARS: usize = 160;
const SNIPPET_CHARS: usize = 120;

/// A note as the library lists it.
#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct NoteSummary {
    pub id: String,
    pub title: String,
    pub preview: String,
    /// Milliseconds since the Unix epoch.
    pub created_at: i64,
    pub updated_at: i64,
    pub trashed: bool,
}

/// One search result. Highlights are UTF-16 ranges in `title` and `snippet`.
#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct SearchHit {
    pub id: String,
    pub title: String,
    pub title_highlights: Vec<Highlight>,
    pub snippet: String,
    pub snippet_highlights: Vec<Highlight>,
    pub updated_at: i64,
}

#[derive(uniffi::Object)]
pub struct NoteStore {
    db: Mutex<Connection>,
    attachments: PathBuf,
}

#[uniffi::export]
impl NoteStore {
    /// Opens (or creates) the store in `directory`.
    #[uniffi::constructor]
    pub fn open(directory: String) -> Result<Arc<Self>, SheafError> {
        let root = PathBuf::from(directory);
        let attachments = root.join("attachments");
        fs::create_dir_all(&attachments)?;
        let mut db = Connection::open(root.join("sheaf.db"))?;
        db.pragma_update(None, "journal_mode", "wal")?;
        db.pragma_update(None, "synchronous", "normal")?;
        db.pragma_update(None, "foreign_keys", true)?;
        migrate(&mut db)?;
        Ok(Arc::new(Self {
            db: Mutex::new(db),
            attachments,
        }))
    }

    /// A new, empty note. Returns its id.
    pub fn create_note(&self) -> Result<String, SheafError> {
        let id = new_id()?;
        let now = now_ms();
        let db = self.db()?;
        db.execute(
            "INSERT INTO notes (id, created_at, updated_at) VALUES (?1, ?2, ?2)",
            params![id, now],
        )?;
        db.execute(
            "INSERT INTO notes_fts (rowid, title, body) VALUES (last_insert_rowid(), '', '')",
            [],
        )?;
        Ok(id)
    }

    /// Loads a note for editing. `peer` must be unique to this device and session.
    pub fn load_note(&self, id: String, peer: u64) -> Result<Arc<NoteDoc>, SheafError> {
        let db = self.db()?;
        let rowid = rowid(&db, &id)?;
        Ok(Arc::new(load(&db, rowid, peer)?))
    }

    /// Saves what changed in `note` since the last save. Returns false when there was nothing to save.
    pub fn save_note(&self, id: String, note: Arc<NoteDoc>) -> Result<bool, SheafError> {
        let mut db = self.db()?;
        let tx = db.transaction()?;
        let saved = save(&tx, &id, &note)?;
        tx.commit()?;
        Ok(saved)
    }

    /// Merges changes that came from another device. The note is created if this device hasn't seen it.
    pub fn merge_remote(&self, id: String, updates: Vec<u8>) -> Result<bool, SheafError> {
        let mut db = self.db()?;
        let tx = db.transaction()?;
        let existing = tx
            .query_row("SELECT rowid FROM notes WHERE id = ?1", [&id], |r| {
                r.get::<_, i64>(0)
            })
            .optional()?;
        let note = match existing {
            Some(rowid) => load(&tx, rowid, 0)?,
            None => {
                let now = now_ms();
                tx.execute(
                    "INSERT INTO notes (id, created_at, updated_at) VALUES (?1, ?2, ?2)",
                    params![id, now],
                )?;
                tx.execute(
                    "INSERT INTO notes_fts (rowid, title, body) VALUES (last_insert_rowid(), '', '')",
                    [],
                )?;
                NoteDoc::empty(0)?
            }
        };
        note.loro().import(&updates)?;
        let saved = save(&tx, &id, &note)?;
        tx.commit()?;
        Ok(saved)
    }

    /// The changes in a note after `since` (empty for all of them), to send to another device.
    pub fn export_note(&self, id: String, since: Vec<u8>) -> Result<Vec<u8>, SheafError> {
        let db = self.db()?;
        let rowid = rowid(&db, &id)?;
        load(&db, rowid, 0)?.export_updates(since)
    }

    pub fn note(&self, id: String) -> Result<Option<NoteSummary>, SheafError> {
        let db = self.db()?;
        Ok(db
            .query_row(
                "SELECT id, title, body, created_at, updated_at, trashed_at FROM notes WHERE id = ?1",
                [&id],
                summary,
            )
            .optional()?)
    }

    /// Notes, most recently changed first: the trash when `trashed` is true, everything else otherwise.
    pub fn list_notes(&self, trashed: bool) -> Result<Vec<NoteSummary>, SheafError> {
        let db = self.db()?;
        let sql = if trashed {
            "SELECT id, title, body, created_at, updated_at, trashed_at FROM notes
             WHERE trashed_at IS NOT NULL ORDER BY trashed_at DESC"
        } else {
            "SELECT id, title, body, created_at, updated_at, trashed_at FROM notes
             WHERE trashed_at IS NULL ORDER BY updated_at DESC"
        };
        let mut stmt = db.prepare_cached(sql)?;
        let rows = stmt.query_map([], summary)?;
        Ok(rows.collect::<Result<_, _>>()?)
    }

    /// Notes outside the trash whose title or text contains every word of `query`, best match first.
    pub fn search(&self, query: String, limit: u32) -> Result<Vec<SearchHit>, SheafError> {
        let terms = search::query_terms(&query);
        if terms.is_empty() {
            return Ok(Vec::new());
        }
        // Trigrams need three characters; shorter words fall back to LIKE on the same table.
        let (long, short): (Vec<&String>, Vec<&String>) =
            terms.iter().partition(|t| t.chars().count() >= 3);

        let mut sql = String::from(
            "SELECT n.id, n.title, n.body, n.updated_at FROM notes_fts f
             JOIN notes n ON n.rowid = f.rowid WHERE n.trashed_at IS NULL",
        );
        let mut args: Vec<String> = Vec::new();
        if !long.is_empty() {
            sql.push_str(" AND notes_fts MATCH ?");
            let phrases: Vec<String> = long
                .iter()
                .map(|t| format!("\"{}\"", t.replace('"', "\"\"")))
                .collect();
            args.push(phrases.join(" "));
        }
        for term in &short {
            sql.push_str(" AND (f.title LIKE ? ESCAPE '\\' OR f.body LIKE ? ESCAPE '\\')");
            let pattern = format!("%{}%", escape_like(term));
            args.push(pattern.clone());
            args.push(pattern);
        }
        sql.push_str(if long.is_empty() {
            " ORDER BY n.updated_at DESC"
        } else {
            " ORDER BY bm25(notes_fts, 4.0, 1.0), n.updated_at DESC"
        });
        sql.push_str(&format!(" LIMIT {}", limit.max(1)));

        let db = self.db()?;
        let mut stmt = db.prepare(&sql)?;
        let rows = stmt.query_map(rusqlite::params_from_iter(args.iter()), |r| {
            Ok((
                r.get::<_, String>(0)?,
                r.get::<_, String>(1)?,
                r.get::<_, String>(2)?,
                r.get::<_, i64>(3)?,
            ))
        })?;
        let mut hits = Vec::new();
        for row in rows {
            let (id, title, body, updated_at) = row?;
            let (_, title_highlights) = search::snippet(&title, &terms, title.chars().count());
            let (snippet, snippet_highlights) = search::snippet(&body, &terms, SNIPPET_CHARS);
            hits.push(SearchHit {
                id,
                title,
                title_highlights,
                snippet,
                snippet_highlights,
                updated_at,
            });
        }
        Ok(hits)
    }

    pub fn trash_note(&self, id: String) -> Result<(), SheafError> {
        self.set_trashed(&id, Some(now_ms()))
    }

    pub fn restore_note(&self, id: String) -> Result<(), SheafError> {
        self.set_trashed(&id, None)
    }

    /// Removes a note and its history for good.
    pub fn delete_note(&self, id: String) -> Result<(), SheafError> {
        let mut db = self.db()?;
        let tx = db.transaction()?;
        let rowid = rowid(&tx, &id)?;
        tx.execute("DELETE FROM notes_fts WHERE rowid = ?1", [rowid])?;
        tx.execute("DELETE FROM notes WHERE rowid = ?1", [rowid])?;
        tx.commit()?;
        Ok(())
    }

    /// Stores an attachment and returns its hash, which an image block keeps.
    pub fn put_attachment(&self, bytes: Vec<u8>, mime: String) -> Result<String, SheafError> {
        let hash = blake3::hash(&bytes).to_hex().to_string();
        let path = self.attachment_file(&hash);
        if !path.exists() {
            fs::create_dir_all(path.parent().expect("attachment paths have a parent"))?;
            let tmp = path.with_extension(format!("tmp-{}", new_id()?));
            fs::write(&tmp, &bytes)?;
            fs::rename(&tmp, &path)?;
        }
        self.db()?.execute(
            "INSERT OR IGNORE INTO attachments (hash, mime, size, created_at) VALUES (?1, ?2, ?3, ?4)",
            params![hash, mime, bytes.len() as i64, now_ms()],
        )?;
        Ok(hash)
    }

    /// The file holding an attachment, if this device has it.
    pub fn attachment_path(&self, hash: String) -> Option<String> {
        if !is_hash(&hash) {
            return None;
        }
        let path = self.attachment_file(&hash);
        path.exists().then(|| path.to_string_lossy().into_owned())
    }

    /// Deletes attachments no note uses any more (notes in the trash still count). Returns how many.
    pub fn remove_unused_attachments(&self) -> Result<u32, SheafError> {
        let db = self.db()?;
        let cutoff = now_ms() - ATTACHMENT_GRACE_MS;
        let unused: Vec<String> = db
            .prepare(
                "SELECT hash FROM attachments a WHERE created_at < ?1
                 AND NOT EXISTS (SELECT 1 FROM note_attachments u WHERE u.hash = a.hash)",
            )?
            .query_map([cutoff], |r| r.get(0))?
            .collect::<Result<_, _>>()?;
        for hash in &unused {
            match fs::remove_file(self.attachment_file(hash)) {
                Ok(()) => {}
                Err(e) if e.kind() == std::io::ErrorKind::NotFound => {}
                Err(e) => return Err(e.into()),
            }
            db.execute("DELETE FROM attachments WHERE hash = ?1", [hash])?;
        }
        Ok(unused.len() as u32)
    }
}

impl NoteStore {
    fn db(&self) -> Result<MutexGuard<'_, Connection>, SheafError> {
        self.db.lock().map_err(|_| SheafError::Storage {
            reason: "the store is unusable after an earlier crash".into(),
        })
    }

    fn attachment_file(&self, hash: &str) -> PathBuf {
        self.attachments.join(&hash[..2]).join(hash)
    }

    fn set_trashed(&self, id: &str, at: Option<i64>) -> Result<(), SheafError> {
        let changed = self.db()?.execute(
            "UPDATE notes SET trashed_at = ?2 WHERE id = ?1",
            params![id, at],
        )?;
        if changed == 0 {
            return Err(unknown_note(id));
        }
        Ok(())
    }
}

fn migrate(db: &mut Connection) -> Result<(), SheafError> {
    let version: i64 = db.pragma_query_value(None, "user_version", |r| r.get(0))?;
    if version < 1 {
        let tx = db.transaction()?;
        tx.execute_batch(
            "CREATE TABLE notes (
                 rowid INTEGER PRIMARY KEY,
                 id TEXT NOT NULL UNIQUE,
                 title TEXT NOT NULL DEFAULT '',
                 body TEXT NOT NULL DEFAULT '',
                 created_at INTEGER NOT NULL,
                 updated_at INTEGER NOT NULL,
                 trashed_at INTEGER,
                 snapshot BLOB,
                 version BLOB NOT NULL DEFAULT x'',
                 pending_updates INTEGER NOT NULL DEFAULT 0
             );
             CREATE INDEX notes_by_update ON notes (trashed_at, updated_at);
             CREATE TABLE updates (
                 seq INTEGER PRIMARY KEY,
                 note INTEGER NOT NULL REFERENCES notes (rowid) ON DELETE CASCADE,
                 data BLOB NOT NULL
             );
             CREATE INDEX updates_by_note ON updates (note, seq);
             CREATE TABLE attachments (
                 hash TEXT PRIMARY KEY,
                 mime TEXT NOT NULL,
                 size INTEGER NOT NULL,
                 created_at INTEGER NOT NULL
             );
             CREATE TABLE note_attachments (
                 note INTEGER NOT NULL REFERENCES notes (rowid) ON DELETE CASCADE,
                 hash TEXT NOT NULL,
                 PRIMARY KEY (note, hash)
             ) WITHOUT ROWID;
             CREATE INDEX note_attachments_by_hash ON note_attachments (hash);
             CREATE VIRTUAL TABLE notes_fts USING fts5 (title, body, tokenize = 'trigram');
             PRAGMA user_version = 1;",
        )?;
        tx.commit()?;
    }
    Ok(())
}

fn load(db: &Connection, rowid: i64, peer: u64) -> Result<NoteDoc, SheafError> {
    let snapshot: Option<Vec<u8>> = db.query_row(
        "SELECT snapshot FROM notes WHERE rowid = ?1",
        [rowid],
        |r| r.get(0),
    )?;
    let mut stmt = db.prepare_cached("SELECT data FROM updates WHERE note = ?1 ORDER BY seq")?;
    let updates: Vec<Vec<u8>> = stmt
        .query_map([rowid], |r| r.get(0))?
        .collect::<Result<_, _>>()?;
    let note = NoteDoc::empty(peer)?;
    if let Some(snapshot) = snapshot {
        note.loro().import(&snapshot)?;
    }
    if !updates.is_empty() {
        note.loro().import_batch(&updates)?;
    }
    Ok(note)
}

fn save(tx: &Transaction, id: &str, note: &NoteDoc) -> Result<bool, SheafError> {
    let (rowid, stored, pending): (i64, Vec<u8>, i64) = tx
        .query_row(
            "SELECT rowid, version, pending_updates FROM notes WHERE id = ?1",
            [id],
            |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?)),
        )
        .optional()?
        .ok_or_else(|| unknown_note(id))?;
    let stored_vv = decode_vv(&stored)?;
    let note_vv = note.loro().oplog_vv();
    if stored_vv.includes_vv(&note_vv) {
        return Ok(false);
    }

    let update = note.export_updates(stored)?;
    tx.execute(
        "INSERT INTO updates (note, data) VALUES (?1, ?2)",
        params![rowid, update],
    )?;
    let mut merged = stored_vv.clone();
    merged.merge(&note_vv);

    // A copy opened before another save lacks that save's changes. Index the whole stored note then.
    let fresh;
    let current = if note_vv.includes_vv(&stored_vv) {
        note
    } else {
        fresh = load(tx, rowid, 0)?;
        &fresh
    };
    let title = current.title();
    let body = current.body_text();
    tx.execute(
        "UPDATE notes SET title = ?2, body = ?3, updated_at = ?4, version = ?5,
         pending_updates = pending_updates + 1 WHERE rowid = ?1",
        params![rowid, title, body, now_ms(), merged.encode()],
    )?;
    tx.execute("DELETE FROM notes_fts WHERE rowid = ?1", [rowid])?;
    tx.execute(
        "INSERT INTO notes_fts (rowid, title, body) VALUES (?1, ?2, ?3)",
        params![rowid, search::fold(&title), search::fold(&body)],
    )?;
    tx.execute("DELETE FROM note_attachments WHERE note = ?1", [rowid])?;
    for hash in current.attachments() {
        tx.execute(
            "INSERT OR IGNORE INTO note_attachments (note, hash) VALUES (?1, ?2)",
            params![rowid, hash],
        )?;
    }
    if pending + 1 >= COMPACT_AFTER {
        compact(tx, rowid)?;
    }
    Ok(true)
}

/// Folds the update log into a new snapshot of everything stored for the note.
fn compact(tx: &Transaction, rowid: i64) -> Result<(), SheafError> {
    let whole = load(tx, rowid, 0)?;
    tx.execute(
        "UPDATE notes SET snapshot = ?2, pending_updates = 0 WHERE rowid = ?1",
        params![rowid, whole.export_snapshot()?],
    )?;
    tx.execute("DELETE FROM updates WHERE note = ?1", [rowid])?;
    Ok(())
}

fn summary(r: &rusqlite::Row) -> rusqlite::Result<NoteSummary> {
    let body: String = r.get(2)?;
    let flat: String = body
        .split_whitespace()
        .collect::<Vec<_>>()
        .join(" ")
        .chars()
        .take(PREVIEW_CHARS)
        .collect();
    Ok(NoteSummary {
        id: r.get(0)?,
        title: r.get(1)?,
        preview: flat,
        created_at: r.get(3)?,
        updated_at: r.get(4)?,
        trashed: r.get::<_, Option<i64>>(5)?.is_some(),
    })
}

fn rowid(db: &Connection, id: &str) -> Result<i64, SheafError> {
    db.query_row("SELECT rowid FROM notes WHERE id = ?1", [id], |r| r.get(0))
        .optional()?
        .ok_or_else(|| unknown_note(id))
}

fn decode_vv(bytes: &[u8]) -> Result<VersionVector, SheafError> {
    if bytes.is_empty() {
        Ok(VersionVector::default())
    } else {
        Ok(VersionVector::decode(bytes)?)
    }
}

fn unknown_note(id: &str) -> SheafError {
    SheafError::UnknownNote { id: id.to_string() }
}

fn escape_like(term: &str) -> String {
    term.replace('\\', "\\\\")
        .replace('%', "\\%")
        .replace('_', "\\_")
}

fn is_hash(s: &str) -> bool {
    s.len() == 64
        && s.bytes()
            .all(|b| b.is_ascii_hexdigit() && !b.is_ascii_uppercase())
}

fn new_id() -> Result<String, SheafError> {
    let mut bytes = [0u8; 16];
    getrandom::fill(&mut bytes).map_err(|e| SheafError::Storage {
        reason: format!("no randomness for a new id: {e}"),
    })?;
    Ok(bytes.iter().map(|b| format!("{b:02x}")).collect())
}

fn now_ms() -> i64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}
