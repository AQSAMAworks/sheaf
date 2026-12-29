//! What the library keeps about a note, gathered in one walk over its blocks.
//!
//! A save copies a note's text, to-dos, hashtags, links and pictures into the store. Reading the document is the
//! costly part of that, so it is read once, here, and everything else is worked out from what was read. A note open in an
//! editor is saved again and again with one line changed, so what each line gave is kept.

use std::collections::{HashMap, HashSet};
use std::sync::Arc;

use loro::TreeID;

use crate::changes::{Watch, lock};
use crate::links::{self, NoteLink};
use crate::{Block, BlockKind, NoteDetails, NoteDoc, Stroke, doc, drawing, search, table, tags};

/// The longest preview a list shows, in characters.
const PREVIEW_CHARS: usize = 160;

#[derive(Debug, PartialEq)]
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
    pub drawings: Vec<Arc<Vec<Stroke>>>,
}

/// What one block gives to its note's [`Digest`].
struct Part {
    text: String,
    words: u32,
    tags: Vec<(String, String)>,
    links: Vec<NoteLink>,
    attachments: Vec<String>,
    picture: Option<String>,
    map: Option<String>,
    voice_ms: u32,
    /// A to-do with words, and whether it is done.
    todo: Option<bool>,
    drawing: Option<Arc<Vec<Stroke>>>,
}

/// The [`Part`]s of a note that is open in an editor.
pub(crate) struct Digested {
    watch: Watch,
    parts: HashMap<TreeID, Part>,
}

impl Digested {
    fn over(note: &NoteDoc) -> Self {
        Self {
            watch: Watch::over(note.loro()),
            parts: HashMap::new(),
        }
    }

    fn catch_up(&mut self, note: &NoteDoc) {
        for (id, block) in self.watch.news(note).blocks {
            self.parts.insert(id, Part::of(block));
        }
        if self.parts.len() > self.watch.order().len() {
            let here: HashSet<TreeID> = self.watch.order().collect();
            self.parts.retain(|id, _| here.contains(id));
        }
    }
}

impl NoteDoc {
    /// Gets ready for the first save of a note open in an editor from its `blocks`, all of them, just read.
    pub(crate) fn digest_from(&self, blocks: &[(TreeID, Block)]) {
        let mut digested = lock(&self.digested);
        if digested.is_none() && self.is_edited() {
            let mut new = Digested::over(self);
            new.watch.catch_up_unread(self);
            new.parts = blocks
                .iter()
                .map(|(id, block)| (*id, Part::of(block.clone())))
                .collect();
            *digested = Some(new);
        }
    }
}

impl Part {
    fn of(block: Block) -> Self {
        let mut text = match &block.kind {
            BlockKind::Table { rows, .. } => table::line(rows),
            _ => block.spans.iter().map(|s| s.text.as_str()).collect(),
        };
        let mut tags = Vec::new();
        let mut links = Vec::new();
        if !matches!(block.kind, BlockKind::Code { .. }) {
            tags::collect(&text, &mut tags);
            links::collect(&block, &mut links);
        }
        // After the tags: the number of a house (`#B4`) is none.
        if let BlockKind::Place { address, .. } = &block.kind {
            // Many a place is called by the first words of its address.
            match address.strip_prefix(text.as_str()) {
                Some(rest) => text.push_str(rest),
                None if address.is_empty() => {}
                None => {
                    text.push_str(", ");
                    text.push_str(address);
                }
            }
        }
        let mut out = Self {
            words: doc::count_words(&text),
            text,
            tags,
            links,
            attachments: Vec::new(),
            picture: None,
            map: None,
            voice_ms: 0,
            todo: None,
            drawing: None,
        };
        match block.kind {
            // A box with no words beside it is nothing to do, and nothing done.
            BlockKind::Todo { checked, .. } if !out.text.trim().is_empty() => {
                out.todo = Some(checked);
            }
            BlockKind::Image {
                attachment,
                original,
                ..
            } if !attachment.is_empty() => {
                out.picture = Some(attachment.clone());
                out.attachments.push(attachment);
                // An edited picture can go back to what it was, on every device.
                if !original.is_empty() {
                    out.attachments.push(original);
                }
            }
            BlockKind::Place { attachment, .. } if !attachment.is_empty() => {
                out.map = Some(attachment.clone());
                out.attachments.push(attachment);
            }
            BlockKind::Audio {
                attachment,
                duration_ms,
                ..
            } => {
                out.voice_ms = duration_ms;
                if !attachment.is_empty() {
                    out.attachments.push(attachment);
                }
            }
            // A drawing with nothing on it has no picture to show.
            BlockKind::Drawing { strokes } if !strokes.is_empty() => {
                let hash = drawing::preview_hash(&strokes);
                out.picture = Some(hash.clone());
                out.attachments.push(hash);
                out.drawing = Some(Arc::new(strokes));
            }
            _ => {}
        }
        out
    }
}

impl Digest {
    /// What is kept about `note`. While it is open in an editor, only the lines that changed since the last time are read.
    pub(crate) fn of(note: &NoteDoc) -> Self {
        if !note.is_edited() {
            let parts: Vec<Part> = note.blocks().into_iter().map(Part::of).collect();
            return Self::from(note, parts.iter());
        }
        let _turn = note.turn();
        let mut digested = lock(&note.digested);
        let digested = digested.get_or_insert_with(|| Digested::over(note));
        digested.catch_up(note);
        let (order, parts) = (digested.watch.order(), &digested.parts);
        Self::from(note, order.filter_map(|id| parts.get(&id)))
    }

    fn from<'a>(note: &NoteDoc, parts: impl Iterator<Item = &'a Part>) -> Self {
        let title = note.title();
        let details = note.details();
        let mut out = Self {
            pinned: note.pinned(),
            folder: note.folder(),
            body: String::new(),
            open_todos: 0,
            done_todos: 0,
            words: doc::count_words(&title),
            tags: Vec::new(),
            links: Vec::new(),
            // What is on the cover comes before what is inside.
            attachments: details.covers.clone(),
            picture: details.covers.first().cloned(),
            map: None,
            voice_ms: 0,
            drawings: Vec::new(),
            title,
            details,
        };
        tags::collect(&out.title, &mut out.tags);
        for (index, part) in parts.enumerate() {
            if index > 0 {
                out.body.push('\n');
            }
            out.body.push_str(&part.text);
            out.words += part.words;
            for tag in &part.tags {
                if !out.tags.iter().any(|(key, _)| *key == tag.0) {
                    out.tags.push(tag.clone());
                }
            }
            for link in &part.links {
                if !out.links.iter().any(|l| l.target == link.target) {
                    out.links.push(link.clone());
                }
            }
            out.attachments.extend(part.attachments.iter().cloned());
            if out.picture.is_none() {
                out.picture.clone_from(&part.picture);
            }
            if out.map.is_none() {
                out.map.clone_from(&part.map);
            }
            out.voice_ms = out.voice_ms.saturating_add(part.voice_ms);
            match part.todo {
                Some(true) => out.done_todos += 1,
                Some(false) => out.open_todos += 1,
                None => {}
            }
            out.drawings.extend(part.drawing.clone());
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

    /// What each line gave is kept between saves of a note that is being edited, and must never be told apart from reading
    /// the whole note again.
    #[test]
    fn a_kept_digest_is_the_one_read_anew() {
        let words = [
            "plain words",
            "#plan and #خطة",
            "[a note](sheaf://note/0123456789abcdef0123456789abcdef) said it",
            "**bold** #plan",
            "",
        ];
        for seed in 1..40u64 {
            let mut state = seed;
            let mut dice = |below: usize| {
                state = state
                    .wrapping_mul(6364136223846793005)
                    .wrapping_add(1442695040888963407);
                (state >> 33) as usize % below
            };
            let note = NoteDoc::new(seed).unwrap();
            let other = NoteDoc::new(seed + 1000).unwrap();
            if seed % 2 == 0 {
                // As the app does when it opens a note.
                note.changes();
            }
            for step in 0..60 {
                let ids: Vec<String> = note.blocks().into_iter().map(|b| b.id).collect();
                let any = (!ids.is_empty()).then(|| ids[dice(ids.len())].clone());
                match (dice(8), any) {
                    (0 | 1, _) | (_, None) => {
                        let line = ["- [ ] ", "- [x] ", "> ", ""][dice(4)];
                        let text = words[dice(words.len())];
                        note.append_markdown(format!("{line}{text}\n")).unwrap();
                    }
                    (2, Some(id)) => note.insert_text(id, 0, "new #tag ".into()).unwrap(),
                    (3, Some(id)) => note.delete_block(id).unwrap(),
                    (4, Some(id)) => note.move_block(id, None, 0).unwrap(),
                    (5, Some(id)) => note
                        .set_kind(
                            id,
                            BlockKind::Todo {
                                checked: dice(2) == 0,
                                done_at: None,
                            },
                        )
                        .unwrap(),
                    (6, _) => {
                        note.undo().unwrap();
                    }
                    (_, _) => {
                        other.import(note.export_snapshot().unwrap()).unwrap();
                        other
                            .append_markdown("- [ ] from elsewhere #far\n".into())
                            .unwrap();
                        note.import(other.export_snapshot().unwrap()).unwrap();
                    }
                }
                if dice(3) > 0 {
                    let parts: Vec<Part> = note.blocks().into_iter().map(Part::of).collect();
                    assert!(note.is_edited());
                    assert_eq!(
                        Digest::of(&note),
                        Digest::from(&note, parts.iter()),
                        "seed {seed}, step {step}"
                    );
                }
            }
        }
    }
}
