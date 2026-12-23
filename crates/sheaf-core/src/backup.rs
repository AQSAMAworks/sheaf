//! Taking back the notes and folders of a backup.
//!
//! A backup is a zip the app writes (`:core:data`): each note's whole document, its folders and its attachments.
//! Restoring one only ever adds. A note that is still here is merged, so nothing written since is lost and an old
//! backup changes nothing; one in the trash comes out of it.
//!
//! A note deleted for good can't have its id back: other devices keep its deletion for ever (see `sync.rs`) and would
//! delete it again. It comes back under an id made from the old one, which is the same on every device and every time,
//! so restoring a backup twice doesn't make two copies. Its folder, and the links to it, follow. Folders do the same.

use std::collections::HashMap;

use loro::LoroDoc;
use rusqlite::{Connection, OptionalExtension, params};

use crate::store::{self, NoteStore};
use crate::sync::{AttachmentInfo, FolderState};
use crate::{NoteDoc, SheafError, Style, links};

/// The ids that the notes and folders of a backup have here, for those that can't keep the ones they had.
#[derive(Debug, Clone, PartialEq, Default, uniffi::Record)]
pub struct RestorePlan {
    pub folders: HashMap<String, String>,
    pub notes: HashMap<String, String>,
}

/// What restoring one note did.
#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum Restored {
    /// It wasn't here, and is now.
    Added,
    /// It was in the trash, and is back in its place.
    OutOfTrash,
    /// It was here without some of what the backup holds, which was merged in.
    Merged,
    /// It was here, with everything the backup holds.
    Same,
}

#[uniffi::export]
impl NoteStore {
    /// The attachments `notes` use that this device has, with the pictures of their drawings.
    pub fn attachments_of(&self, notes: Vec<String>) -> Result<Vec<AttachmentInfo>, SheafError> {
        let db = self.db()?;
        let mut stmt = db.prepare_cached(
            "SELECT a.hash, a.mime, a.size FROM attachments a
             JOIN note_attachments u ON u.hash = a.hash JOIN notes n ON n.rowid = u.note WHERE n.id = ?1",
        )?;
        let mut out: HashMap<String, AttachmentInfo> = HashMap::new();
        for id in &notes {
            let rows = stmt.query_map([id], |r| {
                Ok(AttachmentInfo {
                    hash: r.get(0)?,
                    mime: r.get(1)?,
                    size: r.get::<_, i64>(2)?.max(0) as u64,
                })
            })?;
            for info in rows {
                let info = info?;
                out.insert(info.hash.clone(), info);
            }
        }
        let mut out: Vec<_> = out
            .into_values()
            .filter(|a| self.attachment_file(&a.hash).exists())
            .collect();
        out.sort_by(|a, b| a.hash.cmp(&b.hash));
        Ok(out)
    }

    /// Makes the `folders` of a backup that aren't here, each in its parent where that is here too, and says which ids
    /// the backup's folders and `notes` have here. Folders that are here keep their name, look and place.
    pub fn prepare_restore(
        &self,
        folders: Vec<FolderState>,
        notes: Vec<String>,
    ) -> Result<RestorePlan, SheafError> {
        let mut db = self.db()?;
        let tx = db.transaction()?;
        let mut plan = RestorePlan::default();
        for id in notes.iter().filter(|id| store::is_id(id)) {
            let home = home(&tx, "note", id)?;
            if home != *id {
                plan.notes.insert(id.clone(), home);
            }
        }
        let mut folders: Vec<FolderState> = folders
            .into_iter()
            .filter(|f| !f.deleted && store::is_id(&f.id))
            .collect();
        folders.sort_by_key(|f| f.position);
        for folder in &folders {
            let home = home(&tx, "folder", &folder.id)?;
            if home != folder.id {
                plan.folders.insert(folder.id.clone(), home);
            }
        }
        let place = |id: &String| plan.folders.get(id).unwrap_or(id).clone();
        let mut made = Vec::new();
        for folder in &folders {
            let id = place(&folder.id);
            // A name that makes no sense leaves its folder out, not the whole backup.
            let Ok(name) = store::folder_name(&folder.name) else {
                continue;
            };
            made.push((id.clone(), folder.parent.as_ref().map(&place)));
            tx.execute(
                "INSERT OR IGNORE INTO folders (id, name, parent, created_at, position, color, icon)
                 VALUES (?1, ?2, NULL, ?3, -1, ?4, ?5)",
                params![
                    id,
                    name,
                    folder.created_at,
                    store::folder_look(folder.color.clone()).unwrap_or(None),
                    store::folder_look(folder.icon.clone()).unwrap_or(None)
                ],
            )?;
        }
        // Placed once all of them are here, after what each parent already holds.
        for (id, parent) in made {
            let new = tx
                .query_row(
                    "SELECT 1 FROM folders WHERE id = ?1 AND position = -1",
                    [&id],
                    |_| Ok(()),
                )
                .optional()?
                .is_some();
            if !new {
                continue;
            }
            let parent = match parent {
                Some(p) if !inside(&tx, &p, &id)? => Some(p),
                _ => None,
            };
            let position = store::next_folder_position(&tx, parent.as_deref())?;
            tx.execute(
                "UPDATE folders SET parent = ?2, position = ?3 WHERE id = ?1",
                params![id, parent, position.max(0)],
            )?;
        }
        tx.commit()?;
        Ok(plan)
    }

    /// Takes back one note of a backup: `bytes` is its whole document, the times are the ones it had, and `plan` is
    /// what [`NoteStore::prepare_restore`] said.
    pub fn restore_from_backup(
        &self,
        id: String,
        bytes: Vec<u8>,
        created_at: i64,
        updated_at: i64,
        plan: RestorePlan,
    ) -> Result<Restored, SheafError> {
        if !store::is_id(&id) {
            return Err(SheafError::invalid(format!("{id:?} is not a note's id")));
        }
        // Refuses bytes that aren't whole before anything is changed.
        LoroDoc::decode_import_blob_meta(&bytes, true)?;
        let here = plan.notes.get(&id).unwrap_or(&id);
        let mut db = self.db()?;
        let tx = db.transaction()?;
        let existing: Option<(i64, i64, bool)> = tx
            .query_row(
                "SELECT rowid, updated_at, trashed_at IS NOT NULL FROM notes WHERE id = ?1",
                [here],
                |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?)),
            )
            .optional()?;
        let outcome = if let Some((rowid, updated, trashed)) = existing {
            let note = store::load(&tx, rowid, 0)?;
            note.loro().import(&bytes)?;
            let merged = store::save(&tx, self.attachments_dir(), here, &note)?;
            if merged {
                set_times(&tx, here, created_at, updated.max(updated_at))?;
            }
            tx.execute(
                "UPDATE notes SET trashed_at = NULL WHERE rowid = ?1 AND trashed_at IS NOT NULL",
                [rowid],
            )?;
            match (trashed, merged) {
                (true, _) => Restored::OutOfTrash,
                (false, true) => Restored::Merged,
                (false, false) => Restored::Same,
            }
        } else {
            store::insert_note(&tx, here)?;
            let note = NoteDoc::empty(store::random_peer()?)?;
            note.loro().import(&bytes)?;
            if let Some(folder) = note.folder().and_then(|f| plan.folders.get(&f)) {
                note.set_folder(Some(folder.clone()))?;
            }
            repoint(&note, &plan.notes)?;
            store::save(&tx, self.attachments_dir(), here, &note)?;
            set_times(&tx, here, created_at, updated_at)?;
            // Another device may have said meanwhile that it is in the trash; it is wanted back.
            crate::sync::settle_trash(&tx, here)?;
            tx.execute(
                "UPDATE notes SET trashed_at = NULL WHERE id = ?1 AND trashed_at IS NOT NULL",
                [here],
            )?;
            if *here != id {
                self.repoint_library(&tx, &id, &plan)?;
            }
            Restored::Added
        };
        tx.commit()?;
        Ok(outcome)
    }
}

impl NoteStore {
    /// Turns the links in this device's notes that led to `gone` to where it is now. Their times stay as they were.
    fn repoint_library(
        &self,
        tx: &rusqlite::Transaction,
        gone: &str,
        plan: &RestorePlan,
    ) -> Result<(), SheafError> {
        let linking: Vec<(i64, String, i64)> = tx
            .prepare_cached(
                "SELECT n.rowid, n.id, n.updated_at FROM note_links l JOIN notes n ON n.rowid = l.note
                 WHERE l.target = ?1",
            )?
            .query_map([gone], |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?)))?
            .collect::<Result<_, _>>()?;
        for (rowid, id, updated) in linking {
            let note = store::load(tx, rowid, store::random_peer()?)?;
            repoint(&note, &plan.notes)?;
            if store::save(tx, self.attachments_dir(), &id, &note)? {
                tx.execute(
                    "UPDATE notes SET updated_at = ?2 WHERE rowid = ?1",
                    params![rowid, updated],
                )?;
            }
        }
        Ok(())
    }
}

/// Sets the times a restored note had. One that says it was made after it was changed is as old as that change.
fn set_times(tx: &Connection, id: &str, created: i64, updated: i64) -> Result<(), SheafError> {
    tx.execute(
        "UPDATE notes SET updated_at = ?3, created_at = min(created_at, ?2, ?3) WHERE id = ?1",
        params![id, created, updated],
    )?;
    Ok(())
}

/// The id that `id` has here: its own, or one made from it for as long as that was deleted for good.
fn home(tx: &Connection, kind: &str, id: &str) -> Result<String, SheafError> {
    let mut stmt =
        tx.prepare_cached("SELECT deleted FROM sync_rows WHERE kind = ?1 AND id = ?2")?;
    let mut at = id.to_owned();
    while stmt
        .query_row([kind, &at], |r| r.get::<_, bool>(0))
        .optional()?
        .unwrap_or(false)
    {
        at = blake3::hash(format!("restored:{at}").as_bytes()).to_hex()[..32].to_owned();
    }
    Ok(at)
}

/// Whether folder `id` is `ancestor` or within it, or isn't here at all.
fn inside(tx: &Connection, id: &str, ancestor: &str) -> Result<bool, SheafError> {
    let mut at = Some(id.to_owned());
    // No chain is longer than there are folders, unless it is a loop.
    let mut left: i64 = tx.query_row("SELECT count(*) FROM folders", [], |r| r.get(0))?;
    while let Some(folder) = at {
        if folder == ancestor || left < 0 {
            return Ok(true);
        }
        left -= 1;
        let Some(parent) = tx
            .query_row("SELECT parent FROM folders WHERE id = ?1", [&folder], |r| {
                r.get::<_, Option<String>>(0)
            })
            .optional()?
        else {
            return Ok(true);
        };
        at = parent;
    }
    Ok(false)
}

/// Turns `note`'s links to notes that have another id now to where they are.
fn repoint(note: &NoteDoc, moved: &HashMap<String, String>) -> Result<(), SheafError> {
    if moved.is_empty() {
        return Ok(());
    }
    for block in note.blocks() {
        let mut at = 0u32;
        for span in &block.spans {
            let start = at;
            at += span.text.encode_utf16().count() as u32;
            let target = span.styles.iter().find_map(|s| match s {
                Style::Link { url } => links::note_id(url).and_then(|id| moved.get(id)),
                _ => None,
            });
            if let Some(target) = target {
                let url = links::note_url(target);
                note.add_style(block.id.clone(), start, at, Style::Link { url })?;
            }
        }
    }
    Ok(())
}
