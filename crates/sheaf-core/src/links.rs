//! Links from one note to another.
//!
//! A note link is ordinary text with a [`Style::Link`] whose URL is `sheaf://note/<note id>`, so it syncs, copies
//! and travels through Markdown like any other link. The store mirrors every note's links in a table, as it does
//! hashtags, so what links to a note is one indexed query. Each row keeps the sentence around the link, so listing
//! backlinks opens no notes.

use rusqlite::{Connection, params};

use crate::digest::Digest;
use crate::search::{self, Highlight};
use crate::store::{self, NoteStore, NoteSummary};
use crate::{Block, SheafError, Style};

const SCHEME: &str = "sheaf://note/";
/// The longest sentence kept beside a link, and how much of it may come before the link when it has to be cut.
const SENTENCE_CHARS: usize = 160;
const BEFORE_LINK_CHARS: usize = 60;

/// A note that links to another, with the sentence around its first link there.
#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct Backlink {
    pub id: String,
    pub title: String,
    pub snippet: String,
    /// The link's own text inside `snippet`.
    pub link: Highlight,
}

#[uniffi::export]
impl NoteStore {
    /// The notes outside the trash that link to note `id`, most recently changed first. Its links to itself don't
    /// count.
    pub fn backlinks(&self, id: String) -> Result<Vec<Backlink>, SheafError> {
        let db = self.db()?;
        let mut stmt = db.prepare_cached(
            "SELECT n.id, n.title, l.snippet, l.link_start, l.link_end
             FROM note_links l JOIN notes n ON n.rowid = l.note
             WHERE l.target = ?1 AND n.id != ?1 AND n.trashed_at IS NULL
             ORDER BY n.updated_at DESC, n.rowid DESC",
        )?;
        let rows = stmt.query_map([&id], |r| {
            Ok(Backlink {
                id: r.get(0)?,
                title: r.get(1)?,
                snippet: r.get(2)?,
                link: Highlight {
                    start: r.get(3)?,
                    end: r.get(4)?,
                },
            })
        })?;
        Ok(rows.collect::<Result<_, _>>()?)
    }

    /// Notes to link to while `query` is typed: those outside the trash whose title holds every word of it, the
    /// closest titles first, matched the way search matches. An empty query gives the most recently changed.
    /// Notes without a title, and `exclude` (the note being written), are left out.
    pub fn link_targets(
        &self,
        query: String,
        exclude: String,
        limit: u32,
    ) -> Result<Vec<NoteSummary>, SheafError> {
        let terms = search::query_terms(&query);
        let wanted = terms.join(" ");
        let db = self.db()?;
        let mut titles = db.prepare_cached(
            "SELECT n.rowid, n.title FROM notes n
             WHERE n.trashed_at IS NULL AND n.id != ?1 AND trim(n.title) != ''
             ORDER BY n.updated_at DESC, n.rowid DESC",
        )?;
        let mut rows = titles.query([&exclude])?;
        let mut found: Vec<(i64, u8)> = Vec::new();
        while let Some(row) = rows.next()? {
            let title = search::fold(row.get_ref(1)?.as_str().unwrap_or_default());
            if terms.iter().all(|term| title.contains(term.as_str())) {
                found.push((row.get(0)?, closeness(&title, &wanted)));
                // With nothing typed every title is as close as the next, so the most recent are the answer.
                if terms.is_empty() && found.len() >= limit as usize {
                    break;
                }
            }
        }
        // A stable sort, so equally close titles stay most recent first.
        found.sort_by_key(|&(_, closeness)| closeness);
        found.truncate(limit as usize);
        let mut stmt = db.prepare_cached(&format!("{} WHERE n.rowid = ?1", store::SUMMARY))?;
        found
            .into_iter()
            .map(|(rowid, _)| Ok(stmt.query_row([rowid], store::summary)?))
            .collect()
    }
}

/// How near a folded `title` is to the folded `query`: the same, starting with it, a word starting with it, or
/// holding its words somewhere.
fn closeness(title: &str, query: &str) -> u8 {
    let title = title.split_whitespace().collect::<Vec<_>>().join(" ");
    if title == query {
        0
    } else if title.starts_with(query) {
        1
    } else if title.contains(&format!(" {query}")) {
        2
    } else {
        3
    }
}

/// The id of the note a link's `url` opens, or `None` for every other link. Ids are what [`crate::NoteStore`]
/// makes: 32 lowercase hex digits, and nothing after them.
pub(crate) fn note_id(url: &str) -> Option<&str> {
    url.strip_prefix(SCHEME).filter(|id| {
        id.len() == 32
            && id
                .bytes()
                .all(|b| b.is_ascii_digit() || (b'a'..=b'f').contains(&b))
    })
}

/// The url of a link that opens note `id`.
pub(crate) fn note_url(id: &str) -> String {
    format!("{SCHEME}{id}")
}

/// One note's first link to another note.
#[derive(Debug, Clone, PartialEq)]
pub(crate) struct NoteLink {
    pub(crate) target: String,
    snippet: String,
    link: Highlight,
}

/// Adds the notes `block` links to that `links` hasn't got yet, in reading order. Code shows no links, so a code
/// block has none to give.
pub(crate) fn collect(block: &Block, links: &mut Vec<NoteLink>) {
    let target_of = |styles: &[Style]| {
        styles.iter().find_map(|s| match s {
            Style::Link { url } => note_id(url).map(str::to_owned),
            _ => None,
        })
    };
    if block.spans.iter().all(|s| target_of(&s.styles).is_none()) {
        return;
    }
    // Runs of one link, in characters: a word in bold splits a link's text into several spans.
    let mut runs: Vec<(String, usize, usize)> = Vec::new();
    let mut text: Vec<char> = Vec::new();
    for span in &block.spans {
        let start = text.len();
        text.extend(span.text.chars());
        let Some(target) = target_of(&span.styles) else {
            continue;
        };
        match runs.last_mut() {
            Some((last, _, end)) if *last == target && *end == start => *end = text.len(),
            _ => runs.push((target, start, text.len())),
        }
    }
    for (target, start, end) in runs {
        if links.iter().any(|l| l.target == target) {
            continue;
        }
        let (snippet, link) = sentence_around(&text, start, end);
        links.push(NoteLink {
            target,
            snippet,
            link,
        });
    }
}

/// The sentence holding characters `start..end` of `text`, cut around them when it is long, and where they are in it.
pub(crate) fn sentence_around(text: &[char], start: usize, end: usize) -> (String, Highlight) {
    let ends_sentence = |i: usize| match text[i] {
        '\n' | '。' | '！' | '？' => true,
        '.' | '!' | '?' | '؟' | '۔' | '…' => {
            text.get(i + 1).is_none_or(|next| next.is_whitespace())
        }
        _ => false,
    };
    let mut from = (0..start)
        .rev()
        .find(|&i| ends_sentence(i))
        .map_or(0, |i| i + 1);
    let mut to = (end..text.len())
        .find(|&i| ends_sentence(i))
        .map_or(text.len(), |i| i + 1);
    while from < start && text[from].is_whitespace() {
        from += 1;
    }
    while to > end && text[to - 1].is_whitespace() {
        to -= 1;
    }
    let mut cut_start = false;
    if to - from > SENTENCE_CHARS && start - from > BEFORE_LINK_CHARS {
        cut_start = true;
        from = start - BEFORE_LINK_CHARS;
        // Start at a word when one begins before the link.
        if let Some(space) = text[from..start].iter().position(|c| c.is_whitespace()) {
            from += space + 1;
        }
    }
    let cut_end = to - from > SENTENCE_CHARS;
    if cut_end {
        to = from + SENTENCE_CHARS;
    }

    let mut out = String::new();
    let mut link = Highlight { start: 0, end: 0 };
    let mut units = 0u32;
    if cut_start {
        out.push('…');
        units += 1;
    }
    for (i, &c) in text[from..to].iter().enumerate() {
        if from + i == start {
            link.start = units;
        }
        let c = if c == '\n' { ' ' } else { c };
        out.push(c);
        units += c.len_utf16() as u32;
        if from + i < end {
            link.end = units;
        }
    }
    if cut_end {
        out.push('…');
    }
    (out, link)
}

/// Copies the links of the note at `rowid` into the table backlinks are read from.
pub(crate) fn index(tx: &Connection, rowid: i64, links: &[NoteLink]) -> Result<(), SheafError> {
    tx.prepare_cached("DELETE FROM note_links WHERE note = ?1")?
        .execute([rowid])?;
    let mut insert = tx.prepare_cached(
        "INSERT INTO note_links (note, target, snippet, link_start, link_end) VALUES (?1, ?2, ?3, ?4, ?5)",
    )?;
    for l in links {
        insert.execute(params![
            rowid,
            l.target,
            l.snippet,
            l.link.start,
            l.link.end
        ])?;
    }
    Ok(())
}

/// Version 5: the table of links between notes, filled from the notes already stored. The rows go with the note
/// that holds the links; a link to a note deleted for good stays in the text, and so in the table.
pub(crate) fn migrate(db: &mut Connection) -> Result<(), SheafError> {
    let tx = db.transaction()?;
    tx.execute_batch(
        "CREATE TABLE IF NOT EXISTS note_links (
             note INTEGER NOT NULL REFERENCES notes (rowid) ON DELETE CASCADE,
             target TEXT NOT NULL,
             snippet TEXT NOT NULL,
             link_start INTEGER NOT NULL,
             link_end INTEGER NOT NULL,
             PRIMARY KEY (note, target)
         ) WITHOUT ROWID;
         CREATE INDEX IF NOT EXISTS note_links_by_target ON note_links (target);",
    )?;
    let rowids: Vec<i64> = tx
        .prepare("SELECT rowid FROM notes")?
        .query_map([], |r| r.get(0))?
        .collect::<Result<_, _>>()?;
    for rowid in rowids {
        if let Some(note) = store::load_for_migration(&tx, rowid)? {
            index(&tx, rowid, &Digest::of(&note).links)?;
        }
    }
    tx.execute_batch("PRAGMA user_version = 5;")?;
    tx.commit()?;
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;

    fn around(text: &str, link: &str) -> (String, String) {
        let chars: Vec<char> = text.chars().collect();
        let start = text[..text.find(link).unwrap()].chars().count();
        let (snippet, at) = sentence_around(&chars, start, start + link.chars().count());
        let units: Vec<u16> = snippet.encode_utf16().collect();
        let marked = String::from_utf16(&units[at.start as usize..at.end as usize]).unwrap();
        (snippet, marked)
    }

    #[test]
    fn a_snippet_is_the_sentence_around_the_link() {
        let (snippet, marked) = around(
            "Done. See Trip v1.2 👋 plan for dates! Then rest.",
            "Trip v1.2 👋",
        );
        assert_eq!(snippet, "See Trip v1.2 👋 plan for dates!");
        assert_eq!(marked, "Trip v1.2 👋");
        let (snippet, marked) = around("هل انتهينا؟ راجع خطة السفر قبل الخميس.", "خطة السفر");
        assert_eq!(snippet, "راجع خطة السفر قبل الخميس.");
        assert_eq!(marked, "خطة السفر");
    }

    #[test]
    fn a_long_sentence_is_cut_around_the_link() {
        let text = format!("{}Plan{}", "before ".repeat(60), " after".repeat(60));
        let (snippet, marked) = around(&text, "Plan");
        assert_eq!(marked, "Plan");
        assert!(snippet.starts_with("…before") && snippet.ends_with('…'));
        assert!(snippet.chars().count() <= SENTENCE_CHARS + 2);
        // A link longer than the snippet is cut too, and still marked inside it.
        let long = "word ".repeat(80);
        let (snippet, marked) = around(&long, long.trim_end());
        assert!(snippet.starts_with(&marked));
    }

    #[test]
    fn only_well_formed_note_ids_are_note_links() {
        let id = "0123456789abcdef0123456789abcdef";
        assert_eq!(note_id(&format!("sheaf://note/{id}")), Some(id));
        for url in [
            "sheaf://note/",
            "sheaf://note/0123",
            "sheaf://note/0123456789ABCDEF0123456789ABCDEF",
            "sheaf://note/0123456789abcdef0123456789abcdef?run=1",
            "sheaf://settings/0123456789abcdef0123456789abcdef",
            "https://note/0123456789abcdef0123456789abcdef",
        ] {
            assert_eq!(note_id(url), None, "{url}");
        }
    }
}
