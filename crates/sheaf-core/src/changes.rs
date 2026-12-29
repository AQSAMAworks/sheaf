//! What changed in an open note since someone last asked, so that a tick or a line moved in a note of thousands of lines
//! costs reading the lines it touched and not all of them.
//!
//! Loro says which containers each commit, undo and import changed. A block's own containers name their block; a change
//! of the tree means that the order is walked again (without reading what the blocks say) and compared with the order
//! there was, so what is told never depends on how a move was made.

use std::collections::{HashMap, HashSet};
use std::ops::Range;
use std::sync::{Arc, Mutex, MutexGuard, PoisonError};

use loro::event::DiffEvent;
use loro::{ContainerTrait, Index, LoroDoc, TreeID, TreeParentId};

use crate::Block;
use crate::doc::{NoteDoc, children, read_block};

/// What is different in a note's blocks, see [`NoteDoc::changes`].
#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct NoteChanges {
    /// Where in reading order lines came, went or moved: from this one on...
    pub from: u32,
    /// ...so many of the lines there were...
    pub gone: u32,
    /// ...gave way to the blocks with these ids.
    pub lines: Vec<String>,
    /// The blocks that are new, say or are something else, or stand under another block than before. All others are as they were.
    pub blocks: Vec<Block>,
}

/// Where a block stands.
#[derive(Clone, Copy, PartialEq)]
struct Line {
    id: TreeID,
    parent: TreeParentId,
    depth: u32,
}

/// What Loro said since the last [`NoteDoc::changes`].
#[derive(Default)]
struct Touched {
    order: bool,
    blocks: HashSet<TreeID>,
}

/// [`NoteChanges`] for the core's own use.
pub(crate) struct News {
    from: usize,
    gone: usize,
    /// Where the lines that came are now.
    lines: Range<usize>,
    pub blocks: Vec<(TreeID, Block)>,
}

/// What someone knows of a note: the app what it shows, and the store what it keeps about it (see `digest`).
pub(crate) struct Watch {
    touched: Arc<Mutex<Touched>>,
    /// The lines as they were when it was last asked.
    lines: Vec<Line>,
}

#[uniffi::export]
impl NoteDoc {
    /// What changed in the blocks since this was last called, by an edit, an undo or an import; the first time that is all of them.
    /// For one caller only: what it was told once it isn't told again.
    pub fn changes(&self) -> NoteChanges {
        let _turn = self.turn();
        let mut watch = lock(&self.watch);
        let first = watch.is_none();
        let watch = watch.get_or_insert_with(|| Watch::over(self.loro()));
        let news = watch.news(self);
        if first {
            // All of it was just read, so the first save needn't read it again while someone types.
            self.digest_from(&news.blocks);
        }
        NoteChanges {
            from: news.from as u32,
            gone: news.gone as u32,
            lines: watch.lines[news.lines]
                .iter()
                .map(|line| line.id.to_string())
                .collect(),
            blocks: news.blocks.into_iter().map(|(_, block)| block).collect(),
        }
    }
}

impl Watch {
    /// What is different from the lines it has, which it brings up to the note. The first time that is all of them.
    pub(crate) fn news(&mut self, note: &NoteDoc) -> News {
        let touched = std::mem::take(&mut *lock(&self.touched));
        let before = std::mem::take(&mut self.lines);
        let now = if touched.order {
            note.lines()
        } else {
            before.clone()
        };
        let from = before.iter().zip(&now).take_while(|(a, b)| a == b).count();
        let same_end = before[from..]
            .iter()
            .rev()
            .zip(now[from..].iter().rev())
            .take_while(|(a, b)| a == b)
            .count();
        let moved = from..now.len() - same_end;
        let gone = before.len() - same_end - from;
        let stood: HashMap<TreeID, &Line> = before[from..from + gone]
            .iter()
            .map(|line| (line.id, line))
            .collect();

        let tree = note.tree();
        let blocks = now
            .iter()
            .enumerate()
            .filter(|(at, line)| {
                touched.blocks.contains(&line.id)
                    || moved.contains(at) && stood.get(&line.id) != Some(line)
            })
            .filter_map(|(_, line)| {
                let parent = match line.parent {
                    TreeParentId::Node(id) => Some(id.to_string()),
                    _ => None,
                };
                let meta = tree.get_meta(line.id).ok()?;
                Some((line.id, read_block(line.id, parent, line.depth, &meta)))
            })
            .collect();
        self.lines = now;
        News {
            from,
            gone,
            lines: moved,
            blocks,
        }
    }

    /// Brings it up to the note without reading the blocks, for someone who has them.
    pub(crate) fn catch_up_unread(&mut self, note: &NoteDoc) {
        *lock(&self.touched) = Touched::default();
        self.lines = note.lines();
    }

    /// The blocks in reading order, as of the last [`Self::news`].
    pub(crate) fn order(&self) -> impl ExactSizeIterator<Item = TreeID> + '_ {
        self.lines.iter().map(|line| line.id)
    }
}

impl NoteDoc {
    /// Every block's place, in reading order.
    fn lines(&self) -> Vec<Line> {
        let tree = self.tree();
        let mut out = Vec::new();
        let mut stack = vec![(
            TreeParentId::Root,
            0,
            children(&tree, TreeParentId::Root).into_iter(),
        )];
        while let Some((parent, depth, siblings)) = stack.last_mut() {
            let Some(id) = siblings.next() else {
                stack.pop();
                continue;
            };
            let (parent, depth) = (*parent, *depth);
            out.push(Line { id, parent, depth });
            let here = TreeParentId::Node(id);
            let nested = children(&tree, here);
            if !nested.is_empty() {
                stack.push((here, depth + 1, nested.into_iter()));
            }
        }
        out
    }
}

impl Watch {
    pub(crate) fn over(doc: &LoroDoc) -> Self {
        let touched = Arc::new(Mutex::new(Touched {
            order: true,
            blocks: HashSet::new(),
        }));
        let tree = doc.get_tree(crate::doc::BLOCKS).id();
        let heard = touched.clone();
        // Loro keeps it as long as the note is open.
        doc.subscribe_root(Arc::new(move |event: DiffEvent| {
            let mut touched = lock(&heard);
            for change in &event.events {
                let block = change.path.iter().find_map(|(_, at)| match at {
                    Index::Node(id) => Some(*id),
                    _ => None,
                });
                if let Some(id) = block {
                    touched.blocks.insert(id);
                } else if *change.target == tree {
                    touched.order = true;
                }
            }
        }))
        .detach();
        Self {
            touched,
            lines: Vec::new(),
        }
    }
}

/// What is behind [`Mutex`] here is whole whatever stopped the thread that had it.
pub(crate) fn lock<T>(mutex: &Mutex<T>) -> MutexGuard<'_, T> {
    mutex.lock().unwrap_or_else(PoisonError::into_inner)
}
