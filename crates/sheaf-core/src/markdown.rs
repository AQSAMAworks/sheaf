//! Markdown in and out of a note.
//!
//! Export writes CommonMark with the common extensions (task lists, `~~strike~~`, `==highlight==`, GitHub's
//! `> [!NOTE]` callouts) so a note reads well anywhere Markdown is shown. Import reads the same dialect back,
//! line by line: it is made for notes from other apps and for Sheaf's own export, not as a full CommonMark
//! parser. A note survives a round trip except toggles, which Markdown has no word for and come back as bullets.
//!
//! A drawing is written as a picture of it followed by its strokes in an HTML comment, which Markdown viewers
//! hide: `![Drawing](sheaf:<hash>)<!-- sheaf-drawing <stroke> <stroke> -->`. Reading the comment back restores
//! the drawing itself, stroke for stroke; the picture's hash follows from the strokes.
//!
//! Ink drawn over a block follows it on a line of its own in such a comment, `<!-- sheaf-ink <stroke> … -->`.
//!
//! A picture's caption is its alternative text. One given a size or a side of its own has them in a comment after it,
//! `<!-- sheaf-picture <hundredths of the note's width, or 0> <left, center or right> -->`, and after those what else was
//! chosen for it: `layout=row`, `caption=<place,look,colour,size>`, `original=<hash of the picture before it was edited>`,
//! `cut=<how it was cut from that one>`
//! and `beside=<how many of the blocks after it stand beside it>`. A ticked to-do ends with the date it was done,
//! `<!-- sheaf-done <milliseconds> -->`. The note's covers stand under
//! its title as pictures, each followed by `<!-- sheaf-cover <the cover's look, when it has one> -->`.
//!
//! A numbered list is written with the numbers it shows. One that begins again right after another is written with `)`
//! after its numbers instead of `.`, which is how CommonMark tells two such lists apart. Reading, a number that isn't
//! the next one is the item's own, unless it only repeats the one above: many write `1.` before every item. After
//! something else has come between, the next number of the list above means that the list goes on.
//!
//! A place is a link to it on OpenStreetMap and a recording a link to its
//! file, each called by its name, and what else they hold is in such a comment on the same line:
//! `[Name](https://…)<!-- sheaf-place <latitude,longitude,zoom> <map's hash or -> <address> -->` and
//! `[Name](sheaf:<hash>)<!-- sheaf-audio <milliseconds> <levels or -> -->`. One without a name is called by where it is
//! or how long it lasts, and reads back without one.
//!
//! A table is written as a GitHub pipe table. Its cells are plain text, so marks in them are escaped, a line break
//! is `<br>` and a space at a cell's edge, which Markdown trims, is `&#32;`. Reading one from elsewhere keeps the
//! words of styled cells and drops the column alignment, which Sheaf's tables don't have.

use std::collections::HashMap;

use crate::block::{MIDDLE, PICTURE_WIDTHS, read_at, side_name, side_of};
use crate::drawing::{self, Stroke};
use crate::ink;
use crate::table::{self, TableRow};
use crate::{Block, BlockKind, CaptionStyle, NoteDoc, PictureLayout, SheafError, Span, Style};

/// Scheme of an image block's link, followed by the attachment hash.
const ATTACHMENT_SCHEME: &str = "sheaf:";
/// Opens the comment that carries a drawing's strokes.
const DRAWING_MARK: &str = "<!-- sheaf-drawing";
/// Opens the comment that carries the ink over the block before it.
const INK_MARK: &str = "<!-- sheaf-ink";
/// Opens the comment that carries where a place is.
const PLACE_MARK: &str = "<!-- sheaf-place ";
/// Opens the comment that carries how a picture stands in the note.
const PICTURE_MARK: &str = "<!-- sheaf-picture ";
/// Opens the comment that carries when a to-do was ticked.
const DONE_MARK: &str = "<!-- sheaf-done ";
/// Opens the comment that says the picture before it is on the note's cover.
const COVER_MARK: &str = "<!-- sheaf-cover ";
/// Opens the comment that carries how long a recording is and how loud.
const AUDIO_MARK: &str = "<!-- sheaf-audio ";
/// Indent per nesting level on export; import accepts any consistent indent.
const INDENT: &str = "    ";

// ---------------------------------------------------------------------------------------------------------
// Export
// ---------------------------------------------------------------------------------------------------------

/// The note as Markdown. For `reading`, in another app, it doesn't say when each to-do was done.
pub(crate) fn write(note: &NoteDoc, reading: bool) -> String {
    let mut out = String::new();
    let title = note.title();
    if !title.trim().is_empty() {
        out.push_str("# ");
        out.push_str(&escape_line_start(&escape(&title)));
        out.push('\n');
    }
    let details = note.details();
    if !details.covers.is_empty() {
        if !out.is_empty() {
            out.push('\n');
        }
        let look = details.cover_look.map(|l| l + " ").unwrap_or_default();
        for hash in &details.covers {
            out.push_str(&format!(
                "![]({ATTACHMENT_SCHEME}{hash}){COVER_MARK}{look}-->\n"
            ));
        }
    }
    let blocks = note.blocks();
    let kinds: HashMap<&str, &BlockKind> =
        blocks.iter().map(|b| (b.id.as_str(), &b.kind)).collect();
    // Numbered siblings count up, from the number one was given; anything else between them starts again at 1.
    let mut last_sibling: HashMap<Option<&str>, (u32, char)> = HashMap::new();
    let mut last_above: HashMap<Option<&str>, u32> = HashMap::new();
    let mut previous_was_item = false;
    for block in &blocks {
        let level = list_ancestors(block, &blocks, &kinds);
        let indent = INDENT.repeat(level);
        let item = is_list_item(&block.kind);
        if !out.is_empty() && !(item && previous_was_item) {
            out.push('\n');
        }
        previous_was_item = item;

        let parent = block.parent.as_deref();
        let (mut number, mut point) = (1, '.');
        if let BlockKind::Numbered { start, goes_on } = &block.kind {
            if let Some((n, before)) = last_sibling.get(&parent) {
                (number, point) = (n.saturating_add(1), *before);
                if start.is_some_and(|s| s != number) {
                    point = if point == '.' { ')' } else { '.' };
                }
            } else if *goes_on {
                number = last_above.get(&parent).map_or(1, |n| n.saturating_add(1));
            }
            number = start.unwrap_or(number);
            last_sibling.insert(parent, (number, point));
            last_above.insert(parent, number);
        } else {
            last_sibling.remove(&parent);
        }

        let text = inline(&block.spans);
        let line = match &block.kind {
            BlockKind::Paragraph => escape_line_start(&text),
            BlockKind::Heading { level } => {
                format!("{} {text}", "#".repeat(usize::from(*level) + 1))
            }
            BlockKind::Bullet | BlockKind::Toggle => format!("- {text}"),
            BlockKind::Numbered { .. } => format!("{number}{point} {text}"),
            BlockKind::Todo { checked, done_at } => {
                let done = done_at
                    .filter(|_| !reading)
                    .map_or(String::new(), |at| format!("{DONE_MARK}{at} -->"));
                format!("- [{}] {text}{done}", if *checked { 'x' } else { ' ' })
            }
            BlockKind::Quote => format!("> {text}"),
            BlockKind::Callout => format!("> [!NOTE]\n{indent}> {text}"),
            BlockKind::Divider => "---".to_owned(),
            BlockKind::Image {
                attachment,
                width,
                side,
                layout,
                caption,
                original,
                cut,
            } => {
                let words = escape(&one_line(&block.spans));
                let beside = beside_at(block, level, &blocks, &kinds);
                let mut stands = Vec::new();
                if *layout != PictureLayout::Grid {
                    stands.push(format!("layout={}", layout.name()));
                }
                if *caption != CaptionStyle::default() {
                    stands.push(format!("caption={}", caption.encode()));
                }
                if beside > 0 {
                    stands.push(format!("beside={beside}"));
                }
                if !original.is_empty() {
                    stands.push(format!("original={original}"));
                    if cut_from(cut).is_some() {
                        stands.push(format!("cut={cut}"));
                    }
                }
                if *width != 0 || *side != MIDDLE || !stands.is_empty() {
                    stands.insert(0, format!("{width} {}", side_name(*side)));
                }
                let stands = if stands.is_empty() {
                    String::new()
                } else {
                    format!("{PICTURE_MARK}{} -->", stands.join(" "))
                };
                format!("![{words}]({ATTACHMENT_SCHEME}{attachment}){stands}")
            }
            BlockKind::Place {
                latitude,
                longitude,
                zoom,
                address,
                attachment,
            } => {
                let name = one_line(&block.spans);
                let label = if name.is_empty() {
                    degrees(*latitude, *longitude, ", ")
                } else {
                    escape(&name)
                };
                let map = if attachment.is_empty() {
                    "-"
                } else {
                    attachment
                };
                format!(
                    "[{label}](https://www.openstreetmap.org/?mlat={}&mlon={}#map={zoom}/{}){PLACE_MARK}{latitude},{longitude},{zoom} {map} {}-->",
                    degree(*latitude),
                    degree(*longitude),
                    degrees(*latitude, *longitude, "/"),
                    comment_text(address),
                )
            }
            BlockKind::Audio {
                attachment,
                duration_ms,
                levels,
            } => {
                let name = one_line(&block.spans);
                let label = if name.is_empty() {
                    clock(*duration_ms)
                } else {
                    escape(&name)
                };
                let levels = if levels.is_empty() { "-" } else { levels };
                format!(
                    "[{label}]({ATTACHMENT_SCHEME}{attachment}){AUDIO_MARK}{duration_ms} {levels} -->"
                )
            }
            BlockKind::Drawing { strokes } => {
                let mut line = format!(
                    "![Drawing]({ATTACHMENT_SCHEME}{}){DRAWING_MARK}",
                    drawing::preview_hash(strokes)
                );
                for stroke in strokes {
                    line.push(' ');
                    line.push_str(&stroke.encode());
                }
                line.push_str(" -->");
                line
            }
            BlockKind::Table { columns, rows } => {
                let mut lines: Vec<String> = rows
                    .iter()
                    .map(|r| {
                        let cells: Vec<String> = r.cells.iter().map(|c| escape_cell(c)).collect();
                        format!("| {} |", cells.join(" | "))
                    })
                    .collect();
                lines.insert(1, format!("|{}", " --- |".repeat(columns.len())));
                lines.join(&format!("\n{indent}"))
            }
            BlockKind::Code { language } => {
                let body: String = block.spans.iter().map(|s| s.text.as_str()).collect();
                let fence = fence_for(&body);
                let mut code = format!("{fence}{language}\n");
                for line in body.split('\n') {
                    code.push_str(&indent);
                    code.push_str(line);
                    code.push('\n');
                }
                code.push_str(&indent);
                code.push_str(&fence);
                code
            }
        };
        out.push_str(&indent);
        out.push_str(line.trim_end_matches(' '));
        out.push('\n');
        if !block.ink.is_empty() {
            out.push_str(&indent);
            out.push_str(INK_MARK);
            for stroke in &block.ink {
                out.push(' ');
                out.push_str(&stroke.encode());
            }
            out.push_str(" -->\n");
        }
    }
    out
}

/// A caption or a name: its words on one line, without the spaces around them.
fn one_line(spans: &[Span]) -> String {
    let text: String = spans.iter().map(|s| s.text.as_str()).collect();
    let words: Vec<&str> = text.lines().map(str::trim).collect();
    words.join(" ").trim().to_owned()
}

/// Millionths of a degree as a decimal.
fn degree(millionths: i32) -> String {
    let sign = if millionths < 0 { "-" } else { "" };
    let size = millionths.unsigned_abs();
    format!("{sign}{}.{:06}", size / 1_000_000, size % 1_000_000)
}

fn degrees(latitude: i32, longitude: i32, between: &str) -> String {
    format!("{}{between}{}", degree(latitude), degree(longitude))
}

/// How long a recording lasts, as `4:05`.
fn clock(ms: u32) -> String {
    let seconds = ms / 1000;
    format!("{}:{:02}", seconds / 60, seconds % 60)
}

/// Text inside an HTML comment, which ends at `-->`: every `-` is escaped, so none can end it. A space follows words.
fn comment_text(text: &str) -> String {
    let mut out = String::new();
    for c in text
        .split_whitespace()
        .collect::<Vec<_>>()
        .join(" ")
        .chars()
    {
        if matches!(c, '-' | '\\') {
            out.push('\\');
        }
        out.push(c);
    }
    if !out.is_empty() {
        out.push(' ');
    }
    out
}

fn read_comment_text(text: &str) -> String {
    let mut out = String::new();
    let mut chars = text.trim().chars();
    while let Some(c) = chars.next() {
        out.push(if c == '\\' {
            chars.next().unwrap_or(c)
        } else {
            c
        });
    }
    out
}

fn is_list_item(kind: &BlockKind) -> bool {
    matches!(
        kind,
        BlockKind::Bullet | BlockKind::Numbered { .. } | BlockKind::Todo { .. } | BlockKind::Toggle
    )
}

/// How many list items a block sits under. Markdown can only nest inside list items, so a block under a
/// paragraph or a quote is written at its parent's level.
fn list_ancestors(block: &Block, blocks: &[Block], kinds: &HashMap<&str, &BlockKind>) -> usize {
    let parents: HashMap<&str, Option<&str>> = blocks
        .iter()
        .map(|b| (b.id.as_str(), b.parent.as_deref()))
        .collect();
    let mut level = 0;
    let mut at = block.parent.as_deref();
    while let Some(id) = at {
        if kinds.get(id).is_some_and(|k| is_list_item(k)) {
            level += 1;
        }
        at = parents.get(id).copied().flatten();
    }
    level
}

/// How many of the blocks after the picture `block` are nested in it, at any depth, and written at its own `level`: those
/// are the ones whose indent doesn't say that they stand beside it.
fn beside_at(
    block: &Block,
    level: usize,
    blocks: &[Block],
    kinds: &HashMap<&str, &BlockKind>,
) -> usize {
    let at = blocks.iter().position(|b| b.id == block.id).unwrap_or(0);
    blocks[at + 1..]
        .iter()
        .take_while(|b| b.depth > block.depth)
        .filter(|b| list_ancestors(b, blocks, kinds) == level)
        .count()
}

/// A code fence longer than any run of backticks in the code.
fn fence_for(code: &str) -> String {
    let longest = code.split(|c| c != '`').map(str::len).max().unwrap_or(0);
    "`".repeat(longest.max(2) + 1)
}

/// Order in which marks open, outermost first. Code is innermost because nothing nests inside it.
fn rank(style: &Style) -> u8 {
    match style {
        Style::Link { .. } => 0,
        Style::Bold => 1,
        Style::Italic => 2,
        Style::Strikethrough => 3,
        Style::Highlight => 4,
        Style::Underline => 5,
        Style::Code => 6,
    }
}

fn open_mark(style: &Style, code_ticks: &str) -> String {
    match style {
        Style::Link { .. } => "[".into(),
        Style::Bold => "**".into(),
        Style::Italic => "*".into(),
        Style::Strikethrough => "~~".into(),
        Style::Highlight => "==".into(),
        Style::Underline => "<u>".into(),
        Style::Code => code_ticks.into(),
    }
}

fn close_mark(style: &Style, code_ticks: &str) -> String {
    match style {
        Style::Link { url } => format!("]({})", url.replace(' ', "%20").replace(')', "%29")),
        Style::Underline => "</u>".into(),
        other => open_mark(other, code_ticks),
    }
}

/// Styled spans as inline Markdown. Marks open and close as runs change, so overlapping styles nest instead
/// of repeating (`**a *b***`), and spaces at a run's edge stay outside its marks, where Markdown wants them.
fn inline(spans: &[Span]) -> String {
    // Split each span into leading space, core and trailing space; spaces take only the styles that run on
    // both sides of them.
    let mut pieces: Vec<(String, Option<Vec<Style>>)> = Vec::new();
    for span in spans {
        let core = span.text.trim_matches(' ');
        if core.is_empty() {
            pieces.push((span.text.clone(), None));
            continue;
        }
        let lead = span.text.len() - span.text.trim_start_matches(' ').len();
        let trail = span.text.len() - span.text.trim_end_matches(' ').len();
        if lead > 0 {
            pieces.push((" ".repeat(lead), None));
        }
        let mut styles = span.styles.clone();
        styles.sort_by_key(rank);
        pieces.push((core.to_owned(), Some(styles)));
        if trail > 0 {
            pieces.push((" ".repeat(trail), None));
        }
    }
    let cores: Vec<Option<usize>> = pieces
        .iter()
        .enumerate()
        .map(|(i, p)| p.1.as_ref().map(|_| i))
        .collect();
    let mut runs: Vec<(String, Vec<Style>)> = Vec::new();
    for (i, (text, styles)) in pieces.iter().enumerate() {
        let styles = match styles {
            Some(s) => s.clone(),
            None => {
                let before = cores[..i].iter().rev().flatten().next();
                let after = cores[i + 1..].iter().flatten().next();
                match (before, after) {
                    (Some(&b), Some(&a)) => {
                        let (b, a) = (pieces[b].1.as_ref().unwrap(), pieces[a].1.as_ref().unwrap());
                        b.iter()
                            .filter(|s| a.contains(s) && **s != Style::Code)
                            .cloned()
                            .collect()
                    }
                    _ => Vec::new(),
                }
            }
        };
        match runs.last_mut() {
            Some((t, s)) if *s == styles => t.push_str(text),
            _ => runs.push((text.clone(), styles)),
        }
    }

    let ticks = if runs
        .iter()
        .any(|(t, s)| s.contains(&Style::Code) && t.contains('`'))
    {
        "``"
    } else {
        "`"
    };
    let mut out = String::new();
    let mut open: Vec<Style> = Vec::new();
    for (text, styles) in &runs {
        // Close from the first open mark that doesn't continue, and everything opened after it.
        if let Some(first) = open.iter().position(|s| !styles.contains(s)) {
            for style in open.drain(first..).rev().collect::<Vec<_>>() {
                out.push_str(&close_mark(&style, ticks));
            }
        }
        for style in styles {
            if !open.contains(style) {
                out.push_str(&open_mark(style, ticks));
                open.push(style.clone());
            }
        }
        if open.contains(&Style::Code) {
            if ticks == "``" && (text.starts_with('`') || out.ends_with("``")) {
                out.push(' ');
            }
            out.push_str(text);
        } else {
            out.push_str(&escape(text));
        }
    }
    for style in open.iter().rev() {
        out.push_str(&close_mark(style, ticks));
    }
    out
}

/// Escapes what inline Markdown would read as marks.
fn escape(text: &str) -> String {
    let chars: Vec<char> = text.chars().collect();
    let mut out = String::with_capacity(text.len());
    for (i, &c) in chars.iter().enumerate() {
        let next = chars.get(i + 1).copied();
        let prev = i.checked_sub(1).map(|p| chars[p]);
        let special = match c {
            '\\' | '*' | '`' | '[' | ']' => true,
            '_' => {
                !(prev.is_some_and(char::is_alphanumeric)
                    && next.is_some_and(char::is_alphanumeric))
            }
            '~' | '=' => next == Some(c) || prev == Some(c),
            '<' => {
                text[text.char_indices().nth(i).map_or(0, |(b, _)| b)..].starts_with("<u>")
                    || text[text.char_indices().nth(i).map_or(0, |(b, _)| b)..].starts_with("</u>")
            }
            _ => false,
        };
        if special {
            out.push('\\');
        }
        out.push(c);
    }
    out
}

/// A table cell's text: its marks and pipes escaped, its line breaks as `<br>`, and spaces at its edges as
/// entities, so they aren't taken for the padding around the text.
fn escape_cell(text: &str) -> String {
    let core = text.trim_matches([' ', '\t']);
    let start = text.len() - text.trim_start_matches([' ', '\t']).len();
    let edge = |s: &str| s.replace(' ', "&#32;").replace('\t', "&#9;");
    let mut out = edge(&text[..start]);
    let escaped = escape(core);
    let mut rest = escaped.as_str();
    while let Some(c) = rest.chars().next() {
        let special = c == '|'
            || CELL_MARKUP
                .iter()
                .any(|(mark, _)| starts_with_ignoring_case(rest, mark));
        match c {
            // `escape` has put a backslash before this one already.
            '\\' => {
                let pair: String = rest.chars().take(2).collect();
                out.push_str(&pair);
                rest = &rest[pair.len()..];
                continue;
            }
            '\n' => out.push_str("<br>"),
            _ if special => {
                out.push('\\');
                out.push(c);
            }
            _ => out.push(c),
        }
        rest = &rest[c.len_utf8()..];
    }
    out.push_str(&edge(&text[start + core.len()..]));
    out
}

/// What stands for a character inside a table cell, longest first where one starts another.
const CELL_MARKUP: [(&str, char); 5] = [
    ("<br />", '\n'),
    ("<br/>", '\n'),
    ("<br>", '\n'),
    ("&#32;", ' '),
    ("&#9;", '\t'),
];

fn starts_with_ignoring_case(text: &str, prefix: &str) -> bool {
    text.get(..prefix.len())
        .is_some_and(|start| start.eq_ignore_ascii_case(prefix))
}

/// Escapes what would make a paragraph read as another kind of block.
fn escape_line_start(text: &str) -> String {
    let trimmed = text.trim_start();
    let first = trimmed.chars().next();
    if matches!(first, Some('#' | '>' | '-' | '+')) {
        return format!("\\{trimmed}");
    }
    let digits = trimmed.chars().take_while(char::is_ascii_digit).count();
    if digits > 0 && matches!(trimmed[digits..].chars().next(), Some('.' | ')')) {
        return format!("{}\\{}", &trimmed[..digits], &trimmed[digits..]);
    }
    trimmed.to_owned()
}

// ---------------------------------------------------------------------------------------------------------
// Import
// ---------------------------------------------------------------------------------------------------------

/// Appends the blocks of `markdown` to `note`. A leading `# Title` becomes the title when the note has none.
pub(crate) fn read(note: &NoteDoc, markdown: &str) -> Result<(), SheafError> {
    let lines: Vec<&str> = markdown.lines().collect();
    let mut builder = Builder::new(note);
    let mut i = 0;
    let mut blank_before = true;
    while i < lines.len() {
        let raw = lines[i].trim_end();
        i += 1;
        if raw.trim().is_empty() {
            blank_before = true;
            continue;
        }
        let indent = indent_width(raw);
        let line = raw.trim_start();
        let after_blank = std::mem::replace(&mut blank_before, false);

        if let Some(strokes) = ink_line(line)
            && builder.ink(&strokes)?
        {
            continue;
        }

        if let Some(fence) = code_fence(line) {
            let language = line[fence.len()..].trim().to_owned();
            let mut code = Vec::new();
            while i < lines.len() {
                let body = lines[i];
                i += 1;
                if body.trim_start().starts_with(&fence)
                    && body
                        .trim()
                        .trim_start_matches(fence.chars().next().unwrap())
                        .is_empty()
                {
                    break;
                }
                code.push(strip_indent(body, indent));
            }
            builder.block(
                indent,
                BlockKind::Code { language },
                Inline::plain(code.join("\n")),
            )?;
            continue;
        }

        if !builder.has_title && builder.count == 0 && is_title(line) {
            builder.title(&line[2..])?;
            continue;
        }
        if let Some(level) = heading_level(line) {
            let text = line[level..].trim();
            let kind = if level == 1 {
                BlockKind::Heading { level: 1 }
            } else {
                BlockKind::Heading {
                    level: (level - 1).min(3) as u8,
                }
            };
            builder.block(indent, kind, parse_inline(text))?;
            continue;
        }
        if is_divider(line) {
            builder.block(indent, BlockKind::Divider, Inline::plain(String::new()))?;
            continue;
        }
        if let Some(rest) = line.strip_prefix('>') {
            let rest = rest.strip_prefix(' ').unwrap_or(rest);
            if is_callout_marker(rest) {
                builder.block(indent, BlockKind::Callout, Inline::plain(String::new()))?;
                builder.callout_open = true;
                continue;
            }
            if !after_blank && builder.continues_quote() {
                builder.append(rest)?;
                continue;
            }
            builder.block(indent, BlockKind::Quote, parse_inline(rest))?;
            continue;
        }
        if let Some((kind, rest)) = list_item(line) {
            let (kind, rest) = done_item(kind, rest);
            builder.point = line.chars().find(|c| !c.is_ascii_digit()).unwrap_or('.');
            builder.block(indent, kind, parse_inline(rest))?;
            continue;
        }
        if let Some((columns, rows, used)) = pipe_table(&lines[i - 1..]) {
            let source = &lines[i - 1..i - 1 + used];
            i += used - 1;
            let rows: Vec<TableRow> = rows
                .into_iter()
                .map(|cells| TableRow {
                    id: String::new(),
                    cells,
                })
                .collect();
            let columns = vec![String::new(); columns];
            if table::validate(&columns, &rows).is_ok() {
                let kind = BlockKind::Table { columns, rows };
                builder.block(indent, kind, Inline::plain(String::new()))?;
            } else {
                // Bigger than a table gets: kept whole, as it is written.
                let text: Vec<String> = source.iter().map(|l| strip_indent(l, indent)).collect();
                let kind = BlockKind::Code {
                    language: String::new(),
                };
                builder.block(indent, kind, Inline::plain(text.join("\n")))?;
            }
            continue;
        }
        if let Some(strokes) = drawing_line(line) {
            builder.block(
                indent,
                BlockKind::Drawing { strokes },
                Inline::plain(String::new()),
            )?;
            continue;
        }
        if let Some((kind, name)) = place_line(line).or_else(|| audio_line(line)) {
            builder.block(indent, kind, Inline::plain(name))?;
            continue;
        }
        if let Some((hash, look)) = cover_line(line)
            && builder.cover(hash, look)?
        {
            continue;
        }
        if let Some((kind, caption, beside)) = picture_line(line) {
            builder.block(indent, kind, Inline::plain(parse_inline(caption).text))?;
            if beside > 0 {
                builder.stand_beside(beside);
            }
            continue;
        }
        if !after_blank && builder.continues_text() {
            builder.append(line)?;
            continue;
        }
        builder.block(indent, BlockKind::Paragraph, parse_inline(line))?;
    }
    Ok(())
}

struct Builder<'a> {
    note: &'a NoteDoc,
    /// Open list items that can take nested blocks: (indent, block id).
    stack: Vec<(usize, String)>,
    children: HashMap<Option<String>, u32>,
    /// Under each parent whose last block is a numbered item: the number that item shows, the one it was written with,
    /// and what followed it.
    numbers: HashMap<Option<String>, (u32, u32, char)>,
    /// The number the last numbered item under each parent shows, whatever has come after it.
    above: HashMap<Option<String>, u32>,
    /// What follows the number of the item being read.
    point: char,
    last: Option<(String, BlockKind)>,
    /// The picture that the blocks read next stand beside: what it is nested in itself, its id, and how many are still
    /// to come.
    beside: Vec<(Option<String>, String, usize)>,
    has_title: bool,
    count: usize,
    callout_open: bool,
}

impl<'a> Builder<'a> {
    fn new(note: &'a NoteDoc) -> Self {
        let mut children = HashMap::new();
        let top = note.blocks().iter().filter(|b| b.parent.is_none()).count() as u32;
        children.insert(None, top);
        Self {
            note,
            stack: Vec::new(),
            children,
            numbers: HashMap::new(),
            above: HashMap::new(),
            point: '.',
            last: None,
            beside: Vec::new(),
            has_title: !note.title().trim().is_empty(),
            count: 0,
            callout_open: false,
        }
    }

    fn title(&mut self, text: &str) -> Result<(), SheafError> {
        let parsed = parse_inline(text.trim());
        self.note.set_title(parsed.text)?;
        self.has_title = true;
        Ok(())
    }

    fn block(&mut self, indent: usize, kind: BlockKind, text: Inline) -> Result<(), SheafError> {
        while self.stack.last().is_some_and(|(i, _)| *i >= indent) {
            self.stack.pop();
        }
        let mut parent = self.stack.last().map(|(_, id)| id.clone());
        // The nearest picture that still has blocks to come at this level; those it stands beside itself count it too.
        if let Some(at) = self.beside.iter().rposition(|(level, ..)| *level == parent) {
            let level = parent.clone();
            self.beside.truncate(at + 1);
            parent = Some(self.beside[at].1.clone());
            for (_, _, left) in self.beside.iter_mut().filter(|(l, ..)| *l == level) {
                *left -= 1;
            }
            self.beside.retain(|(.., left)| *left > 0);
        }
        let kind = self.counted(&parent, kind);
        let index = self.children.entry(parent.clone()).or_insert(0);
        let id = self
            .note
            .insert_block(parent, *index, kind.clone(), text.text)?;
        *index += 1;
        for (start, end, style) in text.styles {
            self.note.add_style(id.clone(), start, end, style)?;
        }
        if is_list_item(&kind) {
            self.stack.push((indent, id.clone()));
        }
        self.last = Some((id, kind));
        self.count += 1;
        self.callout_open = false;
        Ok(())
    }

    /// The next `count` blocks at the level of the picture just read stand beside it.
    fn stand_beside(&mut self, count: usize) {
        if let Some((id, _)) = &self.last {
            let level = self.stack.last().map(|(_, id)| id.clone());
            self.beside.push((level, id.clone(), count));
        }
    }

    /// A numbered item with a number of its own only when that isn't the one it would have here anyway.
    fn counted(&mut self, parent: &Option<String>, kind: BlockKind) -> BlockKind {
        let BlockKind::Numbered {
            start: Some(written),
            ..
        } = kind
        else {
            self.numbers.remove(parent);
            return kind;
        };
        let before = self.numbers.get(parent).copied();
        let next = before.map_or(1, |(shown, _, _)| shown.saturating_add(1));
        let repeats = before.is_some_and(|(_, last, point)| last == written && point == self.point);
        let own = written != next && !repeats;
        let goes_on =
            own && before.is_none() && self.above.get(parent).is_some_and(|n| n + 1 == written);
        let shown = if own { written } else { next };
        self.numbers
            .insert(parent.clone(), (shown, written, self.point));
        self.above.insert(parent.clone(), shown);
        BlockKind::Numbered {
            start: (own && !goes_on).then_some(written),
            goes_on,
        }
    }

    /// Puts a picture on the note's cover. False once blocks have begun, and the line is then a picture among them.
    fn cover(&mut self, hash: &str, look: Option<&str>) -> Result<bool, SheafError> {
        if self.count > 0 {
            return Ok(false);
        }
        let mut details = self.note.details();
        if !details.covers.iter().any(|h| h == hash) {
            details.covers.push(hash.to_owned());
        }
        if details.cover_look.is_none() {
            details.cover_look = look.map(str::to_owned);
        }
        Ok(self.note.set_details(details).is_ok())
    }

    /// Puts ink over the last block. False when there is none yet, and the line is then text like any other.
    fn ink(&mut self, strokes: &[Stroke]) -> Result<bool, SheafError> {
        let Some((id, _)) = &self.last else {
            return Ok(false);
        };
        ink::append(&self.note.meta(id)?, strokes)?;
        self.note.commit();
        Ok(true)
    }

    fn continues_quote(&self) -> bool {
        self.callout_open || matches!(self.last, Some((_, BlockKind::Quote | BlockKind::Callout)))
    }

    fn continues_text(&self) -> bool {
        matches!(
            self.last,
            Some((
                _,
                BlockKind::Paragraph
                    | BlockKind::Bullet
                    | BlockKind::Numbered { .. }
                    | BlockKind::Todo { .. }
            ))
        )
    }

    /// Adds a wrapped line to the last block, joined by a space (or nothing, on a callout's first line).
    fn append(&mut self, line: &str) -> Result<(), SheafError> {
        let Some((id, _)) = self.last.clone() else {
            return Ok(());
        };
        let block = self.note.block(id.clone())?;
        let length: u32 = block
            .spans
            .iter()
            .map(|s| s.text.encode_utf16().count() as u32)
            .sum();
        let first = std::mem::replace(&mut self.callout_open, false) || length == 0;
        let joiner = if first { "" } else { " " };
        let parsed = parse_inline(line.trim());
        let start = length + joiner.encode_utf16().count() as u32;
        self.note
            .insert_text(id.clone(), length, format!("{joiner}{}", parsed.text))?;
        for (s, e, style) in parsed.styles {
            self.note
                .add_style(id.clone(), start + s, start + e, style)?;
        }
        Ok(())
    }
}

fn indent_width(line: &str) -> usize {
    line.chars()
        .take_while(|c| c.is_whitespace())
        .map(|c| if c == '\t' { 4 } else { 1 })
        .sum()
}

fn strip_indent(line: &str, indent: usize) -> String {
    let mut removed = 0;
    let mut chars = line.char_indices();
    for (i, c) in chars.by_ref() {
        if removed >= indent || !(c == ' ' || c == '\t') {
            return line[i..].to_owned();
        }
        removed += if c == '\t' { 4 } else { 1 };
    }
    String::new()
}

fn code_fence(line: &str) -> Option<String> {
    for mark in ['`', '~'] {
        let n = line.chars().take_while(|&c| c == mark).count();
        if n >= 3 {
            return Some(mark.to_string().repeat(n));
        }
    }
    None
}

fn is_title(line: &str) -> bool {
    line.starts_with("# ")
}

fn heading_level(line: &str) -> Option<usize> {
    let n = line.chars().take_while(|&c| c == '#').count();
    ((1..=6).contains(&n) && line[n..].starts_with(' ')).then_some(n)
}

fn is_divider(line: &str) -> bool {
    let compact: String = line.chars().filter(|c| !c.is_whitespace()).collect();
    compact.len() >= 3
        && ['-', '*', '_']
            .iter()
            .any(|&m| compact.chars().all(|c| c == m))
}

fn is_callout_marker(rest: &str) -> bool {
    let rest = rest.trim();
    rest.starts_with("[!")
        && rest.ends_with(']')
        && rest[2..rest.len() - 1].chars().all(char::is_alphabetic)
}

fn list_item(line: &str) -> Option<(BlockKind, &str)> {
    for marker in ["- ", "* ", "+ "] {
        if let Some(rest) = line.strip_prefix(marker) {
            for (box_, checked) in [("[ ] ", false), ("[x] ", true), ("[X] ", true)] {
                if let Some(text) = rest.strip_prefix(box_) {
                    return Some((
                        BlockKind::Todo {
                            checked,
                            done_at: None,
                        },
                        text,
                    ));
                }
            }
            if matches!(rest, "[ ]" | "[x]" | "[X]") {
                return Some((
                    BlockKind::Todo {
                        checked: rest != "[ ]",
                        done_at: None,
                    },
                    "",
                ));
            }
            return Some((BlockKind::Bullet, rest));
        }
    }
    if matches!(line, "-" | "*" | "+") {
        return Some((BlockKind::Bullet, ""));
    }
    let digits = line.chars().take_while(char::is_ascii_digit).count();
    if (1..=9).contains(&digits) {
        let rest = &line[digits..];
        for delimiter in [". ", ") "] {
            if let Some(text) = rest.strip_prefix(delimiter) {
                let start = line[..digits].parse().ok();
                let goes_on = false;
                return Some((BlockKind::Numbered { start, goes_on }, text));
            }
        }
    }
    None
}

/// A pipe table at the start of `lines`: a header row, a row of dashes with as many cells, and the rows after it
/// up to a line without a pipe. Gives the number of columns, the rows (the header first, each as wide as the
/// widest) and how many lines it took.
fn pipe_table(lines: &[&str]) -> Option<(usize, Vec<Vec<String>>, usize)> {
    let header = pipe_row(lines.first()?)?;
    let rule = pipe_row(lines.get(1)?)?;
    let dashes = |cell: &String| {
        let inner = cell.strip_prefix(':').unwrap_or(cell);
        let inner = inner.strip_suffix(':').unwrap_or(inner);
        !inner.is_empty() && inner.chars().all(|c| c == '-')
    };
    if rule.len() != header.len() || !rule.iter().all(dashes) {
        return None;
    }
    let mut used = 2;
    let mut rows = vec![header];
    while let Some(row) = lines.get(used).and_then(|l| pipe_row(l)) {
        rows.push(row);
        used += 1;
    }
    for row in &mut rows {
        // Words past the header's last column are kept, in columns of their own; empty cells there are not.
        while row.len() > rule.len() && row.last().is_some_and(String::is_empty) {
            row.pop();
        }
    }
    let columns = rows.iter().map(Vec::len).max().unwrap_or(1);
    for row in &mut rows {
        for cell in row.iter_mut() {
            *cell = read_cell(cell);
        }
        row.resize(columns, String::new());
    }
    Some((columns, rows, used))
}

/// The cells of a table row, still as Markdown, or `None` for a line that isn't one: it has no pipe between
/// cells, or it starts another kind of block.
fn pipe_row(line: &str) -> Option<Vec<String>> {
    let line = line.trim();
    if line.starts_with('>')
        || code_fence(line).is_some()
        || heading_level(line).is_some()
        || list_item(line).is_some()
    {
        return None;
    }
    let mut cells = vec![String::new()];
    let mut chars = line.strip_prefix('|').unwrap_or(line).chars();
    let mut pipes = usize::from(line.starts_with('|'));
    while let Some(c) = chars.next() {
        match c {
            '|' => {
                pipes += 1;
                cells.push(String::new());
            }
            '\\' => {
                let cell = cells.last_mut()?;
                cell.push(c);
                cell.extend(chars.next());
            }
            _ => cells.last_mut()?.push(c),
        }
    }
    if pipes == 0 {
        return None;
    }
    // The pipe that closes the row opens no cell.
    if cells.len() > 1 && cells.last().is_some_and(|c| c.trim().is_empty()) {
        cells.pop();
    }
    Some(
        cells
            .iter()
            .map(|c| c.trim_matches([' ', '\t']).to_owned())
            .collect(),
    )
}

/// A cell's text. Its styles have no place in a table, but a link's address is kept, after its words.
fn read_cell(source: &str) -> String {
    let mut plain = String::with_capacity(source.len());
    let mut rest = source;
    while let Some(c) = rest.chars().next() {
        if c == '\\' {
            let pair: String = rest.chars().take(2).collect();
            plain.push_str(&pair);
            rest = &rest[pair.len()..];
        } else if let Some((mark, stands_for)) = CELL_MARKUP
            .iter()
            .find(|(mark, _)| starts_with_ignoring_case(rest, mark))
        {
            plain.push(*stands_for);
            rest = &rest[mark.len()..];
        } else {
            plain.push(c);
            rest = &rest[c.len_utf8()..];
        }
    }
    let parsed = parse_inline(&plain);
    let mut text = parsed.text;
    let mut links: Vec<(u32, u32, &String)> = parsed
        .styles
        .iter()
        .filter_map(|(start, end, style)| match style {
            Style::Link { url } => Some((*start, *end, url)),
            _ => None,
        })
        .collect();
    links.sort_by_key(|(_, end, _)| *end);
    for (start, end, url) in links.into_iter().rev() {
        let (from, to) = (byte_at_utf16(&text, start), byte_at_utf16(&text, end));
        if text[from..to] != **url {
            text.insert_str(to, &format!(" ({url})"));
        }
    }
    text
}

/// The strokes of a drawing written as Sheaf writes one: a picture followed by the comment holding its strokes.
/// Strokes that don't parse are left out.
fn drawing_line(line: &str) -> Option<Vec<Stroke>> {
    if !line.starts_with("![") {
        return None;
    }
    let start = line.find(DRAWING_MARK)?;
    let body = line[start + DRAWING_MARK.len()..].strip_suffix("-->")?;
    Some(body.split_whitespace().filter_map(Stroke::decode).collect())
}

/// The strokes of a comment holding the ink over the block before it. Strokes that don't parse are left out.
fn ink_line(line: &str) -> Option<Vec<Stroke>> {
    let body = line.strip_prefix(INK_MARK)?.strip_suffix("-->")?;
    Some(body.split_whitespace().filter_map(ink::decode).collect())
}

/// An image block's hash and caption, as it is written.
fn image(line: &str) -> Option<(&str, &str)> {
    let (caption, target) = whole_link(line.strip_prefix('!')?)?;
    Some((hash(target.strip_prefix(ATTACHMENT_SCHEME)?)?, caption))
}

/// A ticked item without the comment at its end, which says when that was.
fn done_item(kind: BlockKind, rest: &str) -> (BlockKind, &str) {
    let BlockKind::Todo { checked: true, .. } = kind else {
        return (kind, rest);
    };
    let at = rest
        .strip_suffix("-->")
        .and_then(|l| l.split_once(DONE_MARK))
        .and_then(|(text, at)| Some((text, at.trim().parse::<i64>().ok()?)));
    match at {
        Some((text, at)) => (
            BlockKind::Todo {
                checked: true,
                done_at: Some(at),
            },
            text,
        ),
        None => (kind, rest),
    }
}

/// A picture as it is written, with the size, side and whatever else it was given, its caption, and how many of the
/// blocks after it stand beside it.
fn picture_line(line: &str) -> Option<(BlockKind, &str, usize)> {
    let Some((shown, kept)) = line
        .strip_suffix("-->")
        .and_then(|l| l.split_once(PICTURE_MARK))
    else {
        let (attachment, words) = image(line)?;
        let kind = BlockKind::Image {
            attachment: attachment.to_owned(),
            width: 0,
            side: MIDDLE,
            layout: PictureLayout::Grid,
            caption: CaptionStyle::default(),
            original: String::new(),
            cut: String::new(),
        };
        return Some((kind, words, 0));
    };
    let (attachment, words) = image(shown)?;
    let mut parts = kept.split_whitespace();
    let width = parts.next().and_then(|w| w.parse().ok());
    let side = side_of(parts.next().unwrap_or_default());
    let more: HashMap<&str, &str> = parts.filter_map(|p| p.split_once('=')).collect();
    let said = |key| more.get(key).copied().unwrap_or_default();
    let kind = BlockKind::Image {
        attachment: attachment.to_owned(),
        width: width.filter(|w| PICTURE_WIDTHS.contains(w)).unwrap_or(0),
        side,
        layout: PictureLayout::of(said("layout")),
        caption: CaptionStyle::decode(said("caption")),
        original: hash(said("original")).unwrap_or_default().to_owned(),
        cut: cut_from(said("cut")).unwrap_or_default().to_owned(),
    };
    Some((kind, words, said("beside").parse().unwrap_or(0)))
}

/// `kept` when it is what a picture editor writes of a cut: a few whole numbers.
fn cut_from(kept: &str) -> Option<&str> {
    (kept.len() <= 200 && kept.split(',').all(|n| n.parse::<i64>().is_ok())).then_some(kept)
}

/// The hash of a picture of the note's cover, and the cover's look.
fn cover_line(line: &str) -> Option<(&str, Option<&str>)> {
    let (shown, kept) = line.strip_suffix("-->")?.split_once(COVER_MARK)?;
    Some((image(shown)?.0, kept.split_whitespace().next()))
}

/// The words and the target of a line that is one link and nothing else.
fn whole_link(line: &str) -> Option<(&str, &str)> {
    // The target has no brackets, and the words may have escaped ones: the last pair is the one between them.
    let (words, target) = line
        .strip_prefix('[')?
        .strip_suffix(')')?
        .rsplit_once("](")?;
    Some((words, target))
}

fn hash(text: &str) -> Option<&str> {
    (!text.is_empty() && text.chars().all(|c| c.is_ascii_hexdigit())).then_some(text)
}

/// A place written as Sheaf writes one, and its name.
fn place_line(line: &str) -> Option<(BlockKind, String)> {
    let (shown, kept) = line.strip_suffix("-->")?.split_once(PLACE_MARK)?;
    let (words, _) = whole_link(shown)?;
    let mut parts = kept.splitn(3, ' ');
    let (latitude, longitude, zoom) = read_at(parts.next()?)?;
    let map = parts.next()?;
    let kind = BlockKind::Place {
        latitude,
        longitude,
        zoom,
        address: read_comment_text(parts.next().unwrap_or_default()),
        attachment: hash(map).unwrap_or_default().to_owned(),
    };
    kind.validate().ok()?;
    let unnamed = words == degrees(latitude, longitude, ", ");
    Some((kind, name_of(words, unnamed)))
}

/// A recording written as Sheaf writes one, and its name.
fn audio_line(line: &str) -> Option<(BlockKind, String)> {
    let (shown, kept) = line.strip_suffix("-->")?.split_once(AUDIO_MARK)?;
    let (words, target) = whole_link(shown)?;
    let mut parts = kept.split_whitespace();
    let duration_ms: u32 = parts.next()?.parse().ok()?;
    let kind = BlockKind::Audio {
        attachment: hash(target.strip_prefix(ATTACHMENT_SCHEME)?)?.to_owned(),
        duration_ms,
        levels: parts
            .next()
            .filter(|levels| *levels != "-")
            .unwrap_or_default()
            .to_owned(),
    };
    kind.validate().ok()?;
    Some((kind, name_of(words, words == clock(duration_ms))))
}

fn name_of(words: &str, unnamed: bool) -> String {
    if unnamed {
        String::new()
    } else {
        parse_inline(words).text
    }
}

/// Plain text with styles over UTF-16 ranges.
#[derive(Debug, Default, PartialEq)]
pub(crate) struct Inline {
    pub(crate) text: String,
    pub(crate) styles: Vec<(u32, u32, Style)>,
}

impl Inline {
    fn plain(text: String) -> Self {
        Self {
            text,
            styles: Vec::new(),
        }
    }
}

fn utf16_len(s: &str) -> u32 {
    s.encode_utf16().count() as u32
}

/// Reads inline Markdown: `**bold**`, `*italic*` and `_italic_`, `~~strike~~`, `==highlight==`, `<u>underline</u>`,
/// `` `code` ``, `[links](url)` and backslash escapes. Marks that never close stay as typed.
pub(crate) fn parse_inline(source: &str) -> Inline {
    let chars: Vec<char> = source.chars().collect();
    let mut out = Inline::default();
    // Open marks: (mark, UTF-16 offset where its text starts).
    let mut open: Vec<(&'static str, u32)> = Vec::new();
    // Counted on from the last character, not from the start each time: a pasted page can be one line.
    let (mut at, mut counted) = (0, 0);
    let mut i = 0;
    while i < chars.len() {
        let c = chars[i];
        let rest: String = if c == '<' {
            chars[i..chars.len().min(i + 4)].iter().collect()
        } else {
            String::new()
        };
        at += utf16_len(&out.text[counted..]);
        counted = out.text.len();

        if c == '\\' && chars.get(i + 1).is_some_and(|n| n.is_ascii_punctuation()) {
            out.text.push(chars[i + 1]);
            i += 2;
            continue;
        }
        if c == '`' {
            let n = chars[i..].iter().take_while(|&&c| c == '`').count();
            let fence: String = "`".repeat(n);
            let after: String = chars[i + n..].iter().collect();
            if let Some(end) = find_exact_run(&after, '`', n) {
                let mut code = after[..end].to_owned();
                if code.len() > 1
                    && code.starts_with(' ')
                    && code.ends_with(' ')
                    && code.trim() != ""
                {
                    code = code[1..code.len() - 1].to_owned();
                }
                let start = at;
                out.text.push_str(&code);
                out.styles.push((start, utf16_len(&out.text), Style::Code));
                i += n + after[..end].chars().count() + n;
                continue;
            }
            out.text.push_str(&fence);
            i += n;
            continue;
        }
        if c == '['
            && let Some((label, url, used)) = link(&chars[i..])
        {
            let inner = parse_inline(&label);
            let start = at;
            out.text.push_str(&inner.text);
            for (s, e, style) in inner.styles {
                out.styles.push((start + s, start + e, style));
            }
            out.styles
                .push((start, utf16_len(&out.text), Style::Link { url }));
            i += used;
            continue;
        }
        if rest.starts_with("<u>") {
            open.push(("<u>", at));
            i += 3;
            continue;
        }
        if rest.starts_with("</u>")
            && let Some(pos) = open.iter().rposition(|(m, _)| *m == "<u>")
        {
            let (_, start) = open.remove(pos);
            out.styles.push((start, at, Style::Underline));
            i += 4;
            continue;
        }
        if c == '*' || c == '_' || c == '~' || c == '=' {
            let mut n = chars[i..].iter().take_while(|&&x| x == c).count();
            let prev = i.checked_sub(1).map(|p| chars[p]);
            let next = chars.get(i + n).copied();
            let can_close = prev.is_some_and(|p| !p.is_whitespace())
                && !(c == '_' && next.is_some_and(char::is_alphanumeric));
            let can_open = next.is_some_and(|n| !n.is_whitespace())
                && !(c == '_' && prev.is_some_and(char::is_alphanumeric));
            let marks: &[&'static str] = match c {
                '*' => &["**", "*"],
                '_' => &["__", "_"],
                '~' => &["~~"],
                _ => &["=="],
            };
            let consumed = n;
            if can_close {
                while n > 0 {
                    let Some(&(mark, start)) = open.last() else {
                        break;
                    };
                    if !marks.contains(&mark) || mark.len() > n {
                        break;
                    }
                    open.pop();
                    if start < at {
                        out.styles.push((start, at, style_of(mark)));
                    }
                    n -= mark.len();
                }
            }
            if can_open {
                while let Some(&mark) = marks.iter().find(|m| m.len() <= n) {
                    open.push((mark, at));
                    n -= mark.len();
                }
            }
            // Whatever neither opened nor closed is literal text; an opener we pushed sits before it.
            if n > 0 {
                let literal: String = std::iter::repeat_n(c, n).collect();
                // Openers pushed above point at `at`; literal text goes after them.
                out.text.push_str(&literal);
                for o in open.iter_mut().rev() {
                    if o.1 == at {
                        o.1 += n as u32;
                    } else {
                        break;
                    }
                }
            }
            i += consumed;
            continue;
        }
        out.text.push(c);
        i += 1;
    }
    // Marks that never closed are text after all.
    for (mark, at) in open.into_iter().rev() {
        let text = if mark == "<u>" { "<u>" } else { mark };
        let byte = byte_at_utf16(&out.text, at);
        out.text.insert_str(byte, text);
        let len = utf16_len(text);
        for (s, e, _) in &mut out.styles {
            if *s >= at {
                *s += len;
            }
            if *e > at {
                *e += len;
            }
        }
    }
    out.styles
        .sort_by_key(|(s, e, style)| (*s, *e, rank(style)));
    out
}

fn style_of(mark: &str) -> Style {
    match mark {
        "**" | "__" => Style::Bold,
        "*" | "_" => Style::Italic,
        "~~" => Style::Strikethrough,
        _ => Style::Highlight,
    }
}

fn byte_at_utf16(text: &str, at: u32) -> usize {
    let mut units = 0;
    for (byte, c) in text.char_indices() {
        if units >= at {
            return byte;
        }
        units += c.len_utf16() as u32;
    }
    text.len()
}

/// Byte offset in `text` of a run of exactly `n` `mark`s.
fn find_exact_run(text: &str, mark: char, n: usize) -> Option<usize> {
    let bytes: Vec<(usize, char)> = text.char_indices().collect();
    let mut i = 0;
    while i < bytes.len() {
        if bytes[i].1 == mark {
            let run = bytes[i..].iter().take_while(|(_, c)| *c == mark).count();
            if run == n {
                return Some(bytes[i].0);
            }
            i += run;
        } else {
            i += 1;
        }
    }
    None
}

/// `[label](url)` at the start of `chars`: the label, the url and how many chars it took.
fn link(chars: &[char]) -> Option<(String, String, usize)> {
    let mut depth = 0;
    let mut close = None;
    let mut i = 0;
    while i < chars.len() {
        match chars[i] {
            '\\' => i += 1,
            '[' => depth += 1,
            ']' => {
                depth -= 1;
                if depth == 0 {
                    close = Some(i);
                    break;
                }
            }
            _ => {}
        }
        i += 1;
    }
    let close = close?;
    if chars.get(close + 1) != Some(&'(') {
        return None;
    }
    let end = chars[close + 2..].iter().position(|&c| c == ')')? + close + 2;
    let url: String = chars[close + 2..end].iter().collect();
    let url = url.trim().trim_start_matches('<').trim_end_matches('>');
    if url.is_empty() || url.contains(char::is_whitespace) {
        return None;
    }
    let label: String = chars[1..close].iter().collect();
    Some((label, url.replace("%20", " ").replace("%29", ")"), end + 1))
}

#[cfg(test)]
mod tests {
    use super::*;

    fn spans(parts: &[(&str, &[Style])]) -> Vec<Span> {
        parts
            .iter()
            .map(|(t, s)| Span {
                text: (*t).to_owned(),
                styles: s.to_vec(),
            })
            .collect()
    }

    #[test]
    fn overlapping_styles_nest() {
        let s = spans(&[
            ("a ", &[Style::Bold]),
            ("b", &[Style::Bold, Style::Italic]),
            (" c", &[]),
        ]);
        assert_eq!(inline(&s), "**a *b*** c");
        let s = spans(&[("bold ", &[Style::Bold]), ("plain", &[])]);
        assert_eq!(inline(&s), "**bold** plain");
    }

    #[test]
    fn plain_text_is_escaped_only_where_it_must_be() {
        assert_eq!(
            escape("snake_case and 2*3 [x]"),
            "snake_case and 2\\*3 \\[x\\]"
        );
        assert_eq!(escape("a = b, a == b"), "a = b, a \\=\\= b");
        assert_eq!(escape_line_start("# not a heading"), "\\# not a heading");
        assert_eq!(escape_line_start("1. not a list"), "1\\. not a list");
    }

    #[test]
    fn inline_marks_parse() {
        let parsed = parse_inline(
            "**bold** and *it* and `co*de` [link](https://x.y) ==hi== ~~no~~ <u>u</u>",
        );
        assert_eq!(parsed.text, "bold and it and co*de link hi no u");
        let styles: Vec<&Style> = parsed.styles.iter().map(|(_, _, s)| s).collect();
        assert!(styles.contains(&&Style::Bold));
        assert!(styles.contains(&&Style::Italic));
        assert!(styles.contains(&&Style::Code));
        assert!(styles.contains(&&Style::Link {
            url: "https://x.y".into()
        }));
        assert!(styles.contains(&&Style::Highlight));
        assert!(styles.contains(&&Style::Strikethrough));
        assert!(styles.contains(&&Style::Underline));
    }

    #[test]
    fn unclosed_and_intraword_marks_stay_text() {
        assert_eq!(parse_inline("2 * 3 = 6").text, "2 * 3 = 6");
        assert_eq!(parse_inline("snake_case_name").text, "snake_case_name");
        assert_eq!(parse_inline("**open").text, "**open");
        assert!(parse_inline("**open").styles.is_empty());
        let nested = parse_inline("***both***");
        assert_eq!(nested.text, "both");
        assert_eq!(nested.styles.len(), 2);
    }

    #[test]
    fn arabic_offsets_are_utf16() {
        let parsed = parse_inline("مرحبا **بالعالم** 👋 *هنا*");
        assert_eq!(parsed.text, "مرحبا بالعالم 👋 هنا");
        let (s, e, _) = parsed
            .styles
            .iter()
            .find(|(_, _, st)| *st == Style::Italic)
            .unwrap();
        let units: Vec<u16> = parsed.text.encode_utf16().collect();
        assert_eq!(
            String::from_utf16(&units[*s as usize..*e as usize]).unwrap(),
            "هنا"
        );
    }
}
