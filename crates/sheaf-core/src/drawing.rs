//! Drawings: sketches kept in a note as strokes.
//!
//! A drawing block holds its strokes in a mergeable Loro list under the block, one string per stroke, so a
//! drawing syncs, merges and undoes like text: adding a stroke on one device and erasing another on a second
//! both survive the merge, and each stroke added or erased is one change. A stroke is written compactly as
//! `id|tool|colour|width|points|pressure`, its points as integers on a canvas [`CANVAS_WIDTH`] units wide, each
//! after the first as the difference from the one before (`120,340,3,-2,4,1`), and its pressure (0 to 100 per
//! point) the same way, or empty when the device gave none. A shape is a stroke of two points, the corners of the box it
//! lies in or the ends of its line, and words are one too, so they merge, undo and erase as strokes do. What only some
//! have (a fill, a broken line, the words themselves) stands at the end: `…|fill=tint;dash;text=Hello%20you`. A version
//! that doesn't know a tool leaves the stroke out and never touches it.
//!
//! The canvas is always [`CANVAS_WIDTH`] wide; its height follows what is drawn (see [`drawing_height`]).
//! Colours are names rather than values, so each screen can choose the tone that reads on its own paper: ink is
//! black on white paper and near white on dark paper.
//!
//! A drawing also has a picture, rendered here as a PNG on white paper, for the library's thumbnails, for
//! Markdown and for anything that can't draw strokes. It is derived from the strokes, so it never needs syncing:
//! the same strokes always render to the same bytes and the same content hash.

use std::collections::hash_map::Entry;
use std::collections::{HashMap, HashSet};
use std::sync::{Mutex, OnceLock};

use loro::{LoroList, LoroValue};
use tiny_skia::{
    Color, FillRule, LineCap, LineJoin, Paint, PathBuilder, Pixmap, Stroke as Line, StrokeDash,
    Transform,
};

use crate::SheafError;

/// The width of every drawing's canvas, in canvas units.
pub const CANVAS_WIDTH: i32 = 2000;
/// The least height of a canvas: half its width.
pub const MIN_HEIGHT: i32 = 1000;
/// The most a canvas grows to; points below it are kept at the edge.
pub const MAX_HEIGHT: i32 = 8000;
/// A canvas grows in steps of this much.
const HEIGHT_STEP: i32 = 250;
/// Room kept under the lowest stroke.
const BOTTOM_ROOM: i32 = 120;
/// The widest stroke, in canvas units.
const MAX_WIDTH: u16 = 400;
/// Points in one stroke, at most: a long scribble is a few thousand.
const MAX_POINTS: usize = 20_000;
/// The most characters in one piece of text on a drawing.
const MAX_TEXT: usize = 2_000;
/// The rendered picture's scale: 1000 pixels wide.
const PREVIEW_SCALE: f32 = 0.5;
/// How opaque a marker is.
const MARKER_ALPHA: u8 = 0x55;
/// How opaque a tinted shape's inside is.
const TINT_ALPHA: u8 = 0x2E;

/// Where a stroke's points may lie; one outside is moved to the edge.
pub(crate) struct Area {
    pub left: i32,
    pub right: i32,
    pub top: i32,
    pub bottom: i32,
}

/// A drawing's canvas.
const CANVAS: Area = Area {
    left: 0,
    right: CANVAS_WIDTH,
    top: 0,
    bottom: MAX_HEIGHT,
};

/// What drew a stroke.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, uniffi::Enum)]
pub enum InkTool {
    /// Solid ink, thinner or thicker with pressure where the device reports it.
    Pen,
    /// A translucent highlighter of even width.
    Marker,
    /// A straight line between its two points.
    Line,
    /// A line with a head at its second point.
    Arrow,
    Rectangle,
    Ellipse,
    Diamond,
    /// Words: the first point is the corner they start in, the second the opposite one, and the width the letters' size.
    Text,
}

/// What a closed shape is filled with.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Default, uniffi::Enum)]
pub enum InkFill {
    #[default]
    None,
    /// A light wash of its colour, through which what is under it shows.
    Tint,
    /// The paper's colour, so that the shape covers what is under it.
    Paper,
    Solid,
}

/// A stroke's colour, by name: each screen picks the tone of it that reads on its paper.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Default, uniffi::Enum)]
pub enum InkColor {
    /// Black on light paper, near white on dark.
    #[default]
    Ink,
    /// The paper's own colour, to draw over other strokes.
    Paper,
    Red,
    Orange,
    Yellow,
    Green,
    Blue,
    Purple,
}

/// One stroke of a drawing.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct Stroke {
    /// Stable across devices; empty when adding a stroke, and the engine gives it one.
    pub id: String,
    pub tool: InkTool,
    pub color: InkColor,
    /// In canvas units, 1 to 400.
    pub width: u16,
    /// x and y of each point in turn, in canvas units.
    pub points: Vec<i32>,
    /// Pressure at each point, 0 to 100 (50 is a normal press), or empty when the device gave none.
    pub pressure: Vec<u8>,
    /// What a rectangle, an ellipse or a diamond is filled with.
    pub fill: InkFill,
    /// Whether the line of a shape is broken.
    pub dashed: bool,
    /// The words of an [`InkTool::Text`], and empty for anything else.
    pub text: String,
}

impl InkTool {
    fn tag(self) -> &'static str {
        match self {
            InkTool::Pen => "pen",
            InkTool::Marker => "marker",
            InkTool::Line => "line",
            InkTool::Arrow => "arrow",
            InkTool::Rectangle => "rect",
            InkTool::Ellipse => "ellipse",
            InkTool::Diamond => "diamond",
            InkTool::Text => "text",
        }
    }

    /// Whether the stroke is drawn from two points and not along a path.
    fn is_shape(self) -> bool {
        !matches!(self, InkTool::Pen | InkTool::Marker)
    }

    fn from_tag(tag: &str) -> Option<Self> {
        match tag {
            "pen" => Some(InkTool::Pen),
            "marker" => Some(InkTool::Marker),
            "line" => Some(InkTool::Line),
            "arrow" => Some(InkTool::Arrow),
            "rect" => Some(InkTool::Rectangle),
            "ellipse" => Some(InkTool::Ellipse),
            "diamond" => Some(InkTool::Diamond),
            "text" => Some(InkTool::Text),
            _ => None,
        }
    }
}

impl InkColor {
    const ALL: [InkColor; 8] = [
        InkColor::Ink,
        InkColor::Paper,
        InkColor::Red,
        InkColor::Orange,
        InkColor::Yellow,
        InkColor::Green,
        InkColor::Blue,
        InkColor::Purple,
    ];

    pub(crate) fn tag(self) -> &'static str {
        match self {
            InkColor::Ink => "ink",
            InkColor::Paper => "paper",
            InkColor::Red => "red",
            InkColor::Orange => "orange",
            InkColor::Yellow => "yellow",
            InkColor::Green => "green",
            InkColor::Blue => "blue",
            InkColor::Purple => "purple",
        }
    }

    /// A colour this version doesn't know reads as ink, so the stroke still shows.
    pub(crate) fn from_tag(tag: &str) -> Self {
        Self::ALL
            .into_iter()
            .find(|c| c.tag() == tag)
            .unwrap_or(InkColor::Ink)
    }

    /// The tone on white paper, as RGB.
    fn on_white(self) -> [u8; 3] {
        match self {
            InkColor::Ink => [0x1C, 0x1B, 0x1F],
            InkColor::Paper => [0xFF, 0xFF, 0xFF],
            InkColor::Red => [0xC6, 0x28, 0x28],
            InkColor::Orange => [0xE6, 0x5C, 0x00],
            InkColor::Yellow => [0xF2, 0xB7, 0x05],
            InkColor::Green => [0x2E, 0x7D, 0x32],
            InkColor::Blue => [0x15, 0x65, 0xC0],
            InkColor::Purple => [0x7B, 0x1F, 0xA2],
        }
    }
}

/// How tall a canvas holding `strokes` is: [`MIN_HEIGHT`], or enough to keep [`BOTTOM_ROOM`] under the lowest
/// point, in steps of 250, up to [`MAX_HEIGHT`]. The app works out the same height on its side.
pub fn drawing_height(strokes: &[Stroke]) -> u32 {
    let lowest = strokes
        .iter()
        .flat_map(|s| s.points.chunks_exact(2).map(|p| p[1]))
        .max()
        .unwrap_or(0);
    let needed = lowest.saturating_add(BOTTOM_ROOM);
    let stepped = (needed + HEIGHT_STEP - 1) / HEIGHT_STEP * HEIGHT_STEP;
    stepped.clamp(MIN_HEIGHT, MAX_HEIGHT) as u32
}

impl Stroke {
    /// Checks the stroke and keeps its points on the canvas.
    pub(crate) fn validated(self) -> Result<Self, SheafError> {
        self.validated_in(&CANVAS)
    }

    /// [`Stroke::validated`] for a surface whose points lie between `top` and `bottom`.
    pub(crate) fn validated_in(mut self, area: &Area) -> Result<Self, SheafError> {
        if self.width == 0 || self.width > MAX_WIDTH {
            return Err(SheafError::invalid(format!(
                "stroke width {} is not 1 to {MAX_WIDTH}",
                self.width
            )));
        }
        if self.points.len() < 2 || !self.points.len().is_multiple_of(2) {
            return Err(SheafError::invalid(
                "a stroke needs whole points, at least one",
            ));
        }
        if self.points.len() / 2 > MAX_POINTS {
            return Err(SheafError::invalid("a stroke has too many points"));
        }
        if !self.pressure.is_empty() && self.pressure.len() != self.points.len() / 2 {
            return Err(SheafError::invalid(
                "a stroke needs one pressure per point, or none",
            ));
        }
        if self.id.contains(['|', ' ']) {
            return Err(SheafError::invalid("a stroke id can't hold '|' or a space"));
        }
        if self.tool.is_shape() {
            if self.points.len() != 4 {
                return Err(SheafError::invalid("a shape has two points"));
            }
            self.pressure.clear();
        } else {
            self.fill = InkFill::None;
            self.dashed = false;
        }
        if self.tool == InkTool::Text {
            if self.text.trim().is_empty() {
                return Err(SheafError::invalid("a text on a drawing needs words"));
            }
            if self.text.chars().count() > MAX_TEXT {
                return Err(SheafError::invalid("a text on a drawing is too long"));
            }
        } else {
            self.text.clear();
        }
        for p in self.points.chunks_exact_mut(2) {
            p[0] = p[0].clamp(area.left, area.right);
            p[1] = p[1].clamp(area.top, area.bottom);
        }
        for p in &mut self.pressure {
            *p = (*p).min(100);
        }
        Ok(self)
    }

    /// The stroke as one string, for the note's list of strokes.
    pub(crate) fn encode(&self) -> String {
        let mut out = format!(
            "{}|{}|{}|{}|",
            self.id,
            self.tool.tag(),
            self.color.tag(),
            self.width
        );
        push_deltas(
            &mut out,
            self.points.chunks_exact(2).flat_map(|p| [p[0], p[1]]),
            2,
        );
        out.push('|');
        push_deltas(&mut out, self.pressure.iter().map(|&p| i32::from(p)), 1);
        let mut more = Vec::new();
        match self.fill {
            InkFill::None => {}
            InkFill::Tint => more.push("fill=tint".to_owned()),
            InkFill::Paper => more.push("fill=paper".to_owned()),
            InkFill::Solid => more.push("fill=solid".to_owned()),
        }
        if self.dashed {
            more.push("dash".to_owned());
        }
        if !self.text.is_empty() {
            more.push(format!("text={}", quote(&self.text)));
        }
        if !more.is_empty() {
            out.push('|');
            out.push_str(&more.join(";"));
        }
        out
    }

    /// Reads a stroke back; `None` for one that doesn't parse, which is then left out rather than failing the
    /// whole drawing.
    pub(crate) fn decode(text: &str) -> Option<Stroke> {
        Self::decode_in(text, &CANVAS)
    }

    pub(crate) fn decode_in(text: &str, area: &Area) -> Option<Stroke> {
        let mut parts = text.split('|');
        let id = parts.next()?.to_owned();
        let tool = InkTool::from_tag(parts.next()?)?;
        let color = InkColor::from_tag(parts.next()?);
        let width: u16 = parts.next()?.parse().ok()?;
        let points = read_deltas(parts.next()?, 2)?;
        let pressure: Vec<u8> = read_deltas(parts.next().unwrap_or(""), 1)?
            .into_iter()
            .map(|p| p.clamp(0, 100) as u8)
            .collect();
        let more: HashMap<&str, &str> = parts
            .next()
            .unwrap_or("")
            .split(';')
            .map(|p| p.split_once('=').unwrap_or((p, "")))
            .collect();
        Stroke {
            id,
            tool,
            color,
            width,
            points,
            pressure,
            fill: match more.get("fill").copied() {
                Some("tint") => InkFill::Tint,
                Some("paper") => InkFill::Paper,
                Some("solid") => InkFill::Solid,
                _ => InkFill::None,
            },
            dashed: more.contains_key("dash"),
            text: more.get("text").map(|t| unquote(t)).unwrap_or_default(),
        }
        .validated_in(area)
        .ok()
    }
}

/// Words as part of a stroke's line, which is split at `|`, `;` and `=`, and in Markdown at spaces and `-->`.
fn quote(text: &str) -> String {
    let mut out = String::new();
    for c in text.chars() {
        if c.is_ascii() && !c.is_ascii_alphanumeric() || c.is_control() || c.is_whitespace() {
            let mut bytes = [0u8; 4];
            for b in c.encode_utf8(&mut bytes).bytes() {
                out.push_str(&format!("%{b:02X}"));
            }
        } else {
            out.push(c);
        }
    }
    out
}

fn unquote(text: &str) -> String {
    let bytes = text.as_bytes();
    let mut out = Vec::with_capacity(bytes.len());
    let mut i = 0;
    while i < bytes.len() {
        let hex = (bytes[i] == b'%')
            .then(|| text.get(i + 1..i + 3))
            .flatten()
            .and_then(|h| u8::from_str_radix(h, 16).ok());
        match hex {
            Some(b) => {
                out.push(b);
                i += 3;
            }
            None => {
                out.push(bytes[i]);
                i += 1;
            }
        }
    }
    String::from_utf8_lossy(&out).into_owned()
}

/// Writes numbers as the first ones in full and the rest as differences, `stride` numbers to a point.
fn push_deltas(out: &mut String, values: impl Iterator<Item = i32>, stride: usize) {
    let mut last = vec![0i32; stride];
    for (i, v) in values.enumerate() {
        if i > 0 {
            out.push(',');
        }
        let slot = i % stride;
        out.push_str(&(v - last[slot]).to_string());
        last[slot] = v;
    }
}

fn read_deltas(text: &str, stride: usize) -> Option<Vec<i32>> {
    if text.is_empty() {
        return Some(Vec::new());
    }
    let mut last = vec![0i32; stride];
    let mut out = Vec::new();
    for (i, part) in text.split(',').enumerate() {
        let slot = i % stride;
        let value = last[slot].checked_add(part.trim().parse::<i32>().ok()?)?;
        last[slot] = value;
        out.push(value);
    }
    Some(out)
}

/// A new stroke id: ten letters and digits, random.
pub(crate) fn new_stroke_id() -> Result<String, SheafError> {
    const ALPHABET: &[u8] = b"0123456789abcdefghijklmnopqrstuvwxyz";
    let mut bytes = [0u8; 10];
    getrandom::fill(&mut bytes).map_err(|e| SheafError::Engine {
        reason: format!("no randomness for a stroke id: {e}"),
    })?;
    Ok(bytes
        .iter()
        .map(|b| ALPHABET[usize::from(*b) % ALPHABET.len()] as char)
        .collect())
}

/// The strokes in a drawing's list, in drawing order.
pub(crate) fn read_list(list: &LoroList) -> Vec<Stroke> {
    read_strokes(list, &CANVAS)
}

/// Deletes from `list` the strokes whose ids are in `ids`. Returns how many it held; the caller commits.
pub(crate) fn erase(list: &LoroList, ids: &[String]) -> Result<u32, SheafError> {
    let ids: HashSet<&str> = ids.iter().map(String::as_str).collect();
    let mut erased = 0;
    for i in (0..list.len()).rev() {
        let Some(Ok(LoroValue::String(s))) = list.get(i).map(|v| v.into_value()) else {
            continue;
        };
        let id = s.split('|').next().unwrap_or("");
        if ids.contains(id) {
            list.delete(i, 1)?;
            erased += 1;
        }
    }
    Ok(erased)
}

/// The strokes in `list`, their points kept between `top` and `bottom`.
pub(crate) fn read_strokes(list: &LoroList, area: &Area) -> Vec<Stroke> {
    let mut out: Vec<Option<Stroke>> = Vec::new();
    let mut places: HashMap<String, usize> = HashMap::new();
    for i in 0..list.len() {
        if let Some(Ok(LoroValue::String(s))) = list.get(i).map(|v| v.into_value())
            && let Some(stroke) = Stroke::decode_in(&s, area)
        {
            // Two devices that change the same shape at once leave it twice: the later one is what it is now.
            if let Some(at) = places.insert(stroke.id.clone(), out.len()) {
                out[at] = None;
            }
            out.push(Some(stroke));
        }
    }
    out.into_iter().flatten().collect()
}

/// Takes the strokes `gone` out of `list` and puts each of `put` in: in the place of the one with its id, or on top of
/// all others when there is none, or when that is among those that go. Returns the ids of `put`; the caller commits.
pub(crate) fn change(
    list: &LoroList,
    gone: &[String],
    put: Vec<Stroke>,
) -> Result<Vec<String>, SheafError> {
    erase(list, gone)?;
    // Read once: a drawing may have thousands of strokes, and all of them may change at once.
    let mut places: HashMap<String, usize> = HashMap::new();
    let mut again = Vec::new();
    for i in 0..list.len() {
        if let Some(Ok(LoroValue::String(s))) = list.get(i).map(|v| v.into_value()) {
            let id = s.split('|').next().unwrap_or("").to_owned();
            match places.entry(id) {
                Entry::Occupied(there) => again.push((i, there.key().clone())),
                Entry::Vacant(free) => {
                    free.insert(i);
                }
            }
        }
    }
    let mut ids = Vec::with_capacity(put.len());
    for mut stroke in put {
        if stroke.id.is_empty() {
            stroke.id = new_stroke_id()?;
        }
        let text = stroke.encode();
        match places.get(&stroke.id) {
            Some(&i) => {
                list.delete(i, 1)?;
                list.insert(i, text)?;
            }
            None => {
                places.insert(stroke.id.clone(), list.len());
                list.push(text)?;
            }
        }
        ids.push(stroke.id);
    }
    // One that was there twice is what it is now, once.
    let now: HashSet<&String> = ids.iter().collect();
    for (i, id) in again.iter().rev() {
        if now.contains(id) {
            list.delete(*i, 1)?;
        }
    }
    Ok(ids)
}

// ---------------------------------------------------------------------------------------------------------
// The picture
// ---------------------------------------------------------------------------------------------------------

/// The drawing on white paper as a PNG, 1000 pixels wide.
pub(crate) fn render_png(strokes: &[Stroke]) -> Vec<u8> {
    let height = drawing_height(strokes) as f32;
    let width = CANVAS_WIDTH as f32 * PREVIEW_SCALE;
    let Some(mut pixmap) = Pixmap::new(width as u32, (height * PREVIEW_SCALE).ceil() as u32) else {
        return Vec::new();
    };
    pixmap.fill(Color::WHITE);
    let transform = Transform::from_scale(PREVIEW_SCALE, PREVIEW_SCALE);
    for stroke in strokes {
        draw(&mut pixmap, stroke, transform);
    }
    pixmap.encode_png().unwrap_or_default()
}

fn draw(pixmap: &mut Pixmap, stroke: &Stroke, transform: Transform) {
    let [r, g, b] = stroke.color.on_white();
    let mut paint = Paint::default();
    let alpha = if stroke.tool == InkTool::Marker {
        MARKER_ALPHA
    } else {
        0xFF
    };
    paint.set_color_rgba8(r, g, b, alpha);
    paint.anti_alias = true;
    let width = f32::from(stroke.width);
    if stroke.tool.is_shape() {
        return draw_shape(pixmap, stroke, &mut paint, transform);
    }
    let points: Vec<(f32, f32)> = stroke
        .points
        .chunks_exact(2)
        .map(|p| (p[0] as f32, p[1] as f32))
        .collect();
    if points.len() == 1 || points.windows(2).all(|w| w[0] == w[1]) {
        let (x, y) = points[0];
        if let Some(dot) = PathBuilder::from_circle(x, y, width / 2.0) {
            pixmap.fill_path(&dot, &paint, FillRule::Winding, transform, None);
        }
        return;
    }
    let line = |w: f32| Line {
        width: w,
        line_cap: LineCap::Round,
        line_join: LineJoin::Round,
        ..Line::default()
    };
    let pressured = stroke.tool == InkTool::Pen && !stroke.pressure.is_empty();
    if !pressured {
        let mut path = PathBuilder::new();
        for segment in segments(&points) {
            if segment.first {
                path.move_to(segment.from.0, segment.from.1);
            }
            path.quad_to(segment.via.0, segment.via.1, segment.to.0, segment.to.1);
        }
        if let Some(path) = path.finish() {
            pixmap.stroke_path(&path, &paint, &line(width), transform, None);
        }
        return;
    }
    for segment in segments(&points) {
        let mut path = PathBuilder::new();
        path.move_to(segment.from.0, segment.from.1);
        path.quad_to(segment.via.0, segment.via.1, segment.to.0, segment.to.1);
        let w = width * pressure_scale(stroke.pressure[segment.point]);
        if let Some(path) = path.finish() {
            pixmap.stroke_path(&path, &paint, &line(w), transform, None);
        }
    }
}

/// A shape, as the app draws it. Words are drawn as the lines they fill: no letters are known here, and the picture is
/// only a small one for a list; where the words must be read, the app draws the picture itself.
fn draw_shape(pixmap: &mut Pixmap, stroke: &Stroke, paint: &mut Paint, transform: Transform) {
    let p: Vec<f32> = stroke.points.iter().map(|&v| v as f32).collect();
    let (x0, y0, x1, y1) = (p[0], p[1], p[2], p[3]);
    let (left, top, right, bottom) = (x0.min(x1), y0.min(y1), x0.max(x1), y0.max(y1));
    let width = f32::from(stroke.width);
    let line = Line {
        width,
        line_cap: LineCap::Round,
        line_join: LineJoin::Round,
        dash: stroke
            .dashed
            .then(|| StrokeDash::new(vec![width * 3.0, width * 2.5], 0.0))
            .flatten(),
        ..Line::default()
    };
    let mut path = PathBuilder::new();
    match stroke.tool {
        InkTool::Line | InkTool::Arrow => {
            path.move_to(x0, y0);
            path.line_to(x1, y1);
        }
        InkTool::Rectangle => {
            let r = corner_radius(right - left, bottom - top);
            path.move_to(left + r, top);
            path.line_to(right - r, top);
            path.quad_to(right, top, right, top + r);
            path.line_to(right, bottom - r);
            path.quad_to(right, bottom, right - r, bottom);
            path.line_to(left + r, bottom);
            path.quad_to(left, bottom, left, bottom - r);
            path.line_to(left, top + r);
            path.quad_to(left, top, left + r, top);
            path.close();
        }
        InkTool::Diamond => {
            let (x, y) = ((left + right) / 2.0, (top + bottom) / 2.0);
            path.move_to(x, top);
            path.line_to(right, y);
            path.line_to(x, bottom);
            path.line_to(left, y);
            path.close();
        }
        InkTool::Ellipse => {
            if let Some(rect) = tiny_skia::Rect::from_ltrb(left, top, right, bottom) {
                path.push_oval(rect);
            }
        }
        InkTool::Text => {
            // One bar for each line, as long as its words.
            let step = width * 1.35;
            let most = ((right - left) / (width * 0.52)).max(1.0);
            let mut y = top + width * 0.75;
            for words in stroke.text.lines() {
                let mut left_over = words.chars().count() as f32;
                loop {
                    let long = left_over.min(most) * width * 0.52;
                    if long > 0.0 && y < bottom + width {
                        path.move_to(left + width * 0.2, y);
                        path.line_to((left + long - width * 0.2).max(left + width * 0.3), y);
                    }
                    y += step;
                    left_over -= most;
                    if left_over <= 0.0 {
                        break;
                    }
                }
            }
            let bar = Line {
                width: width * 0.36,
                line_cap: LineCap::Round,
                ..Line::default()
            };
            if let Some(path) = path.finish() {
                pixmap.stroke_path(&path, paint, &bar, transform, None);
            }
            return;
        }
        InkTool::Pen | InkTool::Marker => return,
    }
    let Some(path) = path.finish() else {
        return;
    };
    let [r, g, b] = stroke.color.on_white();
    let closed = !matches!(stroke.tool, InkTool::Line | InkTool::Arrow);
    if closed && stroke.fill != InkFill::None {
        let mut inside = Paint {
            anti_alias: true,
            ..Paint::default()
        };
        match stroke.fill {
            InkFill::Tint => inside.set_color_rgba8(r, g, b, TINT_ALPHA),
            InkFill::Paper => inside.set_color_rgba8(0xFF, 0xFF, 0xFF, 0xFF),
            _ => inside.set_color_rgba8(r, g, b, 0xFF),
        }
        pixmap.fill_path(&path, &inside, FillRule::Winding, transform, None);
    }
    pixmap.stroke_path(&path, paint, &line, transform, None);
    if stroke.tool == InkTool::Arrow {
        let along = (x1 - x0).hypot(y1 - y0);
        if along > 0.0 {
            let long = (width * 4.0 + 18.0).min(along * 0.6);
            let turn = (y1 - y0).atan2(x1 - x0);
            let mut head = PathBuilder::new();
            for side in [-1.0f32, 1.0] {
                let a = turn + std::f32::consts::PI - side * 0.45;
                head.move_to(x1 + long * a.cos(), y1 + long * a.sin());
                head.line_to(x1, y1);
            }
            let line = Line { dash: None, ..line };
            if let Some(head) = head.finish() {
                pixmap.stroke_path(&head, paint, &line, transform, None);
            }
        }
    }
}

/// How round a rectangle's corners are; the app works out the same.
fn corner_radius(width: f32, height: f32) -> f32 {
    (width.min(height) * 0.18).min(40.0)
}

/// How much pressure widens a pen stroke: 0.4 times at the lightest touch, 1.6 at the hardest, 1 at 50.
fn pressure_scale(p: u8) -> f32 {
    0.4 + 1.2 * f32::from(p.min(100)) / 100.0
}

/// One piece of a smoothed stroke: a quadratic curve from `from` through the control `via` to `to`. The
/// control is a recorded point and the ends are midpoints between points, so the line is smooth and passes
/// close to every point; the first piece starts on the first point and the last ends on the last.
struct Segment {
    first: bool,
    from: (f32, f32),
    via: (f32, f32),
    to: (f32, f32),
    /// The point whose pressure the piece takes.
    point: usize,
}

fn segments(points: &[(f32, f32)]) -> Vec<Segment> {
    let mid = |a: (f32, f32), b: (f32, f32)| ((a.0 + b.0) / 2.0, (a.1 + b.1) / 2.0);
    let n = points.len();
    let mut out = Vec::with_capacity(n);
    if n == 2 {
        out.push(Segment {
            first: true,
            from: points[0],
            via: mid(points[0], points[1]),
            to: points[1],
            point: 0,
        });
        return out;
    }
    let mut from = points[0];
    for i in 1..n - 1 {
        let to = if i == n - 2 {
            points[n - 1]
        } else {
            mid(points[i], points[i + 1])
        };
        out.push(Segment {
            first: i == 1,
            from,
            via: points[i],
            to,
            point: i,
        });
        from = to;
    }
    out
}

/// The content hash of the drawing's picture, rendering it only when these strokes haven't been seen before.
pub(crate) fn preview_hash(strokes: &[Stroke]) -> String {
    preview(strokes).0
}

/// The picture's hash and, when it was rendered just now, its bytes.
pub(crate) fn preview(strokes: &[Stroke]) -> (String, Option<Vec<u8>>) {
    static CACHE: OnceLock<Mutex<HashMap<[u8; 32], String>>> = OnceLock::new();
    let mut hasher = blake3::Hasher::new();
    for stroke in strokes {
        hasher.update(stroke.encode().as_bytes());
        hasher.update(b"\n");
    }
    let key = *hasher.finalize().as_bytes();
    let cache = CACHE.get_or_init(|| Mutex::new(HashMap::new()));
    if let Some(hash) = cache.lock().ok().and_then(|c| c.get(&key).cloned()) {
        return (hash, None);
    }
    let png = render_png(strokes);
    let hash = blake3::hash(&png).to_hex().to_string();
    if let Ok(mut c) = cache.lock() {
        if c.len() > 512 {
            c.clear();
        }
        c.insert(key, hash.clone());
    }
    (hash, Some(png))
}

#[cfg(test)]
mod tests {
    use super::*;

    fn stroke(points: Vec<i32>, pressure: Vec<u8>) -> Stroke {
        Stroke {
            id: "abc".into(),
            tool: InkTool::Pen,
            color: InkColor::Blue,
            width: 8,
            points,
            pressure,
            fill: InkFill::None,
            dashed: false,
            text: String::new(),
        }
    }

    #[test]
    fn strokes_round_trip_through_their_text() {
        let s = stroke(vec![120, 340, 123, 338, 127, 339], vec![50, 55, 40]);
        let text = s.encode();
        assert_eq!(text, "abc|pen|blue|8|120,340,3,-2,4,1|50,5,-15");
        assert_eq!(Stroke::decode(&text), Some(s));
        let plain = stroke(vec![5, 5], vec![]);
        assert_eq!(plain.encode(), "abc|pen|blue|8|5,5|");
        assert_eq!(Stroke::decode(&plain.encode()), Some(plain));
    }

    #[test]
    fn shapes_and_words_round_trip_through_their_text() {
        let shape = Stroke {
            tool: InkTool::Rectangle,
            fill: InkFill::Tint,
            dashed: true,
            ..stroke(vec![10, 20, 300, 200], vec![])
        };
        assert_eq!(
            shape.encode(),
            "abc|rect|blue|8|10,20,290,180||fill=tint;dash"
        );
        assert_eq!(Stroke::decode(&shape.encode()), Some(shape));
        let words = Stroke {
            tool: InkTool::Text,
            width: 60,
            text: "اكتب here --> 50% | a=b;\nنعم".into(),
            ..stroke(vec![10, 20, 900, 200], vec![])
        };
        let text = words.encode();
        assert!(!text.contains(' ') && !text.contains("-->") && !text.contains('\n'));
        assert_eq!(Stroke::decode(&text), Some(words));
        assert_eq!(Stroke::decode("x|text|ink|60|1,2,30,40|"), None);
        assert_eq!(Stroke::decode("x|rect|ink|8|1,2|"), None);
        assert!(render_png(&[Stroke::decode(&text).unwrap()]).starts_with(b"\x89PNG"));
    }

    #[test]
    fn broken_strokes_are_left_out() {
        assert_eq!(Stroke::decode("x|pen|ink|8|1,2,3|"), None);
        assert_eq!(Stroke::decode("x|brush|ink|8|1,2|"), None);
        assert_eq!(Stroke::decode("x|pen|ink|0|1,2|"), None);
        assert_eq!(
            Stroke::decode("x|pen|teal|8|1,2|").map(|s| s.color),
            Some(InkColor::Ink)
        );
    }

    #[test]
    fn the_canvas_grows_with_the_drawing() {
        assert_eq!(drawing_height(&[]), 1000);
        assert_eq!(drawing_height(&[stroke(vec![0, 880], vec![])]), 1000);
        assert_eq!(drawing_height(&[stroke(vec![0, 881], vec![])]), 1250);
        assert_eq!(drawing_height(&[stroke(vec![0, 99_999], vec![])]), 8000);
    }

    #[test]
    fn the_picture_is_the_same_for_the_same_strokes() {
        let strokes = vec![
            stroke(vec![100, 100, 400, 300, 800, 200], vec![]),
            stroke(vec![500, 500], vec![]),
        ];
        let png = render_png(&strokes);
        assert!(png.starts_with(b"\x89PNG"));
        assert_eq!(png, render_png(&strokes));
        assert_eq!(
            preview_hash(&strokes),
            blake3::hash(&png).to_hex().to_string()
        );
    }
}
