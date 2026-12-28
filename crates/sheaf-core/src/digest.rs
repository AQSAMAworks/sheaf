//! What the library keeps about a note, gathered in one walk over its blocks.
//!
//! A save copies a note's text, to-dos, hashtags, links and pictures into the store. Reading the document is the
//! costly part of that, so it is read once, here, and everything else is worked out from what was read.

use crate::links::{self, NoteLink};
use crate::{BlockKind, NoteDetails, NoteDoc, Stroke, doc, drawing, search, table, tags};

/// The longest preview a list shows, in characters.
const PREVIEW_CHARS: usize = 160;

pub(crate) struct Digest {
    pub title: String,
    pub details: NoteDetails,
    pub pinned: bool,
    pub folder: Option<String>,
    /// The blocks' text without the title, one block per line.
    pub body: String,
    pub open_todos: u32,
    pub done_todos: u32,
    /// Words in the title and text.
    pub words: u32,
    /// Hashtags as (folded key, label) pairs, unique by key, in reading order.
    pub tags: Vec<(String, String)>,
    pub links: Vec<NoteLink>,
    /// The files it uses, by their hashes, in reading order: its covers, its pictures, those of its drawings and maps, and its
    /// recordings.
    pub attachments: Vec<String>,
    /// The picture a list shows it by: its cover, its first, or the map of its first place.
    picture: Option<String>,
    map: Option<String>,
    /// How long its recordings are together, in milliseconds.
    pub voice_ms: u32,
    pub drawings: Vec<Vec<Stroke>>,
}

impl Digest {
    pub(crate) fn of(note: &NoteDoc) -> Self {
        let title = note.title();
        let mut out = Self {
            details: note.details(),
            pinned: note.pinned(),
            folder: note.folder(),
            body: String::new(),
            open_todos: 0,
            done_todos: 0,
            words: doc::count_words(&title),
            tags: Vec::new(),
            links: Vec::new(),
            attachments: Vec::new(),
            picture: None,
            map: None,
            voice_ms: 0,
            drawings: Vec::new(),
            title,
        };
        // What is on the cover comes before what is inside.
        out.picture = out.details.covers.first().cloned();
        out.attachments.extend(out.details.covers.iter().cloned());
        tags::collect(&out.title, &mut out.tags);
        for (index, block) in note.blocks().into_iter().enumerate() {
            if index > 0 {
                out.body.push('\n');
            }
            let start = out.body.len();
            match &block.kind {
                BlockKind::Table { rows, .. } => out.body.push_str(&table::line(rows)),
                _ => block.spans.iter().for_each(|s| out.body.push_str(&s.text)),
            }
            if !matches!(block.kind, BlockKind::Code { .. }) {
                tags::collect(&out.body[start..], &mut out.tags);
                links::collect(&block, &mut out.links);
            }
            // After the tags: the number of a house (`#B4`) is none.
            if let BlockKind::Place { address, .. } = &block.kind {
                // Many a place is called by the first words of its address.
                match address.strip_prefix(&out.body[start..]) {
                    Some(rest) => out.body.push_str(rest),
                    None if address.is_empty() => {}
                    None => {
                        out.body.push_str(", ");
                        out.body.push_str(address);
                    }
                }
            }
            out.words += doc::count_words(&out.body[start..]);
            match block.kind {
                // A box with no words beside it is nothing to do, and nothing done.
                BlockKind::Todo { .. } if out.body[start..].trim().is_empty() => {}
                BlockKind::Todo { checked: true, .. } => out.done_todos += 1,
                BlockKind::Todo { checked: false, .. } => out.open_todos += 1,
                BlockKind::Image {
                    attachment,
                    original,
                    ..
                } if !attachment.is_empty() => {
                    out.picture.get_or_insert_with(|| attachment.clone());
                    out.attachments.push(attachment);
                    // An edited picture can go back to what it was, on every device.
                    if !original.is_empty() {
                        out.attachments.push(original);
                    }
                }
                BlockKind::Place { attachment, .. } if !attachment.is_empty() => {
                    out.map.get_or_insert_with(|| attachment.clone());
                    out.attachments.push(attachment);
                }
                BlockKind::Audio {
                    attachment,
                    duration_ms,
                    ..
                } => {
                    out.voice_ms = out.voice_ms.saturating_add(duration_ms);
                    if !attachment.is_empty() {
                        out.attachments.push(attachment);
                    }
                }
                // A drawing with nothing on it has no picture to show.
                BlockKind::Drawing { strokes } if !strokes.is_empty() => {
                    let hash = drawing::preview_hash(&strokes);
                    out.picture.get_or_insert_with(|| hash.clone());
                    out.attachments.push(hash);
                    out.drawings.push(strokes);
                }
                _ => {}
            }
        }
        if out.details.locked {
            out.keep_private();
        }
        out
    }

    /// A locked note keeps its words to itself: no preview, picture, recording or to-dos in a list, no search
    /// result, no tag and no sentence around a link. Its files stay in use.
    fn keep_private(&mut self) {
        self.body.clear();
        self.picture = None;
        self.map = None;
        self.voice_ms = 0;
        self.open_todos = 0;
        self.done_todos = 0;
        self.tags.clear();
        self.links.clear();
    }

    /// The attachment hash of the picture a list shows.
    pub(crate) fn thumbnail(&self) -> Option<&str> {
        self.picture.as_deref().or(self.map.as_deref())
    }

    pub(crate) fn folded(&self) -> (String, String) {
        (search::fold(&self.title), search::fold(&self.body))
    }
}

/// The start of a note's `body` as a list shows it. Lines stay apart, so a list can show its items as items; the
/// space inside a line is squeezed, and lines with nothing on them are left out.
pub(crate) fn preview(body: &str) -> String {
    let mut out = String::new();
    let mut left = PREVIEW_CHARS;
    let mut push = |out: &mut String, text: &str| {
        for c in text.chars().take(left) {
            out.push(c);
            left -= 1;
        }
        left > 0
    };
    for line in body.lines() {
        for (at, word) in line.split_whitespace().enumerate() {
            let gap = match at {
                0 if out.is_empty() => "",
                0 => "\n",
                _ => " ",
            };
            if !push(&mut out, gap) || !push(&mut out, word) {
                return out;
            }
        }
    }
    out
}

#[cfg(test)]
mod tests {
    use super::*;

    /// How the preview was first written: the whole body squeezed, then cut.
    fn squeezed_then_cut(body: &str) -> String {
        body.lines()
            .map(|line| line.split_whitespace().collect::<Vec<_>>().join(" "))
            .filter(|line| !line.is_empty())
            .collect::<Vec<_>>()
            .join("\n")
            .chars()
            .take(PREVIEW_CHARS)
            .collect()
    }

    #[test]
    fn a_preview_is_the_squeezed_start_of_the_body() {
        let long = "كلمة word ".repeat(60);
        for body in [
            "",
            "  \n \n",
            "one",
            "  one   two \n\n\n three\t four ",
            "\n\nfirst line after blanks\nsecond",
            &"a".repeat(400),
            &format!("{}\nx", "a".repeat(PREVIEW_CHARS)),
            &format!("{} b", "a".repeat(PREVIEW_CHARS)),
            &format!("{} b", "a".repeat(PREVIEW_CHARS - 1)),
            &long,
        ] {
            assert_eq!(preview(body), squeezed_then_cut(body), "{body:?}");
        }
    }
}
