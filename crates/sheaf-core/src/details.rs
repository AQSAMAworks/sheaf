//! What a note carries beside its text: its look (colour, typeface, paper), an emoji, a date of its own, a lock and
//! a reminder.
//!
//! They live in the note's `props` map beside its pin and folder, one key each, so they sync and two devices that
//! change different ones both keep their change. Colours, typefaces and papers are names from the app's own sets; a
//! colour may also be a plain `#rrggbb`. A name this version doesn't know is kept as it is.
//!
//! A locked note keeps its text out of everything the library shows without opening it (previews, search, the
//! sentence around a link, to-dos, pictures). The lock is a promise the app keeps on screen; it doesn't encrypt.

use loro::{LoroMap, LoroValue};

use crate::{NoteDoc, SheafError};

const COLOR: &str = "color";
const FONT: &str = "font";
const PAPER: &str = "paper";
const EMOJI: &str = "emoji";
const DATE: &str = "date";
const LOCKED: &str = "locked";
const REMIND_AT: &str = "remind_at";

const MAX_NAME_CHARS: usize = 32;
/// One emoji can be several code points long (families, flags, skin tones); a sentence can't pass for one.
const MAX_EMOJI_CHARS: usize = 16;

/// A note's look and its other properties. `None` leaves each to the app's own default.
#[derive(Debug, Clone, PartialEq, Eq, Default, uniffi::Record)]
pub struct NoteDetails {
    /// A colour of the app's palette by name, or `#rrggbb`. `None` takes the folder's, or the app's own.
    pub color: Option<String>,
    pub font: Option<String>,
    pub paper: Option<String>,
    pub emoji: Option<String>,
    /// The day and time the note is about, in milliseconds since the Unix epoch, when it isn't when it was made.
    pub date: Option<i64>,
    pub locked: bool,
    /// When to remind of the note, in milliseconds since the Unix epoch.
    pub remind_at: Option<i64>,
}

#[uniffi::export]
impl NoteDoc {
    pub fn details(&self) -> NoteDetails {
        let _turn = self.turn();
        let props = self.props();
        NoteDetails {
            color: string(&props, COLOR),
            font: string(&props, FONT),
            paper: string(&props, PAPER),
            emoji: string(&props, EMOJI),
            date: number(&props, DATE),
            locked: matches!(value(&props, LOCKED), Some(LoroValue::Bool(true))),
            remind_at: number(&props, REMIND_AT),
        }
    }

    /// Makes the note's details `details`, writing only those that differ. Like a pin, they aren't undoable.
    pub fn set_details(&self, details: NoteDetails) -> Result<(), SheafError> {
        let _turn = self.turn();
        let wanted = details.validated()?;
        let now = self.details();
        if now == wanted {
            return Ok(());
        }
        let props = self.props();
        put(&props, COLOR, now.color, wanted.color)?;
        put(&props, FONT, now.font, wanted.font)?;
        put(&props, PAPER, now.paper, wanted.paper)?;
        put(&props, EMOJI, now.emoji, wanted.emoji)?;
        put(&props, DATE, now.date, wanted.date)?;
        put(&props, REMIND_AT, now.remind_at, wanted.remind_at)?;
        if now.locked != wanted.locked {
            props.insert(LOCKED, wanted.locked)?;
        }
        self.commit_props();
        Ok(())
    }
}

impl NoteDetails {
    /// Trimmed, with blanks as `None`; an error for a name no palette could hold.
    fn validated(mut self) -> Result<Self, SheafError> {
        for name in [&mut self.color, &mut self.font, &mut self.paper] {
            *name = name
                .take()
                .map(|n| n.trim().to_owned())
                .filter(|n| !n.is_empty());
            if let Some(n) = name
                && (n.chars().count() > MAX_NAME_CHARS
                    || !n
                        .chars()
                        .all(|c| c.is_ascii_alphanumeric() || matches!(c, '-' | '_' | '#')))
            {
                return Err(SheafError::invalid(format!("{n:?} is not a look's name")));
            }
        }
        self.emoji = self
            .emoji
            .map(|e| e.trim().to_owned())
            .filter(|e| !e.is_empty());
        if self
            .emoji
            .as_ref()
            .is_some_and(|e| e.chars().count() > MAX_EMOJI_CHARS)
        {
            return Err(SheafError::invalid("a note's emoji is one emoji"));
        }
        Ok(self)
    }
}

fn value(props: &LoroMap, key: &str) -> Option<LoroValue> {
    props.get(key).and_then(|v| v.into_value().ok())
}

fn string(props: &LoroMap, key: &str) -> Option<String> {
    match value(props, key) {
        Some(LoroValue::String(s)) if !s.is_empty() => Some(s.to_string()),
        _ => None,
    }
}

fn number(props: &LoroMap, key: &str) -> Option<i64> {
    match value(props, key) {
        Some(LoroValue::I64(n)) => Some(n),
        _ => None,
    }
}

fn put<T: PartialEq + Into<LoroValue>>(
    props: &LoroMap,
    key: &str,
    now: Option<T>,
    wanted: Option<T>,
) -> Result<(), SheafError> {
    if now == wanted {
        return Ok(());
    }
    match wanted {
        Some(v) => props.insert(key, v)?,
        None => props.delete(key)?,
    }
    Ok(())
}
