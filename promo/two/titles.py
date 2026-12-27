"""The film's words, set over the pictures: titles.py <folder of plates> <out.mp4> [--first f] [--end f] [--stills a,b,.. sheet.png]

The type is the first film's: Newsreader Bold that rises word by word as it is said, pale at first and then red, or gold
for what matters, with light spilling from it; and small notes in IBM Plex Mono. Words are placed in a 1920 x 1080 frame.
"""
import argparse, functools, json, math, pathlib, subprocess, sys
from concurrent.futures import ProcessPoolExecutor
import cv2, numpy as np, uharfbuzz as hb
from PIL import Image, ImageDraw, ImageFont
sys.path.insert(0, str(pathlib.Path(__file__).parent))
from cues import CUTS, E, LINES, S, TOTAL, W
HERE = pathlib.Path(__file__).parent; FONTS = HERE.parents[1] / "core/designsystem/src/commonMain/composeResources/files/fonts"
WIDE, TALL = 1920, 1080; END = round(TOTAL * 60); BOLD, MONO, AR = "newsreader_bold", "mono", "amiri_bold"
PALE, RED, GOLD, DIM = (np.array(c, np.float32) / 255 for c in ((255, 226, 214), (246, 34, 34), (255, 190, 72), (222, 128, 118)))
MARKS = json.loads((HERE / "marks.json").read_text())

def mark(scene, name, dx=0, dy=0):
    """A point of the scene, in the picture, as a function of time."""
    m = MARKS[scene]; v = m["at"][name]
    def at(t):
        k = (t * 60 - m["first"]) / m["step"]; i = min(max(int(k), 0), len(v) - 2); u = min(max(k - i, 0), 1); a, b = v[i], v[i + 1]
        return (((a[0] + (b[0] - a[0]) * u) * WIDE + dx, (a[1] + (b[1] - a[1]) * u) * TALL + dy) if a and b else (-9999, 0))
    return at

# ── letters ─────────────────────────────────────────────────
@functools.lru_cache(None)
def raw(face): return str(HERE / "ibm-plex-mono-400.ttf") if face == MONO else str(FONTS / f"{face}.ttf")
@functools.lru_cache(None)
def shape(face, size, text):
    f = hb.Font(hb.Face(open(raw(face), "rb").read())); k = size / f.face.upem; b = hb.Buffer(); b.add_str(text); b.guess_segment_properties(); hb.shape(f, b); x = 0; r = []
    for i, p in zip(b.glyph_infos, b.glyph_positions): r.append((i.codepoint, x + p.x_offset * k, p.y_offset * k, i.cluster)); x += p.x_advance * k
    return r, x
def width(face, size, text): return shape(face, size, text)[1]
@functools.lru_cache(None)
def glyph(face, size, gid):
    """A glyph's cover at twice its size, and where its origin is in it."""
    from fontTools.pens.basePen import BasePen
    from fontTools.ttLib import TTFont
    import pathops
    t = _tt(face); gs = t.getGlyphSet(); n = t.getGlyphOrder()[gid]; p = pathops.Path(); gs[n].draw(p.getPen(glyphSet=gs)); p.simplify(fix_winding=True)
    if not p.bounds or p.bounds[2] <= p.bounds[0]: return None
    q = 8; k = 2 * size / t["head"].unitsPerEm; x0, y0, x1, y1 = p.bounds; ox, oy = math.floor(x0 * k) - 2, math.ceil(y1 * k) + 2; w, h = math.ceil(x1 * k) - ox + 3, oy - math.floor(y0 * k) + 3
    polys = [[]]
    class P(BasePen):
        def _moveTo(self, a): polys.append([a])
        def _lineTo(self, a): polys[-1].append(a)
        def _curveToOne(self, a, b, c):
            s = polys[-1][-1]
            for i in range(1, 13): u = i / 12; v = 1 - u; polys[-1].append(tuple(v**3 * s[j] + 3*v*v*u * a[j] + 3*v*u*u * b[j] + u**3 * c[j] for j in (0, 1)))
    p.draw(P(gs)); im = np.zeros((h * q, w * q), np.uint8)
    cv2.fillPoly(im, [np.array([((x * k - ox) * q, (oy - y * k) * q) for x, y in g]).round().astype(np.int32) for g in polys if len(g) > 2], 255)
    return cv2.resize(im, (w, h), interpolation=cv2.INTER_AREA).astype(np.float32) / 255, ox / 2, -oy / 2
@functools.lru_cache(None)
def _tt(face):
    from fontTools.ttLib import TTFont
    return TTFont(raw(face))

def clamp(x, a=0., b=1.): return max(a, min(b, x))
def sm(t, a, b): u = clamp((t - a) / (b - a)); return u * u * (3 - 2 * u)
def spring(x, resp=.32, damp=.8):
    if x <= 0: return 0.
    w = 2 * math.pi / resp; d = w * math.sqrt(1 - damp * damp); return 1 - math.exp(-damp * w * x) * (math.cos(d * x) + damp * w / d * math.sin(d * x))

class Page:
    """The ink of one frame."""
    def __init__(self): self.ink = np.zeros((TALL, WIDE, 3), np.float32); self.a = np.zeros((TALL, WIDE), np.float32); self.any = False; self.halo = np.zeros((TALL // 4, WIDE // 4, 3), np.float32)
    def put(self, m, x, y, k, color, alpha, halo):
        """Mask `m`, drawn at twice its size, with its top left at x, y, `k` times as large."""
        h, w = m.shape; X, Y = math.floor(x) - 1, math.floor(y) - 1; W_, H_ = math.ceil(w * k / 2) + 4, math.ceil(h * k / 2) + 4; x0, y0, x1, y1 = max(0, X), max(0, Y), min(WIDE, X + W_), min(TALL, Y + H_)
        if x1 <= x0 or y1 <= y0 or alpha <= .003: return
        s = k / 2; c = cv2.warpAffine(m, np.float32([[s, 0, x - X + s / 2 - .5], [0, s, y - Y + s / 2 - .5]]), (W_, H_), flags=cv2.INTER_AREA if s < .7 else cv2.INTER_LINEAR)[y0 - Y:y1 - Y, x0 - X:x1 - X] * alpha
        q = c[..., None]; I = self.ink[y0:y1, x0:x1]; I *= 1 - q; I += q * color; A = self.a[y0:y1, x0:x1]; A += c * (1 - A) * 1; self.any = True
        if halo:
            hx0, hy0 = x0 // 4, y0 // 4; b = cv2.resize(c, (max(1, (x1 - x0) // 4), max(1, (y1 - y0) // 4)), interpolation=cv2.INTER_AREA); T = self.halo[hy0:hy0 + b.shape[0], hx0:hx0 + b.shape[1]]; T += (b[:T.shape[0], :T.shape[1], None] * (color ** 1.6) * halo)
    def over(self, x):
        if not self.any: return x
        dark = cv2.resize(cv2.GaussianBlur(cv2.resize(self.a, (WIDE // 8, TALL // 8), interpolation=cv2.INTER_AREA), (0, 0), 5), (WIDE, TALL)); x = x * (1 - .74 * np.clip(dark * 2., 0, 1))[..., None]
        near = cv2.GaussianBlur(self.halo, (0, 0), 2.6); wide = cv2.GaussianBlur(cv2.resize(self.halo, (WIDE // 16, TALL // 16), interpolation=cv2.INTER_AREA), (0, 0), 3.4)
        g = .50 * cv2.resize(near, (WIDE, TALL)) + .62 * cv2.resize(wide, (WIDE, TALL), interpolation=cv2.INTER_CUBIC); x = 1 - (1 - x) * (1 - np.clip(g, 0, 1)); return x * (1 - self.a[..., None]) + self.ink

DIMS = []; ITEMS = []                                                             # (from, until, draw(page, t))
def words(text, times, x, y, size, off, align=0., gold=(), face=BOLD, gap=.016, ink=None):
    """One line whose words come at `times`. x and y (its baseline) may move: give functions of time as `at`."""
    toks = text.split(" "); assert len(toks) == len(times), (text, times); g, w = shape(face, size, text); starts = np.cumsum([0] + [len(k) + 1 for k in toks]); at = x if callable(x) else (lambda t: (x, y))
    def draw(pg, t):
        cx, cy = at(t); cx -= w * align; cx = min(cx, WIDE - 36 - w) if 0 < cx < WIDE else cx; seen = {}
        for gid, gx, gy, cl in g:
            i = int(np.searchsorted(starts, cl, "right") - 1); n = seen.get(i, 0); seen[i] = n + 1; s = t - times[i] - gap * n + .05
            if s <= 0: continue
            r = glyph(face, size, gid)
            if not r: continue
            m, ox, oy = r; u = spring(s); out = clamp((t - off - .006 * n) / .20); color = PALE + ((GOLD if i in gold else RED if ink is None else ink) - PALE) * clamp((s - .10) / .55); flare = 1 + 1.3 * (1 - clamp(s / .4))
            pg.put(m, cx + gx + ox, cy - gy + oy + .62 * size * (1 - u) + .25 * size * out * out, 1, color, clamp(s / .09) * (1 - out), flare)
    ITEMS.append((min(times) - .1, off + .5, draw)); return w
def say(n, i, j, x, y, size, off, align=0., gold=(), end="", lead=.03, ink=None):
    """Words i to j of a line of the narration, each as it is said."""
    w = LINES[n]["words"][i:j]; words(" ".join(a[0].replace("Sheef", "Sheaf") for a in w) + end, [a[1] - lead for a in w], x, y, size, off, align, gold, ink=ink)
def note(text, x, y, t0, off, size=24, align=0., color=DIM, caret=False, speed=46):
    """A small typed note."""
    g, w = shape(MONO, size, text); at = x if callable(x) else (lambda t: (x, y))
    def draw(pg, t):
        cx, cy = at(t); cx -= w * align; k = int((t - t0) * speed); a = 1 - clamp((t - off) / .2)
        for gid, gx, gy, cl in g:
            if cl < k and (r := glyph(MONO, size, gid)): pg.put(r[0], cx + gx + r[1], cy - gy + r[2], 1, color, a * .95, .25)
        if caret or k <= len(text): X = cx + (g[min(k, len(g) - 1)][1] if k < len(g) else w) + 3; bar(pg, X, cy + size * .2, size * .10, size * 1.05, a * (1 if k <= len(text) or (t * 1.05) % 1 < .55 else 0))
    ITEMS.append((t0, off + .25, draw))
_solid = np.ones((64, 64), np.float32)
def box(pg, x, y, w, h, color, a, halo=1.):
    """A plain bar with edges between pixels kept soft."""
    if a <= .01 or w <= 0 or h <= 0: return
    X0, Y0 = math.floor(x), math.floor(y); X1, Y1 = math.ceil(x + w), math.ceil(y + h); cx = np.clip(np.minimum(np.arange(X0, X1) + 1, x + w) - np.maximum(np.arange(X0, X1), x), 0, 1); cy = np.clip(np.minimum(np.arange(Y0, Y1) + 1, y + h) - np.maximum(np.arange(Y0, Y1), y), 0, 1); m = np.outer(cy, cx).astype(np.float32)
    pg.put(np.repeat(np.repeat(m, 2, 0), 2, 1), X0, Y0, 1, color, a, halo)
def bar(pg, x, y, w, h, a): box(pg, x - w / 2, y - h, max(w, 2.5), h, GOLD, a, 1.6)
def rule(x, y, w, t0, off, h=5, color=GOLD, dur=.35):
    def draw(pg, t): u = 1 - (1 - clamp((t - t0) / dur)) ** 3; a = 1 - clamp((t - off) / .2); box(pg, x, y, w * u, h, color, a, 1.4)
    ITEMS.append((t0, off + .25, draw))

# ── what is said, and where ─────────────────────────────────
def sheet():
    cut = {n: (a / 60, b / 60) for n, (a, b) in CUTS.items()}; e = lambda n: cut[n][1] - .16
    # open: a caret waits, as it did at the end of part one.
    ITEMS.append((0, 1.2, lambda pg, t: bar(pg, 160, 520, 6, 96, 1 if t < .35 or .75 < t < 1.12 else 0)))
    h = W("02", "open"); say("01", 0, 2, 110, 520, 88, h - .95); say("01", 2, 5, 110, 615, 88, h - .92)
    say("02", 0, 5, 1240, 470, 84, h + .34, ink=PALE); say("02", 5, 9, 1240, 580, 100, h + .42, gold=(1, 2, 3), ink=PALE)
    off = e("open")
    for k in ("Kotlin", "Rust", "SQLite"):
        t0 = W("04", k); words(k, [t0 - .03], mark("open", k.lower(), 0, -14), 0, 64, off, .5, gold=(0,) if k == "SQLite" else ())
    for i, (k, small) in enumerate((("Kotlin", "Compose Multiplatform"), ("Rust", "a Loro CRDT per note"), ("SQLite", "update log, snapshots,"), ("SQLite", "and its own search"))): note(small, 1500, 520 + 44 * i, W("04", k) + .1 + .3 * (i == 3), off)
    # pair
    off = e("pair"); say("05", 0, 2, 960, 160, 120, off, .5); say("05", 2, 7, 960, 245, 60, off, .5, gold=(1, 4)); note("Android and desktop. The app, recorded.", 960, 1020, W("05", "Your", 1), off, align=.5)
    # tree
    g = W("03", "tree") - .1; say("03", 0, 2, 110, 460, 100, g); say("03", 2, 6, 110, 570, 84, g, gold=(1, 2, 3)); r = W("03", "remembers"); off = e("tree")
    say("03", 13, 15, 1330, 130, 84, off); say("03", 15, 19, 1330, 212, 66, off, gold=(0, 1, 2, 3)); note("every edit is kept", 1332, 262, W("03", "how"), off)
    say("03", 6, 9, 110, 130, 76, r + .25); say("03", 9, 12, 110, 212, 76, r + .25, gold=(1, 2))
    # line
    off = e("line"); say("06", 0, 3, 110, 150, 92, W("06", "Just") - .1); say("06", 3, 7, 110, 250, 92, W("06", "Just") - .1, gold=(1, 2)); say("06", 7, 10, 110, 200, 116, off, gold=(0, 1, 2)); note("lines redrawn: 1. A test fails if it is ever more.", 112, 262, W("06", "Just") + .1, off)
    # tunnel
    off = e("tunnel"); say("07", 12, 15, mark("tunnel", "ms", 0, 118), 0, 76, off, .5); note("1000 ms / 120 frames = 8.3 ms", mark("tunnel", "ms", 0, 176), 0, W("07", "late"), off, align=.5)
    # merge
    j = W("09", "Joplin"); say("08", 0, 2, 960, 150, 100, j - .12, .5); say("08", 2, 6, 960, 250, 84, j - .12, .5, gold=(2, 3)); n = W("09", "Sheef"); off = e("merge")
    note("phone", mark("merge", "phone", -20, 0), 0, W("08", "Two") + .2, n - .1, align=1.); note("laptop", mark("merge", "laptop", -20, 0), 0, W("08", "Two") + .35, n - .1, align=1.)
    say("09", 0, 3, 960, 140, 84, n - .1, .5); say("09", 3, 6, 960, 232, 84, n - .1, .5); note("how Joplin's own help page puts it, too", 960, 282, W("09", "copy"), n - .1, align=.5)
    say("09", 6, 7, 960, 190, 110, off, .5, gold=(0,)); say("09", 7, 11, 960, 300, 84, off, .5)
    # folder
    v = W("11", "Every") - .12; off = e("folder"); say("10", 0, 2, 130, 420, 116, v); say("10", 2, 6, 130, 540, 84, v); say("10", 6, 7, 130, 665, 116, v, gold=(0,)); note("WebDAV, Google Drive, or a folder on disk", 134, 725, W("10", "Yours") + .1, v)
    say("11", 0, 2, 130, 400, 84, off); say("11", 2, 4, 130, 495, 84, off); say("11", 4, 7, 130, 590, 84, off, gold=(0, 1, 2)); say("11", 7, 12, 130, 690, 48, off); note("no Sheaf server in the middle", 134, 745, W("11", "nobody"), off)
    # arabic
    l = W("12", "Lose") - .15; off = e("arabic"); say("12", 0, 3, 960, 965, 72, l, .5, gold=(2,)); say("12", 3, 7, 960, 1038, 56, l, .5); say("12", 7, 10, 520, 970, 72, off); say("12", 10, 15, 520, 1042, 60, off, gold=(2, 3, 4)); note("the app, recorded", 1755, 1040, W("12", "still") + .2, off, align=.5, size=20)
    # thumb
    b = W("13", "because") - .1; off = e("thumb"); say("13", 0, 2, 110, 420, 92, off); say("13", 2, 6, 110, 520, 66, off, gold=(2, 3)); say("13", 6, 8, 110, 690, 60, off); say("13", 8, 12, 110, 768, 60, off, gold=(1, 2))
    # pace
    off = e("pace"); say("14", 0, 3, 90, 915, 56, off, ink=PALE); say("14", 3, 6, 90, 985, 56, off, ink=PALE); say("14", 6, 9, 1390, 900, 50, off, ink=PALE); say("14", 9, 10, 1390, 1005, 110, off, gold=(0,)); note("PACE = 1.2f", 92, 1034, W("14", "sets"), off)
    # better
    off = e("better"); say("15", 0, 3, 210, 330, 100, off)
    # yes
    off = e("yes"); t1 = W("16", "Yes"); capt = [("No account", W("16", "account") - .22), ("No lock-in", W("16", "lock-in") - .24), ("Both edits kept", W("16", "Both"))]
    for i, (c, t0) in enumerate(capt): k = len(c.split(" ")); words(c, [t0 - .03 + .16 * q for q in range(k)], mark("yes", f"yes{i}", 0, 84), 0, 58, off, .5, ink=PALE)
    note("Markdown out, any time", mark("yes", "yes1", 0, 128), 0, t1 - .3, off, align=.5, size=24, color=PALE); say("16", 7, 10, 960, 210, 140, off, .5, gold=(0, 1, 2))
    # no
    f = W("18", "There's") - .1; off = e("no"); say("17", 0, 4, 960, 230, 116, f, .5, gold=(2,)); capt = [("No iPhone app", W("18", "iPhone") - .1), ("Not encrypted by Sheaf", W("18", "encrypted") - .1), ("No writing together, live", W("18", "write") - .1)]
    for i, (c, t0) in enumerate(capt): k = len(c.split(" ")); words(c, [t0 + .15 * q for q in range(k)], mark("no", f"no{i}", 0, 84), 0, 50, off, .5, ink=PALE)
    note("your folder is only as private as where it lives", mark("no", "no1", 0, 126), 0, W("18", "Sheef") + .1, off, align=.5, size=19, color=PALE)
    # plugins
    off = e("plugins"); say("19", 0, 3, 640, 120, 72, off, .5); say("19", 3, 6, 640, 210, 84, off, .5); note("10,683 on 21 November 2026", 700, 256, W("19", "plugins"), off); say("19", 6, 9, mark("plugins", "zero", 0, 130), 0, 72, off, .5, gold=(2,))
    # wool
    q = W("21", "It's") - .12; off = e("wool"); say("20", 0, 5, 960, 965, 84, q, .5); say("20", 5, 9, 960, 1040, 56, q, .5); v = W("21", "I") - .1; say("21", 0, 2, 960, 985, 110, v, .5, gold=(1,)); say("21", 2, 6, 960, 510, 120, off, .5, ink=PALE); say("21", 6, 10, 960, 640, 120, off, .5, ink=PALE); DIMS.append((v, cut["wool"][1], .62)); note("a sketch of the idea, not Obsidian's own picture", 1880, 1050, S("20") + .3, v, align=1., size=20)
    # linked
    off = e("linked"); say("22", 0, 3, 1010, 890, 76, off, gold=(2,)); say("22", 3, 6, 1010, 965, 60, off); say("22", 6, 11, 1010, 1035, 60, off, gold=(0, 1, 2)); note("the app today, recorded", 170, 1050, W("22", "knows"), off, size=20)
    # web
    off = e("web"); p = W("24", "What") - .15; say("23", 0, 4, 960, 985, 100, p, .5, gold=(1, 2, 3)); off2 = W("25", "Finally") - .1
    say("24", 0, 3, 345, 74, 54, S("25") - .15, .5); say("24", 3, 6, 1560, 74, 54, S("25") - .15, .5); say("24", 6, 11, 960, 1050, 54, S("25") - .15, .5, gold=(3,))
    note("a sketch of what is next: not in the app yet", 960, 42, W("23", "pull"), S("25") - .2, align=.5, size=20)
    # end
    x = W("26", "next") - .35; say("25", 0, 6, 960, 1000, 74, x, .5, gold=(5,)); say("25", 6, 7, 960, 1062, 64, x, .5, gold=(0,)); off = TOTAL - .8
    t0 = W("26", "next") + .55; words("That's next.", [W("26", "That's"), W("26", "next.")], 70, 850, 64, off, gold=(1,)); note("a sketch. not in the app yet.", 72, 900, t0 + .2, off, size=22); note("github.com/AQSAMAworks/sheaf", 1870, 850, t0 + .7, off, size=22, align=1., color=GOLD, caret=True); note("free and open source, GPL-3.0", 1870, 900, t0 + 1.3, off, size=20, align=1.)
sheet()

def frame(plate, f):
    """`plate`: the scene's picture, RGB from 0 to 1."""
    t = f / 60; pg = Page()
    for a, b, d in ITEMS:
        if a <= t <= b: d(pg, t)
    for a, b, d in DIMS: plate = plate * (1 - d * sm(t, a, a + .4) * (1 - sm(t, b - .1, b)))
    x = pg.over(plate); k = sm(t, 0, .5) * (1 - sm(t, TOTAL - .75, TOTAL - .1)); return x * k if k < 1 else x

# ── out ─────────────────────────────────────────────────────
def plates(folder, n):
    """The scene's plate: whole, or every second frame."""
    for s in (1, 2):
        p = pathlib.Path(folder) / f"{n}-{s}.mp4"
        if p.exists(): return p, s
    return None, 2
def read(p, i, n):
    r = subprocess.run(["ffmpeg", "-v", "error", "-i", str(p), "-vf", f"select=between(n\\,{i}\\,{i + n - 1}),scale=1920:1080:flags=lanczos:in_color_matrix=bt709:in_range=tv", "-fps_mode", "passthrough", "-pix_fmt", "rgb48le", "-f", "rawvideo", "-"], capture_output=True, check=True).stdout
    return np.frombuffer(r, np.uint16).reshape(-1, TALL, WIDE, 3)
def piece(job):
    folder, n, a, b, out = job; cv2.setNumThreads(1); p, s = plates(folder, n); first = CUTS[n][0]; first += first % s; count = (b - first + s - 1) // s
    dec = subprocess.Popen(["ffmpeg", "-v", "error", "-threads", "1", "-i", str(p), "-vf", "scale=1920:1080:flags=lanczos:in_color_matrix=bt709:in_range=tv", "-pix_fmt", "rgb48le", "-f", "rawvideo", "-"], stdout=subprocess.PIPE)
    enc = subprocess.Popen(["ffmpeg", "-y", "-v", "error", "-f", "rawvideo", "-pix_fmt", "rgb24", "-s", f"{WIDE}x{TALL}", "-r", "60", "-i", "-", "-vf", "scale=out_color_matrix=bt709:out_range=tv,format=yuv420p", "-colorspace", "bt709", "-color_primaries", "bt709", "-color_trc", "bt709", "-color_range", "tv", "-c:v", "libx264", "-preset", "slow", "-crf", "15", "-threads", "2", out], stdin=subprocess.PIPE)
    size = WIDE * TALL * 6; cur, have = None, -1; r = np.random.default_rng(a)
    for f in range(a, b):
        want = max(0, (f - first) // s)
        while have < want:
            raw_ = dec.stdout.read(size)
            if len(raw_) < size: break
            cur = np.frombuffer(raw_, np.uint16).reshape(TALL, WIDE, 3); have += 1
        x = frame(cur.astype(np.float32) / 65535, f); enc.stdin.write((np.clip(x, 0, 1) * 255 + r.random((TALL, WIDE, 1), np.float32)).clip(0, 255).astype(np.uint8).tobytes())
    enc.stdin.close(); dec.stdout.close(); dec.kill(); assert enc.wait() == 0; return out
if __name__ == "__main__":
    a = argparse.ArgumentParser(); a.add_argument("folder"); a.add_argument("out"); a.add_argument("--stills"); a.add_argument("--only"); a = a.parse_args()
    if a.stills:
        ims = []
        for f in map(int, a.stills.split(",")):
            n = next(n for n, (p, q) in CUTS.items() if p <= f < q); p, s = plates(a.folder, n); first = CUTS[n][0] + CUTS[n][0] % s
            look = pathlib.Path(a.folder) / f"{n}-{f:05d}.png"; x = read(p, max(0, (f - first) // s), 1)[0].astype(np.float32) / 65535 if p else cv2.resize(cv2.imread(str(look)), (WIDE, TALL))[..., ::-1].astype(np.float32) / 255 if look.exists() else np.zeros((TALL, WIDE, 3), np.float32) + .01
            ims.append(cv2.resize((np.clip(frame(x, f), 0, 1) * 255).astype(np.uint8)[..., ::-1], (960, 540), interpolation=cv2.INTER_AREA))
        while len(ims) % 2: ims.append(np.zeros_like(ims[0]))
        cv2.imwrite(a.out, np.vstack([np.hstack(ims[i:i + 2]) for i in range(0, len(ims), 2)])); sys.exit()
    work = pathlib.Path(a.out).with_suffix(".parts"); work.mkdir(exist_ok=True); jobs = []
    for n, (p, q) in CUTS.items():
        if not a.only or n in a.only.split(","): jobs += [(a.folder, n, i, min(q, i + 200), str(work / f"{i:05d}.mp4")) for i in range(p, q, 200)]
    with ProcessPoolExecutor(4) as ex: parts = list(ex.map(piece, jobs))
    (work / "list.txt").write_text("".join(f"file '{pathlib.Path(p).name}'\n" for p in parts)); subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "concat", "-safe", "0", "-i", str(work / "list.txt"), "-c", "copy", a.out], check=True)
