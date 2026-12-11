use std::sync::Arc;

use loro::cursor::PosType;
use loro::{
    ExportMode, LoroDoc, LoroMap, LoroText, LoroTree, LoroValue, TextDelta, TreeID, TreeParentId,
    VersionVector,
};

use crate::block::TEXT;
use crate::style::style_config;
use crate::{Block, BlockKind, SheafError, Span, Style};
use crate::{search, tags};

const TITLE: &str = "title";
const BLOCKS: &str = "blocks";
/// A map of note-wide properties: whether it is pinned and which folder holds it.
const PROPS: &str = "props";
const PINNED: &str = "pinned";
const FOLDER: &str = "folder";

/// Where the cursor should go after a split or a merge.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct Caret {
    pub block: String,
    /// Offset in UTF-16 code units, the unit Kotlin strings use.
    pub offset: u32,
}

/// One note. Every method that changes the note commits, so one call is one undoable change that syncs.
/// All text offsets are UTF-16 code units.
#[derive(uniffi::Object)]
pub struct NoteDoc {
    doc: LoroDoc,
}

#[uniffi::export]
impl NoteDoc {
    /// A new, empty note. `peer` must be unique to this device and session; a random 64-bit value works.
    #[uniffi::constructor]
    pub fn new(peer: u64) -> Result<Arc<Self>, SheafError> {
        Ok(Arc::new(Self::with_peer(peer)?))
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
        Ok(Arc::new(note))
    }

    /// Merges changes from another copy of this note. Safe to call with changes it already has.
    pub fn import(&self, bytes: Vec<u8>) -> Result<(), SheafError> {
        self.doc.import(&bytes)?;
        Ok(())
    }

    /// The whole note, history included.
    pub fn export_snapshot(&self) -> Result<Vec<u8>, SheafError> {
        Ok(self.doc.export(ExportMode::Snapshot)?)
    }

    /// Changes made after `since` (a value from [`NoteDoc::version`]); an empty `since` means all of them.
    pub fn export_updates(&self, since: Vec<u8>) -> Result<Vec<u8>, SheafError> {
        let from = if since.is_empty() {
            VersionVector::default()
        } else {
            VersionVector::decode(&since)?
        };
        Ok(self.doc.export(ExportMode::updates(&from))?)
    }

    /// An opaque marker of which changes this copy has.
    pub fn version(&self) -> Vec<u8> {
        self.doc.oplog_vv().encode()
    }

    pub fn title(&self) -> String {
        self.title_text().to_string()
    }

    /// Replaces the title with the smallest edit, so concurrent title edits merge.
    pub fn set_title(&self, title: String) -> Result<(), SheafError> {
        self.title_text()
            .update(&title, Default::default())
            .map_err(|e| SheafError::Engine {
                reason: format!("{e:?}"),
            })?;
        self.doc.commit();
        Ok(())
    }

    /// Whether the note is pinned to the top of the library.
    pub fn pinned(&self) -> bool {
        matches!(
            self.props().get(PINNED).and_then(|v| v.into_value().ok()),
            Some(LoroValue::Bool(true))
        )
    }

    pub fn set_pinned(&self, pinned: bool) -> Result<(), SheafError> {
        if self.pinned() != pinned {
            self.props().insert(PINNED, pinned)?;
            self.doc.commit();
        }
        Ok(())
    }

    /// The id of the folder holding the note, or `None` when it is in no folder.
    pub fn folder(&self) -> Option<String> {
        match self.props().get(FOLDER).and_then(|v| v.into_value().ok()) {
            Some(LoroValue::String(s)) if !s.is_empty() => Some(s.to_string()),
            _ => None,
        }
    }

    pub fn set_folder(&self, folder: Option<String>) -> Result<(), SheafError> {
        if self.folder() == folder {
            return Ok(());
        }
        let props = self.props();
        match folder {
            Some(id) => props.insert(FOLDER, id)?,
            None => props.delete(FOLDER)?,
        }
        self.doc.commit();
        Ok(())
    }

    /// Hashtags written in the title and text (not in code blocks), each once, as first written.
    pub fn tags(&self) -> Vec<String> {
        self.tag_keys()
            .into_iter()
            .map(|(_, label)| label)
            .collect()
    }

    /// Every block in reading order.
    pub fn blocks(&self) -> Vec<Block> {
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
        self.doc.commit();
        Ok(id.to_string())
    }

    /// Deletes a block and everything nested in it.
    pub fn delete_block(&self, id: String) -> Result<(), SheafError> {
        let node = self.node(&id)?;
        self.tree().delete(node)?;
        self.doc.commit();
        Ok(())
    }

    /// Moves a block, with its children, under `parent` at `index`.
    pub fn move_block(
        &self,
        id: String,
        parent: Option<String>,
        index: u32,
    ) -> Result<(), SheafError> {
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
        self.doc.commit();
        Ok(())
    }

    pub fn set_kind(&self, id: String, kind: BlockKind) -> Result<(), SheafError> {
        let meta = self.meta(&id)?;
        kind.write(&meta)?;
        self.doc.commit();
        Ok(())
    }

    pub fn insert_text(&self, id: String, offset: u32, text: String) -> Result<(), SheafError> {
        let body = self.text(&id)?;
        check_offset(&body, offset)?;
        body.insert_utf16(offset as usize, &text)?;
        self.doc.commit();
        Ok(())
    }

    pub fn delete_text(&self, id: String, offset: u32, length: u32) -> Result<(), SheafError> {
        let body = self.text(&id)?;
        check_range(&body, offset, offset.saturating_add(length))?;
        body.delete_utf16(offset as usize, length as usize)?;
        self.doc.commit();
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
        let body = self.text(&id)?;
        check_range(&body, start, end)?;
        if start < end {
            body.mark_utf16(start as usize..end as usize, style.key(), style.value())?;
            self.doc.commit();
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
        let body = self.text(&id)?;
        check_range(&body, start, end)?;
        if start < end {
            body.unmark_utf16(start as usize..end as usize, style.key())?;
            self.doc.commit();
        }
        Ok(())
    }

    /// What Enter does: splits the block at `offset`. The text after the caret, with its styles, moves to a
    /// new block below; a heading continues as a paragraph and a todo as an unchecked todo. At the very start
    /// of a non-empty block, an empty block opens above instead and the caret stays put.
    pub fn split_block(&self, id: String, offset: u32) -> Result<Caret, SheafError> {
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
            self.doc.commit();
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
        self.doc.commit();
        Ok(Caret {
            block: below.to_string(),
            offset: 0,
        })
    }

    /// What Backspace at the start of a block does: joins it onto the block above in reading order and
    /// returns where the caret goes. Its children move up to take its place. An image or divider above is
    /// deleted instead. Returns `None` for the first block.
    pub fn merge_into_previous(&self, id: String) -> Result<Option<Caret>, SheafError> {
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
        if matches!(
            BlockKind::read(&prev_meta),
            BlockKind::Divider | BlockKind::Image { .. }
        ) {
            tree.delete(prev)?;
            self.doc.commit();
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

        let parent = tree.parent(node).unwrap_or(TreeParentId::Root);
        let mut index = sibling_index(&tree, parent, node);
        for child in children(&tree, TreeParentId::Node(node)) {
            index += 1;
            tree.mov_to(child, parent, index)?;
        }
        tree.delete(node)?;
        self.doc.commit();
        Ok(Some(Caret {
            block: prev.to_string(),
            offset: offset as u32,
        }))
    }

    /// The note as Markdown: the title as `# Title`, then its blocks. See `markdown` for the dialect.
    pub fn to_markdown(&self) -> String {
        crate::markdown::write(self)
    }

    /// Appends the blocks written in `markdown`. A leading `# Title` becomes the title if the note has none.
    pub fn append_markdown(&self, markdown: String) -> Result<(), SheafError> {
        crate::markdown::read(self, &markdown)
    }

    /// Title and block text, one block per line, for the search index.
    pub fn plain_text(&self) -> String {
        let mut out = self.title();
        for line in self.block_lines() {
            out.push('\n');
            out.push_str(&line);
        }
        out
    }
}

impl NoteDoc {
    /// Block text without the title, one block per line.
    pub(crate) fn body_text(&self) -> String {
        self.block_lines().join("\n")
    }

    /// Attachment hashes that image blocks point at.
    pub(crate) fn attachments(&self) -> Vec<String> {
        self.blocks()
            .into_iter()
            .filter_map(|b| match b.kind {
                BlockKind::Image { attachment } if !attachment.is_empty() => Some(attachment),
                _ => None,
            })
            .collect()
    }

    /// Hashtags as (folded key, label) pairs, unique by key.
    pub(crate) fn tag_keys(&self) -> Vec<(String, String)> {
        let mut texts = vec![self.title()];
        texts.extend(
            self.blocks()
                .into_iter()
                .filter(|b| !matches!(b.kind, BlockKind::Code { .. }))
                .map(|b| b.spans.into_iter().map(|s| s.text).collect::<String>()),
        );
        let mut out: Vec<(String, String)> = Vec::new();
        for label in texts.iter().flat_map(|t| tags::hashtags(t)) {
            let key = search::fold(&label);
            if !out.iter().any(|(k, _)| *k == key) {
                out.push((key, label));
            }
        }
        out
    }

    /// To-do blocks as (open, done).
    pub(crate) fn todo_counts(&self) -> (u32, u32) {
        self.blocks()
            .into_iter()
            .fold((0, 0), |(open, done), b| match b.kind {
                BlockKind::Todo { checked: true } => (open, done + 1),
                BlockKind::Todo { checked: false } => (open + 1, done),
                _ => (open, done),
            })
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
            .filter_map(|meta| text_of(&meta).ok())
            .map(|text| text.to_string())
            .collect()
    }
}

impl NoteDoc {
    fn with_peer(peer: u64) -> Result<Self, SheafError> {
        let doc = LoroDoc::new();
        doc.set_peer_id(peer)?;
        doc.config_text_style(style_config());
        doc.get_tree(BLOCKS).enable_fractional_index(0);
        Ok(Self { doc })
    }

    fn title_text(&self) -> LoroText {
        self.doc.get_text(TITLE)
    }

    fn props(&self) -> LoroMap {
        self.doc.get_map(PROPS)
    }

    fn tree(&self) -> LoroTree {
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

    fn meta(&self, id: &str) -> Result<LoroMap, SheafError> {
        Ok(self.tree().get_meta(self.node(id)?)?)
    }

    fn text(&self, id: &str) -> Result<LoroText, SheafError> {
        text_of(&self.meta(id)?)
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

fn children(tree: &LoroTree, parent: TreeParentId) -> Vec<TreeID> {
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
        BlockKind::Numbered => BlockKind::Numbered,
        BlockKind::Todo { .. } => BlockKind::Todo { checked: false },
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

fn read_block(id: TreeID, parent: Option<String>, depth: u32, meta: &LoroMap) -> Block {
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
