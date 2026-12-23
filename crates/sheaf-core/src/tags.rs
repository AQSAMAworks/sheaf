//! Hashtags written in a note's text, such as `#groceries` or `#مشتريات`.

use unicode_normalization::char::is_combining_mark;

use crate::search;

const MAX_TAG_CHARS: usize = 64;

/// Adds the hashtags of `text` to `tags`, (folded key, label) pairs that hold each key once, as first written.
pub(crate) fn collect(text: &str, tags: &mut Vec<(String, String)>) {
    for label in hashtags(text) {
        let key = search::fold(&label);
        if !tags.iter().any(|(k, _)| *k == key) {
            tags.push((key, label));
        }
    }
}

/// The hashtags in `text`, without the `#`, in order of appearance (repeats included).
///
/// A tag starts with `#` at the start of the text or after a space or an opening bracket, and runs over
/// letters, digits, combining marks (Arabic harakat), `_` and `-`. It needs at least one letter, so `#1` and a
/// heading's `# ` are not tags. Trailing `-` and `_` are dropped.
pub(crate) fn hashtags(text: &str) -> Vec<String> {
    if !text.contains('#') {
        return Vec::new();
    }
    let chars: Vec<char> = text.chars().collect();
    let mut tags = Vec::new();
    let mut i = 0;
    while i < chars.len() {
        let starts = chars[i] == '#'
            && (i == 0 || chars[i - 1].is_whitespace() || matches!(chars[i - 1], '(' | '[' | '{'));
        if !starts {
            i += 1;
            continue;
        }
        let mut end = i + 1;
        while end < chars.len() && is_tag_char(chars[end]) {
            end += 1;
        }
        let mut tag: Vec<char> = chars[i + 1..end].to_vec();
        while matches!(tag.last(), Some('-' | '_')) {
            tag.pop();
        }
        if tag.iter().any(|c| c.is_alphabetic()) {
            tags.push(tag.into_iter().take(MAX_TAG_CHARS).collect());
        }
        i = end.max(i + 1);
    }
    tags
}

fn is_tag_char(c: char) -> bool {
    c.is_alphanumeric() || c == '_' || c == '-' || is_combining_mark(c)
}

#[cfg(test)]
mod tests {
    use super::hashtags;

    #[test]
    fn finds_tags_in_any_script() {
        assert_eq!(
            hashtags("buy #milk and #خبز_أسمر, see #to-do-."),
            ["milk", "خبز_أسمر", "to-do"]
        );
        assert_eq!(hashtags("#مُهِمّ"), ["مُهِمّ"]);
    }

    #[test]
    fn skips_things_that_are_not_tags() {
        assert!(hashtags("# Heading").is_empty());
        assert!(hashtags("issue#12 and #42 and a#b").is_empty());
        assert!(hashtags("##").is_empty());
        assert_eq!(hashtags("(#idea)"), ["idea"]);
    }
}
