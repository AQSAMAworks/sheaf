//! What the store knows about other devices: which changes each remote already holds, and the state of everything
//! that isn't inside a note.
//!
//! A remote is dumb storage (a WebDAV folder, a Google Drive, a shared folder), so nothing there is ever merged.
//! Each device writes files only it writes, and reads everyone's. Notes merge as Loro documents. Folders, the trash
//! and deletions merge row by row, the last change winning: triggers stamp each row as it changes, so no code that
//! moves a folder or trashes a note has to know about sync.
//!
//! A note deleted for good leaves its row in `sync_rows`, marked deleted, so a device that hasn't heard yet doesn't
//! bring it back. Deleting wins over an edit made elsewhere meanwhile: it is only ever done to a note in the trash.

use std::collections::HashMap;

use loro::{LoroDoc, VersionVector};
use rusqlite::{Connection, OptionalExtension, Transaction, params};

use crate::store::{self, NoteStore};
use crate::{NoteDoc, SheafError};

/// A folder as devices tell each other about it. A deleted one keeps only its id and stamp.
#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct FolderState {
    pub id: String,
    pub name: String,
    pub parent: Option<String>,
    pub position: u32,
    pub color: Option<String>,
    pub icon: Option<String>,
    pub created_at: i64,
    /// When this state was made, in milliseconds since the Unix epoch. The highest wins.
    pub stamp: i64,
    pub deleted: bool,
}

/// What a note's own document doesn't hold: whether it is in the trash, or deleted for good.
#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct NoteState {
    pub id: String,
    pub trashed_at: Option<i64>,
    pub stamp: i64,
    pub deleted: bool,
}

/// Everything about the library that isn't inside a note.
#[derive(Debug, Clone, PartialEq, Default, uniffi::Record)]
pub struct LibraryState {
    pub folders: Vec<FolderState>,
    pub notes: Vec<NoteState>,
}

/// A note to send: the whole of it, with its history.
#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct OutgoingNote {
    pub bytes: Vec<u8>,
    /// Which changes `bytes` holds, for [`NoteStore::mark_sent`].
    pub version: Vec<u8>,
    pub created_at: i64,
    pub updated_at: i64,
}

/// What a merge changed here.
#[derive(Debug, Clone, PartialEq, Default, uniffi::Record)]
pub struct SyncOutcome {
    pub changed: bool,
    /// Notes another device deleted for good, now deleted here.
    pub deleted_notes: Vec<String>,
}

/// An attachment a note uses.
#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct AttachmentInfo {
    pub hash: String,
    pub mime: String,
    pub size: u64,
}

#[uniffi::export]
impl NoteStore {
    /// The notes with changes `remote` doesn't hold yet. A note never written in isn't one of them.
    pub fn notes_to_send(&self, remote: String) -> Result<Vec<String>, SheafError> {
        let db = self.db()?;
        let mut stmt = db.prepare_cached(
            "SELECT n.id, n.version, s.version FROM notes n
             LEFT JOIN sync_sent s ON s.note = n.id AND s.remote = ?1
             WHERE length(n.version) > 0 ORDER BY n.updated_at DESC",
        )?;
        let rows: Vec<(String, Vec<u8>, Option<Vec<u8>>)> = stmt
            .query_map([remote], |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?)))?
            .collect::<Result<_, _>>()?;
        let mut out = Vec::new();
        for (id, here, there) in rows {
            let there = store::decode_vv(&there.unwrap_or_default())?;
            if !there.includes_vv(&store::decode_vv(&here)?) {
                out.push(id);
            }
        }
        Ok(out)
    }

    /// The whole of a note, to write to a remote. `None` when it was deleted meanwhile.
    pub fn outgoing_note(&self, id: String) -> Result<Option<OutgoingNote>, SheafError> {
        let db = self.db()?;
        let Some((rowid, created_at, updated_at)) = db
            .query_row(
                "SELECT rowid, created_at, updated_at FROM notes WHERE id = ?1",
                [&id],
                |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?)),
            )
            .optional()?
        else {
            return Ok(None);
        };
        let note = store::load(&db, rowid, 0)?;
        Ok(Some(OutgoingNote {
            bytes: note.export_snapshot()?,
            version: note.version(),
            created_at,
            updated_at,
        }))
    }

    /// Notes that `remote` holds the changes in `version` of note `id`.
    pub fn mark_sent(
        &self,
        remote: String,
        id: String,
        version: Vec<u8>,
    ) -> Result<(), SheafError> {
        let mut db = self.db()?;
        let tx = db.transaction()?;
        mark(&tx, &remote, &id, store::decode_vv(&version)?)?;
        tx.commit()?;
        Ok(())
    }

    /// Merges a note another device wrote to `remote`, making it here if it is new, and keeps the times that device
    /// gave it. A note deleted here for good stays deleted. Returns whether anything changed here.
    pub fn receive_note(
        &self,
        remote: String,
        id: String,
        bytes: Vec<u8>,
        created_at: i64,
        updated_at: i64,
    ) -> Result<bool, SheafError> {
        if !store::is_id(&id) {
            return Err(SheafError::invalid(format!("{id:?} is not a note's id")));
        }
        let holds = LoroDoc::decode_import_blob_meta(&bytes, true)?.partial_end_vv;
        let mut db = self.db()?;
        let tx = db.transaction()?;
        let deleted: bool = tx
            .query_row(
                "SELECT deleted FROM sync_rows WHERE kind = 'note' AND id = ?1",
                [&id],
                |r| r.get(0),
            )
            .optional()?
            .unwrap_or(false);
        if deleted {
            return Ok(false);
        }
        let existing: Option<(i64, i64)> = tx
            .query_row(
                "SELECT rowid, updated_at FROM notes WHERE id = ?1",
                [&id],
                |r| Ok((r.get(0)?, r.get(1)?)),
            )
            .optional()?;
        let (note, before) = match existing {
            Some((rowid, updated)) => (store::load(&tx, rowid, 0)?, updated),
            None => {
                store::insert_note(&tx, &id)?;
                (NoteDoc::empty(0)?, 0)
            }
        };
        note.loro().import(&bytes)?;
        let saved = store::save(&tx, self.attachments_dir(), &id, &note)?;
        if saved {
            tx.execute(
                "UPDATE notes SET updated_at = ?2, created_at = min(created_at, ?3), arrived_at = ?4 WHERE id = ?1",
                params![id, before.max(updated_at), created_at, store::now_ms()],
            )?;
        }
        mark(&tx, &remote, &id, holds)?;
        // A trash or restore that reached this device before the note itself.
        settle_trash(&tx, &id)?;
        tx.commit()?;
        Ok(saved || existing.is_none())
    }

    /// Folders, the trash and deletions as this device knows them, for its own file on a remote.
    pub fn library_state(&self) -> Result<LibraryState, SheafError> {
        let db = self.db()?;
        let folders = db
            .prepare_cached(
                "SELECT s.id, coalesce(f.name, ''), f.parent, coalesce(f.position, 0), f.color, f.icon,
                        coalesce(f.created_at, 0), s.stamp, s.deleted OR f.id IS NULL
                 FROM sync_rows s LEFT JOIN folders f ON f.id = s.id
                 WHERE s.kind = 'folder' ORDER BY s.id",
            )?
            .query_map([], |r| {
                Ok(FolderState {
                    id: r.get(0)?,
                    name: r.get(1)?,
                    parent: r.get(2)?,
                    position: r.get::<_, i64>(3)?.max(0) as u32,
                    color: r.get(4)?,
                    icon: r.get(5)?,
                    created_at: r.get(6)?,
                    stamp: r.get(7)?,
                    deleted: r.get(8)?,
                })
            })?
            .collect::<Result<_, _>>()?;
        let notes = db
            .prepare_cached(
                "SELECT id, trashed_at, stamp, deleted FROM sync_rows WHERE kind = 'note' ORDER BY id",
            )?
            .query_map([], |r| {
                Ok(NoteState {
                    id: r.get(0)?,
                    trashed_at: r.get(1)?,
                    stamp: r.get(2)?,
                    deleted: r.get(3)?,
                })
            })?
            .collect::<Result<_, _>>()?;
        Ok(LibraryState { folders, notes })
    }

    /// Takes over whatever in `state` is newer than what this device has.
    pub fn merge_library(&self, state: LibraryState) -> Result<SyncOutcome, SheafError> {
        let mut db = self.db()?;
        let tx = db.transaction()?;
        let mut outcome = SyncOutcome::default();
        for folder in &state.folders {
            outcome.changed |= merge_folder(&tx, folder)?;
        }
        if outcome.changed {
            break_folder_loops(&tx)?;
        }
        for note in &state.notes {
            if !newer(&tx, "note", &note.id, note.stamp, note.deleted)? {
                continue;
            }
            if note.deleted {
                if store::delete_row(&tx, &note.id)? {
                    outcome.deleted_notes.push(note.id.clone());
                    outcome.changed = true;
                }
            } else {
                let moved = tx.execute(
                    "UPDATE notes SET trashed_at = ?2 WHERE id = ?1 AND trashed_at IS NOT ?2",
                    params![note.id, note.trashed_at],
                )?;
                outcome.changed |= moved > 0;
            }
            // After the triggers: the stamp is the other device's, so both hold the same state.
            stamp(
                &tx,
                "note",
                &note.id,
                note.stamp,
                note.deleted,
                note.trashed_at,
            )?;
            // By this device's own clock, for [`NoteStore::purge_trash`].
            tx.execute(
                "UPDATE sync_rows SET heard_at = ?2 WHERE kind = 'note' AND id = ?1",
                params![note.id, store::now_ms()],
            )?;
        }
        tx.commit()?;
        Ok(outcome)
    }

    /// The files on `remote` this device has already read or written, each with the version tag it had.
    pub fn seen_files(&self, remote: String) -> Result<HashMap<String, String>, SheafError> {
        let db = self.db()?;
        let mut stmt = db.prepare_cached("SELECT path, tag FROM sync_files WHERE remote = ?1")?;
        let rows = stmt.query_map([remote], |r| Ok((r.get(0)?, r.get(1)?)))?;
        Ok(rows.collect::<Result<_, _>>()?)
    }

    pub fn mark_seen(&self, remote: String, path: String, tag: String) -> Result<(), SheafError> {
        self.db()?.execute(
            "INSERT INTO sync_files (remote, path, tag) VALUES (?1, ?2, ?3)
             ON CONFLICT (remote, path) DO UPDATE SET tag = excluded.tag",
            params![remote, path, tag],
        )?;
        Ok(())
    }

    /// Forgets what `remote` holds, so the next sync with it starts from nothing. No note changes.
    pub fn forget_remote(&self, remote: String) -> Result<(), SheafError> {
        let mut db = self.db()?;
        let tx = db.transaction()?;
        tx.execute("DELETE FROM sync_sent WHERE remote = ?1", [&remote])?;
        tx.execute("DELETE FROM sync_files WHERE remote = ?1", [&remote])?;
        tx.commit()?;
        Ok(())
    }

    /// The attachments this device has and some note uses, less the pictures of drawings, which every device makes
    /// from the strokes itself.
    pub fn attachments_to_send(&self) -> Result<Vec<AttachmentInfo>, SheafError> {
        let db = self.db()?;
        let mut stmt = db.prepare_cached(
            "SELECT hash, mime, size FROM attachments a WHERE derived = 0
             AND EXISTS (SELECT 1 FROM note_attachments u WHERE u.hash = a.hash) ORDER BY hash",
        )?;
        let rows = stmt.query_map([], |r| {
            Ok(AttachmentInfo {
                hash: r.get(0)?,
                mime: r.get(1)?,
                size: r.get::<_, i64>(2)?.max(0) as u64,
            })
        })?;
        Ok(rows.collect::<Result<_, _>>()?)
    }

    /// Attachments a note uses that this device doesn't have, such as a picture in a note that just arrived.
    pub fn missing_attachments(&self) -> Result<Vec<String>, SheafError> {
        let db = self.db()?;
        let hashes: Vec<String> = db
            .prepare_cached("SELECT DISTINCT hash FROM note_attachments ORDER BY hash")?
            .query_map([], |r| r.get(0))?
            .collect::<Result<_, _>>()?;
        Ok(hashes
            .into_iter()
            .filter(|h| store::is_hash(h) && !self.attachment_file(h).exists())
            .collect())
    }
}

/// Whether a state made at `at` beats what this device has. Equal stamps keep a deletion, so devices agree.
fn newer(
    tx: &Connection,
    kind: &str,
    id: &str,
    at: i64,
    deleted: bool,
) -> Result<bool, SheafError> {
    let here: Option<(i64, bool)> = tx
        .query_row(
            "SELECT stamp, deleted FROM sync_rows WHERE kind = ?1 AND id = ?2",
            params![kind, id],
            |r| Ok((r.get(0)?, r.get(1)?)),
        )
        .optional()?;
    Ok(match here {
        None => true,
        // Notes and folders deleted for good never come back.
        Some((_, true)) => false,
        Some((stamp, false)) => deleted || at > stamp,
    })
}

fn stamp(
    tx: &Connection,
    kind: &str,
    id: &str,
    at: i64,
    deleted: bool,
    trashed_at: Option<i64>,
) -> Result<(), SheafError> {
    tx.execute(
        "INSERT INTO sync_rows (kind, id, stamp, deleted, trashed_at) VALUES (?1, ?2, ?3, ?4, ?5)
         ON CONFLICT (kind, id) DO UPDATE SET stamp = excluded.stamp, deleted = excluded.deleted,
             trashed_at = excluded.trashed_at",
        params![kind, id, at, deleted, trashed_at],
    )?;
    Ok(())
}

fn merge_folder(tx: &Transaction, folder: &FolderState) -> Result<bool, SheafError> {
    if !newer(tx, "folder", &folder.id, folder.stamp, folder.deleted)? {
        return Ok(false);
    }
    let changed = if folder.deleted {
        // Its notes and folders were moved by the device that deleted it; they arrive on their own.
        tx.execute("DELETE FROM folders WHERE id = ?1", [&folder.id])? > 0
    } else {
        if !store::is_id(&folder.id) {
            return Ok(false);
        }
        let name = store::folder_name(&folder.name)?;
        let color = store::folder_look(folder.color.clone())?;
        let icon = store::folder_look(folder.icon.clone())?;
        tx.execute(
            "INSERT INTO folders (id, name, parent, created_at, position, color, icon)
             VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7)
             ON CONFLICT (id) DO UPDATE SET name = excluded.name, parent = excluded.parent,
                 position = excluded.position, color = excluded.color, icon = excluded.icon",
            params![
                folder.id,
                name,
                folder.parent,
                folder.created_at,
                folder.position,
                color,
                icon
            ],
        )? > 0
    };
    stamp(tx, "folder", &folder.id, folder.stamp, folder.deleted, None)?;
    Ok(changed)
}

/// Two devices can each put one folder inside the other. The folder with the lowest id of such a loop goes to the
/// top, on every device alike. A folder whose parent is gone goes to the top too, where it can be seen.
fn break_folder_loops(tx: &Transaction) -> Result<(), SheafError> {
    let parents: HashMap<String, Option<String>> = tx
        .prepare("SELECT id, parent FROM folders")?
        .query_map([], |r| Ok((r.get(0)?, r.get(1)?)))?
        .collect::<Result<_, _>>()?;
    let mut ids: Vec<&String> = parents.keys().collect();
    ids.sort();
    let mut freed: Vec<&String> = Vec::new();
    for id in ids {
        let mut at = parents[id].as_ref();
        let mut steps = 0;
        while let Some(up) = at {
            if up == id || steps > parents.len() {
                break;
            }
            at = if freed.contains(&up) {
                None
            } else {
                parents.get(up).and_then(|p| p.as_ref())
            };
            steps += 1;
        }
        let orphan = parents[id].as_ref().is_some_and(|p| {
            !parents.contains_key(p)
                && tx
                    .query_row(
                        "SELECT deleted FROM sync_rows WHERE kind = 'folder' AND id = ?1",
                        [p],
                        |r| r.get::<_, bool>(0),
                    )
                    .unwrap_or(false)
        });
        if at == Some(id) || orphan {
            tx.execute("UPDATE folders SET parent = NULL WHERE id = ?1", [id])?;
            freed.push(id);
        }
    }
    Ok(())
}

/// Puts a note where its row in `sync_rows` says it is, in the trash or out of it.
pub(crate) fn settle_trash(tx: &Connection, id: &str) -> Result<(), SheafError> {
    let row: Option<(i64, Option<i64>)> = tx
        .query_row(
            "SELECT stamp, trashed_at FROM sync_rows WHERE kind = 'note' AND id = ?1",
            [id],
            |r| Ok((r.get(0)?, r.get(1)?)),
        )
        .optional()?;
    if let Some((at, trashed_at)) = row {
        let moved = tx.execute(
            "UPDATE notes SET trashed_at = ?2 WHERE id = ?1 AND trashed_at IS NOT ?2",
            params![id, trashed_at],
        )?;
        if moved > 0 {
            stamp(tx, "note", id, at, false, trashed_at)?;
        }
    }
    Ok(())
}

/// Whether some remote, and so maybe another device, holds the note.
pub(crate) fn is_shared(tx: &Connection, id: &str) -> Result<bool, SheafError> {
    Ok(tx.query_row(
        "SELECT EXISTS (SELECT 1 FROM sync_sent WHERE note = ?1)",
        [id],
        |r| r.get(0),
    )?)
}

/// Whether every remote that holds the note holds all of it.
pub(crate) fn all_sent(tx: &Connection, id: &str, note: &NoteDoc) -> Result<bool, SheafError> {
    let here = store::decode_vv(&note.version())?;
    let sent: Vec<Vec<u8>> = tx
        .prepare_cached("SELECT version FROM sync_sent WHERE note = ?1")?
        .query_map([id], |r| r.get(0))?
        .collect::<Result<_, _>>()?;
    for version in sent {
        if !store::decode_vv(&version)?.includes_vv(&here) {
            return Ok(false);
        }
    }
    Ok(true)
}

/// Takes back what a deletion told other devices, for a note only tidied away here.
pub(crate) fn forget_deletion(tx: &Connection, id: &str) -> Result<(), SheafError> {
    tx.execute(
        "DELETE FROM sync_rows WHERE kind = 'note' AND id = ?1",
        [id],
    )?;
    Ok(())
}

fn mark(tx: &Connection, remote: &str, id: &str, holds: VersionVector) -> Result<(), SheafError> {
    let known: Option<Vec<u8>> = tx
        .query_row(
            "SELECT version FROM sync_sent WHERE remote = ?1 AND note = ?2",
            [remote, id],
            |r| r.get(0),
        )
        .optional()?;
    let mut version = store::decode_vv(&known.unwrap_or_default())?;
    version.merge(&holds);
    tx.execute(
        "INSERT INTO sync_sent (remote, note, version) VALUES (?1, ?2, ?3)
         ON CONFLICT (remote, note) DO UPDATE SET version = excluded.version",
        params![remote, id, version.encode()],
    )?;
    Ok(())
}

/// Version 7: a row remembers when this device heard of it, by its own clock.
pub(crate) fn migrate_heard(db: &mut Connection) -> Result<(), SheafError> {
    let tx = db.transaction()?;
    if !store::has_column(&tx, "sync_rows", "heard_at")? {
        tx.execute_batch("ALTER TABLE sync_rows ADD COLUMN heard_at INTEGER NOT NULL DEFAULT 0;")?;
    }
    tx.execute_batch("PRAGMA user_version = 7;")?;
    tx.commit()?;
    Ok(())
}

/// Version 6: notes get columns for their details, and the store starts to stamp what sync has to tell other
/// devices. Folders and trashed notes already here are stamped as changed when they were made or trashed.
pub(crate) fn migrate(db: &mut Connection) -> Result<(), SheafError> {
    let tx = db.transaction()?;
    for (table, column, kind) in [
        ("notes", "color", "TEXT"),
        ("notes", "font", "TEXT"),
        ("notes", "paper", "TEXT"),
        ("notes", "emoji", "TEXT"),
        ("notes", "note_date", "INTEGER"),
        ("notes", "locked", "INTEGER NOT NULL DEFAULT 0"),
        ("notes", "remind_at", "INTEGER"),
        ("attachments", "derived", "INTEGER NOT NULL DEFAULT 0"),
    ] {
        if !store::has_column(&tx, table, column)? {
            tx.execute_batch(&format!("ALTER TABLE {table} ADD COLUMN {column} {kind};"))?;
        }
    }
    // Later than the last stamp even when the clock was set back, so a change made after another always wins.
    let now = "max((SELECT coalesce(max(stamp), 0) + 1 FROM sync_rows WHERE kind = K AND id = I),
                   CAST(unixepoch('subsec') * 1000 AS INTEGER))";
    let folder_now = now.replace("= K", "= 'folder'").replace("= I", "= new.id");
    let folder_gone = now.replace("= K", "= 'folder'").replace("= I", "= old.id");
    let note_now = now.replace("= K", "= 'note'").replace("= I", "= new.id");
    let note_gone = now.replace("= K", "= 'note'").replace("= I", "= old.id");
    tx.execute_batch(&format!(
        "CREATE TABLE IF NOT EXISTS sync_rows (
             kind TEXT NOT NULL,
             id TEXT NOT NULL,
             stamp INTEGER NOT NULL,
             deleted INTEGER NOT NULL DEFAULT 0,
             trashed_at INTEGER,
             PRIMARY KEY (kind, id)
         ) WITHOUT ROWID;
         CREATE TABLE IF NOT EXISTS sync_sent (
             remote TEXT NOT NULL,
             note TEXT NOT NULL,
             version BLOB NOT NULL,
             PRIMARY KEY (remote, note)
         ) WITHOUT ROWID;
         CREATE TABLE IF NOT EXISTS sync_files (
             remote TEXT NOT NULL,
             path TEXT NOT NULL,
             tag TEXT NOT NULL,
             PRIMARY KEY (remote, path)
         ) WITHOUT ROWID;
         INSERT OR IGNORE INTO sync_rows (kind, id, stamp) SELECT 'folder', id, created_at FROM folders;
         INSERT OR IGNORE INTO sync_rows (kind, id, stamp, trashed_at)
             SELECT 'note', id, trashed_at, trashed_at FROM notes WHERE trashed_at IS NOT NULL;
         CREATE TRIGGER IF NOT EXISTS sync_folder_new AFTER INSERT ON folders BEGIN
             INSERT INTO sync_rows (kind, id, stamp) VALUES ('folder', new.id, {folder_now})
             ON CONFLICT (kind, id) DO UPDATE SET stamp = excluded.stamp, deleted = 0;
         END;
         CREATE TRIGGER IF NOT EXISTS sync_folder_changed AFTER UPDATE ON folders
         WHEN old.name IS NOT new.name OR old.parent IS NOT new.parent OR old.position IS NOT new.position
             OR old.color IS NOT new.color OR old.icon IS NOT new.icon BEGIN
             INSERT INTO sync_rows (kind, id, stamp) VALUES ('folder', new.id, {folder_now})
             ON CONFLICT (kind, id) DO UPDATE SET stamp = excluded.stamp, deleted = 0;
         END;
         CREATE TRIGGER IF NOT EXISTS sync_folder_gone AFTER DELETE ON folders BEGIN
             INSERT INTO sync_rows (kind, id, stamp, deleted) VALUES ('folder', old.id, {folder_gone}, 1)
             ON CONFLICT (kind, id) DO UPDATE SET stamp = excluded.stamp, deleted = 1;
         END;
         CREATE TRIGGER IF NOT EXISTS sync_note_trashed AFTER UPDATE OF trashed_at ON notes
         WHEN old.trashed_at IS NOT new.trashed_at BEGIN
             INSERT INTO sync_rows (kind, id, stamp, trashed_at)
                 VALUES ('note', new.id, {note_now}, new.trashed_at)
             ON CONFLICT (kind, id) DO UPDATE SET stamp = excluded.stamp, trashed_at = excluded.trashed_at,
                 deleted = 0;
         END;
         CREATE TRIGGER IF NOT EXISTS sync_note_gone AFTER DELETE ON notes WHEN length(old.version) > 0 BEGIN
             INSERT INTO sync_rows (kind, id, stamp, deleted) VALUES ('note', old.id, {note_gone}, 1)
             ON CONFLICT (kind, id) DO UPDATE SET stamp = excluded.stamp, deleted = 1, trashed_at = NULL;
         END;
         PRAGMA user_version = 6;"
    ))?;
    tx.commit()?;
    Ok(())
}
