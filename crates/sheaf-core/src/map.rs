//! What a map of the library is drawn from: every link between two notes, and notes that look related and aren't
//! linked yet.
//!
//! Nothing here is a guess from outside the device: two notes look related when one says the other's title, or when
//! they share hashtags and words that few other notes use. Each suggestion says why, so it can be judged at a glance.

use std::collections::{HashMap, HashSet};

use unicode_normalization::char::is_combining_mark;

use crate::block::BlockKind;
use crate::links;
use crate::search::{self, Highlight};
use crate::store::NoteStore;
use crate::{NoteDoc, SheafError, Style};

/// One note's first link to another, with the sentence around it. Both are outside the trash.
#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct MapLink {
    pub from: String,
    pub to: String,
    pub snippet: String,
    /// The link's own text inside `snippet`.
    pub link: Highlight,
}

/// Why two notes look related.
#[derive(Debug, Clone, PartialEq, uniffi::Enum)]
pub enum RelatedBy {
    /// `from` says the title of `to` in this sentence, at `at` inside it.
    Named { snippet: String, at: Highlight },
    /// Hashtags and words both have, as they are written, that few other notes do; the most telling first.
    Shared {
        tags: Vec<String>,
        words: Vec<String>,
    },
}

/// Two notes with no link between them that look related.
#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct RelatedNotes {
    pub from: String,
    pub to: String,
    pub by: RelatedBy,
    /// How sure this is, for putting one before another. It means nothing by itself.
    pub score: f64,
}

/// Where [`NoteDoc::link_note`] put a link, for taking it back.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct PlacedLink {
    pub block: String,
    /// The linked characters, in UTF-16 code units.
    pub start: u32,
    pub end: u32,
    /// Whether the line was added for the link; otherwise the note said the title already.
    pub added: bool,
}

/// How much of a long note is read for what it is about, in characters.
const READ_CHARS: u32 = 12_000;
/// A word or tag in more notes than this says little about any two of them, however large the library.
const COMMON: usize = 12;
/// How many shared words a suggestion gives.
const REASONS: usize = 3;
/// So many telling words in common say something even where neither title has one of them.
const TELLING: usize = 4;
/// A title of one word that more notes than these say is a word like any other: "Sleep", "Work".
const NAMED_MOST: usize = 3;

#[uniffi::export]
impl NoteStore {
    /// Every link from one note to another where neither is in the trash. A note's links to itself don't count, and a
    /// locked note tells of none.
    pub fn map_links(&self) -> Result<Vec<MapLink>, SheafError> {
        let db = self.db()?;
        let mut stmt = db.prepare_cached(
            "SELECT n.id, l.target, l.snippet, l.link_start, l.link_end
             FROM note_links l
             JOIN notes n ON n.rowid = l.note
             JOIN notes t ON t.id = l.target
             WHERE n.trashed_at IS NULL AND t.trashed_at IS NULL AND n.id != t.id
             ORDER BY n.created_at, n.rowid, t.created_at, t.rowid",
        )?;
        let rows = stmt.query_map([], |r| {
            Ok(MapLink {
                from: r.get(0)?,
                to: r.get(1)?,
                snippet: r.get(2)?,
                link: Highlight {
                    start: r.get(3)?,
                    end: r.get(4)?,
                },
            })
        })?;
        Ok(rows.collect::<Result<_, _>>()?)
    }

    /// Notes that look related and have no link between them, the surest first: at most `per_note` of them for any one
    /// note. Locked notes and those in the trash are neither read nor named.
    pub fn related_notes(&self, per_note: u32) -> Result<Vec<RelatedNotes>, SheafError> {
        let (notes, linked) = {
            let db = self.db()?;
            let notes: Vec<Read> = db
                .prepare_cached(
                    "SELECT n.id, n.title, substr(coalesce(b.body, ''), 1, ?1) FROM notes n
                     LEFT JOIN note_bodies b ON b.note = n.rowid
                     WHERE n.trashed_at IS NULL AND NOT n.locked
                     ORDER BY n.created_at, n.rowid",
                )?
                .query_map([READ_CHARS], |r| {
                    Ok(Read {
                        id: r.get(0)?,
                        title: r.get(1)?,
                        body: r.get(2)?,
                    })
                })?
                .collect::<Result<_, _>>()?;
            let linked: Vec<(String, String)> = db
                .prepare_cached(
                    "SELECT n.id, l.target FROM note_links l JOIN notes n ON n.rowid = l.note",
                )?
                .query_map([], |r| Ok((r.get(0)?, r.get(1)?)))?
                .collect::<Result<_, _>>()?;
            (notes, linked)
        };
        // The rest needs no store, so nobody waits for it.
        Ok(related(&notes, &linked, per_note as usize))
    }
}

#[uniffi::export]
impl NoteDoc {
    /// Links this note to `target`, whose title is `title`: on the first words here that say it and aren't linked, or
    /// else on a line of its own at the end. One undo step. Nothing, and `None`, where it links there already.
    pub fn link_note(
        &self,
        target: String,
        title: String,
    ) -> Result<Option<PlacedLink>, SheafError> {
        let _turn = self.turn();
        let title = title.trim();
        let style = Style::Link {
            url: links::note_url(&target),
        };
        let blocks = self.blocks();
        if blocks
            .iter()
            .any(|b| b.spans.iter().any(|s| s.styles.contains(&style)))
        {
            return Ok(None);
        }
        self.new_undo_step()?;
        // Words in the note itself: not the name of a file or a place, and not code, which shows no links.
        let written = |kind: &BlockKind| {
            matches!(
                kind,
                BlockKind::Paragraph
                    | BlockKind::Heading { .. }
                    | BlockKind::Bullet
                    | BlockKind::Numbered { .. }
                    | BlockKind::Todo { .. }
                    | BlockKind::Quote
                    | BlockKind::Toggle
                    | BlockKind::Callout
            )
        };
        for block in blocks.iter().filter(|b| written(&b.kind)) {
            let free = |at: &Highlight| {
                let mut offset = 0;
                !block.spans.iter().any(|span| {
                    let from = offset;
                    offset += span.text.encode_utf16().count() as u32;
                    from < at.end
                        && offset > at.start
                        && span
                            .styles
                            .iter()
                            .any(|s| matches!(s, Style::Link { .. } | Style::Code))
                })
            };
            let text: String = block.spans.iter().map(|s| s.text.as_str()).collect();
            if let Some(at) = mentions(&text, title).into_iter().find(free) {
                self.add_style(block.id.clone(), at.start, at.end, style)?;
                self.new_undo_step()?;
                return Ok(Some(PlacedLink {
                    block: block.id.clone(),
                    start: at.start,
                    end: at.end,
                    added: false,
                }));
            }
        }
        let top = blocks.iter().filter(|b| b.parent.is_none()).count() as u32;
        let end = title.encode_utf16().count() as u32;
        let block = self.insert_block(None, top, BlockKind::Paragraph, title.to_string())?;
        self.add_style(block.clone(), 0, end, style)?;
        self.new_undo_step()?;
        Ok(Some(PlacedLink {
            block,
            start: 0,
            end,
            added: true,
        }))
    }

    /// Takes back what [`NoteDoc::link_note`] placed, wherever nothing has been written over it since: the line it added
    /// goes, and words that were there before only lose the link. False when it isn't as it was.
    pub fn unlink_note(&self, target: String, placed: PlacedLink) -> Result<bool, SheafError> {
        let _turn = self.turn();
        let Ok(block) = self.block(placed.block.clone()) else {
            return Ok(false);
        };
        let url = links::note_url(&target);
        let mut offset = 0;
        let mut covered = 0;
        for span in &block.spans {
            let from = offset;
            offset += span.text.encode_utf16().count() as u32;
            if span
                .styles
                .iter()
                .any(|s| matches!(s, Style::Link { url: u } if *u == url))
            {
                covered += offset
                    .min(placed.end)
                    .saturating_sub(from.max(placed.start));
            }
        }
        // What was put under the added line since would go with it.
        let holds = placed.added
            && self
                .blocks()
                .iter()
                .any(|b| b.parent.as_ref() == Some(&placed.block));
        if holds || covered != placed.end - placed.start || (placed.added && offset != placed.end) {
            return Ok(false);
        }
        self.new_undo_step()?;
        if placed.added {
            self.delete_block(placed.block)?;
        } else {
            self.remove_style(placed.block, placed.start, placed.end, Style::Link { url })?;
        }
        self.new_undo_step()?;
        Ok(true)
    }
}

/// Where the folded `title` stands in `text` as words of its own.
fn mentions(text: &str, title: &str) -> Vec<Highlight> {
    let needle = search::fold(title);
    if needle.is_empty() {
        return Vec::new();
    }
    let units: Vec<u16> = text.encode_utf16().collect();
    let letter = |at: usize| {
        char::decode_utf16(units[at..].iter().copied().take(2))
            .next()
            .and_then(Result::ok)
            .is_some_and(char::is_alphanumeric)
    };
    search::snippet(text, &[needle], usize::MAX)
        .1
        .into_iter()
        .filter(|h| {
            let (start, end) = (h.start as usize, h.end as usize);
            (start == 0 || !letter(start - 1)) && (end >= units.len() || !letter(end))
        })
        .collect()
}

/// A note as it is read for what it is about.
struct Read {
    id: String,
    title: String,
    body: String,
}

/// What one note says: each word once, with how it is written and whether its title has it.
#[derive(Default)]
struct Says {
    words: HashMap<String, Word>,
    tags: HashMap<String, String>,
}

struct Word {
    written: String,
    titled: bool,
}

impl Says {
    fn of(note: &Read) -> Self {
        let mut says = Self::default();
        for (text, titled) in [(&note.title, true), (&note.body, false)] {
            for label in crate::tags::hashtags(text) {
                says.tags.entry(search::fold(&label)).or_insert(label);
            }
            for raw in words(text) {
                let Some(key) = key(raw) else { continue };
                says.words
                    .entry(key)
                    .and_modify(|w| w.titled |= titled)
                    .or_insert_with(|| Word {
                        written: raw.to_string(),
                        titled,
                    });
            }
        }
        // A tag is told of as a tag.
        for tag in says.tags.keys() {
            if let Some(key) = key(tag) {
                says.words.remove(&key);
            }
        }
        says
    }
}

fn words(text: &str) -> impl Iterator<Item = &str> {
    text.split(|c: char| !(c.is_alphanumeric() || is_combining_mark(c) || c == '\u{0640}'))
        .filter(|w| !w.is_empty())
}

/// What `word` is counted as, or `None` for one that says nothing: folded, without the article, and the plain forms of
/// a plural with their singular.
fn key(word: &str) -> Option<String> {
    let folded = search::fold(word);
    if folded.chars().any(|c| c.is_ascii_digit()) {
        return None;
    }
    let arabic = folded
        .chars()
        .any(|c| ('\u{0621}'..='\u{064A}').contains(&c));
    let bare = if arabic {
        ["وال", "بال", "فال", "كال", "ال", "لل"]
            .iter()
            .find_map(|p| {
                folded
                    .strip_prefix(p)
                    .filter(|rest| rest.chars().count() >= 3)
            })
            .unwrap_or(&folded)
    } else {
        folded
            .strip_suffix('s')
            .filter(|rest| rest.len() >= 4 && !rest.ends_with(['s', 'u', 'i']))
            .unwrap_or(&folded)
    };
    let long_enough = bare.chars().count() >= if arabic || !bare.is_ascii() { 3 } else { 4 };
    (long_enough && !PLAIN.contains(&bare) && !PLAIN.contains(&folded.as_str()))
        .then(|| bare.to_string())
}

/// How a shared word is told of: without the capital it only has at the start of a sentence in one of the two.
fn plainest(a: &Word, b: &Word) -> String {
    let small = |w: &Word| !w.written.chars().any(char::is_uppercase);
    if !small(a) && small(b) { b } else { a }.written.clone()
}

fn related(notes: &[Read], linked: &[(String, String)], per_note: usize) -> Vec<RelatedNotes> {
    let index: HashMap<&str, usize> = notes
        .iter()
        .enumerate()
        .map(|(i, n)| (n.id.as_str(), i))
        .collect();
    let pair = |a: usize, b: usize| (a.min(b), a.max(b));
    let between: HashSet<(usize, usize)> = linked
        .iter()
        .filter_map(|(a, b)| Some(pair(*index.get(a.as_str())?, *index.get(b.as_str())?)))
        .collect();
    let mut says: Vec<Says> = notes.iter().map(Says::of).collect();
    // The words of a link are the name of the note it leads to, and not what the note around it is about.
    for (a, b) in linked {
        let (Some(&a), Some(&b)) = (index.get(a.as_str()), index.get(b.as_str())) else {
            continue;
        };
        if a == b {
            continue;
        }
        for key in words(&notes[b].title).filter_map(key) {
            if says[a].words.get(&key).is_some_and(|w| !w.titled) {
                says[a].words.remove(&key);
            }
        }
    }
    let mut by_word: HashMap<&str, Vec<usize>> = HashMap::new();
    let mut by_tag: HashMap<&str, Vec<usize>> = HashMap::new();
    for (i, s) in says.iter().enumerate() {
        s.words
            .keys()
            .for_each(|w| by_word.entry(w).or_default().push(i));
        s.tags
            .keys()
            .for_each(|t| by_tag.entry(t).or_default().push(i));
    }
    // In a small library a word in a few of the notes is common already.
    let common = COMMON.min((notes.len() / 5).max(3));
    let worth = |held: usize| ((notes.len() as f64 + 1.0) / held as f64).ln();

    #[derive(Default)]
    struct Kin<'a> {
        words: Vec<(&'a str, f64)>,
        tags: Vec<(&'a str, f64)>,
        count: usize,
        /// Of the words, how many a title has.
        titled: usize,
    }
    let mut kin: HashMap<(usize, usize), Kin> = HashMap::new();
    let each_pair = |held: &[usize], f: &mut dyn FnMut(usize, usize)| {
        for (at, &a) in held.iter().enumerate() {
            held[at + 1..].iter().for_each(|&b| f(a, b));
        }
    };
    for (&word, held) in by_word
        .iter()
        .filter(|(_, held)| (2..=common).contains(&held.len()))
    {
        each_pair(held, &mut |a, b| {
            let titled = [a, b]
                .iter()
                .filter(|&&n| says[n].words[word].titled)
                .count();
            let k = kin.entry((a, b)).or_default();
            k.words
                .push((word, worth(held.len()) * (1.0 + 0.6 * titled as f64)));
            // In both titles, one word is as good as two.
            k.count += if titled == 2 { 2 } else { 1 };
            k.titled += usize::from(titled > 0);
        });
    }
    for (&tag, held) in by_tag
        .iter()
        .filter(|(_, held)| (2..=common * 2).contains(&held.len()))
    {
        each_pair(held, &mut |a, b| {
            let k = kin.entry((a, b)).or_default();
            k.tags.push((tag, worth(held.len()) * 1.4));
            k.count += 1;
        });
    }

    let mut found: Vec<(usize, usize, RelatedNotes)> = Vec::new();
    let mut named: HashSet<(usize, usize)> = HashSet::new();
    let folded: Vec<String> = notes.iter().map(|n| search::fold(&n.body)).collect();
    for (to, note) in notes.iter().enumerate() {
        // A title is looked for by its rarest word, so few notes are read for it. One plain word is no name.
        let mut keys: Vec<String> = words(&note.title).filter_map(key).collect();
        keys.dedup();
        let Some(rarest) = keys
            .iter()
            .min_by_key(|k| by_word.get(k.as_str()).map_or(0, Vec::len))
        else {
            continue;
        };
        let held = by_word.get(rarest.as_str()).map_or(&[][..], Vec::as_slice);
        if held.len() > common * 2 || (keys.len() == 1 && held.len() > common) {
            continue;
        }
        let title = search::fold(note.title.trim());
        let says_it = |from: usize| folded[from].contains(&title);
        if keys.len() == 1 && held.iter().filter(|&&n| n != to && says_it(n)).count() > NAMED_MOST {
            continue;
        }
        for &from in held {
            if from == to || between.contains(&pair(from, to)) || !says_it(from) {
                continue;
            }
            let Some((snippet, at)) = sentence_naming(&notes[from].body, note.title.trim()) else {
                continue;
            };
            if named.insert(pair(from, to)) {
                found.push((
                    from,
                    to,
                    RelatedNotes {
                        from: notes[from].id.clone(),
                        to: note.id.clone(),
                        by: RelatedBy::Named { snippet, at },
                        score: 100.0 + worth(held.len()) + keys.len() as f64,
                    },
                ));
            }
        }
    }
    let series: Vec<Option<String>> = notes.iter().map(|n| series(&n.title)).collect();
    for ((a, b), mut k) in kin {
        // Long notes share a word or two by chance.
        let size = says[a].words.len().min(says[b].words.len());
        if k.count < 2 + size / 120
            || k.words.is_empty() && k.tags.len() < 2
            // Without a hashtag, what they share has to be what one of them is about, or a good deal.
            || k.tags.is_empty() && k.titled == 0 && k.words.len() < TELLING
            || between.contains(&(a, b))
            || named.contains(&(a, b))
            // "Meeting 7" and "Meeting 8" are alike and not related: whoever numbers notes knows where the others are.
            || series[a].is_some() && series[a] == series[b]
        {
            continue;
        }
        let score = k
            .words
            .iter()
            .chain(&k.tags)
            .map(|&(_, worth)| worth)
            .sum::<f64>()
            / (1.0 + (1.0 + size as f64 / 60.0).ln());
        let telling = |of: &mut Vec<(&str, f64)>| {
            of.sort_by(|x, y| y.1.total_cmp(&x.1).then_with(|| x.0.cmp(y.0)));
            of.truncate(REASONS);
        };
        telling(&mut k.words);
        telling(&mut k.tags);
        // The one that would hold the link is the one written later.
        let (from, to) = (b, a);
        found.push((
            from,
            to,
            RelatedNotes {
                from: notes[from].id.clone(),
                to: notes[to].id.clone(),
                by: RelatedBy::Shared {
                    tags: k
                        .tags
                        .iter()
                        .map(|(t, _)| says[from].tags[*t].clone())
                        .collect(),
                    words: k
                        .words
                        .iter()
                        .map(|(w, _)| plainest(&says[from].words[*w], &says[to].words[*w]))
                        .collect(),
                },
                score,
            },
        ));
    }
    found.sort_by(|x, y| {
        y.2.score
            .total_cmp(&x.2.score)
            .then_with(|| (x.0, x.1).cmp(&(y.0, y.1)))
    });
    let mut given = vec![0usize; notes.len()];
    found
        .into_iter()
        .filter_map(|(a, b, r)| {
            let room = given[a] < per_note && given[b] < per_note;
            if room {
                given[a] += 1;
                given[b] += 1;
            }
            room.then_some(r)
        })
        .collect()
}

/// What a title with a number in it is called without the number, which the others of its series share.
fn series(title: &str) -> Option<String> {
    title
        .contains(char::is_numeric)
        .then(|| search::fold(title).replace(char::is_numeric, ""))
}

/// The first sentence of `body` that says `title` in words of its own.
fn sentence_naming(body: &str, title: &str) -> Option<(String, Highlight)> {
    body.lines().find_map(|line| {
        let at = mentions(line, title).into_iter().next()?;
        let chars: Vec<char> = line.chars().collect();
        let index = |units: u32| {
            let mut seen = 0;
            chars
                .iter()
                .position(|c| {
                    let here = seen >= units;
                    seen += c.len_utf16() as u32;
                    here
                })
                .unwrap_or(chars.len())
        };
        Some(links::sentence_around(
            &chars,
            index(at.start),
            index(at.end),
        ))
    })
}

/// Words that say nothing about what a note is about, folded: a small library has few notes to show that they are common.
const PLAIN: &[&str] = &[
    // English
    "about",
    "after",
    "again",
    "also",
    "another",
    "anything",
    "around",
    "because",
    "been",
    "before",
    "being",
    "between",
    "both",
    "call",
    "came",
    "check",
    "come",
    "could",
    "date",
    "days",
    "does",
    "doing",
    "done",
    "down",
    "each",
    "else",
    "even",
    "ever",
    "every",
    "everything",
    "first",
    "from",
    "getting",
    "give",
    "going",
    "good",
    "great",
    "have",
    "having",
    "here",
    "http",
    "https",
    "idea",
    "into",
    "item",
    "just",
    "keep",
    "know",
    "last",
    "later",
    "least",
    "less",
    "like",
    "line",
    "link",
    "list",
    "little",
    "long",
    "look",
    "made",
    "make",
    "making",
    "many",
    "maybe",
    "more",
    "most",
    "much",
    "must",
    "need",
    "never",
    "next",
    "note",
    "nothing",
    "once",
    "only",
    "other",
    "over",
    "page",
    "part",
    "people",
    "place",
    "point",
    "read",
    "really",
    "right",
    "same",
    "should",
    "since",
    "some",
    "something",
    "still",
    "such",
    "sure",
    "take",
    "text",
    "than",
    "that",
    "their",
    "them",
    "then",
    "there",
    "these",
    "they",
    "thing",
    "think",
    "this",
    "those",
    "through",
    "time",
    "today",
    "todo",
    "together",
    "tomorrow",
    "under",
    "until",
    "used",
    "using",
    "very",
    "want",
    "week",
    "well",
    "were",
    "what",
    "when",
    "where",
    "which",
    "while",
    "will",
    "with",
    "within",
    "without",
    "work",
    "would",
    "write",
    "year",
    "yesterday",
    "your",
    "monday",
    "tuesday",
    "wednesday",
    "thursday",
    "friday",
    "saturday",
    "sunday",
    "january",
    "february",
    "march",
    "april",
    "june",
    "july",
    "august",
    "september",
    "october",
    "november",
    "december",
    "month",
    "morning",
    "evening",
    "answer",
    "answers",
    "appointment",
    "begin",
    "begins",
    "beginning",
    "best",
    "better",
    "book",
    "books",
    "daily",
    "draft",
    "everyone",
    "example",
    "examples",
    "figure",
    "finish",
    "finished",
    "found",
    "half",
    "home",
    "hour",
    "hours",
    "meeting",
    "meetings",
    "minute",
    "minutes",
    "monthly",
    "number",
    "numbers",
    "order",
    "plan",
    "plans",
    "project",
    "projects",
    "question",
    "questions",
    "ready",
    "second",
    "small",
    "start",
    "started",
    "starts",
    "step",
    "steps",
    "task",
    "tasks",
    "third",
    "thought",
    "three",
    "tonight",
    "twice",
    "visit",
    "weekly",
    "weekend",
    "weeks",
    "yearly",
    "years",
    // Arabic
    "الخ",
    "متعدد",
    "متعدده",
    "متعددة",
    "مختلف",
    "مختلفه",
    "قديم",
    "كبيره",
    "صغيره",
    "احسن",
    "اريده",
    "ربما",
    "مثلا",
    "بشكل",
    "كذلك",
    "اخري",
    "اخرى",
    "ثاني",
    "عده",
    "واحد",
    "واحده",
    "بحيث",
    "لذلك",
    "الخاص",
    "خاص",
    "اضافه",
    "امكانيه",
    "حاليا",
    "جيد",
    "ممتاز",
    "هذا",
    "هذه",
    "ذلك",
    "تلك",
    "هناك",
    "هنا",
    "التي",
    "الذي",
    "الذين",
    "التى",
    "كان",
    "كانت",
    "يكون",
    "تكون",
    "على",
    "علي",
    "الي",
    "الى",
    "عند",
    "عندما",
    "بعد",
    "قبل",
    "بين",
    "حتي",
    "منذ",
    "حول",
    "خلال",
    "ضمن",
    "دون",
    "بدون",
    "غير",
    "كما",
    "لكن",
    "لان",
    "لانه",
    "اذا",
    "ثمه",
    "ايضا",
    "فقط",
    "جدا",
    "اكثر",
    "اقل",
    "كثير",
    "كثيرا",
    "قليل",
    "بعض",
    "كلها",
    "كله",
    "جميع",
    "شيء",
    "شي",
    "اشياء",
    "مره",
    "مرات",
    "اليوم",
    "يوم",
    "ايام",
    "غدا",
    "امس",
    "الان",
    "اسبوع",
    "شهر",
    "سنه",
    "عام",
    "وقت",
    "ساعه",
    "دقيقه",
    "صباح",
    "مساء",
    "سوف",
    "يجب",
    "يمكن",
    "ممكن",
    "نحن",
    "انا",
    "انت",
    "هو",
    "هي",
    "هم",
    "له",
    "لها",
    "لهم",
    "فيه",
    "فيها",
    "منه",
    "منها",
    "عنه",
    "عنها",
    "معه",
    "معها",
    "ماذا",
    "متي",
    "كيف",
    "لماذا",
    "اين",
    "ملاحظه",
    "ملاحظات",
    "قائمه",
    "اول",
    "اخر",
    "احد",
    "اثنين",
    "ثلاثاء",
    "اربعاء",
    "خميس",
    "جمعه",
    "سبت",
    "جديد",
    "جديده",
    "كبير",
    "صغير",
    "نفس",
    "مثل",
    "وهو",
    "وهي",
    "ومن",
    "وفي",
    "وعلي",
    "وان",
    "كنت",
    "ليس",
    "ليست",
    "لدي",
    "اريد",
    "احتاج",
    "شخص",
    "ناس",
    "يومي",
    "يوميه",
    "اسبوعي",
    "اسبوعيه",
    "شهري",
    "شهريه",
    "سنوي",
    "بدايه",
    "بدايته",
    "ابدا",
    "يبدا",
    "تبدا",
    "بدات",
    "انتهيت",
    "نهايه",
    "سؤال",
    "اسئله",
    "جواب",
    "اجتماع",
    "اجتماعات",
    "خطه",
    "خطط",
    "مشروع",
    "مشاريع",
    "مهمه",
    "مهام",
    "موعد",
    "مواعيد",
    "رقم",
    "ارقام",
    "فكره",
    "افكار",
    "مثال",
    "امثله",
    "نص",
    "نصف",
    "ثلاثه",
    "اربعه",
    "خمسه",
    "سته",
    "سبعه",
    "ثمانيه",
    "تسعه",
    "عشره",
    "ثلاث",
    "اربع",
    "خمس",
    "ست",
    "عشر",
    "مرتين",
    "افضل",
    "اسوا",
    "اشهر",
    "اسابيع",
    "ساعات",
    "دقائق",
    "سنوات",
    "شهرين",
    "اسبوعين",
    "يومين",
    "كتاب",
    "كتب",
    "بيت",
    "زياره",
    "مكان",
    "اماكن",
];
