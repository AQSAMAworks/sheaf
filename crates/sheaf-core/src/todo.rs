//! When a to-do was ticked.
//!
//! The date shown is the block's `done`, in milliseconds. Which date is the right one is only a question when a to-do is
//! ticked again, and there the rule follows what most likely happened: a box touched by mistake is put right within
//! [`SLIP_MS`], and then nothing has happened, so the earlier date comes back; later than that the to-do was opened again
//! and done again, so the new date counts. The dates before it are kept, and any of them can be chosen instead.
//!
//! An app from before these dates ticks a box without touching them, so a to-do opened here, ticked there and seen here
//! again shows the date it had before. Known and left: nothing in the note says that it happened.

use loro::{LoroMap, LoroValue};

use crate::{BlockKind, NoteDoc, SheafError};

/// The date of a ticked to-do.
pub(crate) const DONE: &str = "done";
/// What has happened to the box, in one value so that two devices never mix theirs: `<unticked at>|<the date it had
/// then>|<every date, oldest first>`.
const TICKS: &str = "ticks";
/// A tick taken off, or put back, within this long was a slip of the finger.
pub const SLIP_MS: i64 = 10 * 60 * 1000;
/// So many dates are kept; the first of them always is.
const MAX_TICKS: usize = 12;

#[derive(Default)]
struct Ticks {
    undone_at: i64,
    had: i64,
    all: Vec<i64>,
}

impl Ticks {
    fn read(meta: &LoroMap) -> Self {
        let Some(LoroValue::String(text)) = meta.get(TICKS).and_then(|v| v.into_value().ok())
        else {
            return Self::default();
        };
        let mut parts = text.split('|');
        let mut number = || {
            parts
                .next()
                .and_then(|p| p.parse::<i64>().ok())
                .unwrap_or(0)
        };
        let (undone_at, had) = (number(), number());
        let all = parts
            .next()
            .unwrap_or("")
            .split(',')
            .filter_map(|p| p.parse().ok())
            .take(MAX_TICKS)
            .collect();
        Self {
            undone_at,
            had,
            all,
        }
    }

    fn write(&self, meta: &LoroMap) -> Result<(), SheafError> {
        let all: Vec<String> = self.all.iter().map(i64::to_string).collect();
        meta.insert(
            TICKS,
            format!("{}|{}|{}", self.undone_at, self.had, all.join(",")),
        )?;
        Ok(())
    }

    fn add(&mut self, at: i64) {
        self.all.retain(|t| *t != at);
        self.all.push(at);
        self.all.sort_unstable();
        while self.all.len() > MAX_TICKS {
            self.all.remove(1);
        }
    }
}

#[uniffi::export]
impl NoteDoc {
    /// Ticks or unticks the to-do `id` at `now` (milliseconds) and gives it its date; see the module for which one.
    /// A block that is no to-do, or is as asked already, stays as it is.
    pub fn tick(&self, id: String, checked: bool, now: i64) -> Result<(), SheafError> {
        let _turn = self.turn();
        let meta = self.meta(&id)?;
        let BlockKind::Todo {
            checked: was,
            done_at,
        } = BlockKind::read(&meta)
        else {
            return Ok(());
        };
        if was == checked {
            return Ok(());
        }
        let mut ticks = Ticks::read(&meta);
        let done_at = if checked {
            let slipped = ticks.had > 0 && (0..=SLIP_MS).contains(&(now - ticks.undone_at));
            let at = if slipped { ticks.had } else { now };
            ticks.add(at);
            ticks.undone_at = 0;
            ticks.had = 0;
            Some(at)
        } else {
            if let Some(at) = done_at {
                // Ticked by mistake: it never happened, whatever is ticked later.
                if (0..=SLIP_MS).contains(&(now - at)) {
                    ticks.all.retain(|t| *t != at);
                }
                ticks.had = at;
                ticks.undone_at = now;
            }
            None
        };
        ticks.write(&meta)?;
        BlockKind::Todo { checked, done_at }.write(&meta)?;
        self.commit();
        Ok(())
    }

    /// Gives the ticked to-do `id` the date `at` instead of the one it has, or none at all.
    pub fn set_done_at(&self, id: String, at: Option<i64>) -> Result<(), SheafError> {
        let _turn = self.turn();
        let meta = self.meta(&id)?;
        let BlockKind::Todo {
            checked: true,
            done_at,
        } = BlockKind::read(&meta)
        else {
            return Err(SheafError::invalid(
                "only a ticked to-do has a date it was done",
            ));
        };
        if done_at == at {
            return Ok(());
        }
        if let Some(at) = at {
            let mut ticks = Ticks::read(&meta);
            ticks.add(at);
            ticks.write(&meta)?;
        }
        BlockKind::Todo {
            checked: true,
            done_at: at,
        }
        .write(&meta)?;
        self.commit();
        Ok(())
    }

    /// Every date the to-do `id` was ticked on that is still known, oldest first.
    pub fn tick_dates(&self, id: String) -> Result<Vec<i64>, SheafError> {
        let _turn = self.turn();
        Ok(Ticks::read(&self.meta(&id)?).all)
    }
}
