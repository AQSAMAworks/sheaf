use loro::{LoroList, LoroMap, LoroValue};

use crate::drawing::{self, InkColor, Stroke};
use crate::table::{self, TableRow};
use crate::todo::DONE;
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
    /// An item of a numbered list. It counts on from the numbered item right before it, or begins at 1. `start` gives
    /// it a number of its own instead; those after it then count on from that. With `goes_on` it counts on from the last
    /// numbered item above it at its level, whatever stands between them.
    Numbered {
        start: Option<u32>,
        goes_on: bool,
    },
    /// `done_at` is when it was ticked, in milliseconds, or nothing where that isn't known; see `todo`.
    Todo {
        checked: bool,
        done_at: Option<i64>,
    },
    Quote,
    Code {
        language: String,
    },
    Toggle,
    Callout,
    Divider,
    /// A picture; its caption is the block's text, and `caption` how that is written. `attachment` is the content hash of
    /// the file in the attachment store. `width` is how much of the note's width it takes, in hundredths
    /// ([`PICTURE_WIDTHS`]), or 0 to leave it to the note, and `side` where it stands when it takes less, 0 at the left of the page to 100 at its right. `layout` is how
    /// it lies with the pictures right after it; the first of them decides for all. What is nested in a picture stands
    /// beside it. `original` is the picture before it was cropped, turned or otherwise edited, or blank, and `cut` how
    /// this one was cut from it: whole numbers with commas between, which only the picture editor reads.
    Image {
        attachment: String,
        width: u8,
        side: u8,
        layout: PictureLayout,
        caption: CaptionStyle,
        original: String,
        cut: String,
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
    /// A place on the map; its name is the block's text. The degrees are in millionths, about the width of a hand,
    /// so blocks compare exactly. `attachment` is a picture of the map there, kept with the note so that it shows
    /// without a connection, or blank while there is none.
    Place {
        latitude: i32,
        longitude: i32,
        zoom: u8,
        address: String,
        attachment: String,
    },
    /// A sound recording; its name is the block's text. `levels` draws how loud it is along its length, one
    /// character from `0` (silence) to `z` for each part.
    Audio {
        attachment: String,
        duration_ms: u32,
        levels: String,
    },
}

/// The middle of the page, for a picture narrower than the note.
pub(crate) const MIDDLE: u8 = 50;

/// How a picture's place across the page is written: `left`, `center` and `right` as they always were, and anything between as
/// its hundredths.
pub(crate) fn side_name(side: u8) -> String {
    match side {
        0 => "left".to_owned(),
        MIDDLE => "center".to_owned(),
        100.. => "right".to_owned(),
        _ => side.to_string(),
    }
}

pub(crate) fn side_of(name: &str) -> u8 {
    match name {
        "left" => 0,
        "right" => 100,
        _ => name.parse().ok().filter(|s| *s <= 100).unwrap_or(MIDDLE),
    }
}

/// How pictures that follow each other lie together.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Default, uniffi::Enum)]
pub enum PictureLayout {
    /// In rows, as their shapes fit.
    #[default]
    Grid,
    /// All in one row, which slides when they need more room than there is.
    Row,
    /// One under another.
    Column,
    /// On top of each other, turned over like cards.
    Stack,
}

impl PictureLayout {
    pub(crate) fn name(self) -> &'static str {
        match self {
            PictureLayout::Grid => "grid",
            PictureLayout::Row => "row",
            PictureLayout::Column => "column",
            PictureLayout::Stack => "stack",
        }
    }

    pub(crate) fn of(name: &str) -> PictureLayout {
        match name {
            "row" => PictureLayout::Row,
            "column" => PictureLayout::Column,
            "stack" => PictureLayout::Stack,
            _ => PictureLayout::Grid,
        }
    }
}

/// Where a picture's caption is written.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Default, uniffi::Enum)]
pub enum CaptionPlace {
    #[default]
    Below,
    Above,
    Beside,
    /// On the picture, along its top, across its middle or along its bottom.
    Top,
    Middle,
    Bottom,
}

/// What sets a caption off from what is behind it.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Default, uniffi::Enum)]
pub enum CaptionLook {
    #[default]
    Plain,
    /// A soft light around the letters.
    Halo,
    Shadow,
    /// A band of colour behind them.
    Band,
}

/// How a picture's caption is written. `size` is 0 for a caption, 1 for larger letters and 2 for a title's.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Default, uniffi::Record)]
pub struct CaptionStyle {
    pub place: CaptionPlace,
    pub look: CaptionLook,
    pub color: InkColor,
    pub size: u8,
}

impl CaptionStyle {
    /// As one value, so that two devices changing it at once never mix their halves.
    pub(crate) fn encode(&self) -> String {
        let place = match self.place {
            CaptionPlace::Below => "below",
            CaptionPlace::Above => "above",
            CaptionPlace::Beside => "beside",
            CaptionPlace::Top => "top",
            CaptionPlace::Middle => "middle",
            CaptionPlace::Bottom => "bottom",
        };
        let look = match self.look {
            CaptionLook::Plain => "plain",
            CaptionLook::Halo => "halo",
            CaptionLook::Shadow => "shadow",
            CaptionLook::Band => "band",
        };
        format!("{place},{look},{},{}", self.color.tag(), self.size.min(2))
    }

    /// What this version doesn't know of it is as it is without being asked for.
    pub(crate) fn decode(text: &str) -> CaptionStyle {
        let mut parts = text.split(',');
        let mut next = || parts.next().unwrap_or("");
        CaptionStyle {
            place: match next() {
                "above" => CaptionPlace::Above,
                "beside" => CaptionPlace::Beside,
                "top" => CaptionPlace::Top,
                "middle" => CaptionPlace::Middle,
                "bottom" => CaptionPlace::Bottom,
                _ => CaptionPlace::Below,
            },
            look: match next() {
                "halo" => CaptionLook::Halo,
                "shadow" => CaptionLook::Shadow,
                "band" => CaptionLook::Band,
                _ => CaptionLook::Plain,
            },
            color: InkColor::from_tag(next()),
            size: next().parse::<u8>().unwrap_or(0).min(2),
        }
    }
}

/// The widths a picture can be given, in hundredths of the note's.
pub const PICTURE_WIDTHS: std::ops::RangeInclusive<u8> = 15..=100;
/// The highest number a list can be given: Markdown's own limit is nine digits.
pub const MAX_LIST_NUMBER: u32 = 999_999_999;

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
/// A place's `latitude,longitude,zoom`: one value, so two devices moving it at once never mix their halves.
const AT: &str = "at";
const ADDRESS: &str = "address";
const DURATION: &str = "duration";
const LEVELS: &str = "levels";
const START: &str = "start";
const GOES_ON: &str = "goes_on";
const WIDTH: &str = "width";
const SIDE: &str = "side";
const LAYOUT: &str = "layout";
const CAPTION: &str = "caption";
const ORIGINAL: &str = "original";
const CUT: &str = "cut";
const PROPS: [&str; 17] = [
    LEVEL, CHECKED, LANGUAGE, ATTACHMENT, AT, ADDRESS, DURATION, LEVELS, START, WIDTH, SIDE,
    GOES_ON, LAYOUT, CAPTION, ORIGINAL, CUT, DONE,
];
const MAX_ADDRESS_CHARS: usize = 500;
const MAX_LEVELS: usize = 512;
/// A drawing's list of strokes. Left in place when the block becomes another kind, so turning it back keeps them.
pub(crate) const STROKES: &str = "strokes";

impl BlockKind {
    fn tag(&self) -> &'static str {
        match self {
            BlockKind::Paragraph => "paragraph",
            BlockKind::Heading { .. } => "heading",
            BlockKind::Bullet => "bullet",
            BlockKind::Numbered { .. } => "numbered",
            BlockKind::Todo { .. } => "todo",
            BlockKind::Quote => "quote",
            BlockKind::Code { .. } => "code",
            BlockKind::Toggle => "toggle",
            BlockKind::Callout => "callout",
            BlockKind::Divider => "divider",
            BlockKind::Image { .. } => "image",
            BlockKind::Drawing { .. } => "drawing",
            BlockKind::Table { .. } => table::TAG,
            BlockKind::Place { .. } => "place",
            BlockKind::Audio { .. } => "audio",
        }
    }

    pub(crate) fn validate(&self) -> Result<(), SheafError> {
        match self {
            BlockKind::Heading { level } if !(1..=3).contains(level) => Err(SheafError::invalid(
                format!("heading level {level} is not 1, 2 or 3"),
            )),
            BlockKind::Numbered { start: Some(n), .. } if *n > MAX_LIST_NUMBER => {
                Err(SheafError::invalid(format!("a list can't count from {n}")))
            }
            BlockKind::Image { attachment, .. } if attachment.is_empty() => {
                Err(SheafError::invalid("an image needs an attachment hash"))
            }
            BlockKind::Image { width, .. } if *width != 0 && !PICTURE_WIDTHS.contains(width) => {
                Err(SheafError::invalid(format!(
                    "a picture can't take {width} hundredths of the note"
                )))
            }
            BlockKind::Drawing { strokes } => {
                for stroke in strokes {
                    stroke.clone().validated()?;
                }
                Ok(())
            }
            BlockKind::Table { columns, rows } => table::validate(columns, rows),
            BlockKind::Place {
                latitude,
                longitude,
                zoom,
                address,
                ..
            } => {
                if !on_earth(*latitude, *longitude, *zoom) {
                    return Err(SheafError::invalid("that place is not on the map"));
                }
                if address.chars().count() > MAX_ADDRESS_CHARS {
                    return Err(SheafError::invalid("the address is too long"));
                }
                Ok(())
            }
            BlockKind::Audio {
                attachment, levels, ..
            } => {
                if attachment.is_empty() {
                    return Err(SheafError::invalid("a recording needs an attachment hash"));
                }
                if levels.len() > MAX_LEVELS || !levels.chars().all(is_level) {
                    return Err(SheafError::invalid("those are not a recording's levels"));
                }
                Ok(())
            }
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
        let mut picture = vec![ATTACHMENT];
        let keep: &[&str] = match self {
            BlockKind::Heading { level } => {
                meta.insert(LEVEL, i64::from(*level))?;
                &[LEVEL]
            }
            BlockKind::Todo { checked, done_at } => {
                meta.insert(CHECKED, *checked)?;
                match done_at {
                    Some(at) if *checked => {
                        meta.insert(DONE, *at)?;
                        &[CHECKED, DONE]
                    }
                    _ => &[CHECKED],
                }
            }
            BlockKind::Code { language } => {
                meta.insert(LANGUAGE, language.as_str())?;
                &[LANGUAGE]
            }
            BlockKind::Numbered {
                start: Some(start), ..
            } => {
                meta.insert(START, i64::from(*start))?;
                &[START]
            }
            BlockKind::Numbered {
                start: None,
                goes_on: true,
            } => {
                meta.insert(GOES_ON, true)?;
                &[GOES_ON]
            }
            BlockKind::Image {
                attachment,
                width,
                side,
                layout,
                caption,
                original,
                cut,
            } => {
                meta.insert(ATTACHMENT, attachment.as_str())?;
                // Only what it was given is written: a note full of pictures stays small.
                if *width != 0 {
                    meta.insert(WIDTH, i64::from(*width))?;
                    picture.push(WIDTH);
                }
                if *side != MIDDLE {
                    meta.insert(SIDE, side_name(*side))?;
                    picture.push(SIDE);
                }
                if *layout != PictureLayout::Grid {
                    meta.insert(LAYOUT, layout.name())?;
                    picture.push(LAYOUT);
                }
                if *caption != CaptionStyle::default() {
                    meta.insert(CAPTION, caption.encode())?;
                    picture.push(CAPTION);
                }
                if !original.is_empty() {
                    meta.insert(ORIGINAL, original.as_str())?;
                    picture.push(ORIGINAL);
                }
                if !cut.is_empty() {
                    meta.insert(CUT, cut.as_str())?;
                    picture.push(CUT);
                }
                &picture
            }
            BlockKind::Drawing { strokes } => {
                write_strokes(meta, strokes)?;
                &[]
            }
            BlockKind::Table { columns, rows } => {
                table::write(meta, columns, rows)?;
                &[]
            }
            BlockKind::Place {
                latitude,
                longitude,
                zoom,
                address,
                attachment,
            } => {
                meta.insert(AT, format!("{latitude},{longitude},{zoom}"))?;
                meta.insert(ADDRESS, address.as_str())?;
                meta.insert(ATTACHMENT, attachment.as_str())?;
                &[AT, ADDRESS, ATTACHMENT]
            }
            BlockKind::Audio {
                attachment,
                duration_ms,
                levels,
            } => {
                meta.insert(ATTACHMENT, attachment.as_str())?;
                meta.insert(DURATION, i64::from(*duration_ms))?;
                meta.insert(LEVELS, levels.as_str())?;
                &[ATTACHMENT, DURATION, LEVELS]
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

    /// A place's address, when it has one.
    pub(crate) fn read_address(meta: &LoroMap) -> Option<String> {
        // Asked of every line of every note that is saved: nothing else of the kind is read for it.
        meta.get(ADDRESS)?;
        match BlockKind::read(meta) {
            BlockKind::Place { address, .. } if !address.is_empty() => Some(address),
            _ => None,
        }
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
            "numbered" => BlockKind::Numbered {
                start: match value(START) {
                    Some(LoroValue::I64(n)) => Some(n.clamp(0, i64::from(MAX_LIST_NUMBER)) as u32),
                    _ => None,
                },
                goes_on: value(START).is_none()
                    && matches!(value(GOES_ON), Some(LoroValue::Bool(true))),
            },
            "todo" => BlockKind::Todo {
                checked: matches!(value(CHECKED), Some(LoroValue::Bool(true))),
                done_at: match (value(CHECKED), value(DONE)) {
                    (Some(LoroValue::Bool(true)), Some(LoroValue::I64(at))) => Some(at),
                    _ => None,
                },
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
                width: match value(WIDTH) {
                    Some(LoroValue::I64(w)) if w > 0 => w.clamp(
                        i64::from(*PICTURE_WIDTHS.start()),
                        i64::from(*PICTURE_WIDTHS.end()),
                    ) as u8,
                    _ => 0,
                },
                side: side_of(&string(SIDE)),
                layout: PictureLayout::of(&string(LAYOUT)),
                caption: CaptionStyle::decode(&string(CAPTION)),
                original: string(ORIGINAL),
                cut: string(CUT),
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
            // A place that is nowhere has only its name left to show.
            "place" => match read_at(&string(AT)) {
                Some((latitude, longitude, zoom)) => BlockKind::Place {
                    latitude,
                    longitude,
                    zoom,
                    address: string(ADDRESS).chars().take(MAX_ADDRESS_CHARS).collect(),
                    attachment: string(ATTACHMENT),
                },
                None => BlockKind::Paragraph,
            },
            "audio" => BlockKind::Audio {
                attachment: string(ATTACHMENT),
                duration_ms: match value(DURATION) {
                    Some(LoroValue::I64(ms)) => ms.clamp(0, i64::from(u32::MAX)) as u32,
                    _ => 0,
                },
                levels: string(LEVELS)
                    .chars()
                    .filter(|c| is_level(*c))
                    .take(MAX_LEVELS)
                    .collect(),
            },
            _ => BlockKind::Paragraph,
        }
    }
}

fn is_level(c: char) -> bool {
    c.is_ascii_digit() || c.is_ascii_lowercase()
}

fn on_earth(latitude: i32, longitude: i32, zoom: u8) -> bool {
    latitude.abs() <= 90_000_000 && longitude.abs() <= 180_000_000 && (1..=20).contains(&zoom)
}

/// A place's `latitude,longitude,zoom`, when it is one.
pub(crate) fn read_at(text: &str) -> Option<(i32, i32, u8)> {
    let mut parts = text.split(',');
    let latitude = parts.next()?.parse().ok()?;
    let longitude = parts.next()?.parse().ok()?;
    let zoom = parts.next()?.parse().ok()?;
    (parts.next().is_none() && on_earth(latitude, longitude, zoom))
        .then_some((latitude, longitude, zoom))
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
