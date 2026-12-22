//! Drawings: sketches kept in a note as strokes.
//!
//! A drawing block holds its strokes in a mergeable Loro list under the block, one string per stroke, so a
//! drawing syncs, merges and undoes like text: adding a stroke on one device and erasing another on a second
//! both survive the merge, and each stroke added or erased is one change. A stroke is written compactly as
//! `id|tool|colour|width|points|pressure`, its points as integers on a canvas [`CANVAS_WIDTH`] units wide, each
//! after the first as the difference from the one before (`120,340,3,-2,4,1`), and its pressure (0 to 100 per
//! point) the same way, or empty when the device gave none.
//!
//! The canvas is always [`CANVAS_WIDTH`] wide; its height follows what is drawn (see [`drawing_height`]).
//! Colours are names rather than values, so each screen can choose the tone that reads on its own paper: ink is
//! black on white paper and near white on dark paper.
//!
//! A drawing also has a picture, rendered here as a PNG on white paper, for the library's thumbnails, for
//! Markdown and for anything that can't draw strokes. It is derived from the strokes, so it never needs syncing:
//! the same strokes always render to the same bytes and the same content hash.

use std::collections::HashMap;
use std::sync::{Mutex, OnceLock};

use loro::{LoroList, LoroValue};
use tiny_skia::{
    Color, FillRule, LineCap, LineJoin, Paint, PathBuilder, Pixmap, Stroke as Line, Transform,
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
/// The rendered picture's scale: 1000 pixels wide.
const PREVIEW_SCALE: f32 = 0.5;
/// How opaque a marker is.
const MARKER_ALPHA: u8 = 0x55;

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
}

/// A stroke's colour, by name: each screen picks the tone of it that reads on its paper.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, uniffi::Enum)]
pub enum InkColor {
    /// Black on light paper, near white on dark.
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
}

impl InkTool {
    fn tag(self) -> &'static str {
        match self {
            InkTool::Pen => "pen",
            InkTool::Marker => "marker",
        }
    }

    fn from_tag(tag: &str) -> Option<Self> {
        match tag {
            "pen" => Some(InkTool::Pen),
            "marker" => Some(InkTool::Marker),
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

    fn tag(self) -> &'static str {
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
    fn from_tag(tag: &str) -> Self {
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
        Stroke {
            id,
            tool,
            color,
            width,
            points,
            pressure,
        }
        .validated_in(area)
        .ok()
    }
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
    let mut erased = 0;
    for i in (0..list.len()).rev() {
        let Some(Ok(LoroValue::String(s))) = list.get(i).map(|v| v.into_value()) else {
            continue;
        };
        let id = s.split('|').next().unwrap_or("");
        if ids.iter().any(|e| e == id) {
            list.delete(i, 1)?;
            erased += 1;
        }
    }
    Ok(erased)
}

/// The strokes in `list`, their points kept between `top` and `bottom`.
pub(crate) fn read_strokes(list: &LoroList, area: &Area) -> Vec<Stroke> {
    let mut out = Vec::new();
    for i in 0..list.len() {
        if let Some(Ok(LoroValue::String(s))) = list.get(i).map(|v| v.into_value())
            && let Some(stroke) = Stroke::decode_in(&s, area)
        {
            out.push(stroke);
        }
    }
    out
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
