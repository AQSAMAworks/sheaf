use loro::{LoroList, LoroMap, LoroValue};

use crate::drawing::{self, Stroke};
use crate::table::{self, TableRow};
use crate::{SheafError, Style};

/// What a block is. Its text lives beside it; these are the kind's own properties.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Enum)]
pub enum BlockKind {
    Paragraph,
    /// Level 1 to 3.
    Heading {
        level: u8,
    },
    Bullet,
    Numbered,
    Todo {
        checked: bool,
    },
    Quote,
    Code {
        language: String,
    },
    Toggle,
    Callout,
    Divider,
    /// `attachment` is the content hash of the file in the attachment store.
    Image {
        attachment: String,
    },
    /// A sketch. Its strokes live in a list of their own under the block, so strokes added and erased on two
    /// devices merge; see `drawing`.
    Drawing {
        strokes: Vec<Stroke>,
    },
    /// A grid of plain-text cells, the first row its header; see `table`. `columns` are the columns' ids, in order.
    /// Given with neither columns nor rows, the block keeps the table it held before, or gets a new blank one.
    Table {
        columns: Vec<String>,
        rows: Vec<TableRow>,
    },
}

/// A run of text that shares one set of styles.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct Span {
    pub text: String,
    pub styles: Vec<Style>,
}

/// One block as the UI sees it, in reading order (depth first).
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct Block {
    pub id: String,
    pub parent: Option<String>,
    pub depth: u32,
    pub kind: BlockKind,
    pub spans: Vec<Span>,
    /// What was drawn over the block; see `ink`.
    pub ink: Vec<Stroke>,
}

pub(crate) const KIND: &str = "kind";
pub(crate) const TEXT: &str = "text";
const LEVEL: &str = "level";
const CHECKED: &str = "checked";
const LANGUAGE: &str = "language";
const ATTACHMENT: &str = "attachment";
const PROPS: [&str; 4] = [LEVEL, CHECKED, LANGUAGE, ATTACHMENT];
/// A drawing's list of strokes. Left in place when the block becomes another kind, so turning it back keeps them.
pub(crate) const STROKES: &str = "strokes";

impl BlockKind {
    fn tag(&self) -> &'static str {
        match self {
            BlockKind::Paragraph => "paragraph",
            BlockKind::Heading { .. } => "heading",
            BlockKind::Bullet => "bullet",
            BlockKind::Numbered => "numbered",
            BlockKind::Todo { .. } => "todo",
            BlockKind::Quote => "quote",
            BlockKind::Code { .. } => "code",
            BlockKind::Toggle => "toggle",
            BlockKind::Callout => "callout",
            BlockKind::Divider => "divider",
            BlockKind::Image { .. } => "image",
            BlockKind::Drawing { .. } => "drawing",
            BlockKind::Table { .. } => table::TAG,
        }
    }

    pub(crate) fn validate(&self) -> Result<(), SheafError> {
        match self {
            BlockKind::Heading { level } if !(1..=3).contains(level) => Err(SheafError::invalid(
                format!("heading level {level} is not 1, 2 or 3"),
            )),
            BlockKind::Image { attachment } if attachment.is_empty() => {
                Err(SheafError::invalid("an image needs an attachment hash"))
            }
            BlockKind::Drawing { strokes } => {
                for stroke in strokes {
                    stroke.clone().validated()?;
                }
                Ok(())
            }
            BlockKind::Table { columns, rows } => table::validate(columns, rows),
            _ => Ok(()),
        }
    }

    /// Writes the kind into a block's meta map, clearing properties the new kind does not use.
    pub(crate) fn write(&self, meta: &LoroMap) -> Result<(), SheafError> {
        self.validate()?;
        self.put(meta)
    }

    /// [`BlockKind::write`] for a kind read from a note, which is copied as it is: merged edits may have grown a
    /// table past the size one edit allows.
    pub(crate) fn put(&self, meta: &LoroMap) -> Result<(), SheafError> {
        meta.insert(KIND, self.tag())?;
        let keep: &[&str] = match self {
            BlockKind::Heading { level } => {
                meta.insert(LEVEL, i64::from(*level))?;
                &[LEVEL]
            }
            BlockKind::Todo { checked } => {
                meta.insert(CHECKED, *checked)?;
                &[CHECKED]
            }
            BlockKind::Code { language } => {
                meta.insert(LANGUAGE, language.as_str())?;
                &[LANGUAGE]
            }
            BlockKind::Image { attachment } => {
                meta.insert(ATTACHMENT, attachment.as_str())?;
                &[ATTACHMENT]
            }
            BlockKind::Drawing { strokes } => {
                write_strokes(meta, strokes)?;
                &[]
            }
            BlockKind::Table { columns, rows } => {
                table::write(meta, columns, rows)?;
                &[]
            }
            _ => &[],
        };
        for key in PROPS {
            if !keep.contains(&key) && meta.get(key).is_some() {
                meta.delete(key)?;
            }
        }
        Ok(())
    }

    /// Reads a kind back. A kind this version does not know reads as a paragraph, so its text still shows.
    pub(crate) fn read(meta: &LoroMap) -> BlockKind {
        let string = |key| match meta.get(key).and_then(|v| v.into_value().ok()) {
            Some(LoroValue::String(s)) => s.to_string(),
            _ => String::new(),
        };
        let value = |key| meta.get(key).and_then(|v| v.into_value().ok());
        match string(KIND).as_str() {
            "heading" => {
                let level = match value(LEVEL) {
                    Some(LoroValue::I64(l)) => l.clamp(1, 3) as u8,
                    _ => 1,
                };
                BlockKind::Heading { level }
            }
            "bullet" => BlockKind::Bullet,
            "numbered" => BlockKind::Numbered,
            "todo" => BlockKind::Todo {
                checked: matches!(value(CHECKED), Some(LoroValue::Bool(true))),
            },
            "quote" => BlockKind::Quote,
            "code" => BlockKind::Code {
                language: string(LANGUAGE),
            },
            "toggle" => BlockKind::Toggle,
            "callout" => BlockKind::Callout,
            "divider" => BlockKind::Divider,
            "image" => BlockKind::Image {
                attachment: string(ATTACHMENT),
            },
            "drawing" => BlockKind::Drawing {
                strokes: strokes_of(meta)
                    .map(|list| drawing::read_list(&list))
                    .unwrap_or_default(),
            },
            table::TAG => {
                let (columns, rows) = table::read(meta);
                BlockKind::Table { columns, rows }
            }
            _ => BlockKind::Paragraph,
        }
    }
}

/// Makes a drawing's list hold `strokes`: nothing changes when it already does, so turning a drawing into a
/// drawing again (or copying one) never rewrites what is there. Strokes without an id get one.
fn write_strokes(meta: &LoroMap, strokes: &[Stroke]) -> Result<(), SheafError> {
    let list = meta.ensure_mergeable_list(STROKES)?;
    let mut wanted = Vec::with_capacity(strokes.len());
    for stroke in strokes {
        let mut stroke = stroke.clone().validated()?;
        if stroke.id.is_empty() {
            stroke.id = drawing::new_stroke_id()?;
        }
        wanted.push(stroke);
    }
    if drawing::read_list(&list) == wanted && list.len() == wanted.len() {
        return Ok(());
    }
    if !list.is_empty() {
        list.delete(0, list.len())?;
    }
    for stroke in &wanted {
        list.push(stroke.encode())?;
    }
    Ok(())
}

/// A drawing's list of strokes, without making one: reading a note never changes it.
pub(crate) fn strokes_of(meta: &LoroMap) -> Option<LoroList> {
    meta.get(STROKES)
        .and_then(|v| v.into_container().ok())
        .and_then(|c| c.into_list().ok())
}
