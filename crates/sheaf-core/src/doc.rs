use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Arc, Mutex, MutexGuard};

use loro::cursor::PosType;
use loro::{
    ExportMode, LoroDoc, LoroMap, LoroText, LoroTree, LoroValue, TextDelta, TreeID, TreeParentId,
    UndoManager, VersionVector,
};
use parking_lot::{ReentrantMutex, ReentrantMutexGuard};

use crate::block::{STROKES, TEXT};
use crate::changes::Watch;
use crate::digest::Digested;
use crate::drawing::{self, Stroke};
use crate::style::style_config;
use crate::{Block, BlockKind, NoteDetails, SheafError, Span, Style};
use crate::{ink, table, tags};

const TITLE: &str = "title";
pub(crate) const BLOCKS: &str = "blocks";
/// A map of note-wide properties: whether it is pinned and which folder holds it.
const PROPS: &str = "props";
const PINNED: &str = "pinned";
const FOLDER: &str = "folder";

/// Local edits closer together than this undo as one step, so typing undoes in word-sized chunks.
pub const UNDO_MERGE_MS: i64 = 600;
/// How many steps back undo can go.
const UNDO_STEPS: usize = 500;
/// The commit origin of pin and folder changes. They organize the note rather than edit it, so undo skips
/// them.
const PROPS_ORIGIN: &str = "sheaf:props";

/// Where the cursor should go after a split or a merge.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct Caret {
    pub block: String,
    /// Offset in UTF-16 code units, the unit Kotlin strings use.
    pub offset: u32,
}

/// One note. Every method that changes the note commits, so one call is one change that syncs.
/// All text offsets are UTF-16 code units.
///
/// A note opened for editing (by [`NoteDoc::new`], [`NoteDoc::open`] or `NoteStore::load_note`) keeps an undo
/// history of this session's own edits: changes merged from other copies are never undone, and edits within
/// [`UNDO_MERGE_MS`] of each other undo together. Pins and folders are not part of it.
#[derive(uniffi::Object)]
pub struct NoteDoc {
    doc: LoroDoc,
    /// Held by whoever is in the note, see [`NoteDoc::turn`].
    turn: ReentrantMutex<()>,
    /// `None` for copies the store opens for its own work, which never undo.
    undo: Mutex<Option<UndoManager>>,
    /// Set by [`NoteDoc::new_undo_step`]: the next edit starts a step of its own.
    split_undo: AtomicBool,
    /// What the app was told of the note; `None` until it asks, see [`NoteDoc::changes`].
    pub(crate) watch: Mutex<Option<Watch>>,
    /// What each line gave to the last save, so that the next reads only those that changed. For a note open in an editor.
    pub(crate) digested: Mutex<Option<Digested>>,
}

#[uniffi::export]
impl NoteDoc {
    /// A new, empty note. `peer` must be unique to this device and session; a random 64-bit value works.
    #[uniffi::constructor]
    pub fn new(peer: u64) -> Result<Arc<Self>, SheafError> {
        let note = Self::with_peer(peer)?;
        note.track_undo()?;
        Ok(Arc::new(note))
    }

    /// Opens a note from a snapshot and any updates saved after it.
    #[uniffi::constructor]
    pub fn open(
        peer: u64,
        snapshot: Vec<u8>,
        updates: Vec<Vec<u8>>,
    ) -> Result<Arc<Self>, SheafError> {
        let note = Self::with_peer(peer)?;
        note.doc.import(&snapshot)?;
        if !updates.is_empty() {
            note.doc.import_batch(&updates)?;
        }
        note.track_undo()?;
        Ok(Arc::new(note))
    }

    /// Merges changes from another copy of this note. Safe to call with changes it already has.
    pub fn import(&self, bytes: Vec<u8>) -> Result<(), SheafError> {
        let _turn = self.turn();
        self.doc.import(&bytes)?;
        Ok(())
    }

    /// The whole note, history included.
    pub fn export_snapshot(&self) -> Result<Vec<u8>, SheafError> {
        let _turn = self.turn();
        Ok(self.doc.export(ExportMode::Snapshot)?)
    }

    /// Changes made after `since` (a value from [`NoteDoc::version`]); an empty `since` means all of them.
    pub fn export_updates(&self, since: Vec<u8>) -> Result<Vec<u8>, SheafError> {
        let _turn = self.turn();
        let from = if since.is_empty() {
            VersionVector::default()
        } else {
            VersionVector::decode(&since)?
        };
        Ok(self.doc.export(ExportMode::updates(&from))?)
    }

    /// An opaque marker of which changes this copy has.
    pub fn version(&self) -> Vec<u8> {
        let _turn = self.turn();
        self.doc.oplog_vv().encode()
    }

    pub fn title(&self) -> String {
        let _turn = self.turn();
        self.title_text().to_string()
    }

    /// Replaces the title with the smallest edit, so concurrent title edits merge.
    pub fn set_title(&self, title: String) -> Result<(), SheafError> {
        let _turn = self.turn();
        self.title_text()
            .update(&title, Default::default())
            .map_err(|e| SheafError::Engine {
                reason: format!("{e:?}"),
            })?;
        self.commit();
        Ok(())
    }

    /// Whether the note is pinned to the top of the library.
    pub fn pinned(&self) -> bool {
        let _turn = self.turn();
        matches!(
            self.props().get(PINNED).and_then(|v| v.into_value().ok()),
            Some(LoroValue::Bool(true))
        )
    }

    pub fn set_pinned(&self, pinned: bool) -> Result<(), SheafError> {
        let _turn = self.turn();
        if self.pinned() != pinned {
            self.props().insert(PINNED, pinned)?;
            self.commit_props();
        }
        Ok(())
    }

    /// The id of the folder holding the note, or `None` when it is in no folder.
    pub fn folder(&self) -> Option<String> {
        let _turn = self.turn();
        match self.props().get(FOLDER).and_then(|v| v.into_value().ok()) {
            Some(LoroValue::String(s)) if !s.is_empty() => Some(s.to_string()),
            _ => None,
        }
    }

    pub fn set_folder(&self, folder: Option<String>) -> Result<(), SheafError> {
        let _turn = self.turn();
        if self.folder() == folder {
            return Ok(());
        }
        let props = self.props();
        match folder {
            Some(id) => props.insert(FOLDER, id)?,
            None => props.delete(FOLDER)?,
        }
        self.commit_props();
        Ok(())
    }

    /// Reverts this session's most recent undo step. Returns false when there was nothing to undo.
    pub fn undo(&self) -> Result<bool, SheafError> {
        let _turn = self.turn();
        match self.undo_manager()?.as_mut() {
            Some(undo) => Ok(undo.undo()?),
            None => Ok(false),
        }
    }

    /// Applies again the step the last [`NoteDoc::undo`] reverted. Returns false when there was nothing to redo.
    /// Any new edit clears what can be redone.
    pub fn redo(&self) -> Result<bool, SheafError> {
        let _turn = self.turn();
        match self.undo_manager()?.as_mut() {
            Some(undo) => Ok(undo.redo()?),
            None => Ok(false),
        }
    }

    pub fn can_undo(&self) -> bool {
        let _turn = self.turn();
        self.undo_manager()
            .ok()
            .and_then(|u| u.as_ref().map(UndoManager::can_undo))
            .unwrap_or(false)
    }

    pub fn can_redo(&self) -> bool {
        let _turn = self.turn();
        self.undo_manager()
            .ok()
            .and_then(|u| u.as_ref().map(UndoManager::can_redo))
            .unwrap_or(false)
    }

    /// Ends the current undo step, so the next edit undoes on its own even if it comes quickly (after Enter,
    /// a style change or a paste, say).
    pub fn new_undo_step(&self) -> Result<(), SheafError> {
        let _turn = self.turn();
        if let Some(undo) = self.undo_manager()?.as_mut() {
            // Merging is judged when an edit commits, so it is turned off until the next one has.
            undo.set_merge_interval(0);
            self.split_undo.store(true, Ordering::Relaxed);
        }
        Ok(())
    }

    /// Hashtags written in the title and text (not in code blocks), each once, as first written.
    pub fn tags(&self) -> Vec<String> {
        let _turn = self.turn();
        let mut tags = Vec::new();
        tags::collect(&self.title(), &mut tags);
        for block in self.blocks() {
            match &block.kind {
                BlockKind::Code { .. } => {}
                BlockKind::Table { rows, .. } => tags::collect(&table::line(rows), &mut tags),
                _ => {
                    let text: String = block.spans.into_iter().map(|s| s.text).collect();
                    tags::collect(&text, &mut tags);
                }
            }
        }
        tags.into_iter().map(|(_, label)| label).collect()
    }

    /// Every block in reading order.
    pub fn blocks(&self) -> Vec<Block> {
        let _turn = self.turn();
        let tree = self.tree();
        let mut out = Vec::new();
        let mut stack: Vec<(TreeID, Option<String>, u32)> = children(&tree, TreeParentId::Root)
            .into_iter()
            .rev()
            .map(|id| (id, None, 0))
            .collect();
        while let Some((id, parent, depth)) = stack.pop() {
            if let Ok(meta) = tree.get_meta(id) {
                out.push(read_block(id, parent, depth, &meta));
            }
            let me = Some(id.to_string());
            for child in children(&tree, TreeParentId::Node(id)).into_iter().rev() {
                stack.push((child, me.clone(), depth + 1));
            }
        }
        out
    }

    pub fn block(&self, id: String) -> Result<Block, SheafError> {
        let _turn = self.turn();
        let tree = self.tree();
        let node = self.node(&id)?;
        let parent = match tree.parent(node) {
            Some(TreeParentId::Node(p)) => Some(p),
            _ => None,
        };
        let depth = ancestors(&tree, node) as u32;
        Ok(read_block(
            node,
            parent.map(|p| p.to_string()),
            depth,
            &tree.get_meta(node)?,
        ))
    }

    /// Adds a block under `parent` (or at the top level) at `index` among its siblings, and returns its id.
    pub fn insert_block(
        &self,
        parent: Option<String>,
        index: u32,
        kind: BlockKind,
        text: String,
    ) -> Result<String, SheafError> {
        let _turn = self.turn();
        kind.validate()?;
        let parent = self.parent_id(parent)?;
        let tree = self.tree();
        check_index(&tree, parent, index as usize)?;
        let id = tree.create_at(parent, index as usize)?;
        let meta = tree.get_meta(id)?;
        kind.write(&meta)?;
        let body = text_of(&meta)?;
        if !text.is_empty() {
            body.insert_utf16(0, &text)?;
        }
        self.commit();
        Ok(id.to_string())
    }

    /// Deletes a block and everything nested in it.
    pub fn delete_block(&self, id: String) -> Result<(), SheafError> {
        let _turn = self.turn();
        let node = self.node(&id)?;
        self.tree().delete(node)?;
        self.commit();
        Ok(())
    }

    /// Moves a block, with its children, under `parent` at `index`.
    pub fn move_block(
        &self,
        id: String,
        parent: Option<String>,
        index: u32,
    ) -> Result<(), SheafError> {
        let _turn = self.turn();
        let node = self.node(&id)?;
        let parent = self.parent_id(parent)?;
        let tree = self.tree();
        if let TreeParentId::Node(p) = parent
            && (p == node || is_descendant(&tree, p, node))
        {
            return Err(SheafError::invalid("a block cannot move inside itself"));
        }
        let same_parent = tree.parent(node) == Some(parent);
        let limit = children(&tree, parent).len() - usize::from(same_parent);
        if index as usize > limit {
            return Err(SheafError::invalid(format!(
                "index {index} is past the end ({limit})"
            )));
        }
        tree.mov_to(node, parent, index as usize)?;
        self.commit();
        Ok(())
    }

    /// Adds a stroke on top of drawing `id` and returns the stroke's id (the one given, or a new one when it is
    /// empty). Each stroke is an undo step of its own, however quickly the next one follows.
    pub fn add_stroke(&self, id: String, stroke: Stroke) -> Result<String, SheafError> {
        let _turn = self.turn();
        let list = self.strokes(&id)?;
        let mut stroke = stroke.validated()?;
        if stroke.id.is_empty() {
            stroke.id = drawing::new_stroke_id()?;
        }
        self.new_undo_step()?;
        list.push(stroke.encode())?;
        self.commit();
        self.new_undo_step()?;
        Ok(stroke.id)
    }

    /// Erases the strokes of drawing `id` whose ids are in `strokes`, in one change and one undo step. Ids it
    /// doesn't hold (erased already, on another device say) are skipped. Returns how many were erased.
    pub fn erase_strokes(&self, id: String, strokes: Vec<String>) -> Result<u32, SheafError> {
        let _turn = self.turn();
        let list = self.strokes(&id)?;
        self.new_undo_step()?;
        let erased = drawing::erase(&list, &strokes)?;
        if erased > 0 {
            self.commit();
        }
        self.new_undo_step()?;
        Ok(erased)
    }

    /// Changes drawing `id` in one undo step: `gone` go, and each of `put` takes the place of the stroke with its id, or
    /// lies on top of all when there is none or it is among `gone`. Returns the ids of `put`.
    pub fn change_strokes(
        &self,
        id: String,
        gone: Vec<String>,
        put: Vec<Stroke>,
    ) -> Result<Vec<String>, SheafError> {
        let _turn = self.turn();
        let list = self.strokes(&id)?;
        let put = put
            .into_iter()
            .map(Stroke::validated)
            .collect::<Result<Vec<_>, _>>()?;
        self.new_undo_step()?;
        let ids = drawing::change(&list, &gone, put)?;
        self.commit();
        self.new_undo_step()?;
        Ok(ids)
    }

    /// Erases every stroke of drawing `id` in one undoable change.
    pub fn clear_drawing(&self, id: String) -> Result<(), SheafError> {
        let _turn = self.turn();
        let list = self.strokes(&id)?;
        if !list.is_empty() {
            self.new_undo_step()?;
            list.delete(0, list.len())?;
            self.commit();
            self.new_undo_step()?;
        }
        Ok(())
    }

    pub fn set_kind(&self, id: String, kind: BlockKind) -> Result<(), SheafError> {
        let _turn = self.turn();
        let meta = self.meta(&id)?;
        kind.write(&meta)?;
        self.commit();
        Ok(())
    }

    pub fn insert_text(&self, id: String, offset: u32, text: String) -> Result<(), SheafError> {
        let _turn = self.turn();
        let body = self.text(&id)?;
        check_offset(&body, offset)?;
        body.insert_utf16(offset as usize, &text)?;
        self.commit();
        Ok(())
    }

    pub fn delete_text(&self, id: String, offset: u32, length: u32) -> Result<(), SheafError> {
        let _turn = self.turn();
        let body = self.text(&id)?;
        check_range(&body, offset, offset.saturating_add(length))?;
        body.delete_utf16(offset as usize, length as usize)?;
        self.commit();
        Ok(())
    }

    /// Applies a style to `[start, end)`.
    pub fn add_style(
        &self,
        id: String,
        start: u32,
        end: u32,
        style: Style,
    ) -> Result<(), SheafError> {
        let _turn = self.turn();
        let body = self.text(&id)?;
        check_range(&body, start, end)?;
        if start < end {
            body.mark_utf16(start as usize..end as usize, style.key(), style.value())?;
            self.commit();
        }
        Ok(())
    }

    /// Removes a style from `[start, end)`. For links the url is ignored.
    pub fn remove_style(
        &self,
        id: String,
        start: u32,
        end: u32,
        style: Style,
    ) -> Result<(), SheafError> {
        let _turn = self.turn();
        let body = self.text(&id)?;
        check_range(&body, start, end)?;
        if start < end {
            body.unmark_utf16(start as usize..end as usize, style.key())?;
            self.commit();
        }
        Ok(())
    }

    /// What Enter does: splits the block at `offset`. The text after the caret, with its styles, moves to a
    /// new block below; a heading continues as a paragraph and a todo as an unchecked todo. At the very start
    /// of a non-empty block, an empty block opens above instead and the caret stays put.
    pub fn split_block(&self, id: String, offset: u32) -> Result<Caret, SheafError> {
        let _turn = self.turn();
        let node = self.node(&id)?;
        let tree = self.tree();
        let meta = tree.get_meta(node)?;
        let body = text_of(&meta)?;
        check_offset(&body, offset)?;
        let len = body.len_utf16();
        let parent = tree.parent(node).unwrap_or(TreeParentId::Root);
        let index = sibling_index(&tree, parent, node);
        let next_kind = continuation(&BlockKind::read(&meta));

        if offset == 0 && len > 0 {
            let above = tree.create_at(parent, index)?;
            next_kind.write(&tree.get_meta(above)?)?;
            text_of(&tree.get_meta(above)?)?;
            self.commit();
            return Ok(Caret {
                block: id,
                offset: 0,
            });
        }

        let tail = body.slice_delta(offset as usize, len, PosType::Utf16)?;
        let below = tree.create_at(parent, index + 1)?;
        let below_meta = tree.get_meta(below)?;
        next_kind.write(&below_meta)?;
        write_delta(&text_of(&below_meta)?, &tail)?;
        if (offset as usize) < len {
            body.delete_utf16(offset as usize, len - offset as usize)?;
        }
        self.commit();
        Ok(Caret {
            block: below.to_string(),
            offset: 0,
        })
    }

    /// What Backspace at the start of a block does: joins it onto the block above in reading order and
    /// returns where the caret goes. Its children move up to take its place. An image, drawing, place, recording,
    /// divider or blank table above is deleted instead; a table with words in it stays, and so does the block.
    /// Returns `None` for the first block.
    pub fn merge_into_previous(&self, id: String) -> Result<Option<Caret>, SheafError> {
        let _turn = self.turn();
        let node = self.node(&id)?;
        let order: Vec<TreeID> = self.order();
        let Some(pos) = order.iter().position(|n| *n == node) else {
            return Err(SheafError::UnknownBlock { id });
        };
        if pos == 0 {
            return Ok(None);
        }
        let tree = self.tree();
        let prev = order[pos - 1];
        let prev_meta = tree.get_meta(prev)?;
        if table::is_table(&tree.get_meta(node)?) {
            return Err(SheafError::invalid("a table can't join the block above"));
        }
        // Their words are a caption or a name, which would be left behind without what it names.
        if matches!(
            BlockKind::read(&tree.get_meta(node)?),
            BlockKind::Image { .. } | BlockKind::Place { .. } | BlockKind::Audio { .. }
        ) {
            return Err(SheafError::invalid(
                "a picture, place or recording can't join the block above",
            ));
        }
        let above = BlockKind::read(&prev_meta);
        let goes = match &above {
            BlockKind::Divider
            | BlockKind::Image { .. }
            | BlockKind::Drawing { .. }
            | BlockKind::Place { .. }
            | BlockKind::Audio { .. } => true,
            BlockKind::Table { rows, .. } => table::is_blank(rows),
            _ => false,
        };
        if goes {
            // What stands beside a picture stays, in its place.
            let parent = tree.parent(prev).unwrap_or(TreeParentId::Root);
            let index = sibling_index(&tree, parent, prev);
            for (n, child) in children(&tree, TreeParentId::Node(prev))
                .into_iter()
                .enumerate()
            {
                tree.mov_to(child, parent, index + n)?;
            }
            tree.delete(prev)?;
            self.commit();
        }
        if goes || matches!(above, BlockKind::Table { .. }) {
            return Ok(Some(Caret {
                block: id,
                offset: 0,
            }));
        }

        let prev_text = text_of(&prev_meta)?;
        let offset = prev_text.len_utf16();
        let body = text_of(&tree.get_meta(node)?)?;
        let delta = body.slice_delta(0, body.len_utf16(), PosType::Utf16)?;
        write_delta_at(&prev_text, offset, &delta)?;
        // What was drawn on the joined line stays with its words.
        ink::append(&prev_meta, &ink::read(&tree.get_meta(node)?))?;

        let parent = tree.parent(node).unwrap_or(TreeParentId::Root);
        let mut index = sibling_index(&tree, parent, node);
        for child in children(&tree, TreeParentId::Node(node)) {
            index += 1;
            tree.mov_to(child, parent, index)?;
        }
        tree.delete(node)?;
        self.commit();
        Ok(Some(Caret {
            block: prev.to_string(),
            offset: offset as u32,
        }))
    }

    /// The note as Markdown: the title as `# Title`, then its blocks. See `markdown` for the dialect.
    pub fn to_markdown(&self) -> String {
        let _turn = self.turn();
        crate::markdown::write(self, false)
    }

    /// [`Self::to_markdown`] for reading in another app, without when each to-do was done.
    pub fn to_shared_markdown(&self) -> String {
        let _turn = self.turn();
        crate::markdown::write(self, true)
    }

    /// Appends the blocks written in `markdown`. A leading `# Title` becomes the title if the note has none.
    pub fn append_markdown(&self, markdown: String) -> Result<(), SheafError> {
        let _turn = self.turn();
        crate::markdown::read(self, &markdown)
    }

    /// Title and block text, one block per line, for the search index.
    pub fn plain_text(&self) -> String {
        let _turn = self.turn();
        let mut out = self.title();
        for line in self.block_lines() {
            out.push('\n');
            out.push_str(&line);
        }
        out
    }
}

impl NoteDoc {
    /// Starts keeping undo history. Called once the note's saved history is loaded, so that is not undoable.
    pub(crate) fn track_undo(&self) -> Result<(), SheafError> {
        let mut slot = self.undo_manager()?;
        if slot.is_none() {
            let mut undo = UndoManager::new(&self.doc);
            undo.set_merge_interval(UNDO_MERGE_MS);
            undo.set_max_undo_steps(UNDO_STEPS);
            undo.add_exclude_origin_prefix(PROPS_ORIGIN);
            *slot = Some(undo);
        }
        Ok(())
    }

    /// Writes this note's title, blocks (with their styles) and folder into `target`, an empty note, in one
    /// commit. The copy starts a history of its own: nothing deleted from this note comes with it.
    pub(crate) fn copy_into(&self, target: &NoteDoc) -> Result<(), SheafError> {
        let title = self.title();
        if !title.is_empty() {
            target.title_text().insert(0, &title)?;
        }
        let from = self.tree();
        let to = target.tree();
        let mut stack: Vec<(TreeID, TreeParentId)> = children(&from, TreeParentId::Root)
            .into_iter()
            .rev()
            .map(|id| (id, TreeParentId::Root))
            .collect();
        while let Some((id, parent)) = stack.pop() {
            let Ok(meta) = from.get_meta(id) else {
                continue;
            };
            let index = children(&to, parent).len();
            let copy = to.create_at(parent, index)?;
            let copy_meta = to.get_meta(copy)?;
            BlockKind::read(&meta).put(&copy_meta)?;
            let body = text_of(&meta)?;
            let delta = body.slice_delta(0, body.len_utf16(), PosType::Utf16)?;
            write_delta(&text_of(&copy_meta)?, &delta)?;
            ink::append(&copy_meta, &ink::read(&meta))?;
            for child in children(&from, TreeParentId::Node(id)).into_iter().rev() {
                stack.push((child, TreeParentId::Node(copy)));
            }
        }
        if let Some(folder) = self.folder() {
            target.props().insert(FOLDER, folder)?;
        }
        target.doc.commit();
        // The copy looks like the original and is as private; its day and its reminder are its own.
        target.set_details(NoteDetails {
            date: None,
            remind_at: None,
            ..self.details()
        })
    }

    /// One thread at a time in a note. An editor types in it while a save on another thread reads it, and Loro
    /// commits whatever has been done so far when it is read: in the middle of an edit that cuts its undo step in
    /// two, and the two can also end up waiting for each other's locks for good. Everything exported takes a turn, for
    /// as long as it runs; one thread can take it again. Never wait for the store with a turn in hand: the store
    /// takes one while it is locked.
    pub(crate) fn turn(&self) -> ReentrantMutexGuard<'_, ()> {
        self.turn.lock()
    }

    pub(crate) fn loro(&self) -> &LoroDoc {
        &self.doc
    }

    pub(crate) fn empty(peer: u64) -> Result<Self, SheafError> {
        Self::with_peer(peer)
    }

    fn block_lines(&self) -> Vec<String> {
        let tree = self.tree();
        self.order()
            .into_iter()
            .filter_map(|id| tree.get_meta(id).ok())
            .filter_map(|meta| {
                if table::is_table(&meta) {
                    return Some(table::line(&table::read(&meta).1));
                }
                let text = text_of(&meta).ok()?.to_string();
                match BlockKind::read_address(&meta) {
                    // Many a place is called by the first words of its address.
                    Some(address) if address.starts_with(&text) => Some(address),
                    Some(address) => Some(format!("{text}, {address}")),
                    None => Some(text),
                }
            })
            .collect()
    }
}

impl NoteDoc {
    fn with_peer(peer: u64) -> Result<Self, SheafError> {
        let doc = LoroDoc::new();
        doc.set_peer_id(peer)?;
        doc.config_text_style(style_config());
        doc.get_tree(BLOCKS).enable_fractional_index(0);
        Ok(Self {
            doc,
            turn: ReentrantMutex::new(()),
            undo: Mutex::new(None),
            split_undo: AtomicBool::new(false),
            watch: Mutex::new(None),
            digested: Mutex::new(None),
        })
    }

    /// Whether this copy is open in an editor, and not one the store opened for its own work.
    pub(crate) fn is_edited(&self) -> bool {
        self.undo_manager().is_ok_and(|undo| undo.is_some())
    }

    fn undo_manager(&self) -> Result<MutexGuard<'_, Option<UndoManager>>, SheafError> {
        self.undo.lock().map_err(|_| SheafError::Engine {
            reason: "the undo history is unusable after an earlier crash".into(),
        })
    }

    /// Commits an edit as one change, and as its own undo step after [`NoteDoc::new_undo_step`].
    pub(crate) fn commit(&self) {
        self.doc.commit();
        if self.split_undo.swap(false, Ordering::Relaxed)
            && let Ok(mut slot) = self.undo_manager()
            && let Some(undo) = slot.as_mut()
        {
            undo.set_merge_interval(UNDO_MERGE_MS);
        }
    }

    pub(crate) fn commit_props(&self) {
        self.doc.set_next_commit_origin(PROPS_ORIGIN);
        self.doc.commit();
    }

    fn title_text(&self) -> LoroText {
        self.doc.get_text(TITLE)
    }

    pub(crate) fn props(&self) -> LoroMap {
        self.doc.get_map(PROPS)
    }

    pub(crate) fn tree(&self) -> LoroTree {
        self.doc.get_tree(BLOCKS)
    }

    fn node(&self, id: &str) -> Result<TreeID, SheafError> {
        let unknown = || SheafError::UnknownBlock { id: id.to_string() };
        let node = TreeID::try_from(id).map_err(|_| unknown())?;
        match self.tree().is_node_deleted(&node) {
            Ok(false) => Ok(node),
            _ => Err(unknown()),
        }
    }

    fn parent_id(&self, parent: Option<String>) -> Result<TreeParentId, SheafError> {
        Ok(match parent {
            Some(p) => TreeParentId::Node(self.node(&p)?),
            None => TreeParentId::Root,
        })
    }

    pub(crate) fn meta(&self, id: &str) -> Result<LoroMap, SheafError> {
        Ok(self.tree().get_meta(self.node(id)?)?)
    }

    fn text(&self, id: &str) -> Result<LoroText, SheafError> {
        text_of(&self.meta(id)?)
    }

    /// The list of strokes of drawing `id`; an error for a block that isn't a drawing.
    fn strokes(&self, id: &str) -> Result<loro::LoroList, SheafError> {
        let meta = self.meta(id)?;
        if !matches!(BlockKind::read(&meta), BlockKind::Drawing { .. }) {
            return Err(SheafError::invalid(format!("block {id} is not a drawing")));
        }
        Ok(meta.ensure_mergeable_list(STROKES)?)
    }

    /// Block ids in reading order.
    fn order(&self) -> Vec<TreeID> {
        let tree = self.tree();
        let mut out = Vec::new();
        let mut stack: Vec<TreeID> = children(&tree, TreeParentId::Root)
            .into_iter()
            .rev()
            .collect();
        while let Some(id) = stack.pop() {
            out.push(id);
            stack.extend(children(&tree, TreeParentId::Node(id)).into_iter().rev());
        }
        out
    }
}

/// Words in `text`. Latin, Arabic and other alphabets count runs of letters and digits (marks such as harakat, and
/// an apostrophe or hyphen inside a word, don't split one); each Chinese or Japanese character counts as a word.
pub(crate) fn count_words(text: &str) -> u32 {
    let mut chars = text.chars().peekable();
    let mut count = 0;
    let mut in_word = false;
    let mut prev = ' ';
    while let Some(c) = chars.next() {
        if is_letter(c) {
            if is_ideograph(c) {
                count += 1;
                in_word = false;
            } else if !in_word {
                count += 1;
                in_word = true;
            }
        } else if c == ' ' {
            in_word = false;
        } else if unicode_normalization::char::is_combining_mark(c)
            || matches!(c, '\u{0640}' | '\u{200C}' | '\u{200D}')
        {
            // Harakat, accents, tatweel and joiners never split a word.
        } else if in_word && inside_word(c, prev, chars.peek().copied()) {
            // "don't", "well-known", "3.14" and "1,000" are one word each.
        } else {
            in_word = false;
        }
        prev = c;
    }
    count
}

/// Whether `c` is part of a word. The letters most text is made of are known without looking them up.
fn is_letter(c: char) -> bool {
    matches!(c, 'a'..='z' | 'A'..='Z' | '\u{0621}'..='\u{063A}' | '\u{0641}'..='\u{064A}')
        || (!matches!(c, ' '..='/') && (c.is_alphanumeric() || is_ideograph(c)))
}

/// Whether punctuation between `prev` and `next` keeps a word going.
fn inside_word(c: char, prev: char, next: Option<char>) -> bool {
    let Some(next) = next.filter(|n| n.is_alphanumeric() && !is_ideograph(*n)) else {
        return false;
    };
    match c {
        '\'' | '\u{2019}' | '-' => true,
        '.' | ',' => prev.is_numeric() && next.is_numeric(),
        _ => false,
    }
}

/// Characters of scripts written without spaces between words: Chinese ideographs and Japanese kana.
fn is_ideograph(c: char) -> bool {
    matches!(c,
        '\u{3040}'..='\u{30FF}' // Hiragana, Katakana
        | '\u{3400}'..='\u{4DBF}' // CJK Extension A
        | '\u{4E00}'..='\u{9FFF}' // CJK Unified Ideographs
        | '\u{F900}'..='\u{FAFF}' // CJK Compatibility Ideographs
        | '\u{20000}'..='\u{2FA1F}') // CJK Extensions B and later
}

pub(crate) fn children(tree: &LoroTree, parent: TreeParentId) -> Vec<TreeID> {
    tree.children(parent).unwrap_or_default()
}

fn sibling_index(tree: &LoroTree, parent: TreeParentId, node: TreeID) -> usize {
    children(tree, parent)
        .iter()
        .position(|n| *n == node)
        .unwrap_or(0)
}

fn ancestors(tree: &LoroTree, mut node: TreeID) -> usize {
    let mut depth = 0;
    while let Some(TreeParentId::Node(p)) = tree.parent(node) {
        depth += 1;
        node = p;
    }
    depth
}

fn is_descendant(tree: &LoroTree, mut node: TreeID, ancestor: TreeID) -> bool {
    while let Some(TreeParentId::Node(p)) = tree.parent(node) {
        if p == ancestor {
            return true;
        }
        node = p;
    }
    false
}

fn check_index(tree: &LoroTree, parent: TreeParentId, index: usize) -> Result<(), SheafError> {
    let len = children(tree, parent).len();
    if index > len {
        return Err(SheafError::invalid(format!(
            "index {index} is past the end ({len})"
        )));
    }
    Ok(())
}

fn check_offset(body: &LoroText, offset: u32) -> Result<(), SheafError> {
    check_range(body, offset, offset)
}

fn check_range(body: &LoroText, start: u32, end: u32) -> Result<(), SheafError> {
    let len = body.len_utf16();
    if start > end || end as usize > len {
        return Err(SheafError::invalid(format!(
            "range {start}..{end} is outside 0..{len}"
        )));
    }
    // The ends of the text split nothing, and that is where most typing happens.
    if [start as usize, end as usize]
        .iter()
        .all(|&at| at == 0 || at == len)
    {
        return Ok(());
    }
    // An offset between the two halves of a surrogate pair (an emoji, say) would corrupt the note
    // for every device that syncs it, so refuse it here.
    let text = body.to_string();
    for offset in [start, end] {
        if !on_char_boundary(&text, offset as usize) {
            return Err(SheafError::invalid(format!(
                "offset {offset} splits a character"
            )));
        }
    }
    Ok(())
}

fn on_char_boundary(text: &str, utf16_offset: usize) -> bool {
    let mut units = 0;
    for c in text.chars() {
        if units >= utf16_offset {
            break;
        }
        units += c.len_utf16();
    }
    units == utf16_offset
}

fn text_of(meta: &LoroMap) -> Result<LoroText, SheafError> {
    Ok(meta.ensure_mergeable_text(TEXT)?)
}

fn continuation(kind: &BlockKind) -> BlockKind {
    match kind {
        BlockKind::Bullet => BlockKind::Bullet,
        // It counts on from the one before it.
        BlockKind::Numbered { .. } => BlockKind::Numbered {
            start: None,
            goes_on: false,
        },
        BlockKind::Todo { .. } => BlockKind::Todo {
            checked: false,
            done_at: None,
        },
        BlockKind::Quote => BlockKind::Quote,
        _ => BlockKind::Paragraph,
    }
}

fn write_delta(body: &LoroText, delta: &[TextDelta]) -> Result<(), SheafError> {
    write_delta_at(body, body.len_utf16(), delta)
}

/// Inserts styled runs at a UTF-16 offset. Done run by run, in UTF-16 units throughout, so the offsets
/// never mix units.
fn write_delta_at(body: &LoroText, mut at: usize, delta: &[TextDelta]) -> Result<(), SheafError> {
    for op in delta {
        if let TextDelta::Insert { insert, attributes } = op {
            let len = insert.encode_utf16().count();
            body.insert_utf16(at, insert)?;
            for (key, value) in attributes.iter().flatten() {
                if Style::from_mark(key, value).is_some() {
                    body.mark_utf16(at..at + len, key, value.clone())?;
                }
            }
            at += len;
        }
    }
    Ok(())
}

pub(crate) fn read_block(id: TreeID, parent: Option<String>, depth: u32, meta: &LoroMap) -> Block {
    let kind = BlockKind::read(meta);
    let spans = match meta
        .get(TEXT)
        .and_then(|v| v.into_container().ok())
        .and_then(|c| c.into_text().ok())
    {
        Some(text) => spans(&text),
        None => Vec::new(),
    };
    Block {
        id: id.to_string(),
        parent,
        depth,
        kind,
        spans,
        ink: ink::read(meta),
    }
}

fn spans(text: &LoroText) -> Vec<Span> {
    let mut out: Vec<Span> = Vec::new();
    for op in text.to_delta() {
        let TextDelta::Insert { insert, attributes } = op else {
            continue;
        };
        let mut styles: Vec<Style> = attributes
            .iter()
            .flatten()
            .filter_map(|(k, v)| Style::from_mark(k, v))
            .collect();
        styles.sort_by_key(Style::rank);
        match out.last_mut() {
            Some(last) if last.styles == styles => last.text.push_str(&insert),
            _ => out.push(Span {
                text: insert,
                styles,
            }),
        }
    }
    out
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn the_letters_known_at_once_are_letters() {
        for c in '\0'..=char::MAX {
            assert_eq!(
                is_letter(c),
                c.is_alphanumeric() || is_ideograph(c),
                "U+{:04X}",
                c as u32
            );
        }
    }

    #[test]
    fn words_are_counted_in_any_script() {
        for (text, words) in [
            ("", 0),
            ("  one  two\tthree\n", 3),
            ("don't stop, well-known 3.14 and 1,000 - ok", 7),
            ("كَتَبَ أحمدُ الدرسَ، ســلام", 4),
            ("日本語 text", 4),
            ("a-", 1),
            ("'quoted'", 1),
        ] {
            assert_eq!(count_words(text), words, "{text:?}");
        }
    }
}
