//! Tables: grids of plain-text cells kept in a note.
//!
//! Every row and column has a stable id, so an edit names the cell it means rather than a position that another
//! device may have shifted. Under the block's meta map a table keeps a movable list of row ids (`rows`), a movable
//! list of column ids (`columns`) and a map of cells (`cells`), keyed `row:column`. The first row is the header.
//!
//! - Rows and columns merge as list items: one added or moved here and a cell edited there both survive.
//! - A cell is a mergeable Loro text of its own rather than a last-writer-wins string, so two people typing in one
//!   cell both keep their words. It is made when the cell first gets text; a blank cell stores nothing.
//! - Deleting a row takes its id out of the list and leaves its cells where they are, out of sight. A cell edited
//!   on another device at the same time stays out of sight with them, so half a row never comes back, and undoing
//!   the delete brings the row back whole. A copy of the note doesn't take them along.
//!
//! Merges can leave the lists in states no single edit would, and reading settles them the same way everywhere:
//! an id listed twice (two devices undid the same delete) counts once, where it is first, and a table whose every
//! row or column was deleted, each on another device, reads as having one blank one.

use std::collections::HashSet;

use loro::{LoroMap, LoroMovableList, LoroText, LoroValue};

use crate::block::KIND;
use crate::drawing::new_stroke_id as new_id;
use crate::{NoteDoc, SheafError};

/// The most rows a table grows to, the header included.
pub const MAX_TABLE_ROWS: usize = 200;
/// The most columns a table grows to.
pub const MAX_TABLE_COLUMNS: usize = 20;
/// The size of a new table.
const NEW_ROWS: usize = 3;
const NEW_COLUMNS: usize = 2;

pub(crate) const TAG: &str = "table";
const CELLS: &str = "cells";

/// One row of a table.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct TableRow {
    /// Stable across devices; empty when making a table, and the engine gives it one.
    pub id: String,
    /// The text of each cell, one per column in the table's order.
    pub cells: Vec<String>,
}

/// What an operation works along.
#[derive(Debug, Clone, Copy)]
enum Axis {
    Row,
    Column,
}

impl Axis {
    fn key(self) -> &'static str {
        match self {
            Axis::Row => "rows",
            Axis::Column => "columns",
        }
    }

    fn name(self) -> &'static str {
        match self {
            Axis::Row => "row",
            Axis::Column => "column",
        }
    }

    fn limit(self) -> usize {
        match self {
            Axis::Row => MAX_TABLE_ROWS,
            Axis::Column => MAX_TABLE_COLUMNS,
        }
    }
}

#[uniffi::export]
impl NoteDoc {
    /// Makes the cell of table `id` at `row` and `column` (their ids) hold `text`, with the smallest edit, so typing
    /// in one cell on two devices merges. Edits close together in time undo as one step, as typing in a block does.
    pub fn set_table_cell(
        &self,
        id: String,
        row: String,
        column: String,
        text: String,
    ) -> Result<(), SheafError> {
        let _turn = self.turn();
        let meta = self.table(&id)?;
        for (axis, wanted) in [(Axis::Row, &row), (Axis::Column, &column)] {
            position(&ids(&meta, axis), axis, wanted)?;
        }
        if cell_text(&meta, &row, &column) == text {
            return Ok(());
        }
        list(&meta, Axis::Row)?;
        list(&meta, Axis::Column)?;
        write_cell(&meta, &row, &column, &text)?;
        self.commit();
        Ok(())
    }

    /// Puts `values`, rows of cells, into table `id` from the cell at `row` and `column` (their ids) on, over what is
    /// there, adding the rows and columns they need at the end: a paste from a spreadsheet, in one undo step. Fails
    /// with nothing changed when the table would grow past its limits.
    pub fn fill_table(
        &self,
        id: String,
        row: String,
        column: String,
        values: Vec<Vec<String>>,
    ) -> Result<(), SheafError> {
        let _turn = self.turn();
        self.change_table(&id, |meta| {
            let mut rows = ids(meta, Axis::Row);
            let mut columns = ids(meta, Axis::Column);
            let first_row = position(&rows, Axis::Row, &row)?;
            let first_column = position(&columns, Axis::Column, &column)?;
            let width = values.iter().map(Vec::len).max().unwrap_or(0);
            let grow = [
                (Axis::Row, &mut rows, first_row + values.len()),
                (Axis::Column, &mut columns, first_column + width),
            ];
            // Both limits first, so nothing is half done.
            if let Some((axis, _, need)) = grow.iter().find(|(axis, _, need)| *need > axis.limit())
            {
                return Err(SheafError::invalid(format!(
                    "a table can't have {need} {}s",
                    axis.name()
                )));
            }
            for (axis, have, need) in grow {
                let list = list(meta, axis)?;
                while have.len() < need {
                    let new = new_id()?;
                    list.push(new.as_str())?;
                    have.push(new);
                }
            }
            for (r, cells) in values.iter().enumerate() {
                for (c, text) in cells.iter().enumerate() {
                    let (row, column) = (&rows[first_row + r], &columns[first_column + c]);
                    if cell_text(meta, row, column) != *text {
                        write_cell(meta, row, column, text)?;
                    }
                }
            }
            Ok(())
        })
    }

    /// Adds a blank row to table `id` at `index` among its rows and returns the row's id. One undo step, like every
    /// change to a table's rows and columns.
    pub fn insert_table_row(&self, id: String, index: u32) -> Result<String, SheafError> {
        let _turn = self.turn();
        self.change_table(&id, |meta| insert(meta, Axis::Row, index as usize))
    }

    /// Deletes a row of table `id` with its cells. A table keeps at least one row.
    pub fn delete_table_row(&self, id: String, row: String) -> Result<(), SheafError> {
        let _turn = self.turn();
        self.change_table(&id, |meta| delete(meta, Axis::Row, &row))
    }

    /// Moves a row of table `id`, with its cells, so it ends up at `index` among the rows.
    pub fn move_table_row(&self, id: String, row: String, index: u32) -> Result<(), SheafError> {
        let _turn = self.turn();
        self.change_table(&id, |meta| relocate(meta, Axis::Row, &row, index as usize))
    }

    /// Adds a blank column to table `id` at `index` among its columns and returns the column's id.
    pub fn insert_table_column(&self, id: String, index: u32) -> Result<String, SheafError> {
        let _turn = self.turn();
        self.change_table(&id, |meta| insert(meta, Axis::Column, index as usize))
    }

    /// Deletes a column of table `id` with its cells. A table keeps at least one column.
    pub fn delete_table_column(&self, id: String, column: String) -> Result<(), SheafError> {
        let _turn = self.turn();
        self.change_table(&id, |meta| delete(meta, Axis::Column, &column))
    }

    /// Moves a column of table `id`, with its cells, so it ends up at `index` among the columns.
    pub fn move_table_column(
        &self,
        id: String,
        column: String,
        index: u32,
    ) -> Result<(), SheafError> {
        let _turn = self.turn();
        self.change_table(&id, |meta| {
            relocate(meta, Axis::Column, &column, index as usize)
        })
    }
}

impl NoteDoc {
    /// The meta map of table `id`; an error for a block that isn't a table.
    fn table(&self, id: &str) -> Result<LoroMap, SheafError> {
        let meta = self.meta(id)?;
        if !is_table(&meta) {
            return Err(SheafError::invalid(format!("block {id} is not a table")));
        }
        Ok(meta)
    }

    fn change_table<R>(
        &self,
        id: &str,
        change: impl FnOnce(&LoroMap) -> Result<R, SheafError>,
    ) -> Result<R, SheafError> {
        let meta = self.table(id)?;
        self.new_undo_step()?;
        let result = change(&meta)?;
        self.commit();
        self.new_undo_step()?;
        Ok(result)
    }
}

pub(crate) fn is_table(meta: &LoroMap) -> bool {
    matches!(
        meta.get(KIND).and_then(|v| v.into_value().ok()),
        Some(LoroValue::String(s)) if s.as_str() == TAG
    )
}

/// The table's column ids and rows, without changing the note.
pub(crate) fn read(meta: &LoroMap) -> (Vec<String>, Vec<TableRow>) {
    let columns = ids(meta, Axis::Column);
    let rows = ids(meta, Axis::Row)
        .into_iter()
        .map(|id| TableRow {
            cells: columns.iter().map(|c| cell_text(meta, &id, c)).collect(),
            id,
        })
        .collect();
    (columns, rows)
}

/// Whether no cell has a word in it.
pub(crate) fn is_blank(rows: &[TableRow]) -> bool {
    rows.iter()
        .all(|r| r.cells.iter().all(|c| c.trim().is_empty()))
}

/// The table's words on one line, for search, tags and the library's previews: `Item · Cost · Tent · 120`.
pub(crate) fn line(rows: &[TableRow]) -> String {
    rows.iter()
        .flat_map(|r| &r.cells)
        .map(|c| c.split_whitespace().collect::<Vec<_>>().join(" "))
        .filter(|c| !c.is_empty())
        .collect::<Vec<_>>()
        .join(" · ")
}

/// Checks a whole table given at once. One with neither rows nor columns is fine: see [`write`].
pub(crate) fn validate(columns: &[String], rows: &[TableRow]) -> Result<(), SheafError> {
    if columns.is_empty() && rows.is_empty() {
        return Ok(());
    }
    for (axis, len) in [(Axis::Row, rows.len()), (Axis::Column, columns.len())] {
        if len == 0 || len > axis.limit() {
            return Err(SheafError::invalid(format!(
                "a table needs 1 to {} {}s, not {len}",
                axis.limit(),
                axis.name()
            )));
        }
    }
    if rows.iter().any(|r| r.cells.len() > columns.len()) {
        return Err(SheafError::invalid(
            "a table row has more cells than columns",
        ));
    }
    let row_ids: Vec<&String> = rows.iter().map(|r| &r.id).collect();
    for given in [row_ids, columns.iter().collect()] {
        let mut seen = HashSet::new();
        for id in given.into_iter().filter(|id| !id.is_empty()) {
            if !id.chars().all(|c| c.is_ascii_alphanumeric()) || !seen.insert(id) {
                return Err(SheafError::invalid(format!(
                    "{id:?} can't be the id of a table's row or column here"
                )));
            }
        }
    }
    Ok(())
}

/// Makes the block's table hold these columns and rows, giving ids to those without one; nothing changes when it
/// already does. With neither, the block keeps the table it held before it was another kind of block, or gets a
/// new blank one.
pub(crate) fn write(
    meta: &LoroMap,
    columns: &[String],
    rows: &[TableRow],
) -> Result<(), SheafError> {
    if columns.is_empty() && rows.is_empty() {
        if stored(meta, Axis::Row).is_empty() && stored(meta, Axis::Column).is_empty() {
            for (axis, count) in [(Axis::Row, NEW_ROWS), (Axis::Column, NEW_COLUMNS)] {
                let list = meta.ensure_mergeable_movable_list(axis.key())?;
                for _ in 0..count {
                    list.push(new_id()?)?;
                }
            }
        }
        return Ok(());
    }
    if read(meta) == (columns.to_vec(), rows.to_vec()) {
        return Ok(());
    }
    let named = |id: &String| {
        if id.is_empty() {
            new_id()
        } else {
            Ok(id.clone())
        }
    };
    let columns: Vec<String> = columns.iter().map(named).collect::<Result<_, _>>()?;
    let row_ids: Vec<String> = rows
        .iter()
        .map(|r| named(&r.id))
        .collect::<Result<_, _>>()?;
    for (axis, wanted) in [(Axis::Column, &columns), (Axis::Row, &row_ids)] {
        let list = meta.ensure_mergeable_movable_list(axis.key())?;
        list.clear()?;
        for id in wanted {
            list.push(id.as_str())?;
        }
    }
    for (id, row) in row_ids.iter().zip(rows) {
        for (i, column) in columns.iter().enumerate() {
            let text = row.cells.get(i).map_or("", String::as_str);
            if cell_text(meta, id, column) != text {
                write_cell(meta, id, column, text)?;
            }
        }
    }
    Ok(())
}

// ---------------------------------------------------------------------------------------------------------
// Rows and columns
// ---------------------------------------------------------------------------------------------------------

/// The ids in an axis's list, each with its index there. An id listed twice counts where it is first.
fn stored(meta: &LoroMap, axis: Axis) -> Vec<(usize, String)> {
    let Some(list) = meta
        .get(axis.key())
        .and_then(|v| v.into_container().ok())
        .and_then(|c| c.into_movable_list().ok())
    else {
        return Vec::new();
    };
    let mut seen = HashSet::new();
    list.to_vec()
        .into_iter()
        .enumerate()
        .filter_map(|(i, v)| match v {
            LoroValue::String(s) if seen.insert(s.to_string()) => Some((i, s.to_string())),
            _ => None,
        })
        .collect()
}

/// The ids of the table's rows or columns, never none: an empty list reads as one blank row or column.
fn ids(meta: &LoroMap, axis: Axis) -> Vec<String> {
    let ids: Vec<String> = stored(meta, axis).into_iter().map(|(_, id)| id).collect();
    if ids.is_empty() {
        vec![blank_id(meta, axis)]
    } else {
        ids
    }
}

/// The id of the row or column an empty list stands for: the first number no written cell belongs to, so every
/// device picks the same one and nothing deleted shows in it.
fn blank_id(meta: &LoroMap, axis: Axis) -> String {
    let written: HashSet<String> = cells(meta)
        .map(|cells| cells.keys().map(|k| k.to_string()).collect::<Vec<_>>())
        .unwrap_or_default()
        .into_iter()
        .filter_map(|key| {
            let (row, column) = key.split_once(':')?;
            Some(match axis {
                Axis::Row => row.to_owned(),
                Axis::Column => column.to_owned(),
            })
        })
        .collect();
    let mut n = 0usize;
    while written.contains(&n.to_string()) {
        n += 1;
    }
    n.to_string()
}

/// An axis's list, ready to change: the blank row or column an empty list stands for is written down first.
fn list(meta: &LoroMap, axis: Axis) -> Result<LoroMovableList, SheafError> {
    let list = meta.ensure_mergeable_movable_list(axis.key())?;
    if stored(meta, axis).is_empty() {
        list.push(blank_id(meta, axis))?;
    }
    Ok(list)
}

fn position(ids: &[String], axis: Axis, id: &str) -> Result<usize, SheafError> {
    ids.iter()
        .position(|i| i == id)
        .ok_or_else(|| SheafError::invalid(format!("the table has no {} {id}", axis.name())))
}

fn insert(meta: &LoroMap, axis: Axis, index: usize) -> Result<String, SheafError> {
    let count = ids(meta, axis).len();
    if index > count {
        return Err(SheafError::invalid(format!(
            "index {index} is past the end ({count})"
        )));
    }
    if count >= axis.limit() {
        return Err(SheafError::invalid(format!(
            "a table holds at most {} {}s",
            axis.limit(),
            axis.name()
        )));
    }
    let list = list(meta, axis)?;
    let at = stored(meta, axis)
        .get(index)
        .map_or(list.len(), |(raw, _)| *raw);
    let id = new_id()?;
    list.insert(at, id.as_str())?;
    Ok(id)
}

fn delete(meta: &LoroMap, axis: Axis, id: &str) -> Result<(), SheafError> {
    let ids = ids(meta, axis);
    position(&ids, axis, id)?;
    if ids.len() == 1 {
        return Err(SheafError::invalid(format!(
            "a table keeps at least one {}",
            axis.name()
        )));
    }
    remove(&list(meta, axis)?, id, 0)
}

fn relocate(meta: &LoroMap, axis: Axis, id: &str, index: usize) -> Result<(), SheafError> {
    let ids = ids(meta, axis);
    let from = position(&ids, axis, id)?;
    if index >= ids.len() {
        return Err(SheafError::invalid(format!(
            "index {index} is past the end ({})",
            ids.len() - 1
        )));
    }
    if from == index {
        return Ok(());
    }
    let list = list(meta, axis)?;
    // Listed twice, the row must not stay behind where its other mention is.
    remove(&list, id, 1)?;
    let stored = stored(meta, axis);
    list.mov(stored[from].0, stored[index].0)?;
    Ok(())
}

/// Takes every mention of `id` after the first `keep` out of `list`.
fn remove(list: &LoroMovableList, id: &str, keep: usize) -> Result<(), SheafError> {
    let mentions: Vec<usize> = list
        .to_vec()
        .iter()
        .enumerate()
        .filter(|(_, v)| matches!(v, LoroValue::String(s) if s.as_str() == id))
        .map(|(i, _)| i)
        .collect();
    for &at in mentions.iter().skip(keep).rev() {
        list.delete(at, 1)?;
    }
    Ok(())
}

// ---------------------------------------------------------------------------------------------------------
// Cells
// ---------------------------------------------------------------------------------------------------------

fn cells(meta: &LoroMap) -> Option<LoroMap> {
    meta.get(CELLS)
        .and_then(|v| v.into_container().ok())
        .and_then(|c| c.into_map().ok())
}

fn cell_key(row: &str, column: &str) -> String {
    format!("{row}:{column}")
}

fn cell_text(meta: &LoroMap, row: &str, column: &str) -> String {
    cells(meta)
        .and_then(|cells| cells.get(&cell_key(row, column)))
        .and_then(|v| v.into_container().ok())
        .and_then(|c| c.into_text().ok())
        .map(|text: LoroText| text.to_string())
        .unwrap_or_default()
}

fn write_cell(meta: &LoroMap, row: &str, column: &str, text: &str) -> Result<(), SheafError> {
    meta.ensure_mergeable_map(CELLS)?
        .ensure_mergeable_text(&cell_key(row, column))?
        .update(text, Default::default())
        .map_err(|e| SheafError::Engine {
            reason: format!("{e:?}"),
        })
}
