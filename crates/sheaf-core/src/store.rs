//! Where notes live on disk.
//!
//! One SQLite database holds every note as a snapshot plus the updates saved after it (the op log). Saving a
//! note appends only what changed since the last save, so a keystroke costs a few bytes. After
//! [`COMPACT_AFTER`] updates, or one of [`COMPACT_AT`] bytes, the log is folded into a new snapshot. A trigram FTS5
//! index of folded text (see [`crate::search`]) lets search find substrings in Arabic and English alike. Indexing a long note takes longer
//! than all the rest of a save, so an editor's save only notes that the index is behind (`search_pending`), and the
//! next search catches it up first: typing never waits for it, and a search never misses anything.
//!
//! A row of `notes` holds only what a list shows, so the library lists, sorts and counts by reading little; the
//! whole text (`note_bodies`) and the snapshot (`note_snapshots`) have tables of their own.
//!
//! Pins and folders live in the note itself (so they sync like its text); the database copies them into columns,
//! with the note's hashtags, links to other notes, to-do counts, word count and first picture, so the library can
//! list, filter, sort and count without opening notes.
//!
//! A small key/value table holds this device's settings. They don't sync.
//!
//! Attachments are files named by the BLAKE3 hash of their bytes, so the same picture is stored once. The
//! database records which notes use which attachment, and unused files can be removed.

use std::collections::HashMap;
use std::fs;
use std::path::{Path, PathBuf};
use std::sync::{Arc, Mutex, MutexGuard};
use std::time::{SystemTime, UNIX_EPOCH};

use loro::VersionVector;
use rusqlite::{Connection, OptionalExtension, Transaction, params};

use crate::details;
use crate::digest::{self, Digest};
use crate::drawing;
use crate::links;
use crate::search::{self, Highlight};
use crate::sync;
use crate::table;
use crate::{BlockKind, NoteDetails, NoteDoc, SheafError, Stroke};

/// Updates kept in the log before they are folded into a snapshot.
pub const COMPACT_AFTER: i64 = 32;

/// An update this large, in bytes, folds at once: a long note that was imported, pasted or synced in one piece opens several
/// times faster from a snapshot than from the edits that made it.
const COMPACT_AT: usize = 16 * 1024;

/// The database version this code writes, and brings older ones up to.
const SCHEMA: i64 = 11;

/// Unused attachments younger than this are kept: a picture is stored before the block that shows it.
const ATTACHMENT_GRACE_MS: i64 = 24 * 60 * 60 * 1000;

/// Statements kept prepared: about as many as the store has.
const STATEMENTS: usize = 64;
const MAX_FOLDER_NAME_CHARS: usize = 100;
/// The longest name a folder's colour or icon can have; they name entries of the app's own palette and icon set.
const MAX_FOLDER_LOOK_CHARS: usize = 32;

/// Which notes have something to look at or listen to.
const HAS_MEDIA: &str = "(n.thumbnail IS NOT NULL OR n.voice_ms > 0)";

/// What every list query selects, in the order [`summary`] reads it.
pub(crate) const SUMMARY: &str = "SELECT n.id, n.title, n.preview, n.created_at, n.updated_at, n.trashed_at, n.pinned,
     (SELECT f.id FROM folders f WHERE f.id = n.folder), n.open_todos, n.done_todos,
     (SELECT group_concat(label, char(31)) FROM (SELECT label FROM note_tags t WHERE t.note = n.rowid
      ORDER BY label COLLATE NOCASE)),
     n.thumbnail, n.word_count, n.color, n.font, n.paper, n.emoji, n.note_date, n.locked, n.remind_at,
     n.voice_ms, n.arrived_at, n.covers, n.cover_look
     FROM notes n";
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
    /// When the note went to the trash, or `None` outside it.
    pub trashed_at: Option<i64>,
    pub pinned: bool,
    /// The folder holding the note, if that folder exists on this device.
    pub folder: Option<String>,
    /// Hashtags in the note, as written, sorted.
    pub tags: Vec<String>,
    pub open_todos: u32,
    pub done_todos: u32,
    /// The attachment hash of its cover, the note's first picture, or else its first map, for a thumbnail in the list.
    pub thumbnail: Option<String>,
    /// Words in the title and text.
    pub word_count: u32,
    /// How long the note's recordings are together, in milliseconds; 0 when it has none.
    pub voice_ms: u32,
    /// When another device's edit last reached this one, by this device's clock; 0 when none has.
    pub arrived_at: i64,
    /// Its look, date, lock and reminder. A locked note has no preview, picture, recording or to-dos here.
    pub details: NoteDetails,
}

/// The order of a library list.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Default, uniffi::Enum)]
pub enum NoteSort {
    /// Most recently changed first; in the trash, most recently trashed first.
    #[default]
    Edited,
    /// Newest first.
    Created,
    /// By title, ignoring case, accents and Arabic spelling variants; notes without a title last.
    Title,
}

/// How many notes each smart view of the library holds.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct LibraryCounts {
    /// Every note outside the trash.
    pub all: u32,
    pub pinned: u32,
    /// Notes with to-dos left to tick.
    pub todos: u32,
    /// Notes in no folder this device knows.
    pub unfiled: u32,
    /// Notes with a picture, a place or a recording.
    pub pictures: u32,
    pub trash: u32,
}

/// Which notes a library list shows. Every view but [`NoteView::Trash`] leaves out trashed notes.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Enum)]
pub enum NoteView {
    All,
    Pinned,
    /// Notes in no folder (or in a folder this device doesn't know).
    Unfiled,
    /// Notes directly in one folder.
    InFolder {
        id: String,
    },
    /// Notes carrying a hashtag. Matched the way search matches, so `#Ideas` and `#ideas` are one tag.
    Tagged {
        tag: String,
    },
    /// Notes with to-dos left to tick.
    Todos,
    /// Notes with a picture, a place or a recording.
    Pictures,
    Trash,
}

/// A folder. Folders nest; `parent` is `None` at the top.
#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct Folder {
    pub id: String,
    pub name: String,
    pub parent: Option<String>,
    /// Notes directly in it, outside the trash.
    pub note_count: u32,
    /// Where it sits among the folders beside it (the same parent), from 0 at the top.
    pub position: u32,
    /// A colour from the app's folder palette, by name; `None` for the plain folder colour.
    pub color: Option<String>,
    /// An icon from the app's folder icons, by name; `None` for the plain folder.
    pub icon: Option<String>,
}

/// A hashtag in use, as most often written, with how many notes outside the trash carry it.
#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct Tag {
    pub label: String,
    pub note_count: u32,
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
        db.pragma_update(None, "temp_store", "memory")?;
        // 8 MiB of pages: a big library's list rows stay in memory between one list and the next.
        db.pragma_update(None, "cache_size", -8192)?;
        db.set_prepared_statement_cache_capacity(STATEMENTS);
        search::add_functions(&db)?;
        migrate(&mut db)?;
        Ok(Arc::new(Self {
            db: Mutex::new(db),
            attachments,
        }))
    }

    /// A new, empty note. Returns its id.
    pub fn create_note(&self) -> Result<String, SheafError> {
        let id = new_id()?;
        let mut db = self.db()?;
        let tx = db.transaction()?;
        insert_note(&tx, &id)?;
        tx.commit()?;
        Ok(id)
    }

    /// A new note made from Markdown, such as a file from another app or text shared into Sheaf. Returns its id.
    pub fn import_markdown(&self, markdown: String) -> Result<String, SheafError> {
        let id = self.create_note()?;
        self.change_note(&id, |note| note.append_markdown(markdown))?;
        Ok(id)
    }

    /// A note as Markdown.
    pub fn export_markdown(&self, id: String) -> Result<String, SheafError> {
        Ok(self.read_note(&id, random_peer()?)?.to_markdown())
    }

    /// A note as Markdown for reading in another app: see [`NoteDoc::to_shared_markdown`].
    pub fn share_markdown(&self, id: String) -> Result<String, SheafError> {
        Ok(self.read_note(&id, random_peer()?)?.to_shared_markdown())
    }

    /// Loads a note for editing. `peer` must be unique to this device and session.
    pub fn load_note(&self, id: String, peer: u64) -> Result<Arc<NoteDoc>, SheafError> {
        let note = self.read_note(&id, peer)?;
        note.track_undo()?;
        Ok(Arc::new(note))
    }

    /// Saves what changed in `note` since the last save. Returns false when there was nothing to save.
    pub fn save_note(&self, id: String, note: Arc<NoteDoc>) -> Result<bool, SheafError> {
        let mut db = self.db()?;
        let tx = db.transaction()?;
        let saved = save_changes(&tx, &self.attachments, &id, &note, Indexing::Later)?;
        tx.commit()?;
        Ok(saved)
    }

    /// Brings the search index up to the notes saved since the last search, so that search needn't. Returns how
    /// many notes it was behind.
    pub fn catch_up_search(&self) -> Result<u32, SheafError> {
        index_pending(&mut *self.db()?)
    }

    /// Empties the search index and reads every note into it again, for an index that has gone wrong. Cut
    /// short, the next search takes in what is left. Returns how many notes there are.
    pub fn rebuild_search(&self) -> Result<u32, SheafError> {
        let mut db = self.db()?;
        let tx = db.transaction()?;
        tx.execute("DELETE FROM notes_fts", [])?;
        tx.execute(
            "INSERT OR IGNORE INTO search_pending (note) SELECT rowid FROM notes",
            [],
        )?;
        tx.commit()?;
        index_pending(&mut db)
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
                insert_note(&tx, &id)?;
                NoteDoc::empty(0)?
            }
        };
        note.loro().import(&updates)?;
        let saved = save(&tx, &self.attachments, &id, &note)?;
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
            .query_row(&format!("{SUMMARY} WHERE n.id = ?1"), [&id], summary)
            .optional()?)
    }

    /// Notes, most recently changed first: the trash when `trashed` is true, everything else otherwise.
    pub fn list_notes(&self, trashed: bool) -> Result<Vec<NoteSummary>, SheafError> {
        let view = if trashed {
            NoteView::Trash
        } else {
            NoteView::All
        };
        self.list_view(view, NoteSort::Edited)
    }

    /// The notes one view of the library shows, in `sort` order. Pinned notes are not lifted to the top here.
    pub fn list_view(
        &self,
        view: NoteView,
        sort: NoteSort,
    ) -> Result<Vec<NoteSummary>, SheafError> {
        let live = "n.trashed_at IS NULL";
        let (filter, arg): (String, Option<String>) = match view {
            NoteView::All => (live.into(), None),
            NoteView::Pinned => (format!("{live} AND n.pinned = 1"), None),
            NoteView::Unfiled => (
                format!("{live} AND NOT EXISTS (SELECT 1 FROM folders f WHERE f.id = n.folder)"),
                None,
            ),
            NoteView::InFolder { id } => (format!("{live} AND n.folder = ?1"), Some(id)),
            NoteView::Tagged { tag } => (
                format!(
                    "{live} AND EXISTS (SELECT 1 FROM note_tags t WHERE t.note = n.rowid AND t.tag = ?1)"
                ),
                Some(search::fold(tag.trim_start_matches('#'))),
            ),
            NoteView::Todos => (format!("{live} AND n.open_todos > 0"), None),
            NoteView::Pictures => (format!("{live} AND {HAS_MEDIA}"), None),
            NoteView::Trash => ("n.trashed_at IS NOT NULL".into(), None),
        };
        let trash = filter.starts_with("n.trashed_at IS NOT NULL");
        let order = match sort {
            NoteSort::Edited if trash => "n.trashed_at DESC, n.rowid DESC",
            NoteSort::Created => "n.created_at DESC, n.rowid DESC",
            // Titles are sorted below, from the most recently changed, so equal titles keep that order.
            NoteSort::Edited | NoteSort::Title => "n.updated_at DESC, n.rowid DESC",
        };
        let db = self.db()?;
        let mut stmt = db.prepare_cached(&format!("{SUMMARY} WHERE {filter} ORDER BY {order}"))?;
        let mut rows: Vec<NoteSummary> = match &arg {
            Some(a) => stmt.query_map([a], summary)?.collect::<Result<_, _>>()?,
            None => stmt.query_map([], summary)?.collect::<Result<_, _>>()?,
        };
        if sort == NoteSort::Title {
            let mut keyed: Vec<(Option<String>, NoteSummary)> = rows
                .into_iter()
                .map(|n| {
                    let key = search::fold(n.title.trim());
                    ((!key.is_empty()).then_some(key), n)
                })
                .collect();
            // `None` (no title) after every title; a stable sort keeps the recency order among equals.
            keyed.sort_by(|a, b| match (&a.0, &b.0) {
                (Some(x), Some(y)) => x.cmp(y),
                (Some(_), None) => std::cmp::Ordering::Less,
                (None, Some(_)) => std::cmp::Ordering::Greater,
                (None, None) => std::cmp::Ordering::Equal,
            });
            rows = keyed.into_iter().map(|(_, n)| n).collect();
        }
        Ok(rows)
    }

    /// How many notes each smart view holds, in one query.
    pub fn library_counts(&self) -> Result<LibraryCounts, SheafError> {
        let db = self.db()?;
        let mut stmt = db.prepare_cached(&format!(
            "SELECT
                 coalesce(sum(n.trashed_at IS NULL), 0),
                 coalesce(sum(n.trashed_at IS NULL AND n.pinned = 1), 0),
                 coalesce(sum(n.trashed_at IS NULL AND n.open_todos > 0), 0),
                 coalesce(sum(n.trashed_at IS NULL
                     AND NOT EXISTS (SELECT 1 FROM folders f WHERE f.id = n.folder)), 0),
                 coalesce(sum(n.trashed_at IS NULL AND {HAS_MEDIA}), 0),
                 coalesce(sum(n.trashed_at IS NOT NULL), 0)
             FROM notes n",
        ))?;
        Ok(stmt.query_row([], |r| {
            Ok(LibraryCounts {
                all: r.get::<_, i64>(0)? as u32,
                pinned: r.get::<_, i64>(1)? as u32,
                todos: r.get::<_, i64>(2)? as u32,
                unfiled: r.get::<_, i64>(3)? as u32,
                pictures: r.get::<_, i64>(4)? as u32,
                trash: r.get::<_, i64>(5)? as u32,
            })
        })?)
    }

    /// A copy of a note: the same title, blocks and folder, not pinned, with a history of its own. Returns the
    /// copy's id.
    pub fn duplicate_note(&self, id: String) -> Result<String, SheafError> {
        let mut db = self.db()?;
        let tx = db.transaction()?;
        let original = load(&tx, rowid(&tx, &id)?, random_peer()?)?;
        let copy = NoteDoc::empty(random_peer()?)?;
        original.copy_into(&copy)?;
        let copy_id = new_id()?;
        insert_note(&tx, &copy_id)?;
        save(&tx, &self.attachments, &copy_id, &copy)?;
        tx.commit()?;
        Ok(copy_id)
    }

    /// Pins or unpins a note.
    pub fn set_pinned(&self, id: String, pinned: bool) -> Result<(), SheafError> {
        self.change_note(&id, |note| note.set_pinned(pinned))
    }

    /// Sets a note's look, date, lock and reminder.
    pub fn set_details(&self, id: String, details: NoteDetails) -> Result<(), SheafError> {
        self.change_note(&id, |note| note.set_details(details))
    }

    /// Moves a note into a folder, or out of every folder with `None`.
    pub fn move_note(&self, id: String, folder: Option<String>) -> Result<(), SheafError> {
        if let Some(f) = &folder {
            self.folder_exists(f)?;
        }
        self.change_note(&id, |note| note.set_folder(folder.clone()))
    }

    /// A new folder inside `parent` (or at the top). Returns its id.
    pub fn create_folder(
        &self,
        name: String,
        parent: Option<String>,
    ) -> Result<String, SheafError> {
        let name = folder_name(&name)?;
        if let Some(p) = &parent {
            self.folder_exists(p)?;
        }
        let id = new_id()?;
        let db = self.db()?;
        let position = next_folder_position(&db, parent.as_deref())?;
        db.execute(
            "INSERT INTO folders (id, name, parent, created_at, position) VALUES (?1, ?2, ?3, ?4, ?5)",
            params![id, name, parent, now_ms(), position],
        )?;
        Ok(id)
    }

    pub fn rename_folder(&self, id: String, name: String) -> Result<(), SheafError> {
        let name = folder_name(&name)?;
        let changed = self.db()?.execute(
            "UPDATE folders SET name = ?2 WHERE id = ?1",
            params![id, name],
        )?;
        if changed == 0 {
            return Err(unknown_folder(&id));
        }
        Ok(())
    }

    /// Moves a folder into another one, or to the top with `None`, after the folders already there. A folder
    /// can't go inside itself.
    pub fn move_folder(&self, id: String, parent: Option<String>) -> Result<(), SheafError> {
        let db = self.db()?;
        check_folder_parent(&db, &id, parent.as_deref())?;
        let current: Option<String> =
            db.query_row("SELECT parent FROM folders WHERE id = ?1", [&id], |r| {
                r.get(0)
            })?;
        if current == parent {
            return Ok(());
        }
        let position = next_folder_position(&db, parent.as_deref())?;
        db.execute(
            "UPDATE folders SET parent = ?2, position = ?3 WHERE id = ?1",
            params![id, parent, position],
        )?;
        Ok(())
    }

    /// Puts a folder inside `parent` (or at the top with `None`) at `index` among the folders there, counted
    /// without it; an index past the end puts it last. The folders beside it are renumbered so their order stays
    /// as it was. A folder can't go inside itself or inside a folder within it.
    pub fn place_folder(
        &self,
        id: String,
        parent: Option<String>,
        index: u32,
    ) -> Result<(), SheafError> {
        let mut db = self.db()?;
        let tx = db.transaction()?;
        check_folder_parent(&tx, &id, parent.as_deref())?;
        let mut siblings: Vec<String> = tx
            .prepare(
                "SELECT id FROM folders WHERE parent IS ?1 AND id != ?2
                 ORDER BY position, name COLLATE NOCASE, created_at",
            )?
            .query_map(params![parent, id], |r| r.get(0))?
            .collect::<Result<_, _>>()?;
        let at = (index as usize).min(siblings.len());
        siblings.insert(at, id.clone());
        tx.execute(
            "UPDATE folders SET parent = ?2 WHERE id = ?1",
            params![id, parent],
        )?;
        {
            let mut set = tx.prepare("UPDATE folders SET position = ?2 WHERE id = ?1")?;
            for (position, folder) in siblings.iter().enumerate() {
                set.execute(params![folder, position as i64])?;
            }
        }
        tx.commit()?;
        Ok(())
    }

    /// Sets a folder's colour and icon, each by its name in the app's own set; `None` clears it.
    pub fn set_folder_look(
        &self,
        id: String,
        color: Option<String>,
        icon: Option<String>,
    ) -> Result<(), SheafError> {
        let color = folder_look(color)?;
        let icon = folder_look(icon)?;
        let changed = self.db()?.execute(
            "UPDATE folders SET color = ?2, icon = ?3 WHERE id = ?1",
            params![id, color, icon],
        )?;
        if changed == 0 {
            return Err(unknown_folder(&id));
        }
        Ok(())
    }

    /// Deletes a folder. Its notes and folders move up into its parent; no note is deleted. The folders inside it
    /// take its place among the folders beside it, in their own order, and the whole row is renumbered.
    pub fn delete_folder(&self, id: String) -> Result<(), SheafError> {
        let mut db = self.db()?;
        let tx = db.transaction()?;
        let parent: Option<String> = tx
            .query_row("SELECT parent FROM folders WHERE id = ?1", [&id], |r| {
                r.get(0)
            })
            .optional()?
            .ok_or_else(|| unknown_folder(&id))?;
        let ordered = |parent: Option<&str>| -> Result<Vec<String>, SheafError> {
            Ok(tx
                .prepare(
                    "SELECT id FROM folders WHERE parent IS ?1
                     ORDER BY position, name COLLATE NOCASE, created_at",
                )?
                .query_map([parent], |r| r.get(0))?
                .collect::<Result<_, _>>()?)
        };
        let children = ordered(Some(&id))?;
        let mut siblings = ordered(parent.as_deref())?;
        let at = siblings
            .iter()
            .position(|f| *f == id)
            .unwrap_or(siblings.len());
        siblings.splice(at..(at + 1).min(siblings.len()), children);
        {
            let mut set =
                tx.prepare("UPDATE folders SET parent = ?2, position = ?3 WHERE id = ?1")?;
            for (position, folder) in siblings.iter().enumerate() {
                set.execute(params![folder, parent, position as i64])?;
            }
        }
        let notes: Vec<(i64, String)> = tx
            .prepare("SELECT rowid, id FROM notes WHERE folder = ?1")?
            .query_map([&id], |r| Ok((r.get(0)?, r.get(1)?)))?
            .collect::<Result<_, _>>()?;
        for (rowid, note_id) in notes {
            let note = load(&tx, rowid, random_peer()?)?;
            note.set_folder(parent.clone())?;
            save(&tx, &self.attachments, &note_id, &note)?;
        }
        tx.execute("DELETE FROM folders WHERE id = ?1", [&id])?;
        tx.commit()?;
        Ok(())
    }

    /// Every folder, in the order it was placed among the folders beside it (then by name), with how many
    /// notes each holds directly.
    pub fn list_folders(&self) -> Result<Vec<Folder>, SheafError> {
        let db = self.db()?;
        let mut stmt = db.prepare_cached(
            "SELECT f.id, f.name, f.parent,
                 (SELECT count(*) FROM notes n WHERE n.folder = f.id AND n.trashed_at IS NULL),
                 f.position, f.color, f.icon
             FROM folders f ORDER BY f.position, f.name COLLATE NOCASE, f.created_at",
        )?;
        let rows = stmt.query_map([], |r| {
            Ok(Folder {
                id: r.get(0)?,
                name: r.get(1)?,
                parent: r.get(2)?,
                note_count: r.get::<_, i64>(3)? as u32,
                position: r.get::<_, i64>(4)?.max(0) as u32,
                color: r.get(5)?,
                icon: r.get(6)?,
            })
        })?;
        Ok(rows.collect::<Result<_, _>>()?)
    }

    /// Hashtags used by notes outside the trash, most used first.
    pub fn list_tags(&self) -> Result<Vec<Tag>, SheafError> {
        let db = self.db()?;
        let mut stmt = db.prepare_cached(
            "SELECT t.tag, t.label, count(*) FROM note_tags t JOIN notes n ON n.rowid = t.note
             WHERE n.trashed_at IS NULL GROUP BY t.tag, t.label",
        )?;
        let rows: Vec<(String, String, i64)> = stmt
            .query_map([], |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?)))?
            .collect::<Result<_, _>>()?;
        // One entry per folded tag, labelled with its most common spelling.
        let mut tags: Vec<(String, String, i64, i64)> = Vec::new();
        for (key, label, count) in rows {
            match tags.iter_mut().find(|t| t.0 == key) {
                Some(t) => {
                    t.3 += count;
                    if count > t.2 {
                        t.1 = label;
                        t.2 = count;
                    }
                }
                None => tags.push((key, label, count, count)),
            }
        }
        tags.sort_by(|a, b| {
            b.3.cmp(&a.3)
                .then_with(|| a.1.to_lowercase().cmp(&b.1.to_lowercase()))
        });
        Ok(tags
            .into_iter()
            .map(|(_, label, _, total)| Tag {
                label,
                note_count: total as u32,
            })
            .collect())
    }

    /// Notes outside the trash whose title or text contains every word of `query`, best match first.
    pub fn search(&self, query: String, limit: u32) -> Result<Vec<SearchHit>, SheafError> {
        let terms = search::query_terms(&query);
        if terms.is_empty() {
            return Ok(Vec::new());
        }
        let mut db = self.db()?;
        index_pending(&mut db)?;
        // Trigrams need three characters; shorter words are looked for in the same folded text, note by note.
        let (long, short): (Vec<&String>, Vec<&String>) =
            terms.iter().partition(|t| t.chars().count() >= 3);
        let mut args: Vec<String> = Vec::new();
        let mut sql = String::from(if long.is_empty() {
            // From the newest note back, so a word many notes hold is found without looking through them all.
            "SELECT n.rowid FROM notes n CROSS JOIN notes_fts f ON f.rowid = n.rowid
             WHERE n.trashed_at IS NULL"
        } else {
            let phrases: Vec<String> = long
                .iter()
                .map(|t| format!("\"{}\"", t.replace('"', "\"\"")))
                .collect();
            args.push(phrases.join(" "));
            "SELECT n.rowid FROM notes_fts f CROSS JOIN notes n ON n.rowid = f.rowid
             WHERE notes_fts MATCH ? AND n.trashed_at IS NULL"
        });
        for term in &short {
            sql.push_str(" AND (holds(f.title, ?) OR holds(f.body, ?))");
            args.push(term.to_string());
            args.push(term.to_string());
        }
        sql.push_str(if long.is_empty() {
            " ORDER BY n.updated_at DESC"
        } else {
            " ORDER BY bm25(notes_fts, 4.0, 1.0), n.updated_at DESC"
        });
        sql.push_str(" LIMIT ");
        sql.push_str(&limit.max(1).to_string());
        // Only the notes that made it are read whole, for their excerpts.
        let found: Vec<i64> = db
            .prepare_cached(&sql)?
            .query_map(rusqlite::params_from_iter(args.iter()), |r| r.get(0))?
            .collect::<Result<_, _>>()?;
        let mut read = db.prepare_cached(
            "SELECT n.id, n.title, coalesce(b.body, ''), n.updated_at
             FROM notes n LEFT JOIN note_bodies b ON b.note = n.rowid WHERE n.rowid = ?1",
        )?;
        let mut hits = Vec::with_capacity(found.len());
        for rowid in found {
            hits.push(read.query_row([rowid], |r| {
                let title: String = r.get(1)?;
                // A window wider than the title keeps it whole, so the marks line up with the full title.
                let (_, title_highlights) = search::snippet(&title, &terms, usize::MAX / 4);
                let (snippet, snippet_highlights) =
                    search::snippet(r.get_ref(2)?.as_str()?, &terms, SNIPPET_CHARS);
                Ok(SearchHit {
                    id: r.get(0)?,
                    title,
                    title_highlights,
                    snippet,
                    snippet_highlights,
                    updated_at: r.get(3)?,
                })
            })?);
        }
        Ok(hits)
    }

    /// Moves a note to the trash. A note already there keeps the time it went, so trashing it again (an editor
    /// and the list both sending it) never restarts its retention.
    pub fn trash_note(&self, id: String) -> Result<(), SheafError> {
        let changed = self.db()?.execute(
            "UPDATE notes SET trashed_at = coalesce(trashed_at, ?2) WHERE id = ?1",
            params![id, now_ms()],
        )?;
        if changed == 0 {
            return Err(unknown_note(&id));
        }
        Ok(())
    }

    pub fn restore_note(&self, id: String) -> Result<(), SheafError> {
        let changed = self
            .db()?
            .execute("UPDATE notes SET trashed_at = NULL WHERE id = ?1", [&id])?;
        if changed == 0 {
            return Err(unknown_note(&id));
        }
        Ok(())
    }

    /// Removes a note and its history for good.
    pub fn delete_note(&self, id: String) -> Result<(), SheafError> {
        let mut db = self.db()?;
        let tx = db.transaction()?;
        if !delete_row(&tx, &id)? {
            return Err(unknown_note(&id));
        }
        tx.commit()?;
        Ok(())
    }

    /// Lets go of a note left with nothing in it. One no other device can have is deleted for good; one that was
    /// sent somewhere goes to the trash, since someone may be writing in it there. Returns whether it was deleted.
    pub fn discard_note(&self, id: String) -> Result<bool, SheafError> {
        let mut db = self.db()?;
        let tx = db.transaction()?;
        let shared = sync::is_shared(&tx, &id)?;
        let found = if shared {
            tx.execute(
                "UPDATE notes SET trashed_at = coalesce(trashed_at, ?2) WHERE id = ?1",
                params![id, now_ms()],
            )? > 0
        } else {
            delete_row(&tx, &id)?
        };
        if !found {
            return Err(unknown_note(&id));
        }
        tx.commit()?;
        Ok(!shared)
    }

    /// Deletes for good every note trashed before `older_than_ms` (milliseconds since the Unix epoch), as
    /// [`NoteStore::delete_note`] does. Returns how many. A note another device trashed counts from when this device
    /// heard of it, so one with its clock set wrong can't have it deleted here on arrival.
    pub fn purge_trash(&self, older_than_ms: i64) -> Result<u32, SheafError> {
        let mut db = self.db()?;
        let tx = db.transaction()?;
        let due = "trashed_at IS NOT NULL AND trashed_at < ?1 AND NOT EXISTS
                 (SELECT 1 FROM sync_rows s WHERE s.kind = 'note' AND s.id = notes.id AND s.heard_at >= ?1)";
        tx.execute(
            &format!("DELETE FROM notes_fts WHERE rowid IN (SELECT rowid FROM notes WHERE {due})"),
            [older_than_ms],
        )?;
        // Updates, tags, links and attachment uses go with each note (ON DELETE CASCADE).
        let purged = tx.execute(&format!("DELETE FROM notes WHERE {due}"), [older_than_ms])?;
        tx.commit()?;
        Ok(purged as u32)
    }

    /// Deletes for good the notes left with nothing in them, such as one made with + just before the app was
    /// stopped: no title, no text in any block, no divider or picture, outside the trash, and made before
    /// `created_before_ms`. A pin alone is not content: a note made with + in the pinned view and never written
    /// in goes too. Notes in `keep` (open in an editor) stay, and so does a note that can't be read. Returns the
    /// ids deleted.
    ///
    /// Nobody asked for these to go, so other devices are not told: a note one of them has meanwhile written in
    /// comes back from there. One emptied here stays until the devices it was sent to have heard of that.
    pub fn remove_empty_notes(
        &self,
        created_before_ms: i64,
        keep: Vec<String>,
    ) -> Result<Vec<String>, SheafError> {
        let mut db = self.db()?;
        let tx = db.transaction()?;
        // The stored columns narrow it down; the note itself has the last word.
        let candidates: Vec<(i64, String)> = tx
            .prepare(
                "SELECT n.rowid, n.id FROM notes n
                 WHERE n.trashed_at IS NULL AND n.created_at < ?1
                   AND trim(n.title, ' ' || char(9) || char(10) || char(13)) = ''
                   AND n.preview = ''
                   AND NOT EXISTS (SELECT 1 FROM note_attachments a WHERE a.note = n.rowid)",
            )?
            .query_map([created_before_ms], |r| Ok((r.get(0)?, r.get(1)?)))?
            .collect::<Result<_, _>>()?;
        let mut removed = Vec::new();
        for (rowid, id) in candidates {
            if keep.contains(&id) {
                continue;
            }
            // A note that can't be read is kept: it may hold more than its columns show.
            let Ok(note) = load(&tx, rowid, 0) else {
                continue;
            };
            let empty = note.title().trim().is_empty()
                && note.blocks().iter().all(|b| {
                    b.ink.is_empty()
                        && match &b.kind {
                            BlockKind::Divider
                            | BlockKind::Image { .. }
                            | BlockKind::Place { .. }
                            | BlockKind::Audio { .. } => false,
                            // A drawing with nothing on it is as empty as a line with no words.
                            BlockKind::Drawing { strokes } => strokes.is_empty(),
                            BlockKind::Table { rows, .. } => table::is_blank(rows),
                            _ => b.spans.iter().all(|s| s.text.trim().is_empty()),
                        }
                });
            if !empty || !sync::all_sent(&tx, &id, &note)? {
                continue;
            }
            delete_row(&tx, &id)?;
            sync::forget_deletion(&tx, &id)?;
            removed.push(id);
        }
        tx.commit()?;
        Ok(removed)
    }

    /// One of this device's settings, or `None` when it was never set.
    pub fn get_setting(&self, key: String) -> Result<Option<String>, SheafError> {
        Ok(self
            .db()?
            .prepare_cached("SELECT value FROM settings WHERE key = ?1")?
            .query_row([key], |r| r.get(0))
            .optional()?)
    }

    pub fn set_setting(&self, key: String, value: String) -> Result<(), SheafError> {
        self.set_settings(HashMap::from([(key, value)]))
    }

    /// Sets several settings at once: all of them are stored, or none.
    pub fn set_settings(&self, values: HashMap<String, String>) -> Result<(), SheafError> {
        let mut db = self.db()?;
        let tx = db.transaction()?;
        {
            let mut stmt = tx.prepare_cached(
                "INSERT INTO settings (key, value) VALUES (?1, ?2)
                 ON CONFLICT (key) DO UPDATE SET value = excluded.value",
            )?;
            for (key, value) in &values {
                if key.is_empty() {
                    return Err(SheafError::invalid("a setting needs a key"));
                }
                stmt.execute(params![key, value])?;
            }
        }
        tx.commit()?;
        Ok(())
    }

    /// Every setting stored on this device.
    pub fn all_settings(&self) -> Result<HashMap<String, String>, SheafError> {
        let db = self.db()?;
        let mut stmt = db.prepare_cached("SELECT key, value FROM settings")?;
        let rows = stmt.query_map([], |r| Ok((r.get(0)?, r.get(1)?)))?;
        Ok(rows.collect::<Result<_, _>>()?)
    }

    /// Stores an attachment and returns its hash, which an image block keeps.
    pub fn put_attachment(&self, bytes: Vec<u8>, mime: String) -> Result<String, SheafError> {
        let hash = blake3::hash(&bytes).to_hex().to_string();
        write_attachment(&self.attachment_file(&hash), &bytes)?;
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
    pub(crate) fn db(&self) -> Result<MutexGuard<'_, Connection>, SheafError> {
        self.db.lock().map_err(|_| SheafError::Storage {
            reason: "the store is unusable after an earlier crash".into(),
        })
    }

    pub(crate) fn attachments_dir(&self) -> &Path {
        &self.attachments
    }

    pub(crate) fn attachment_file(&self, hash: &str) -> PathBuf {
        attachment_file(&self.attachments, hash)
    }

    /// Loads a note. The store is held only while its rows are read: putting a long note together takes far longer, and
    /// whatever else asks meanwhile, such as the list on the screen, needn't wait for it.
    fn read_note(&self, id: &str, peer: u64) -> Result<NoteDoc, SheafError> {
        let stored = {
            let db = self.db()?;
            let rowid = rowid(&db, id)?;
            stored(&db, rowid)?
        };
        stored.note(peer)
    }

    /// Loads a note with a fresh peer id, applies `change` and saves, all in one transaction.
    fn change_note(
        &self,
        id: &str,
        change: impl FnOnce(&NoteDoc) -> Result<(), SheafError>,
    ) -> Result<(), SheafError> {
        let mut db = self.db()?;
        let tx = db.transaction()?;
        let rowid = rowid(&tx, id)?;
        let note = load(&tx, rowid, random_peer()?)?;
        change(&note)?;
        save(&tx, &self.attachments, id, &note)?;
        tx.commit()?;
        Ok(())
    }

    fn folder_exists(&self, id: &str) -> Result<(), SheafError> {
        self.db()?
            .query_row("SELECT 1 FROM folders WHERE id = ?1", [id], |_| Ok(()))
            .optional()?
            .ok_or_else(|| unknown_folder(id))
    }
}

fn migrate(db: &mut Connection) -> Result<(), SheafError> {
    let version: i64 = db.pragma_query_value(None, "user_version", |r| r.get(0))?;
    if version == SCHEMA {
        return Ok(());
    }
    if version < 1 {
        let tx = db.transaction()?;
        tx.execute_batch(
            "CREATE TABLE notes (
                 rowid INTEGER PRIMARY KEY,
                 id TEXT NOT NULL UNIQUE,
                 title TEXT NOT NULL DEFAULT '',
                 created_at INTEGER NOT NULL,
                 updated_at INTEGER NOT NULL,
                 trashed_at INTEGER,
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
    // Before the others: they read notes, which are read from where this puts them.
    if version < 8 {
        migrate_slim_rows(db)?;
    }
    if version < 2 {
        let tx = db.transaction()?;
        tx.execute_batch(
            "ALTER TABLE notes ADD COLUMN pinned INTEGER NOT NULL DEFAULT 0;
             ALTER TABLE notes ADD COLUMN folder TEXT;
             ALTER TABLE notes ADD COLUMN open_todos INTEGER NOT NULL DEFAULT 0;
             ALTER TABLE notes ADD COLUMN done_todos INTEGER NOT NULL DEFAULT 0;
             CREATE INDEX notes_by_folder ON notes (folder);
             CREATE TABLE folders (
                 id TEXT PRIMARY KEY,
                 name TEXT NOT NULL,
                 parent TEXT,
                 created_at INTEGER NOT NULL
             );
             CREATE TABLE note_tags (
                 note INTEGER NOT NULL REFERENCES notes (rowid) ON DELETE CASCADE,
                 tag TEXT NOT NULL,
                 label TEXT NOT NULL,
                 PRIMARY KEY (note, tag)
             ) WITHOUT ROWID;
             CREATE INDEX note_tags_by_tag ON note_tags (tag);",
        )?;
        // Notes saved before this version have hashtags and to-dos to index.
        let rowids: Vec<i64> = tx
            .prepare("SELECT rowid FROM notes")?
            .query_map([], |r| r.get(0))?
            .collect::<Result<_, _>>()?;
        for rowid in rowids {
            if let Some(note) = load_for_migration(&tx, rowid)? {
                index_organization(&tx, rowid, &Digest::of(&note))?;
            }
        }
        tx.execute_batch("PRAGMA user_version = 2;")?;
        tx.commit()?;
    }
    if version < 3 {
        let tx = db.transaction()?;
        tx.execute_batch(
            "ALTER TABLE notes ADD COLUMN thumbnail TEXT;
             ALTER TABLE notes ADD COLUMN word_count INTEGER NOT NULL DEFAULT 0;
             CREATE INDEX notes_by_creation ON notes (trashed_at, created_at);
             CREATE TABLE settings (
                 key TEXT PRIMARY KEY,
                 value TEXT NOT NULL
             ) WITHOUT ROWID;",
        )?;
        // Notes saved before this version have words to count and pictures to find.
        let rowids: Vec<i64> = tx
            .prepare("SELECT rowid FROM notes")?
            .query_map([], |r| r.get(0))?
            .collect::<Result<_, _>>()?;
        for rowid in rowids {
            if let Some(note) = load_for_migration(&tx, rowid)? {
                let digest = Digest::of(&note);
                tx.execute(
                    "UPDATE notes SET word_count = ?2, thumbnail = ?3 WHERE rowid = ?1",
                    params![rowid, digest.words, digest.thumbnail()],
                )?;
            }
        }
        tx.execute_batch("PRAGMA user_version = 3;")?;
        tx.commit()?;
    }
    if version < 4 {
        migrate_folder_order_and_looks(db)?;
    }
    if version < 5 {
        links::migrate(db)?;
    }
    if version < 6 {
        sync::migrate(db)?;
    }
    if version < 7 {
        sync::migrate_heard(db)?;
    }
    if version < 9 {
        migrate_media(db)?;
    }
    if version < 10 {
        migrate_covers(db)?;
    }
    if version < 11 {
        migrate_todo_counts(db)?;
    }
    db.pragma_update(None, "user_version", SCHEMA)?;
    // What the migrations wrote is folded into the database now, rather than left in a log that size for good.
    db.query_row("PRAGMA wal_checkpoint(TRUNCATE)", [], |_| Ok(()))?;
    Ok(())
}

/// Version 11: a to-do with nothing written in it no longer counts, so the notes with to-dos are counted again.
fn migrate_todo_counts(db: &mut Connection) -> Result<(), SheafError> {
    let tx = db.transaction()?;
    let rowids: Vec<i64> = tx
        .prepare("SELECT rowid FROM notes WHERE open_todos + done_todos > 0")?
        .query_map([], |r| r.get(0))?
        .collect::<Result<_, _>>()?;
    for rowid in rowids {
        if let Some(note) = load_for_migration(&tx, rowid)? {
            let digest = Digest::of(&note);
            tx.prepare_cached(
                "UPDATE notes SET open_todos = ?2, done_todos = ?3 WHERE rowid = ?1",
            )?
            .execute(params![rowid, digest.open_todos, digest.done_todos])?;
        }
    }
    tx.commit()?;
    Ok(())
}

/// Version 10: what is on a note's cover. As with version 9, a device that had covers may have sent some already, and
/// their files are still to be asked for.
fn migrate_covers(db: &mut Connection) -> Result<(), SheafError> {
    let tx = db.transaction()?;
    for column in ["covers", "cover_look"] {
        if !has_column(&tx, "notes", column)? {
            tx.execute_batch(&format!("ALTER TABLE notes ADD COLUMN {column} TEXT;"))?;
        }
    }
    let synced: Vec<i64> = tx
        .prepare("SELECT rowid FROM notes WHERE id IN (SELECT note FROM sync_sent)")?
        .query_map([], |r| r.get(0))?
        .collect::<Result<_, _>>()?;
    for rowid in synced {
        let Some(note) = load_for_migration(&tx, rowid)? else {
            continue;
        };
        let details = note.details();
        let Some(first) = details.covers.first() else {
            continue;
        };
        tx.execute(
            "UPDATE notes SET covers = ?2, cover_look = ?3, thumbnail = ?4 WHERE rowid = ?1",
            params![
                rowid,
                details::write_covers(&details.covers),
                details.cover_look,
                (!details.locked).then_some(first)
            ],
        )?;
        for hash in &details.covers {
            tx.execute(
                "INSERT OR IGNORE INTO note_attachments (note, hash) VALUES (?1, ?2)",
                params![rowid, hash],
            )?;
        }
    }
    tx.commit()?;
    Ok(())
}

/// Version 9: how long a note speaks, and when another device's edit last came in. No earlier version could record or
/// add a place, but one that syncs may have been sent such a note by a device that could. What that version made of it
/// is put right here: otherwise its files would be asked for only once someone edits it.
fn migrate_media(db: &mut Connection) -> Result<(), SheafError> {
    let tx = db.transaction()?;
    for column in ["voice_ms", "arrived_at"] {
        if !has_column(&tx, "notes", column)? {
            tx.execute_batch(&format!(
                "ALTER TABLE notes ADD COLUMN {column} INTEGER NOT NULL DEFAULT 0;"
            ))?;
        }
    }
    let synced: Vec<i64> = tx
        .prepare("SELECT rowid FROM notes WHERE id IN (SELECT note FROM sync_sent)")?
        .query_map([], |r| r.get(0))?
        .collect::<Result<_, _>>()?;
    for rowid in synced {
        let Some(note) = load_for_migration(&tx, rowid)? else {
            continue;
        };
        let digest = Digest::of(&note);
        tx.prepare_cached(
            "UPDATE notes SET voice_ms = ?2, thumbnail = ?3, word_count = ?4, preview = ?5 WHERE rowid = ?1",
        )?
        .execute(params![
            rowid,
            digest.voice_ms,
            digest.thumbnail(),
            digest.words,
            digest::preview(&digest.body)
        ])?;
        for hash in &digest.attachments {
            tx.prepare_cached(
                "INSERT OR IGNORE INTO note_attachments (note, hash) VALUES (?1, ?2)",
            )?
            .execute(params![rowid, hash])?;
        }
        let changed = tx
            .prepare_cached("UPDATE note_bodies SET body = ?2 WHERE note = ?1 AND body != ?2")?
            .execute(params![rowid, digest.body])?;
        if changed > 0 {
            tx.prepare_cached("INSERT OR IGNORE INTO search_pending (note) VALUES (?1)")?
                .execute([rowid])?;
        }
    }
    tx.commit()?;
    Ok(())
}

/// Version 8: a note's whole text and its snapshot leave its row for tables of their own, and the row keeps the
/// preview a list shows. A list used to read every note's text and step over every snapshot to reach the columns
/// after them. All of it happens or none, and a database that has been through it is left as it is.
fn migrate_slim_rows(db: &mut Connection) -> Result<(), SheafError> {
    let tx = db.transaction()?;
    tx.execute_batch(
        "CREATE TABLE IF NOT EXISTS note_bodies (
             note INTEGER PRIMARY KEY REFERENCES notes (rowid) ON DELETE CASCADE,
             body TEXT NOT NULL
         );
         CREATE TABLE IF NOT EXISTS note_snapshots (
             note INTEGER PRIMARY KEY REFERENCES notes (rowid) ON DELETE CASCADE,
             data BLOB NOT NULL
         );
         CREATE TABLE IF NOT EXISTS search_pending (
             note INTEGER PRIMARY KEY REFERENCES notes (rowid) ON DELETE CASCADE
         );",
    )?;
    if !has_column(&tx, "notes", "preview")? {
        tx.execute_batch("ALTER TABLE notes ADD COLUMN preview TEXT NOT NULL DEFAULT '';")?;
    }
    if has_column(&tx, "notes", "body")? {
        tx.execute_batch(
            "INSERT OR REPLACE INTO note_bodies (note, body) SELECT rowid, body FROM notes WHERE body != '';
             ALTER TABLE notes DROP COLUMN body;",
        )?;
        let mut set = tx.prepare("UPDATE notes SET preview = ?2 WHERE rowid = ?1")?;
        let mut bodies = tx.prepare("SELECT note, body FROM note_bodies")?;
        let mut rows = bodies.query([])?;
        while let Some(row) = rows.next()? {
            set.execute(params![
                row.get::<_, i64>(0)?,
                digest::preview(&row.get::<_, String>(1)?)
            ])?;
        }
    }
    if has_column(&tx, "notes", "snapshot")? {
        tx.execute_batch(
            "INSERT OR REPLACE INTO note_snapshots (note, data)
                 SELECT rowid, snapshot FROM notes WHERE snapshot IS NOT NULL;
             ALTER TABLE notes DROP COLUMN snapshot;",
        )?;
    }
    tx.commit()?;
    Ok(())
}

/// Version 4: folders keep the order they are placed in (starting from their order by name) and may carry a
/// colour and an icon. Columns already there are kept, so a database part-way through is finished, not broken.
fn migrate_folder_order_and_looks(db: &mut Connection) -> Result<(), SheafError> {
    let tx = db.transaction()?;
    for (column, kind) in [
        ("position", "INTEGER NOT NULL DEFAULT 0"),
        ("color", "TEXT"),
        ("icon", "TEXT"),
    ] {
        if !has_column(&tx, "folders", column)? {
            tx.execute_batch(&format!("ALTER TABLE folders ADD COLUMN {column} {kind};"))?;
        }
    }
    tx.execute_batch(
        "WITH ranked AS (
             SELECT id, row_number() OVER (
                 PARTITION BY parent ORDER BY name COLLATE NOCASE, created_at, id) - 1 AS at
             FROM folders)
         UPDATE folders SET position = (SELECT at FROM ranked WHERE ranked.id = folders.id);
         CREATE INDEX IF NOT EXISTS folders_by_parent ON folders (parent, position);
         PRAGMA user_version = 4;",
    )?;
    tx.commit()?;
    Ok(())
}

pub(crate) fn has_column(db: &Connection, table: &str, column: &str) -> Result<bool, SheafError> {
    let mut stmt = db.prepare(&format!("PRAGMA table_info({table})"))?;
    let names: Vec<String> = stmt
        .query_map([], |r| r.get::<_, String>(1))?
        .collect::<Result<_, _>>()?;
    Ok(names.iter().any(|n| n == column))
}

/// The position after the last folder inside `parent` (or at the top).
pub(crate) fn next_folder_position(
    db: &Connection,
    parent: Option<&str>,
) -> Result<i64, SheafError> {
    Ok(db.query_row(
        "SELECT coalesce(max(position) + 1, 0) FROM folders WHERE parent IS ?1",
        [parent],
        |r| r.get(0),
    )?)
}

/// Checks that folder `id` exists and may go inside `parent`: that exists too, and isn't `id` or inside it.
fn check_folder_parent(db: &Connection, id: &str, parent: Option<&str>) -> Result<(), SheafError> {
    let exists = |f: &str| -> Result<(), SheafError> {
        db.query_row("SELECT 1 FROM folders WHERE id = ?1", [f], |_| Ok(()))
            .optional()?
            .ok_or_else(|| unknown_folder(f))
    };
    exists(id)?;
    if let Some(target) = parent {
        exists(target)?;
        // Walk up from the target; meeting `id` means the move would make a loop.
        let mut at = Some(target.to_string());
        while let Some(current) = at {
            if current == id {
                return Err(SheafError::invalid("a folder can't go inside itself"));
            }
            at = db
                .query_row(
                    "SELECT parent FROM folders WHERE id = ?1",
                    [&current],
                    |r| r.get::<_, Option<String>>(0),
                )
                .optional()?
                .flatten();
        }
    }
    Ok(())
}

/// A folder colour or icon name: trimmed, blank for none, short, and plain letters, digits, `-` and `_`.
pub(crate) fn folder_look(name: Option<String>) -> Result<Option<String>, SheafError> {
    let Some(name) = name.map(|n| n.trim().to_string()).filter(|n| !n.is_empty()) else {
        return Ok(None);
    };
    if name.chars().count() > MAX_FOLDER_LOOK_CHARS
        || !name
            .chars()
            .all(|c| c.is_ascii_alphanumeric() || c == '-' || c == '_')
    {
        return Err(SheafError::invalid(format!(
            "{name:?} is not a folder colour or icon name"
        )));
    }
    Ok(Some(name))
}

/// A stored note for a migration to index, or `None` when its saved history can't be read: one damaged note
/// keeps its columns' defaults (no tags, no words, no picture) rather than stopping the store from opening.
/// The note itself is left as it is. Only its id is reported, never what it says. A failing database still fails.
pub(crate) fn load_for_migration(
    tx: &Transaction,
    rowid: i64,
) -> Result<Option<NoteDoc>, SheafError> {
    match load(tx, rowid, 0) {
        Ok(note) => Ok(Some(note)),
        Err(SheafError::Engine { .. }) => {
            let id: String =
                tx.query_row("SELECT id FROM notes WHERE rowid = ?1", [rowid], |r| {
                    r.get(0)
                })?;
            eprintln!("sheaf: note {id} could not be read while upgrading the store; skipped");
            Ok(None)
        }
        Err(e) => Err(e),
    }
}

/// Adds the rows of a new, empty note.
pub(crate) fn insert_note(tx: &Transaction, id: &str) -> Result<(), SheafError> {
    tx.execute(
        "INSERT INTO notes (id, created_at, updated_at) VALUES (?1, ?2, ?2)",
        params![id, now_ms()],
    )?;
    tx.execute(
        "INSERT INTO notes_fts (rowid, title, body) VALUES (last_insert_rowid(), '', '')",
        [],
    )?;
    Ok(())
}

/// Copies a note's pin, folder, hashtags and to-do counts into the columns the library filters on, as version 2 has
/// them.
fn index_organization(tx: &Connection, rowid: i64, note: &Digest) -> Result<(), SheafError> {
    tx.execute(
        "UPDATE notes SET pinned = ?2, folder = ?3, open_todos = ?4, done_todos = ?5 WHERE rowid = ?1",
        params![rowid, note.pinned, note.folder, note.open_todos, note.done_todos],
    )?;
    index_tags(tx, rowid, &note.tags)
}

fn index_tags(tx: &Connection, rowid: i64, tags: &[(String, String)]) -> Result<(), SheafError> {
    tx.prepare_cached("DELETE FROM note_tags WHERE note = ?1")?
        .execute([rowid])?;
    let mut insert = tx
        .prepare_cached("INSERT OR IGNORE INTO note_tags (note, tag, label) VALUES (?1, ?2, ?3)")?;
    for (tag, label) in tags {
        insert.execute(params![rowid, tag, label])?;
    }
    Ok(())
}

/// Puts a note's folded text in the search index in place of what was there.
fn index_text(tx: &Connection, rowid: i64, title: &str, body: &str) -> Result<(), SheafError> {
    tx.prepare_cached("DELETE FROM notes_fts WHERE rowid = ?1")?
        .execute([rowid])?;
    tx.prepare_cached("INSERT INTO notes_fts (rowid, title, body) VALUES (?1, ?2, ?3)")?
        .execute(params![rowid, title, body])?;
    tx.prepare_cached("DELETE FROM search_pending WHERE note = ?1")?
        .execute([rowid])?;
    Ok(())
}

/// Indexes the notes an editor saved since the index was last looked at. Returns how many there were.
fn index_pending(db: &mut Connection) -> Result<u32, SheafError> {
    let behind: Vec<i64> = db
        .prepare_cached("SELECT note FROM search_pending")?
        .query_map([], |r| r.get(0))?
        .collect::<Result<_, _>>()?;
    if behind.is_empty() {
        return Ok(0);
    }
    let tx = db.transaction()?;
    for rowid in &behind {
        let (title, body) = tx
            .prepare_cached(
                "SELECT n.title, coalesce(b.body, '') FROM notes n
                 LEFT JOIN note_bodies b ON b.note = n.rowid WHERE n.rowid = ?1",
            )?
            .query_row([rowid], |r| {
                Ok((
                    search::fold(r.get_ref(0)?.as_str()?),
                    search::fold(r.get_ref(1)?.as_str()?),
                ))
            })?;
        index_text(&tx, *rowid, &title, &body)?;
    }
    tx.commit()?;
    Ok(behind.len() as u32)
}

pub(crate) fn load(db: &Connection, rowid: i64, peer: u64) -> Result<NoteDoc, SheafError> {
    stored(db, rowid)?.note(peer)
}

/// A note as the store keeps it.
struct Stored {
    snapshot: Option<Vec<u8>>,
    updates: Vec<Vec<u8>>,
}

fn stored(db: &Connection, rowid: i64) -> Result<Stored, SheafError> {
    let snapshot = db
        .prepare_cached("SELECT data FROM note_snapshots WHERE note = ?1")?
        .query_row([rowid], |r| r.get(0))
        .optional()?;
    let updates = db
        .prepare_cached("SELECT data FROM updates WHERE note = ?1 ORDER BY seq")?
        .query_map([rowid], |r| r.get(0))?
        .collect::<Result<_, _>>()?;
    Ok(Stored { snapshot, updates })
}

impl Stored {
    fn note(self, peer: u64) -> Result<NoteDoc, SheafError> {
        let note = NoteDoc::empty(peer)?;
        if let Some(snapshot) = self.snapshot {
            note.loro().import(&snapshot)?;
        }
        if !self.updates.is_empty() {
            note.loro().import_batch(&self.updates)?;
        }
        Ok(note)
    }
}

/// When a save brings the search index up to the note.
#[derive(Clone, Copy, PartialEq, Eq)]
enum Indexing {
    /// In the same transaction, for notes that arrive many at a time: none of them waits for a search.
    Now,
    /// Before the next search, for an editor, which saves the same note again and again as it is typed in.
    Later,
}

/// Saves what changed in `note`, and indexes it for search. False when there was nothing to save.
pub(crate) fn save(
    tx: &Transaction,
    attachments: &Path,
    id: &str,
    note: &NoteDoc,
) -> Result<bool, SheafError> {
    save_changes(tx, attachments, id, note, Indexing::Now)
}

fn save_changes(
    tx: &Transaction,
    attachments: &Path,
    id: &str,
    note: &NoteDoc,
    indexing: Indexing,
) -> Result<bool, SheafError> {
    let (rowid, stored, pending): (i64, Vec<u8>, i64) = tx
        .prepare_cached("SELECT rowid, version, pending_updates FROM notes WHERE id = ?1")?
        .query_row([id], |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?)))
        .optional()?
        .ok_or_else(|| unknown_note(id))?;
    let stored_vv = decode_vv(&stored)?;
    // Someone may be typing in the note: they wait while it is read, and not while what was read is written down.
    let turn = note.turn();
    let note_vv = note.loro().oplog_vv();
    if stored_vv.includes_vv(&note_vv) {
        return Ok(false);
    }

    let update = note.export_updates(stored)?;
    let large = update.len() >= COMPACT_AT;
    tx.prepare_cached("INSERT INTO updates (note, data) VALUES (?1, ?2)")?
        .execute(params![rowid, update])?;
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
    let digest = Digest::of(current);
    // Everything stored for the note is in `current`, so once in a while the log folds into a snapshot of it.
    let snapshot = if large || pending + 1 >= COMPACT_AFTER {
        Some(current.export_snapshot()?)
    } else {
        None
    };
    drop(turn);

    let details = &digest.details;
    tx.prepare_cached(
        "UPDATE notes SET title = ?2, preview = ?3, updated_at = ?4, version = ?5, pending_updates = ?6,
         pinned = ?7, folder = ?8, open_todos = ?9, done_todos = ?10, word_count = ?11, thumbnail = ?12,
         color = ?13, font = ?14, paper = ?15, emoji = ?16, note_date = ?17, locked = ?18, remind_at = ?19,
         voice_ms = ?20, covers = ?21, cover_look = ?22
         WHERE rowid = ?1",
    )?
    .execute(params![
        rowid,
        digest.title,
        digest::preview(&digest.body),
        now_ms(),
        merged.encode(),
        if snapshot.is_some() { 0 } else { pending + 1 },
        digest.pinned,
        digest.folder,
        digest.open_todos,
        digest.done_todos,
        digest.words,
        digest.thumbnail(),
        details.color,
        details.font,
        details.paper,
        details.emoji,
        details.date,
        details.locked,
        details.remind_at,
        digest.voice_ms,
        details::write_covers(&details.covers),
        details.cover_look
    ])?;
    tx.prepare_cached(
        "INSERT INTO note_bodies (note, body) VALUES (?1, ?2)
         ON CONFLICT (note) DO UPDATE SET body = excluded.body",
    )?
    .execute(params![rowid, digest.body])?;
    // A locked note leaves the index at once: its words must not be found a moment longer.
    if indexing == Indexing::Now || details.locked {
        let (title, body) = digest.folded();
        index_text(tx, rowid, &title, &body)?;
    } else {
        tx.prepare_cached("INSERT OR IGNORE INTO search_pending (note) VALUES (?1)")?
            .execute([rowid])?;
    }
    keep_drawing_pictures(tx, attachments, &digest.drawings)?;
    tx.prepare_cached("DELETE FROM note_attachments WHERE note = ?1")?
        .execute([rowid])?;
    for hash in &digest.attachments {
        tx.prepare_cached("INSERT OR IGNORE INTO note_attachments (note, hash) VALUES (?1, ?2)")?
            .execute(params![rowid, hash])?;
    }
    index_tags(tx, rowid, &digest.tags)?;
    links::index(tx, rowid, &digest.links)?;
    if let Some(snapshot) = snapshot {
        tx.prepare_cached(
            "INSERT INTO note_snapshots (note, data) VALUES (?1, ?2)
             ON CONFLICT (note) DO UPDATE SET data = excluded.data",
        )?
        .execute(params![rowid, snapshot])?;
        tx.prepare_cached("DELETE FROM updates WHERE note = ?1")?
            .execute([rowid])?;
    }
    Ok(true)
}

/// Writes the picture of each of the note's drawings into the attachment store, when it isn't there yet, so the
/// library's thumbnails and exported Markdown can show it. The pictures follow from the strokes, so a drawing
/// that arrived from another device gets its picture here too.
fn keep_drawing_pictures(
    tx: &Transaction,
    attachments: &Path,
    drawings: &[Arc<Vec<Stroke>>],
) -> Result<(), SheafError> {
    for strokes in drawings {
        let (hash, rendered) = drawing::preview(strokes);
        let path = attachment_file(attachments, &hash);
        let size = if path.exists() {
            fs::metadata(&path)?.len()
        } else {
            let bytes = rendered.unwrap_or_else(|| drawing::render_png(strokes));
            write_attachment(&path, &bytes)?;
            bytes.len() as u64
        };
        tx.execute(
            "INSERT INTO attachments (hash, mime, size, created_at, derived) VALUES (?1, 'image/png', ?2, ?3, 1)
             ON CONFLICT (hash) DO UPDATE SET derived = 1",
            params![hash, size as i64, now_ms()],
        )?;
    }
    Ok(())
}

/// Writes an attachment's file unless it is there already, through a temporary file so a crash never leaves half
/// of one under its hash.
fn write_attachment(path: &Path, bytes: &[u8]) -> Result<(), SheafError> {
    if path.exists() {
        return Ok(());
    }
    fs::create_dir_all(path.parent().expect("attachment paths have a parent"))?;
    let tmp = path.with_extension(format!("tmp-{}", new_id()?));
    fs::write(&tmp, bytes)?;
    fs::rename(&tmp, path)?;
    Ok(())
}

fn attachment_file(dir: &Path, hash: &str) -> PathBuf {
    dir.join(&hash[..2]).join(hash)
}

pub(crate) fn summary(r: &rusqlite::Row) -> rusqlite::Result<NoteSummary> {
    Ok(NoteSummary {
        id: r.get(0)?,
        title: r.get(1)?,
        preview: r.get(2)?,
        created_at: r.get(3)?,
        updated_at: r.get(4)?,
        trashed_at: r.get(5)?,
        trashed: r.get::<_, Option<i64>>(5)?.is_some(),
        pinned: r.get(6)?,
        folder: r.get(7)?,
        open_todos: r.get::<_, i64>(8)? as u32,
        done_todos: r.get::<_, i64>(9)? as u32,
        tags: r
            .get::<_, Option<String>>(10)?
            .map(|s| s.split('\u{1f}').map(str::to_string).collect())
            .unwrap_or_default(),
        thumbnail: r.get(11)?,
        word_count: r.get::<_, i64>(12)? as u32,
        voice_ms: r.get::<_, i64>(20)?.clamp(0, u32::MAX as i64) as u32,
        arrived_at: r.get(21)?,
        details: NoteDetails {
            color: r.get(13)?,
            font: r.get(14)?,
            paper: r.get(15)?,
            emoji: r.get(16)?,
            date: r.get(17)?,
            locked: r.get(18)?,
            remind_at: r.get(19)?,
            covers: details::read_covers(r.get::<_, Option<String>>(22)?.as_deref()),
            cover_look: r.get(23)?,
        },
    })
}

/// Deletes a note with its history and index entry. False when there is no such note.
pub(crate) fn delete_row(tx: &Connection, id: &str) -> Result<bool, SheafError> {
    let rowid: Option<i64> = tx
        .query_row("SELECT rowid FROM notes WHERE id = ?1", [id], |r| r.get(0))
        .optional()?;
    let Some(rowid) = rowid else {
        return Ok(false);
    };
    tx.execute("DELETE FROM notes_fts WHERE rowid = ?1", [rowid])?;
    tx.execute("DELETE FROM notes WHERE rowid = ?1", [rowid])?;
    Ok(true)
}

fn rowid(db: &Connection, id: &str) -> Result<i64, SheafError> {
    db.query_row("SELECT rowid FROM notes WHERE id = ?1", [id], |r| r.get(0))
        .optional()?
        .ok_or_else(|| unknown_note(id))
}

pub(crate) fn decode_vv(bytes: &[u8]) -> Result<VersionVector, SheafError> {
    if bytes.is_empty() {
        Ok(VersionVector::default())
    } else {
        Ok(VersionVector::decode(bytes)?)
    }
}

fn unknown_note(id: &str) -> SheafError {
    SheafError::UnknownNote { id: id.to_string() }
}

fn unknown_folder(id: &str) -> SheafError {
    SheafError::invalid(format!("no folder with id {id}"))
}

pub(crate) fn folder_name(name: &str) -> Result<String, SheafError> {
    let name = name.split_whitespace().collect::<Vec<_>>().join(" ");
    if name.is_empty() {
        return Err(SheafError::invalid("a folder needs a name"));
    }
    if name.chars().count() > MAX_FOLDER_NAME_CHARS {
        return Err(SheafError::invalid(format!(
            "a folder name can be at most {MAX_FOLDER_NAME_CHARS} characters"
        )));
    }
    Ok(name)
}

pub(crate) fn is_hash(s: &str) -> bool {
    s.len() == 64
        && s.bytes()
            .all(|b| b.is_ascii_hexdigit() && !b.is_ascii_uppercase())
}

/// A note's or a folder's id as [`new_id`] makes them. Checked for ids that come from outside: they name files.
pub(crate) fn is_id(s: &str) -> bool {
    s.len() == 32
        && s.bytes()
            .all(|b| b.is_ascii_digit() || (b'a'..=b'f').contains(&b))
}

/// A random peer id for an edit the store makes itself, so it never collides with a device's own edits.
pub(crate) fn random_peer() -> Result<u64, SheafError> {
    let mut bytes = [0u8; 8];
    getrandom::fill(&mut bytes).map_err(|e| SheafError::Storage {
        reason: format!("no randomness for a peer id: {e}"),
    })?;
    // Loro reserves u64::MAX.
    Ok(u64::from_le_bytes(bytes) % (u64::MAX - 1) + 1)
}

fn new_id() -> Result<String, SheafError> {
    let mut bytes = [0u8; 16];
    getrandom::fill(&mut bytes).map_err(|e| SheafError::Storage {
        reason: format!("no randomness for a new id: {e}"),
    })?;
    Ok(bytes.iter().map(|b| format!("{b:02x}")).collect())
}

pub(crate) fn now_ms() -> i64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}
