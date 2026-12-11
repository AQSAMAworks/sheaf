//! Text folding for search, and snippets that point back into the original text.
//!
//! The index stores folded text, and queries are folded the same way, so a search ignores case, Latin accents,
//! Arabic diacritics (harakat), tatweel and the usual alef, yaa and taa marbuta spellings, and matches
//! Arabic-Indic digits with ASCII ones. Folding never changes what the user sees: snippets are cut from the
//! original text through a map from folded characters to original ones.

use unicode_normalization::UnicodeNormalization;
use unicode_normalization::char::is_combining_mark;

/// A highlighted range inside a snippet, in UTF-16 code units.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct Highlight {
    pub start: u32,
    pub end: u32,
}

/// Folds `text` for indexing or querying.
pub fn fold(text: &str) -> String {
    folded_chars(text).into_iter().map(|(c, _)| c).collect()
}

/// Folded characters, each with the index of the original character it came from.
fn folded_chars(text: &str) -> Vec<(char, usize)> {
    let mut out = Vec::with_capacity(text.len());
    for (index, original) in text.chars().enumerate() {
        let mut buf = [0u8; 4];
        for c in original.encode_utf8(&mut buf).nfd() {
            if is_combining_mark(c) || c == '\u{0640}' {
                continue;
            }
            for lower in c.to_lowercase() {
                out.push((fold_letter(lower), index));
            }
        }
    }
    out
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
    let original: Vec<char> = text.chars().collect();
    let folded = folded_chars(text);
    let haystack: Vec<char> = folded.iter().map(|(c, _)| *c).collect();

    // Characters that fold to nothing (diacritics, tatweel) stay with the letter before them.
    let mut silent = vec![true; original.len()];
    for &(_, index) in &folded {
        silent[index] = false;
    }

    // Matches as ranges of original characters.
    let mut matches: Vec<(usize, usize)> = Vec::new();
    for term in terms {
        let needle: Vec<char> = term.chars().collect();
        if needle.is_empty() || needle.len() > haystack.len() {
            continue;
        }
        for start in 0..=haystack.len() - needle.len() {
            if haystack[start..start + needle.len()] == needle[..] {
                let from = folded[start].1;
                let mut to = folded[start + needle.len() - 1].1 + 1;
                while to < original.len() && silent[to] {
                    to += 1;
                }
                matches.push((from, to));
            }
        }
    }
    matches.sort_unstable();

    let anchor = matches.first().map(|m| m.0).unwrap_or(0);
    let mut from = anchor.saturating_sub(max_chars / 3);
    // Start at a word boundary when there is one close by.
    if from > 0
        && let Some(space) = original[from..anchor]
            .iter()
            .position(|c| c.is_whitespace())
    {
        from += space + 1;
    }
    let to = (from + max_chars).min(original.len());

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
    if to < original.len() {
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

    #[test]
    fn snippet_without_a_match_is_the_start() {
        let (snip, highlights) = snippet("hello world", &query_terms("zzz"), 5);
        assert_eq!(snip, "hello…");
        assert!(highlights.is_empty());
    }
}
