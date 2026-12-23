//! Text folding for search, and snippets that point back into the original text.
//!
//! The index stores folded text, and queries are folded the same way, so a search ignores case, Latin accents,
//! Arabic diacritics (harakat), tatweel and the usual alef, yaa and taa marbuta spellings, and matches
//! Arabic-Indic digits with ASCII ones. Folding never changes what the user sees: snippets are cut from the
//! original text through a map from folded characters to original ones.

use rusqlite::Connection;
use rusqlite::functions::FunctionFlags;
use rusqlite::types::FromSqlError;
use unicode_normalization::UnicodeNormalization;
use unicode_normalization::char::is_combining_mark;

/// How many characters an excerpt looks through at a time for its first match.
const STRETCH: usize = 256;

/// A highlighted range inside a snippet, in UTF-16 code units.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct Highlight {
    pub start: u32,
    pub end: u32,
}

/// Folds `text` for indexing or querying.
pub fn fold(text: &str) -> String {
    let mut out = String::with_capacity(text.len());
    for c in text.chars() {
        fold_char(c, |folded| out.push(folded));
    }
    out
}

/// Gives `emit` the characters `original` folds to: none for a mark, usually one.
fn fold_char(original: char, mut emit: impl FnMut(char)) {
    // What most text is made of folds to itself or to one letter, with nothing to look up.
    match original {
        '\0'..='\x7f' => return emit(original.to_ascii_lowercase()),
        // Arabic letters without a hamza or madda of their own, before and after tatweel.
        '\u{0621}' | '\u{0627}'..='\u{063A}' | '\u{0641}'..='\u{064A}' => {
            return emit(fold_letter(original));
        }
        _ => {}
    }
    let mut buf = [0u8; 4];
    for c in original.encode_utf8(&mut buf).nfd() {
        if is_combining_mark(c) || c == '\u{0640}' {
            continue;
        }
        for lower in c.to_lowercase() {
            emit(fold_letter(lower));
        }
    }
}

/// Text folded a stretch at a time, so an excerpt from the start of a long note never folds all of it.
struct Folding<'a> {
    rest: std::str::Chars<'a>,
    /// The characters read so far.
    original: Vec<char>,
    folded: Vec<char>,
    /// For each folded character, the index of the original one it came from.
    from: Vec<usize>,
}

impl Folding<'_> {
    fn of(text: &str) -> Folding<'_> {
        Folding {
            rest: text.chars(),
            original: Vec::new(),
            folded: Vec::new(),
            from: Vec::new(),
        }
    }

    /// Reads until `enough`, or to the end of the text. Returns whether there was anything left to read.
    fn read_until(&mut self, enough: impl Fn(&Self) -> bool) -> bool {
        let before = self.original.len();
        while !enough(self) {
            let Some(c) = self.rest.next() else { break };
            let index = self.original.len();
            self.original.push(c);
            fold_char(c, |folded| {
                self.folded.push(folded);
                self.from.push(index);
            });
        }
        self.original.len() > before
    }

    /// Whether the original character at `index` folds to nothing: a mark, which stays with the letter before it.
    fn silent(&self, index: usize) -> bool {
        self.from.binary_search(&index).is_err()
    }
}

/// Where `needle` first stands in `haystack`, at `from` or after.
fn find(haystack: &[char], needle: &[char], from: usize) -> Option<usize> {
    let (first, rest) = needle.split_first()?;
    let last = haystack.len().checked_sub(needle.len())?;
    (from..=last).find(|&at| haystack[at] == *first && haystack[at + 1..].starts_with(rest))
}

/// Adds `holds(text, term)` to SQL: whether the folded `text` has the folded `term` in it. It is `LIKE '%term%'`
/// without the pattern to read, at the speed the machine compares bytes.
pub(crate) fn add_functions(db: &Connection) -> rusqlite::Result<()> {
    db.create_scalar_function(
        "holds",
        2,
        FunctionFlags::SQLITE_UTF8 | FunctionFlags::SQLITE_DETERMINISTIC,
        |ctx| {
            let term = ctx.get_or_create_aux(1, |v| -> Result<_, FromSqlError> {
                Ok(memchr::memmem::Finder::new(v.as_bytes()?).into_owned())
            })?;
            let text = ctx.get_raw(0).as_bytes_or_null()?.unwrap_or_default();
            Ok(term.find(text).is_some())
        },
    )
}

fn fold_letter(c: char) -> char {
    match c {
        // Alef wasla (the hamza forms already lose their hamza to NFD).
        '\u{0671}' => '\u{0627}',
        // Alef maqsura and Farsi yeh to yeh.
        '\u{0649}' | '\u{06CC}' => '\u{064A}',
        // Taa marbuta to haa.
        '\u{0629}' => '\u{0647}',
        // Arabic-Indic and Extended Arabic-Indic digits.
        '\u{0660}'..='\u{0669}' => char::from(b'0' + (c as u32 - 0x0660) as u8),
        '\u{06F0}'..='\u{06F9}' => char::from(b'0' + (c as u32 - 0x06F0) as u8),
        _ => c,
    }
}

/// Splits a query into folded terms.
pub fn query_terms(query: &str) -> Vec<String> {
    fold(query)
        .split(|c: char| c.is_whitespace())
        .filter(|t| !t.is_empty())
        .map(str::to_string)
        .collect()
}

/// A short excerpt of `text` around the first match of any term, with every match inside it highlighted.
/// Without a match it is the start of the text.
pub fn snippet(text: &str, terms: &[String], max_chars: usize) -> (String, Vec<Highlight>) {
    let needles: Vec<Vec<char>> = terms
        .iter()
        .map(|t| t.chars().collect())
        .filter(|n: &Vec<char>| !n.is_empty())
        .collect();
    let longest = needles.iter().map(Vec::len).max().unwrap_or(0);
    let mut read = Folding::of(text);

    // The first match of any term, looking only as far as it takes to be sure no other begins before it.
    let first = |read: &Folding, from: usize| {
        needles
            .iter()
            .filter_map(|n| find(&read.folded, n, from))
            .min()
    };
    let mut looked = 0;
    let anchor = loop {
        let target = read.original.len() + STRETCH;
        let more = !needles.is_empty() && read.read_until(|r| r.original.len() >= target);
        if let Some(at) = first(&read, looked) {
            read.read_until(|r| r.folded.len() >= at + longest);
            break first(&read, looked).map_or(0, |at| read.from[at]);
        }
        if !more {
            break 0;
        }
        looked = read.folded.len().saturating_sub(longest);
    };

    let mut from = anchor.saturating_sub(max_chars / 3);
    // Start at a word boundary when there is one close by.
    if from > 0
        && let Some(space) = read.original[from..anchor]
            .iter()
            .position(|c| c.is_whitespace())
    {
        from += space + 1;
    }
    // The excerpt, and one letter more: marks before it belong to the letter they follow.
    let end = from.saturating_add(max_chars);
    read.read_until(|r| r.from.last().is_some_and(|&last| last > end));
    let to = end.min(read.original.len());
    let original = &read.original;
    let whole = to == original.len() && read.rest.as_str().is_empty();

    // Matches as ranges of original characters.
    let mut matches: Vec<(usize, usize)> = Vec::new();
    for needle in &needles {
        let mut at = read.from.partition_point(|&index| index < from);
        while let Some(start) = find(&read.folded, needle, at) {
            let mut end = read.from[start + needle.len() - 1] + 1;
            while end < original.len() && read.silent(end) {
                end += 1;
            }
            matches.push((read.from[start], end));
            at = start + 1;
        }
    }
    matches.sort_unstable();

    let mut out = String::new();
    let mut units = 0u32;
    if from > 0 {
        out.push('…');
        units += 1;
    }
    let mut highlights = Vec::new();
    let mut offsets = Vec::with_capacity(to - from + 1);
    for &c in &original[from..to] {
        offsets.push(units);
        let c = if c == '\n' { ' ' } else { c };
        out.push(c);
        units += c.len_utf16() as u32;
    }
    offsets.push(units);
    for (start, end) in matches {
        if start >= from && end <= to {
            let h = Highlight {
                start: offsets[start - from],
                end: offsets[end - from],
            };
            if highlights.last() != Some(&h) {
                highlights.push(h);
            }
        }
    }
    if !whole {
        out.push('…');
    }
    (out, highlights)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn folds_arabic_spelling_variants() {
        assert_eq!(fold("كَتَبَ"), "كتب");
        assert_eq!(fold("أحمد"), fold("احمد"));
        assert_eq!(fold("إسلام"), fold("اسلام"));
        assert_eq!(fold("مدرسة"), fold("مدرسه"));
        assert_eq!(fold("على"), fold("علي"));
        assert_eq!(fold("ســلام"), "سلام");
        assert_eq!(fold("٢٠٢٦"), "2026");
    }

    #[test]
    fn folds_latin_case_and_accents() {
        assert_eq!(fold("Café NAÏVE"), "cafe naive");
    }

    #[test]
    fn snippet_points_into_the_original_text() {
        let text = "مقدمة طويلة جدًا قبل المقصود. ثم كَتَبَ أحمدُ الدرسَ في الصباح.";
        let terms = query_terms("احمد");
        let (snip, highlights) = snippet(text, &terms, 30);
        assert_eq!(highlights.len(), 1);
        let units: Vec<u16> = snip.encode_utf16().collect();
        let h = &highlights[0];
        let hit = String::from_utf16(&units[h.start as usize..h.end as usize]).unwrap();
        assert_eq!(hit, "أحمدُ");
        assert!(snip.starts_with('…'));
    }

    /// The plain way to fold: every character through NFD and lower case, one at a time.
    fn fold_plainly(text: &str) -> Vec<(char, usize)> {
        let mut out = Vec::new();
        for (index, original) in text.chars().enumerate() {
            for c in original.to_string().nfd() {
                if is_combining_mark(c) || c == '\u{0640}' {
                    continue;
                }
                out.extend(c.to_lowercase().map(|lower| (fold_letter(lower), index)));
            }
        }
        out
    }

    /// The plain way to find an excerpt: fold everything, find every match, then cut.
    fn snippet_plainly(text: &str, terms: &[String], max: usize) -> (String, Vec<Highlight>) {
        let original: Vec<char> = text.chars().collect();
        let folded = fold_plainly(text);
        let silent = |i: usize| folded.iter().all(|&(_, from)| from != i);
        let mut matches = Vec::new();
        for needle in terms.iter().map(|t| t.chars().collect::<Vec<_>>()) {
            for (start, window) in folded.windows(needle.len()).enumerate() {
                if window.iter().map(|w| w.0).eq(needle.iter().copied()) {
                    let mut end = folded[start + needle.len() - 1].1 + 1;
                    while end < original.len() && silent(end) {
                        end += 1;
                    }
                    matches.push((folded[start].1, end));
                }
            }
        }
        matches.sort_unstable();
        matches.dedup();
        let anchor = matches.first().map_or(0, |m| m.0);
        let mut from = anchor.saturating_sub(max / 3);
        if from > 0 {
            let space = original[from..anchor]
                .iter()
                .position(|c| c.is_whitespace());
            from += space.map_or(0, |s| s + 1);
        }
        let to = (from + max).min(original.len());
        let lead = if from > 0 { "…" } else { "" };
        let units = |range: &[char]| range.iter().map(|c| c.len_utf16() as u32).sum::<u32>();
        let at = |i: usize| lead.encode_utf16().count() as u32 + units(&original[from..i]);
        let middle: String = original[from..to].iter().collect();
        let tail = if to < original.len() { "…" } else { "" };
        let highlights = matches
            .iter()
            .filter(|m| m.0 >= from && m.1 <= to)
            .map(|m| Highlight {
                start: at(m.0),
                end: at(m.1),
            })
            .collect();
        (
            format!("{lead}{}{tail}", middle.replace('\n', " ")),
            highlights,
        )
    }

    #[test]
    fn folding_and_excerpts_are_what_the_plain_way_gives() {
        const PIECES: &[&str] = &[
            "plan",
            "Plan",
            " ",
            " ",
            "\n",
            "a",
            "ab",
            "aab",
            "é",
            "e\u{0301}",
            "İ",
            "ß",
            "👋",
            "كَتَبَ",
            "أحمدُ",
            "ـــ",
            "ة",
            "ى",
            "ي",
            "ؤ",
            "٣",
            "۷",
            "ٱ",
            "\u{064E}\u{0651}",
            "漢字",
            "한",
            "ﷺ",
            "-",
            ".",
        ];
        let mut dice = 0x5eafu64;
        let mut roll = |below: usize| {
            dice ^= dice << 13;
            dice ^= dice >> 7;
            dice ^= dice << 17;
            (dice % below as u64) as usize
        };
        for round in 0..1_500 {
            // Now and then a text long enough to be read in several stretches, its match far in.
            let pieces = if round % 10 == 0 { 600 } else { roll(60) };
            let mut text = String::new();
            for _ in 0..pieces {
                text.push_str(PIECES[roll(PIECES.len())]);
            }
            let mut query = PIECES[roll(PIECES.len())].to_string();
            query.push_str(PIECES[roll(PIECES.len())]);
            if round % 3 == 0 {
                query.push_str(" zz ");
                query.push_str(PIECES[roll(PIECES.len())]);
            }
            let plain: String = fold_plainly(&text).into_iter().map(|(c, _)| c).collect();
            assert_eq!(fold(&text), plain);
            let terms = query_terms(&query);
            for max in [1, 30, 120, usize::MAX / 4] {
                let max_plain = max.min(1_000_000);
                assert_eq!(
                    snippet(&text, &terms, max),
                    snippet_plainly(&text, &terms, max_plain),
                    "{query:?} in {text:?} within {max}"
                );
            }
        }
    }

    #[test]
    fn every_letter_with_a_short_way_folds_as_it_would_the_long_way() {
        for c in ('\0'..='\u{0700}').chain('\u{FB50}'..='\u{FEFF}') {
            let text = c.to_string();
            let plain: String = fold_plainly(&text).into_iter().map(|(c, _)| c).collect();
            assert_eq!(fold(&text), plain, "U+{:04X}", c as u32);
        }
    }

    #[test]
    fn snippet_without_a_match_is_the_start() {
        let (snip, highlights) = snippet("hello world", &query_terms("zzz"), 5);
        assert_eq!(snip, "hello…");
        assert!(highlights.is_empty());
    }
}
