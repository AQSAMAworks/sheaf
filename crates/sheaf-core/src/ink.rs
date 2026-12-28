//! Ink drawn over a note: on its words, its pictures, its tables, or in the margin.
//!
//! Text reflows with the width of the window and the size of the letters, so ink can't be kept at a place on the
//! page. Each stroke belongs to the block it was drawn on, in a mergeable list under that block, with y counted from
//! the top of the block (negative above it). Ink therefore moves with its block, goes with it when it is deleted, and
//! syncs, merges and undoes as a drawing's strokes do.
//!
//! What a unit is depends on the block, so ink stays where it was put as the page changes:
//! - over a picture or a drawing, which grow with the page, the block is [`crate::CANVAS_WIDTH`] units wide;
//! - over anything else, 5 units are one dp at the default text size. x counts rightwards from the page's left edge,
//!   or, when negative, leftwards from its right edge, which is where right-to-left lines start.

use loro::{LoroList, LoroMap};

use crate::drawing::{self, Area, Stroke};
use crate::{BlockKind, NoteDoc, SheafError};

/// A block's list of ink. Left in place when the block becomes another kind.
pub(crate) const INK: &str = "ink";
/// How far from its block's corner a point may lie, in any direction: a few screens, more than one stroke reaches.
const REACH: i32 = 40_000;
const AROUND: Area = Area {
    left: -REACH,
    right: REACH,
    top: -REACH,
    bottom: REACH,
};

/// Some strokes over one block.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct InkOnBlock {
    pub block: String,
    /// The ids of the strokes.
    pub strokes: Vec<String>,
}

#[uniffi::export]
impl NoteDoc {
    /// Adds `stroke` over block `id` and returns the stroke's id (a new one when it has none). Each stroke is an
    /// undo step of its own.
    pub fn add_ink(&self, id: String, stroke: Stroke) -> Result<String, SheafError> {
        let _turn = self.turn();
        let list = self.meta(&id)?.ensure_mergeable_list(INK)?;
        let mut stroke = checked(stroke)?;
        if stroke.id.is_empty() {
            stroke.id = drawing::new_stroke_id()?;
        }
        self.new_undo_step()?;
        list.push(stroke.encode())?;
        self.commit();
        self.new_undo_step()?;
        Ok(stroke.id)
    }

    /// Changes the ink over block `id` in one undo step, as [`NoteDoc::change_strokes`] does a drawing's.
    pub fn change_ink(
        &self,
        id: String,
        gone: Vec<String>,
        put: Vec<Stroke>,
    ) -> Result<Vec<String>, SheafError> {
        let _turn = self.turn();
        let list = self.meta(&id)?.ensure_mergeable_list(INK)?;
        let put = put
            .into_iter()
            .map(checked)
            .collect::<Result<Vec<_>, _>>()?;
        self.new_undo_step()?;
        let ids = drawing::change(&list, &gone, put)?;
        self.commit();
        self.new_undo_step()?;
        Ok(ids)
    }

    /// Changes what a block is and the ink over it together, in one undo step: a picture that was cut has other
    /// attachments, and its ink lies elsewhere. `gone` and `put` are as in [`NoteDoc::change_ink`].
    pub fn change_with_ink(
        &self,
        id: String,
        kind: BlockKind,
        gone: Vec<String>,
        put: Vec<Stroke>,
    ) -> Result<Vec<String>, SheafError> {
        let _turn = self.turn();
        let meta = self.meta(&id)?;
        let put = put
            .into_iter()
            .map(checked)
            .collect::<Result<Vec<_>, _>>()?;
        self.new_undo_step()?;
        kind.write(&meta)?;
        let ids = if gone.is_empty() && put.is_empty() {
            Vec::new()
        } else {
            drawing::change(&meta.ensure_mergeable_list(INK)?, &gone, put)?
        };
        self.commit();
        self.new_undo_step()?;
        Ok(ids)
    }

    /// Erases strokes over any number of blocks, in one change and one undo step. Blocks and strokes that have gone
    /// meanwhile are skipped. Returns how many were erased.
    pub fn erase_ink(&self, ink: Vec<InkOnBlock>) -> Result<u32, SheafError> {
        let _turn = self.turn();
        self.new_undo_step()?;
        let mut erased = 0;
        for on in ink {
            let Ok(meta) = self.meta(&on.block) else {
                continue;
            };
            if let Some(list) = list_of(&meta) {
                erased += drawing::erase(&list, &on.strokes)?;
            }
        }
        if erased > 0 {
            self.commit();
        }
        self.new_undo_step()?;
        Ok(erased)
    }

    /// Erases all the ink over the note's blocks in one undoable change.
    pub fn clear_ink(&self) -> Result<(), SheafError> {
        let _turn = self.turn();
        self.new_undo_step()?;
        let mut cleared = false;
        for block in self.blocks() {
            if let Some(list) = list_of(&self.meta(&block.id)?)
                && !list.is_empty()
            {
                list.delete(0, list.len())?;
                cleared = true;
            }
        }
        if cleared {
            self.commit();
        }
        self.new_undo_step()?;
        Ok(())
    }
}

/// The ink over the block with this `meta`. Reading never changes the note.
pub(crate) fn read(meta: &LoroMap) -> Vec<Stroke> {
    list_of(meta)
        .map(|list| drawing::read_strokes(&list, &AROUND))
        .unwrap_or_default()
}

/// Adds `strokes` to the ink over a block, keeping their ids. The caller commits.
pub(crate) fn append(meta: &LoroMap, strokes: &[Stroke]) -> Result<(), SheafError> {
    if strokes.is_empty() {
        return Ok(());
    }
    let list = meta.ensure_mergeable_list(INK)?;
    for stroke in strokes {
        let mut stroke = checked(stroke.clone())?;
        if stroke.id.is_empty() {
            stroke.id = drawing::new_stroke_id()?;
        }
        list.push(stroke.encode())?;
    }
    Ok(())
}

/// Reads one stroke of ink back from its text.
pub(crate) fn decode(text: &str) -> Option<Stroke> {
    Stroke::decode_in(text, &AROUND)
}

fn checked(stroke: Stroke) -> Result<Stroke, SheafError> {
    stroke.validated_in(&AROUND)
}

fn list_of(meta: &LoroMap) -> Option<LoroList> {
    meta.get(INK)
        .and_then(|v| v.into_container().ok())
        .and_then(|c| c.into_list().ok())
}
