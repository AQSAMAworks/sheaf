"""Every shot of the second film. A scene is a function that fills a Stage; times are seconds in the film."""
import math, random
import numpy as np
from mathutils import Matrix, Quaternion, Vector
from cues import CUTS, E, S, W
from stage import FPS, Stage, clamp, into, lerp, mix, out, path, rod, sm, spring

SCENES = {}
def scene(f): SCENES[f.__name__] = f; return f
def build(name): s = Stage(); a, b = CUTS[name]; SCENES[name](s, a / FPS, b / FPS); return s
def Rz(a): return Quaternion((0, 0, 1), math.radians(a))
def Rx(a): return Quaternion((1, 0, 0), math.radians(a))
def Ry(a): return Quaternion((0, 1, 0), math.radians(a))
RED, GOLD, PALE, OFF = (1., .012, .014), (1., .42, .07), (1., .72, .62), (.05, .002, .003)
def glow(c, k): return (c[0] * k, c[1] * k, c[2] * k)
PH = 2.168                                                             # a phone's height by its width

def studio(s, key=1., rim=1., top=1., z=2.):
    """The room of every shot: a soft red key from the left, a long rim behind, a warm strip overhead."""
    if key: s.area((-6, -5, 5.5), (0, 0, z * .6), (3, 3), 420 * key, (1., .33, .25))
    if rim: s.area((5.5, 6, 3.2), (0, 0, z * .7), (1.2, 5), 760 * rim, (1., .045, .04))
    if top: s.area((0, 1.5, 8), (0, 0, z * .5), (7, .5), 300 * top, (1., .55, .38))

def phone(s, clip, frame, w=1.6, parent=None, k=1.35, gain=None, body=None):
    """A whole phone about its middle, facing -y."""
    e = s.empty(parent); h = w * PH; r = w * .10; b = w * .035
    s.frame(w + 2*b, h + 2*b, w * .11, r + b, b, body or s.mat("chassis", (.42, .02, .024), .22, 1.), w * .012, e)
    s.slab(w + .01, h + .01, w * .06, r, s.dark(), .01, e).location.y = w * .012
    q = s.panel(w, h, r, s.screen(clip, frame, k, gain), e, -w * .030); g = s.panel(w, h, r, s.glass((1., .5, .45), .03), e, -w * .045); s.still += [q, g]; return e

def gear(s, R, teeth, depth, mat, hole=.35, parent=None):
    p = []; n = teeth
    for i in range(n):
        for a, r in ((-.27, R * .86), (-.16, R), (.16, R), (.27, R * .86)): q = 2 * math.pi * (i + a) / n; p.append((r * math.cos(q), r * math.sin(q)))
    ring = lambda r, m=40, cx=0, cz=0: [(cx + r * math.cos(-2 * math.pi * k / m), cz + r * math.sin(-2 * math.pi * k / m)) for k in range(m)]
    loops = [p, ring(R * hole)] + [ring(R * .11, 20, R * .60 * math.cos(2 * math.pi * k / 6), R * .60 * math.sin(2 * math.pi * k / 6)) for k in range(6)]
    return s.curve(loops, depth, .014, mat, parent, "gear")

def text(s, words, size, depth, mat, parent=None, align=.5, font="newsreader_bold", bevel=None):
    """A line of letters as one object."""
    g, w = s.glyphs(words, font, size); loops = [[tuple((a + x - w * align, b + y) for a, b in q) for q in L] for o, x, y, _, _ in g for L in o]
    return s.curve(loops, depth, min(depth * .22, size * .012) if bevel is None else bevel, mat, parent, "text")

# ── the phone, opened ───────────────────────────────────────
@scene
def open(s, a, b):
    s.floor(rough=.17); hit = W("02", "open"); studio(s, .8, 1.2, 1.)
    s.area((-4.5, -7, 3.4), (0, 0, 2), (2, 4), 420, (1., .42, .32))
    ks, rs, qs = W("04", "Kotlin"), W("04", "Rust"), W("04", "SQLite")
    e = lambda t: spring(t, hit, 1.15, .82)
    root = s.empty(); s.move(root, lambda t: dict(loc=(0, 0, 2.12 + .035 * math.sin(t * 1.3)), rot=Rz(lerp(16 - 7 * (t - a), -50, sm(t, hit - .25, hit + 1.1)) + 5 * sm(t, hit + 1, b + 1))))
    w = 1.6; h = w * PH; layer = {}
    for i, n in enumerate(("glass", "kotlin", "rust", "sqlite", "back")):
        o = layer[n] = s.empty(root); y = (i - 2) * 1.62
        s.move(o, lambda t, y=y, i=i: dict(loc=(0, y * spring(t, hit + .05 * (2 - abs(i - 2)), 1.05, .78) + (-.09 + .045 * i) * (1 - e(t)), 0), scale=(1, lerp(.05, 1, clamp(e(t) * 1.6 - .25)), 1)))
    # the glass
    on = lambda t: .25 + .75 * sm(t, a + .1, a + .9)
    s.still += [s.panel(w, h, .16, s.screen("dock", lambda t: min(100, 12 + (t - a) * 30), 1.3, on), layer["glass"], -.01), s.panel(w, h, .16, s.glass((1., .5, .45), .04), layer["glass"], -.04)]
    s.frame(w + .07, h + .07, .05, .19, .035, s.mat("chassis", (.42, .02, .024), .22, 1.), .012, layer["glass"])
    lit = s.lit()
    # Kotlin: a board of the app's own modules
    s.slab(w, h, .05, .16, s.dark(), .012, layer["kotlin"])
    s.move(s.frame(w + .04, h + .04, .06, .18, .022, s.lit(name="edge"), .006, layer["kotlin"]), lambda t: dict(color=glow(RED, .25 + 5 * e(t) * (.35 + .65 * sm(t, ks, ks + .2)))))
    for i, n in enumerate(("app", "editor", "notes", "sync", "data", "engine", "model", "design")):
        x, z = (-.36 if i % 2 == 0 else .36), 1.22 - .81 * (i // 2); on_ = ks + .02 + .05 * i
        q = s.slab(.64, .70, .10, .08, s.lit((.10, .006, .009), .3, name="tile"), .014, layer["kotlin"]); s.move(q, lambda t, x=x, z=z, on_=on_: dict(loc=(x, -.06 - .05 * spring(t, on_, .4, .5), z), color=glow(RED, .03 + .16 * out(t, on_, .25))))
        l = text(s, n, .165, .02, s.lit(name="ink"), q); l.location = (0, -.058, -.04); s.move(l, lambda t, on_=on_: dict(color=glow(mix(RED, PALE, .7), .25 + 1.6 * out(t, on_, .2))))
    # Rust: the works
    s.move(s.frame(w + .04, h + .04, .10, .18, .05, s.iron(), .012, layer["rust"]), lambda t: {})
    turn = lambda t: 24 * (t - a) + 200 * max(0, t - rs) * out(t, rs, .8, 1)
    for x, z, R, n, sgn, ph in ((.02, .62, .74, 20, 1, 0), (-.18, -.50, .44, 12, -1.667, 11), (.36, -1.03, .34, 9, 2.22, 4)):
        g = gear(s, R, n, .16, s.iron(), .34, layer["rust"]); s.move(g, lambda t, x=x, z=z, sgn=sgn, ph=ph: dict(loc=(x, 0, z), rot=Ry(ph + sgn * turn(t))))
        c = s.prim("rod", s.lit((.05, .004, .004), name="heat"), layer["rust"]); s.move(c, lambda t, x=x, z=z, R=R: dict(loc=(x, .09, z), rot=Rx(90), scale=(R * .27, R * .27, .18), color=glow(mix(RED, GOLD, .35), .5 + 9 * out(t, rs, .35))))
    # SQLite: the drum that keeps it all
    for i in range(6):
        z = -1.12 + .44 * i; d = s.prim("rod", s.gold(), layer["sqlite"], 72); s.move(d, lambda t, z=z, i=i: dict(loc=(0, 0, z + .06 * i * out(t, qs, .4) - .15 * out(t, qs, .4)), scale=(.70, .70, .31)))
        if i < 5: r = s.prim("rod", s.lit(name="heat"), layer["sqlite"], 72); s.move(r, lambda t, z=z, i=i: dict(loc=(0, 0, z + .30), scale=(.665, .665, .24), color=glow(GOLD, .15 + 7 * out(t, qs + .07 * i, .25))))
    # the back
    s.slab(w + .06, h + .06, .09, .18, s.red(), .03, layer["back"])
    for z in (1.32, .82): o = s.frame(.42, .42, .09, .2, .05, s.gold(), .012, layer["back"]); o.location = (-.45, .07, z)
    for n in ("glass", "kotlin", "rust", "sqlite"): s.mark(n, lambda t, o=layer[n]: o.matrix_world @ Vector((0, 0, h / 2 + .16)))
    s.camera(lambda t: path(t, [(a, (.5, -9.6, 2.0)), (hit - .1, (.1, -8.4, 2.2)), (hit + 1.2, (-.5, -14.0, 3.2)), (b + .3, (.7, -12.8, 2.8))]), lambda t: path(t, [(a, (0, 0, 2.3)), (hit, (0, 0, 2.15)), (hit + 1.2, (0, 0, 2.30)), (b, (.05, 0, 2.30))]), 45,
             lambda t: path(t, [(a, 1.6), (hit, 1.8), (hit + 1, 3.2)]), focus=lambda t: path(t, [(a, (0, -.1, 2.3)), (hit, (0, -.1, 2.2)), (ks, (-1.6, -.9, 2.1)), (rs, (0, 0, 2.1)), (qs + .3, (1., .9, 2.1))]))

# ── one codebase ────────────────────────────────────────────
@scene
def pair(s, a, b):
    s.floor(rough=.16); studio(s, 1.0, .7, 1.5); go = W("05", "laptop"); g2 = W("05", "phone")
    lap = s.empty(); s.move(lap, lambda t: dict(loc=(.9, .5, .1), rot=Rz(-9)))
    base = s.slab(4.5, 3.0, .12, .16, s.mat("deck", (.16, .010, .013), .42, coat=.2), .03, lap); base.rotation_quaternion = Rx(-90); base.location = (0, -.2, 0)
    for r in range(5):
        for c in range(13): k = s.prim("cube", s.dark(), lap); k.location = (-1.86 + .31 * c, .75 - .30 * r, .075); k.scale = (.26, .25, .05)
    lid = s.empty(lap, (0, 1.32, .06)); s.move(lid, lambda t: dict(rot=Rx(lerp(86, -14, spring(t, a - .15, 1.0, .95)))))
    s.slab(4.5, 2.76, .08, .14, s.dark(), .02, lid).location = (0, .03, 1.40)
    q = s.panel(4.3, 4.3 * 9 / 16, .08, s.screen("wide", lambda t: 20 + (t - a) * 60, 1.25, lambda t: sm(t, a + .15, a + .7)), lid, -.02); q.location = (0, 0, 1.42); s.still.append(q)
    p = phone(s, "dock", lambda t: min(100, (t - a) * 40), 1.12, gain=lambda t: sm(t, a, a + .4)); s.move(p, lambda t: dict(loc=(-2.35, lerp(-2.4, -1.5, spring(t, a - .2, .9, .9)), 1.34), rot=Rz(15) @ Rx(-7)))
    pts = [(-2.3, -1.5, .03), (-2.0, -.4, .02), (-1.7, .1, .02), (-1.3, .1, .06)]
    s.camera(lambda t: path(t, [(a, (-3.6, -10.4, 2.0)), (b + .2, (-1.6, -10.2, 2.5))]), lambda t: path(t, [(a, (-.4, 0, 1.62)), (b + .2, (-.2, 0, 1.60))]), 42, 2.0, focus=lambda t: path(t, [(g2, (-2.3, -1.6, 1.4)), (go, (0, .9, 1.4))]))

# ── a note is a tree ────────────────────────────────────────
def block(s, kind, parent):
    w, h = 1.62, .74; bar = lambda x, z, l, m=None: _bar(s, parent, x, z, l, m or s.pale(.55)); s.slab(w, h, .08, .09, s.mat("block", (.06, .006, .009), .3, coat=.8), .018, parent)
    if kind == "title": text(s, "Friday dinner", .225, .03, s.pale(1.5), parent).location = (0, -.055, -.07)
    if kind == "words":
        for i, l in enumerate((1.2, 1.3, .7)): bar(-.65 + l / 2, .19 - .19 * i, l)
    if kind == "ticks":
        for i, l in enumerate((.8, .95, .55)):
            z = .2 - .2 * i; s.frame(.14, .14, .03, .03, .022, s.amber(2.) if i < 2 else s.neon(3.), .004, parent).location = (-.6, -.055, z); bar(-.42 + l / 2, z, l)
            if i < 2: s.tube([(-.64, -.075, z), (-.61, -.075, z - .035), (-.55, -.075, z + .045)], .012, s.amber(4.), parent, smooth=False)
    if kind == "table":
        for i in range(4): bar(0, .24 - .16 * i, 1.3, s.neon(2.))
        for i in range(4):
            o = s.prim("cube", s.neon(2.), parent); o.location = (-.65 + .4333 * i, -.05, 0); o.scale = (.02, .03, .5)
    if kind == "picture":
        s.curve([[(-.68, -.27), (-.25, .16), (.02, -.08), (.27, .12), (.68, -.27)]], .03, .006, s.neon(1.6), parent).location.y = -.055
        o = s.prim("ball", s.amber(3.), parent); o.location = (.42, -.05, .17); o.scale = (.075, .03, .075)
    if kind == "voice":
        for i in range(19): v = .07 + .40 * abs(math.sin(i * 1.7) * math.sin(i * .33 + .3)); o = s.prim("cube", s.neon(3.) if i > 7 else s.amber(3.), parent); o.location = (-.63 + .07 * i, -.05, 0); o.scale = (.034, .03, v)
    if kind == "drawing":
        s.tube([(-.6 + 1.2 * i / 40, -.06, .20 * math.sin(i / 40 * 9) * math.cos(i / 40 * 3.1)) for i in range(41)], .017, s.amber(3.), parent)
def _bar(s, parent, x, z, l, m): o = s.prim("cube", m, parent); o.location = (x, -.05, z); o.scale = (l, .03, .06); return o

@scene
def tree(s, a, b):
    s.floor(-.2, rough=.2); studio(s, .9, 1.1, 1.); grow = W("03", "tree"); back = W("03", "remembers"); file = W("03", "file")
    kinds = [("title", 0, 0), ("words", 1, 0), ("ticks", 1, 0), ("table", 1, 0), ("picture", 2, 1), ("voice", 2, 2), ("drawing", 2, 3)]
    flat = [(0, 0, 5.05 - .80 * i) for i in range(7)]; spread = [(0, 0, 4.55), (-2.5, 0, 2.95), (0, 0, 2.95), (2.5, 0, 2.95), (-2.5, 0, 1.25), (0, 0, 1.25), (2.5, 0, 1.25)]
    where = []
    for i, (k, d, p) in enumerate(kinds):
        f = lambda t, i=i, d=d: Vector(mix(flat[i], spread[i], spring(t, grow - .05 + .06 * i, .75, .72))) + Vector((0, 0, .03 * math.sin(t * 1.7 + i)))
        where.append(f); e = s.empty(); s.move(e, lambda t, f=f, i=i: dict(loc=f(t), scale=.01 + .99 * spring(t, a - .35 + .05 * i, .5, .8))); block(s, k, e)
        # what it was before: one outline for each earlier version, and a line through them
        for j in range(1, 9):
            o = s.frame(1.62, .74, .012, .09, .014, s.lit(name="was"), .002, e)
            s.move(o, lambda t, j=j, i=i: dict(loc=(.03 * math.sin(i * 3 + j), .62 * j * spring(t, back + .03 * j, .9, .85), .05 * math.sin(i + j * 1.3) * spring(t, back, .9, .9)), color=glow(mix(RED, GOLD, clamp(j / 9) ** 2), 2.6 * .84 ** j * sm(t, back, back + .25)),
                                                         scale=lerp(1, 1 - .035 * j, sm(t, back, back + .6))))
    page = s.frame(2.0, 5.9, .06, .16, .025, s.lit(name="page"), .006); s.move(page, lambda t: dict(loc=(0, .1, 2.65), color=glow(RED, 3.2 * (1 - sm(t, grow - .15, grow + .25))), scale=1 + .5 * into(t, grow - .1, .4)))
    for p, c in ((0, 1), (0, 2), (0, 3), (1, 4), (2, 5), (3, 6)):
        o = s.prim("rod", s.lit(name="link"), seg=16)
        def pose(t, p=p, c=c):
            u = out(t, grow + .18 + .08 * c, .45); A = where[p](t) + Vector((0, .06, -.38)); B = where[c](t) + Vector((0, .06, .38)); return dict(**rod(A, A.lerp(B, max(u, .001)), .018 * (u > .01)), color=glow(GOLD, 3. * u))
        s.move(o, pose)
    s.mark("note", lambda t: where[0](t) + Vector((0, 0, .6)))
    s.camera(lambda t: path(t, [(a, (1.6, -13.2, 2.9)), (file, (.7, -11.8, 2.85)), (grow + .4, (0, -11.0, 3.0)), (back, (-1.0, -10.4, 3.2)), (back + 1.3, (-9.2, -7.4, 4.9)), (b + .4, (-10.2, -5.8, 5.2))]), lambda t: path(t, [(a, (0, 0, 2.7)), (back, (0, 0, 2.85)), (back + 1.3, (.2, 1.7, 2.7)), (b + .4, (.3, 2.0, 2.65))]), 42, lambda t: path(t, [(a, 2.2), (back, 2.6), (back + 1, 4.5)]),
             focus=lambda t: path(t, [(back, (0, 0, 2.9)), (back + 1.2, (-1, .4, 2.9))]))

# ── one line ────────────────────────────────────────────────
LINES9 = ["We followed the river until the light went.", "Omar says the boat is ready by June.", "Bread, olives, and the good cheese.", "Take the slow train, and sit on the left.", "Look under the coat. Always under the coat.", "Water the tomatoes in the morning.", "He kept every ticket in a biscuit tin.", "Cold, clear, and worth it.", "Practise the left hand on its own."]
@scene
def line(s, a, b):
    s.floor(-.02, rough=.24, bump=.06); hit = W("06", "one"); drop = W("06", "letter"); just = W("06", "Just"); me = 4; key = lambda t: 1 - .6 * sm(t, hit, hit + .2)
    s.area((-6, -1, 5), (0, 1, 0), (2, 5), 520, (1., .28, .2), f=key); s.area((7, 7, 2.6), (0, 0, 0), (1, 6), 700, (1., .04, .035), f=key)
    for i, words in enumerate(LINES9):
        y = 3.6 - .92 * i; last = words[-6:]; body = words if i != me else words[:-1]
        g, full = s.glyphs(words, "newsreader_bold", .62); o = text(s, body, .62, .13, s.lit((.23, .010, .013), .32, name="type", coat=.8), align=0)
        x0 = -full / 2
        def pose(t, y=y, i=i, x0=x0):
            k = out(t, hit - .02, .16) if i == me else 0; bump = math.exp(-max(0, t - hit) * 5) * math.sin(max(0, t - hit) * 26) * .05 if i == me and t > hit else 0
            return dict(loc=(x0, y, .065 + bump), rot=Rx(-90), color=glow(mix(RED, GOLD, .9), 2.3 * k) if k else (0, 0, 0))
        s.move(o, pose)
        if i == me:
            L, _ = s.letters(".", .62, .13, s.lit((.23, .010, .013), .32, name="type", coat=.8)); lo, _at = L[0]; X = x0 + g[-1][1] + .09
            s.move(lo, lambda t, X=X, y=y: dict(loc=(X, y, .065 + 5.5 * (1 - into(t, drop - .1, hit - drop + .1, 2.4))), rot=Rx(-90) @ Ry(300 * (1 - out(t, drop - .1, hit - drop + .1, 1.3))), color=glow(GOLD, 3 + 2 * math.exp(-max(0, t - hit) * 4))))
            s.mark("dot", (X, y, .2)); s.mark("end", (X + .3, y, .1))
            pool = s.area((0, y, 1.6), (0, y, 0), (full, .12), 120, (1., .5, .12), spread=.5, f=lambda t: out(t, hit, .15) * (.55 + .45 * math.exp(-max(0, t - hit) * 3)))
    s.camera(lambda t: path(t, [(a, (4.8, -6.0, 2.7)), (hit, (4.1, -4.9, 2.3)), (b + .3, (-1.8, -6.6, 4.3))]), lambda t: path(t, [(a, (2.0, .2, .1)), (hit, (2.4, 0, .1)), (b + .3, (0, .15, 0))]), 40, lambda t: path(t, [(a, 1.1), (hit, 1.2), (b, 2.6)]), focus=lambda t: path(t, [(a, (3.4, -.1, .1)), (hit, (3.5, -.1, .1)), (b, (0, -.1, .1))]))

# ── eight milliseconds ──────────────────────────────────────
@scene
def tunnel(s, a, b):
    # Under three frames a second reach the eye, and they dim as they do: more of them would flash in a way that harms some people.
    s.floor(-1.9, rough=.12, bump=.05); eight = W("07", "eight"); gap = 2.8
    m = s.lit(name="frame"); first = s.frame(4.4, 2.6, .05, .20, .045, m, .010); s.scene.collection.objects.unlink(first)
    cam = lambda t: path(t, [(a, 26.), (eight - .15, 42.5), (eight + 1.1, 48.5), (b + .3, 50.)])
    for k in range(10):
        o = s.link(first.copy()); y = 24.4 + k * gap
        s.move(o, lambda t, y=y, k=k: dict(loc=(0, y, 0), rot=Ry(4.5 * math.sin(k * .28) + 10 * math.sin(k * .09 + t * .8)), color=glow(GOLD if k % 4 == 2 else RED, (4.0 if k % 4 == 2 else 2.6) * (.35 + .65 * math.exp(-abs(y - cam(t) - 9) * .10)) * lerp(.10, 1, sm(y - cam(t), 3.2, 8.)))))
    n, _ = s.letters("8 ms", 2.3, .55, s.mat("hotgold", (1., .48, .10), .26, .9, glow=.22, glow_color=(1., .40, .06)), align=.5); Y = 60.5
    for i, (o, p) in enumerate(n): s.move(o, lambda t, p=p, i=i: dict(loc=(p.x, Y, -1.9 + 1.12 + p.z * 1), rot=Rz(25 * (1 - spring(t, eight - .25 + .05 * i, .7, .7)))))
    s.area((-5, Y - 5, 4), (0, Y, 0), (2, 3), 900, (1., .5, .34)); s.area((4.5, Y + 4, 2.5), (0, Y, 0), (1, 5), 900, (1., .06, .05)); s.area((0, Y - 1, 5), (0, Y, 0), (6, .4), 500, (1., .7, .45))
    s.mark("ms", (0, Y - .3, -1.35))
    s.camera(lambda t: (.35 * math.sin((t - a) * 1.4), cam(t), .1), lambda t: (0, cam(t) + 12, lerp(.0, -.12, sm(t, eight, b))), lambda t: path(t, [(a, 26), (eight, 26), (eight + 1, 40)]), 3.2, focus=lambda t: (0, min(cam(t) + 9, Y), 0), roll=lambda t: .10 * math.sin((t - a) * 1.1) * (1 - sm(t, eight - .3, eight + .7)))

# ── two edits, one sentence ─────────────────────────────────
@scene
def merge(s, a, b):
    s.floor(0, rough=.17); studio(s, 1.1, 1.3, 1.4, 1.5); s.area((0, -9, 6), (0, 0, 1), (9, 1.5), 500, (1., .5, .4))
    con = W("09", "conflict"); she = W("09", "weaves") - .18; tog = W("09", "together"); sent = W("08", "sentence"); sig = W("08", "no"); jo = W("09", "Joplin")
    end = "BUY OAT MILK NOW"; p = .50; X = lambda i: (i - (len(end) - 1) / 2) * p; w = .46; letters = {}
    tile = s.mat("tile", (.34, .008, .012), .25, coat=1.); hot = s.mat("hottile", (.95, .36, .05), .32, coat=1., glow=.32, glow_color=(1., .42, .07))
    rows = [("BUY MILK NOW", [*range(4), *range(8, 16)], range(8, 12), 1.0, 1), ("BUY OAT MILK", [*range(12)], range(4, 8), -1.0, -1)]
    y0 = lambda t, side: side * 1.35 * (1 - spring(t, she, .8, .85)) ; rows_ = []
    for words, home, new, _, side in rows:
        first = [i for i in range(len(words)) if i not in new]; typed = [i for i in new if words[i] != " "]
        start = {i: X(home[i]) if True else 0 for i in range(len(words))}; shift = 0
        # Before they meet, each sentence stands closed up and centred in its own row.
        own = {i: (i - (len(words) - 1) / 2) * p for i in range(len(words))}
        for i, c in enumerate(words):
            if c == " ": continue
            fresh = i in new; t_in = (sent + .02 + .11 * typed.index(i)) if fresh else a - .3 + .02 * i; e = s.empty(); m = hot if fresh else tile
            q = s.slab(w, w * 1.12, .20, .07, m, .028, e); q.location.z = w * .56
            l = text(s, c, .40, .03, s.dark() if fresh else s.pale(.9), e); l.location = (0, -.112, .125)
            base = not fresh and side < 0
            def pose(t, i=i, side=side, t_in=t_in, own=own, home=home, fresh=fresh, base=base):
                u = spring(t, she + .012 * home[i], .7, .80); x = lerp(own[i], X(home[i]), u); y = side * 1.45 * (1 - u) + (.0 if not base else .02 * u)
                hop = 1.15 * math.sin(math.pi * clamp((t - she - .012 * home[i]) / .5)) * (1 if fresh else .35); drop = 3.4 * (1 - out(t, t_in, .34, 2)) if fresh else 0
                slam = .10 * math.exp(-abs(t - con) * 9) if t > con and t < she else 0
                return dict(loc=(x, y - side * .0, hop + drop), rot=Rz(0) @ Rx(-8 * math.sin(math.pi * clamp((t - she) / .6))), scale=(.001 if t < t_in else 1) * (1 if not base else 1 - .98 * sm(t, she + .35, she + .5)))
            s.move(e, pose)
    # the copy nobody asked for: the front row's page, stamped, dropped between them
    c = s.empty(); s.slab(5.6, 1.15, .10, .08, s.red(), .02, c).location.z = .58; text(s, "Friday dinner (conflict)", .46, .05, s.pale(1.3), c).location = (0, -.08, .45)
    s.move(c, lambda t: dict(loc=(0, -.1, 5 * (1 - into(t, con - .28, .28, 2)) + 5.5 * into(t, she - .22, .4)), rot=Ry(-3 + 9 * into(t, she - .2, .4)) @ Rx(-6 * math.exp(-max(0, t - con) * 6)), scale=1 if t > con - .3 else .001))
    o = s.tube([(X(-.8), -.36, .03), (X(4), -.46, .03), (X(11), -.34, .03), (X(15.8), -.42, .03)], .03, s.amber(7.)); s.move(o, lambda t: dict(loc=(X(-1) * (1 - out(t, tog - .1, .5)), 0, 0), scale=(max(.001, out(t, tog - .1, .5)),) + (1 if t > tog - .1 else .0001,) * 2))
    s.mark("phone", lambda t: (-3.35, 1.45, .3)); s.mark("laptop", lambda t: (-3.35, -1.45, .3)); s.mark("result", (0, 0, 1.1))
    s.camera(lambda t: path(t, [(a, (-3.4, -8.4, 3.5)), (jo, (-1.8, -9.4, 3.5)), (she, (.2, -10.2, 3.0)), (b + .3, (1.0, -10.0, 2.0))]), lambda t: path(t, [(a, (-.4, 0, .6)), (jo, (0, 0, .85)), (she, (0, 0, .9)), (b, (0, 0, .62))]), 38, 3.0, focus=lambda t: path(t, [(a, (0, -1.4, .3)), (jo, (0, -.8, .4)), (she + .4, (0, 0, .3))]))

# ── sync is a folder ────────────────────────────────────────
@scene
def folder(s, a, b):
    s.floor(0, rough=.17); studio(s, 1., 1.3, 1.2); ev = W("11", "Every"); yours = W("10", "Yours"); fo = W("10", "folder")
    f = s.empty(); s.move(f, lambda t: dict(loc=(0, 0, 0), rot=Rz(lerp(-16, 6, sm(t, a - .5, b + .5))), scale=lerp(.55, 1, spring(t, a - .12, .65, .7))))
    w, h = 4.6, 2.9; back = s.curve([[(-w/2, 0), (w/2, 0), (w/2, h), (-.2, h), (-.5, h + .32), (-w/2 + .12, h + .32), (-w/2, h + .2)]], .07, .02, s.red(), f); back.location.y = .55
    fr = s.empty(f, (0, -.45, .03)); s.slab(w, 2.45, .07, .12, s.red(), .02, fr).location.z = 1.22; s.move(fr, lambda t: dict(rot=Rx(lerp(3, 24, spring(t, fo - .1, .8, .7)))))
    o = text(s, "sheaf", .62, .05, s.amber(2.2), fr); o.location = (0, -.06, .95)
    base = s.slab(w, 1.0, .05, .05, s.dark(), .01, f); base.rotation_quaternion = Rx(-90); base.location = (0, .05, .03)
    div = s.slab(.05, 2.1, .9, .02, s.gold(), .01, f); div.location = (0, .05, 1.08)
    for i in range(12):
        side = -1 if i % 2 == 0 else 1; k = i // 2; at = (ev + .06 + .15 * i) if i > 1 else a + .30 + .1 * i; e = s.empty(f); c = RED if side < 0 else GOLD
        s.slab(1.85, 2.25, .035, .07, s.dark(), .008, e); s.move(s.frame(1.87, 2.27, .045, .08, .03, s.lit(name="sheet"), .006, e), lambda t, c=c: dict(color=glow(c, 2.6)))
        for r in range(5): l = (1.3, 1.1, 1.35, .8, 1.2)[(r + i) % 5]; _bar(s, e, -.68 + l / 2, .78 - .24 * r, l, s.neon(1.5) if side < 0 else s.amber(1.2)).scale.z = .07
        rest = Vector((side * 1.12, .42 - .15 * k, 1.32 + .05 * ((i * 7) % 3)))
        def pose(t, side=side, at=at, rest=rest, i=i):
            u = clamp((t - at) / .62); q = u * u * (3 - 2 * u); fly = Vector((side * 6.5, -1.6, 4.4)); top = rest + Vector((0, 0, 2.6)); v = 1 - q
            p = fly * v * v + top * 2 * v * q + rest * q * q; return dict(loc=p, rot=Rz(-side * 55 * v) @ Ry(side * 25 * v) @ Rx(-4), scale=1 if u > 0 else .001)
        s.move(e, pose)
    s.mark("phone", lambda t: f.matrix_world @ Vector((-1.15, .3, 3.05))); s.mark("laptop", lambda t: f.matrix_world @ Vector((1.15, .3, 3.05)))
    s.camera(lambda t: path(t, [(a, (-.6, -10.2, 2.1)), (ev, (-1.2, -11.2, 3.2)), (b + .3, (-2.6, -11.4, 4.3))]), lambda t: path(t, [(a, (-1.9, 0, 1.6)), (ev, (-2.0, 0, 1.8)), (b, (-2.0, 0, 1.8))]), 42, 2.4, focus=(0, -.5, 1.4))

# ── the marks fall off ──────────────────────────────────────
@scene
def arabic(s, a, b):
    s.floor(0, rough=.16); studio(s, 1.1, 1.4, 1.2, 1.4); lose = W("12", "Lose"); find = W("12", "finds"); side = W("12", "still") - .1; r = random.Random(4)
    s.area((-2, -8, 5), (0, 0, 1), (5, 1.5), 260, (1., .5, .4))
    root = s.empty(); s.move(root, lambda t: dict(loc=(lerp(0, -1.45, spring(t, side, .9, .9)), 0, .62), scale=lerp(1, .80, spring(t, side, .9, .9))))
    from stage import _font
    T, F, Z = "الكِتَابُ", "amiri_bold", 2.9; adv = _font(F)["hmtx"]; red = s.lit((.36, .006, .010), .28, name="word", coat=.9); g, w = s.letters(T, Z, .42, red, F, root)
    word, _ = s.joined(T, Z, .42, red, F, root, lambda n: adv[n][0] > 0); s.move(word, lambda t: dict(color=glow(GOLD, 1.5 * out(t, find, .35))))
    names = [x[4] for x in s.glyphs(T, F, Z)[0] if x[0]]
    for i, (o, at) in enumerate(g):
        if adv[names[i]][0] == 0:
            o.data.materials.clear(); o.data.materials.append(s.gold()); v = (r.uniform(-.7, .7), r.uniform(-1.3, -.6)); spin = Vector((r.uniform(-1, 1), r.uniform(-1, 1), r.uniform(-1, 1))).normalized(); t0 = lose + .06 * i * .6; H = at.z + .5
            def pose(t, at=at, v=v, spin=spin, t0=t0, H=H):
                x = max(0, t - t0); G = 11; z, y_, hits = _bounce(x, H, G); return dict(loc=(at.x + v[0] * x * (1 if x < 1.6 else 1.6 / x), at.y + v[1] * min(x, 1.6), at.z - H + z), rot=Quaternion(spin, min(x, 1.1) * 5.2), scale=1)
            s.move(o, pose)
        else: o.hide_render = True                                     # `word` stands for all of these
    p = phone(s, "arabic", lambda t: 46 + (t - W("12", "the", 1)) * 48, 1.62, k=1.4); s.move(p, lambda t: dict(loc=(lerp(8, 2.95, spring(t, side, .85, .85)), -.5, 1.92), rot=Rz(-20 + 6 * sm(t, side, b))))
    s.camera(lambda t: path(t, [(a, (1.6, -9.6, 1.3)), (lose, (.4, -9.2, 1.7)), (b + .3, (-.5, -9.6, 2.3))]), lambda t: path(t, [(a, (0, 0, 1.5)), (lose + .4, (0, 0, 1.3)), (b, (.2, 0, 1.75))]), 40, 2.4, focus=(0, -.3, 1.4))
def _bounce(x, H, G):
    """Height above the floor of something let go from H, that keeps two fifths of its speed at each bounce."""
    T = math.sqrt(2 * H / G)
    if x < T: return H - G * x * x / 2, 0, 0
    x -= T; v = math.sqrt(2 * G * H) * .42; n = 1
    while v > .4:
        d = 2 * v / G
        if x < d: return v * x - G * x * x / 2 + .10, 0, n
        x -= d; v *= .42; n += 1
    return .10, 0, n

# ── where the thumb lives ───────────────────────────────────
@scene
def thumb(s, a, b):
    s.floor(0, rough=.16); studio(s, .8, 1.3, 1.2); bot = W("13", "bottom"); th = W("13", "thumb")
    root = s.empty(); s.move(root, lambda t: dict(loc=(0, 0, 2.0), rot=Rz(lerp(-24, -14, sm(t, a, b))) @ Rx(-16)))
    w = 2.0; h = w * PH; phone(s, "dock", lambda t: 4 + 0 * t, w, root, k=1.25)
    c = Vector((w * .62, -.16, -h / 2 - .06))
    for i in range(7):
        R = .55 + .36 * i; pts = [c + Vector((R * math.cos(q), 0, R * math.sin(q))) for q in np.linspace(math.radians(72), math.radians(188), 26)]; o = s.tube(pts, .016 + .004 * (i < 4), s.lit(name="arc"), root)
        s.move(o, lambda t, i=i: dict(color=glow(mix(GOLD, RED, i / 6), (5.5 - .75 * i) * out(t, th - .12 + .055 * i, .18) * (.55 + .45 * math.exp(-max(0, t - th - .055 * i) * 2.5))), scale=1 if t > th - .13 + .055 * i else .001))
    bar = s.frame(w * .74, .44, .05, .2, .03, s.lit(name="arc"), .008, root); s.move(bar, lambda t: dict(loc=(-w * .10, -.12, -h / 2 + .245), color=glow(GOLD, 6 * out(t, bot, .2)), scale=1 + .15 * (1 - out(t, bot, .3)) if t > bot else .001))
    s.mark("dock", lambda t: root.matrix_world @ Vector((-w * .5, -.1, -h / 2 + .245)))
    s.camera(lambda t: path(t, [(a, (.2, -8.6, 3.6)), (bot, (-1.6, -6.2, 1.5)), (b + .3, (-2.0, -5.8, 1.35))]), lambda t: path(t, [(a, (-.5, 0, 2.2)), (bot, (-.98, 0, 1.05)), (b + .3, (-1.0, 0, 1.05))]), 42, 2.2, focus=lambda t: path(t, [(a, (0, 0, 2)), (bot, (0, -.6, .6))]))

# ── one number ──────────────────────────────────────────────
@scene
def pace(s, a, b):
    s.floor(0, rough=.15); studio(s, .8, 1.3, 1.3); one = W("14", "One", -1) if False else E("14") - .35; num = W("14", "number")
    knob = s.empty(); s.move(knob, lambda t: dict(loc=(0, -2.6, 1.02), rot=Rx(-38) @ Ry(0)))
    ring = s.empty(knob); turn = lambda t: lerp(-130, 0, sm(t, a, one)) + 0
    s.move(ring, lambda t: dict(rot=Ry(turn(t)))); teeth = []
    for i in range(72):
        for q, R in ((-.25, .97), (-.12, 1.02), (.12, 1.02), (.25, .97)): z = 2 * math.pi * (i + q) / 72; teeth.append((R * math.cos(z), R * math.sin(z)))
    s.curve([teeth], .42, .02, s.gold(), ring); s.curve([[(.80 * math.cos(k / 64 * 2 * math.pi), .80 * math.sin(k / 64 * 2 * math.pi)) for k in range(64)]], .06, .015, s.dark(), ring).location.y = -.22
    text(s, "1.2", .62, .05, s.amber(3.5), knob).location = (0, -.28, -.20); m = s.prim("cube", s.amber(8.), ring); m.location = (0, -.23, .90); m.scale = (.045, .05, .16)
    for k in range(25): q = math.radians(-130 + 260 * k / 24); o = s.prim("cube", s.lit(name="scale"), knob); o.rotation_quaternion = Ry(math.degrees(q)); o.location = (1.28 * math.sin(q), 0, 1.28 * math.cos(q)); o.scale = (.025, .05, .17); s.move(o, lambda t, k=k: dict(color=glow(GOLD if turn(t) >= -130 + 260 * k / 24 else RED, 4 if turn(t) >= -130 + 260 * k / 24 else .7)))
    swing = lambda t: 26 * math.sin((t - one) * 2 * math.pi / 1.2) * path(t, [(a, .55), (one, 1.)])
    for r in range(5):
        for c in range(11):
            x = (c - 5) * 1.35 + (.0 if r % 2 else .67); y = 1.2 + 1.7 * r; top = Vector((x, y, 5.6)); e = s.empty(loc=top)
            # Out of step until the number is set.
            lag = random.Random(r * 20 + c).uniform(-1, 1); s.move(e, lambda t, lag=lag, top=top: dict(loc=top, rot=Ry(26 * math.sin((t - one) * 2 * math.pi / 1.2 + 2.6 * lag * (1 - sm(t, a + .3, one))) )))
            k = s.prim("rod", s.iron(), e, 12); k.scale = (.014, .014, 3.6); k.location.z = -3.6
            n = s.prim("ball", s.lit((.3, .006, .01), .22, name="bob"), e, 32); n.location.z = -3.7; n.scale = (.24, .24, .24); s.move(n, lambda t: dict(color=glow(mix(RED, GOLD, sm(t, one - .1, one + .1)), .25 + 2.2 * sm(t, one - .1, one + .1))))
    s.mark("knob", lambda t: (0, -3.3, 2.2))
    s.camera(lambda t: path(t, [(a, (-2.8, -9.4, 2.4)), (b + .4, (1.2, -9.9, 3.3))]), lambda t: path(t, [(a, (-.2, -1.5, 1.5)), (b, (0, 0, 1.75))]), 38, 2.0, focus=(0, -2.9, 1.2))

# ── is it better? ───────────────────────────────────────────
@scene
def better(s, a, b):
    s.floor(0, rough=.13); q = W("15", "is"); g, w = s.letters("better?", 2.6, .55, s.red())
    for i, (o, at) in enumerate(g):
        if i == 6: o.data.materials.clear(); o.data.materials.append(s.gold())
        at.x += 0; s.move(o, lambda t, at=at, i=i: dict(loc=(at.x, at.y, at.z + .02 + (3.5 * (1 - into(t, q - .15 + .045 * i, .26, 2)) if t < q + .11 + .045 * i else .16 * abs(math.sin(min(1, (t - q - .11 - .045 * i) / .22) * math.pi)))), rot=Rx(0), scale=1 if t > q - .16 + .045 * i else .001))
    s.area((-6, -6, 4), (0, 0, 1), (2, 3), 700, (1., .4, .3)); s.area((3, -8, 3), (3, 0, 1), (3, 3), 420, (1., .45, .3)); s.area((6, 5, 3), (0, 0, 1), (1, 5), 1000, (1., .05, .04)); s.area((0, 0, 7), (0, 0, 0), (9, .3), 400, (1., .7, .5))
    s.camera(lambda t: path(t, [(a, (2.4, -11.5, .9)), (b + .2, (.6, -10.2, 1.3))]), (0, 0, 1.05), 38, 2.6, focus=(0, -.3, 1.0))

def tickbox(s, x, mat, k=1.5): e = s.empty(loc=(x, 0, k / 2)); s.frame(k, k, .34, .20, .13, mat, .03, e); return e
def tick(s, parent, t0, m):
    o = s.curve([[(-.46, .02), (-.30, .18), (-.10, -.05), (.52, .72), (.70, .56), (-.09, -.36)]], .22, .035, m, parent)
    s.move(o, lambda t: dict(loc=(0, -.05 - 2.4 * (1 - out(t, t0, .2, 2)), -.05 + .5 * (1 - out(t, t0, .2, 2))), rot=Ry(18 * math.exp(-max(0, t - t0) * 9) * math.cos(max(0, t - t0) * 30)), scale=lerp(1.7, 1, spring(t, t0, .28, .55)) if t > t0 else .001)); return o
@scene
def yes(s, a, b):
    s.floor(0, rough=.14); studio(s, 1.1, 1.4, 1.3, 1.); at = [W("16", "account"), W("16", "lockin") if False else S("16") + .0, 0]; ts = [W("16", "account") + .1, W("16", "No", 1) + .35, W("16", "kept")]
    s.area((0, -7, 3), (0, 0, .8), (7, 1), 260, (1., .6, .42))
    for i, x in enumerate((-3.6, 0, 3.6)):
        e = tickbox(s, x, s.red()); tick(s, e, ts[i], s.mat("tickgold", (1., .48, .10), .24, .85, glow=.5, glow_color=(1., .40, .06))); s.mark(f"yes{i}", (x, -.3, -.02))
        s.area((x, -2.2, 3.4), (x, 0, .6), (.8, .8), 200, (1., .5, .15), f=lambda t, i=i: math.exp(-max(0, t - ts[i]) * 2.2) + .25 if t > ts[i] else 0)
    s.camera(lambda t: path(t, [(a, (-4.2, -7.2, 1.5)), (ts[1], (-1.4, -8.6, 1.7)), (b + .2, (1.0, -11.4, 1.9))]), lambda t: path(t, [(a, (-2.7, 0, .75)), (ts[1], (-.8, 0, .74)), (b + .2, (.05, 0, .70))]), 38, 2.2, focus=lambda t: path(t, [(ts[0], (-3.6, -.2, .7)), (ts[1], (0, -.2, .7)), (ts[2], (3.6, -.2, .7))]))
@scene
def no(s, a, b):
    s.floor(0, rough=.14); ts = [W("18", "iPhone"), W("18", "encrypted"), W("18", "write")]; h = W("17", "honest")
    s.area((-5, 7, 4), (0, 0, .6), (2, 5), 900, (1., .05, .045)); s.area((0, .8, 7), (0, 0, 0), (9, .4), 300, (1., .5, .4))
    r = random.Random(2)
    for i, x in enumerate((-3.6, 0, 3.6)):
        e = tickbox(s, x, s.mat("dull", (.15, .018, .022), .38, coat=.6)); s.mark(f"no{i}", (x, -.3, -.02))
        k = s.frame(1.27, 1.27, .05, .10, .02, s.lit(name="empty"), .004, e); k.location.y = -.16; s.move(k, lambda t, i=i: dict(color=glow(RED, 3.2 * out(t, ts[i], .08) * (1 if t > ts[i] + .30 or math.sin((t - ts[i]) * 55) > -.3 else .25))))
        s.area((x, -2.4, 4), (x, 0, .3), (.7, .7), 170, (1., .32, .25), spread=1.2, f=lambda t, i=i: out(t, ts[i], .1) * (.6 + .4 * math.exp(-max(0, t - ts[i]) * 1.5)))
    s.camera(lambda t: path(t, [(a, (4.8, -9.4, 1.1)), (ts[0], (.4, -9.6, 1.35)), (b + .2, (-1.2, -11.8, 2.0))]), lambda t: path(t, [(a, (.8, 0, .8)), (ts[0], (-.3, 0, .74)), (b + .2, (0, 0, .70))]), 38, 2.0, focus=lambda t: path(t, [(a, (0, -.2, .7)), (ts[0], (-3.6, -.2, .7)), (ts[1], (0, -.2, .7)), (ts[2], (3.6, -.2, .7))]))

# ── thousands, and none ─────────────────────────────────────
@scene
def plugins(s, a, b):
    s.floor(0, rough=.15); studio(s, 1.1, 1.3, 1.1, 1.); th = W("19", "Obsidian"); none = W("19", "none"); r = random.Random(9); rest = []
    # A heap: slots of a cone, filled from the floor up.
    d = .255
    for L in range(14):
        R = 2.75 - .20 * L; n = int(R / d) + 1
        for i in range(-n, n + 1):
            for j in range(-n, n + 1):
                x, y = (i + .5 * (L % 2)) * d, (j + .5 * (L % 2)) * d
                if x * x + y * y < R * R and (x * x + y * y > (R - .62) ** 2 or L > 11): rest.append((x + r.uniform(-.05, .05), y + r.uniform(-.05, .05), .11 + .205 * L))
    ms = [s.red(), s.mat("cube2", (.10, .008, .012), .25, coat=1.), s.iron(), s.mat("cube3", (.62, .02, .02), .3, coat=.8)]
    for i, p in enumerate(rest):
        o = s.prim("cube", ms[r.randrange(4)], key="p"); q0 = Quaternion((r.uniform(-1, 1), r.uniform(-1, 1), r.uniform(-1, 1)), r.uniform(0, .5)); t0 = th + (i / len(rest)) * (W("19", "plugins") + .25 - th) + r.uniform(-.04, .04) - .35; ax = Vector((r.uniform(-1, 1), r.uniform(-1, 1), r.uniform(-1, 1))); X = -2.7
        def pose(t, p=p, q0=q0, t0=t0, ax=ax):
            u = into(t, t0, .42, 2); return dict(loc=(X + p[0] * lerp(.55, 1, u), p[1] * lerp(.55, 1, u), p[2] + 6.5 * (1 - u)), rot=Quaternion(ax, 5 * (1 - u)) @ q0, scale=.21 if t > t0 else .001)
        s.move(o, pose)
    c = s.prim("rod", s.dark(), seg=96); c.location = (3.3, 0, 0); c.scale = (1.05, 1.05, .34); c = s.prim("rod", s.mat("plinth", (.10, .012, .014), .5), seg=96, key="g"); c.location = (3.3, 0, .34); c.scale = (1.0, 1.0, .03)
    o = text(s, "0", 1.7, .34, s.mat("hotgold", (1., .48, .10), .26, .9, glow=.22, glow_color=(1., .40, .06))); s.move(o, lambda t: dict(loc=(3.3, 0, .38 + 2.8 * (1 - out(t, none - .2, .22, 2))), scale=1 if t > none - .21 else .001, rot=Rz(-12 + 10 * (t - none))))
    s.area((3.3, -1.2, 5), (3.3, 0, .8), (.8, .8), 210, (1., .62, .35), spread=.8, f=lambda t: out(t, W("19", "I") - .05, .15)); s.mark("many", (-2.7, -.3, 3.15)); s.mark("zero", (3.3, -1.1, -.05))
    s.camera(lambda t: path(t, [(a, (-4.2, -8.6, 1.5)), (W("19", "I"), (-1.6, -9.8, 2.6)), (b + .3, (1.6, -10.0, 2.3))]), lambda t: path(t, [(a, (-2.2, 0, 1.3)), (W("19", "I"), (-.6, 0, 1.35)), (b, (.5, 0, 1.25))]), 38, 2.2, focus=lambda t: path(t, [(a, (-2.7, -1.6, 1)), (none - .3, (-2.0, -1.4, 1)), (none + .2, (3.3, -.3, 1))]))

# ── the ball of wool, and the graph ─────────────────────────
class Web:
    """Three hundred notes and their links: first as everyone draws them, then in an order that answers something."""
    N = 300
    def __init__(self):
        r = random.Random(12); g = np.random.default_rng(12); hub = g.normal(size=(9, 3)); hub *= (2.0 / np.linalg.norm(hub, axis=1))[:, None]; hub[0] = 0
        c = [r.randrange(9) for _ in range(self.N)]; p = hub[c] + g.normal(size=(self.N, 3)) * .85; self.ball = p * (3.1 / np.quantile(np.linalg.norm(p, axis=1), .97)); self.links = set()
        for i in range(self.N):
            near = np.argsort(np.linalg.norm(self.ball - self.ball[i], axis=1))[1:7]
            for j in r.sample(list(near), 2): self.links.add((min(i, int(j)), max(i, int(j))))
        for _ in range(150): i, j = r.sample(range(self.N), 2); self.links.add((min(i, j), max(i, j)))
        self.size = [.030 + .075 * r.random() ** 4 for _ in range(self.N)]; self.me = int(np.argmin(np.linalg.norm(self.ball - np.array([.5, -1.6, .5]), axis=1))); self.r = r
        near = [int(i) for i in np.argsort(np.linalg.norm(self.ball - self.ball[self.me], axis=1))[1:]]
        self.before, self.after, self.loose = near[2:14:4] + [near[20]], near[3:15:4] + [near[25]], [near[40], near[60]]
        self.links = {l for l in self.links if self.me not in l} | {(min(self.me, i), max(self.me, i)) for i in self.before + self.after}
        self.picked = {self.me: 0, **{i: k for k, i in enumerate(self.before + self.after + self.loose)}}; self.links = sorted(self.links)
CARD = {"me": "Lisbon", "before": ["Letter from Mona", "Books to read", "Trip costs", "Old photographs"], "after": ["Packing", "Pastry list", "Trains I have loved", "Call with Omar"], "loose": ["Lentil soup", "Piano lesson"]}

def graph(s, a, b, untie, calm):
    """`untie`: when the thread is pulled, or None. `calm`: when the rest falls into rows, or None."""
    w = Web(); C = Vector((0, 0, 3.4)); led, came, forgot = W("24", "led"), W("24", "next"), W("24", "forgot"); T = untie or 1e9; K = calm or 1e9
    spin = lambda t: Rz(9 * (t - S("20"))) @ Rx(6 * math.sin(t * .4))
    node = s.lit((.10, .004, .006), .3, name="node"); wire = s.lit((.02, .001, .001), .5, name="wire"); held = {}
    def lane(kind, k): return {"before": Vector((-3.45, -3.2, 5.10 - 1.02 * k)), "after": Vector((3.45, -3.2, 5.10 - 1.02 * k)), "loose": Vector((-1.15 + 2.3 * k, -3.6, .95)), "me": Vector((0, -3.6, 3.55))}[kind]
    kind = {w.me: ("me", 0, T)}; kind |= {i: ("before", k, led - .10 + .10 * k) for k, i in enumerate(w.before)} | {i: ("after", k, came - .12 + .10 * k) for k, i in enumerate(w.after)} | {i: ("loose", k, forgot - .1 + .16 * k) for k, i in enumerate(w.loose)}
    rows = {}; rest = [i for i in range(w.N) if i not in kind]; rest.sort(key=lambda i: w.ball[i][0])
    for n, i in enumerate(rest): c = n // 9; rows[i] = Vector(((c - 15.5) * .66, 3.6 + .0 * c, .55 + .62 * (n % 9)))
    cache = {}
    def P(i, t):
        if (i, t) in cache: return cache[i, t]
        p = spin(t) @ Vector(w.ball[i]) + C + Vector((math.sin(t * .7 + i), math.cos(t * .6 + i * 1.3), math.sin(t * .8 + i * 2.1))) * .035
        if i in kind:
            n, k, t0 = kind[i]; u = spring(t, t0, .95, .82)
            if n == "me" and u == 0: pass
            p = p.lerp(lane(n, k) + Vector((0, 0, .02 * math.sin(t * 1.4 + i))), u)
        else:
            u = sm(t, T + .05, T + 1.3); p = p + Vector((0, 4.2, .2)) * u; v = spring(t, K + .012 * abs(rows[i].x) * 6, .95, .9); p = p.lerp(rows[i], v)
        cache[i, t] = p; return p
    dim = lambda t: lerp(1, .20, sm(t, T, T + .5)) + .28 * sm(t, K, K + .8)
    for i in range(w.N):
        o = s.prim("ball", node, seg=24)
        if i in kind:
            n, k, t0 = kind[i]; c = GOLD if n != "loose" else PALE
            s.move(o, lambda t, i=i, t0=t0, c=c: dict(loc=P(i, t), scale=lerp(w.size[i], .11, out(t, t0, .3)) * (1 - .999 * sm(t, t0 + .28, t0 + .42)), color=glow(mix(RED, c, out(t, t0, .12)), lerp(2.6 * dim(t), 7, out(t, t0, .12)))))
        else: s.move(o, lambda t, i=i: dict(loc=P(i, t), scale=lerp(w.size[i], .085, sm(t, K, K + .6)), color=glow(RED, (1.1 + 16 * w.size[i]) * dim(t))))
    for n, (i, j) in enumerate(w.links):
        o = s.prim("rod", wire, seg=8); mine = w.me in (i, j); other = j if i == w.me else i
        if mine:
            t0 = kind[other][2]
            def pose(t, i=i, j=j, other=other, t0=t0):
                A, B = P(w.me, t), P(other, t); u = out(t, t0, .3); d = -1 if kind[other][0] == "before" else 1; A = A + Vector((1.28 * d * sm(t, T + .3, T + .5), 0, 0)); B = B - Vector((1.12 * d * sm(t, t0 + .3, t0 + .5), 0, 0)); return dict(**rod(A, B, lerp(.008, .020, u)), color=glow(mix(RED, GOLD, max(u, out(t, T, .2))), lerp(1., 5., u)))
        else: pose = lambda t, i=i, j=j: dict(**rod(P(i, t), P(j, t), .0062 * (1 - .6 * sm(t, K, K + .8))), color=glow(RED, .75 * dim(t) * (1 - .55 * sm(t, K, K + .8))))
        s.move(o, pose)
    if untie:
        for i, (n, k, t0) in kind.items():
            big = n == "me"; W_, H_ = (2.5, 1.5) if big else (2.2, .72); e = s.empty(); s.move(e, lambda t, i=i, t0=t0: dict(loc=P(i, t) + Vector((0, -.02, 0)), scale=max(.001, spring(t, t0 + .28, .42, .72)), rot=Rz(0)))
            s.slab(W_, H_, .09, .13, s.mat("card", (.040, .004, .007), .55), .02, e); f = s.frame(W_ + .02, H_ + .02, .10, .14, .03, s.lit(name="cardrim"), .008, e); later = forgot + .75
            s.move(f, lambda t, n=n: dict(color=glow(GOLD if n != "loose" else mix(RED, GOLD, out(t, later, .3)), 3.2 if n != "loose" else 2.6)))
            words = CARD["me"] if big else CARD[n][k]; l = text(s, words, .44 if big else .235, .025, s.pale(1.5), e); l.location = (0, -.058, .22 if big else -.07)
            if big:
                for r, q in enumerate((1.9, 1.6)): _bar(s, e, -.95 + q / 2, -.12 - .22 * r, q, s.pale(.35))
        # What was never linked: dashes that offer, then a line that holds.
        for i in w.loose:
            for d in range(9):
                o = s.prim("rod", s.lit(name="dash"), seg=12)
                def pose(t, i=i, d=d):
                    A = P(w.me, t) + Vector((0, 0, -.78)); B = P(i, t) + Vector((0, 0, .40)); j = out(t, later, .35); t1 = forgot + .42 + .03 * d; u0, u1 = (d + .18 * (1 - j)) / 9, (d + 1 - .22 * (1 - j)) / 9; return dict(**rod(A.lerp(B, u0), A.lerp(B, u1), .020 if t > t1 else .0001), color=glow(GOLD, 5 + 5 * math.exp(-max(0, t - later) * 4) * (t > later)))
                s.move(o, pose)
    return P, w, kind

@scene
def wool(s, a, b):
    s.floor(0, rough=.13); studio(s, .5, .7, .5, 3.); graph(s, a, b, None, None); g = W("21", "gorgeous")
    s.camera(lambda t: path(t, [(a, (0, -10.6, 3.2)), (g, (2.4, -8.4, 3.9)), (W("21", "never"), (1.2, -3.6, 3.7)), (b + .3, (-.9, -1.9, 3.3))]), lambda t: path(t, [(a, (0, 0, 3.0)), (g, (0, 0, 3.3)), (b, (0, 1.5, 3.5))]), 36, lambda t: path(t, [(a, 2.4), (g, 1.8), (b, .9)]), focus=lambda t: path(t, [(a, (0, -1.5, 3.2)), (b, (0, 1.2, 3.4))]))
@scene
def linked(s, a, b):
    s.floor(0, rough=.14); studio(s, .8, 1.0, 1., 3.); P, w, k = graph(s, a, b, None, None); know = W("22", "knows"); at = Vector((-1.9, -4.6, 3.0))
    where = lambda t: dict(loc=(at.x, at.y - 2.2 * (1 - spring(t, a - .25, 1., .95)), at.z), rot=Rz(lerp(28, 14, sm(t, a - .3, b))))
    e = s.empty(); s.move(e, where); phone(s, "linked", lambda t: 4 + (t - a) * 34, 1.7, e, k=1.4)
    # Three rows of the page, each with a thread to the note it came from: trains, pastry, packing.
    for n, i in enumerate((w.after[2], w.after[1], w.after[0])):
        o = s.prim("rod", s.lit(name="link"), seg=16); t0 = know - .1 + .13 * n
        def pose(t, i=i, n=n, t0=t0): q = where(t); A = Vector(q["loc"]) + q["rot"] @ Vector((.80, -.08, .06 - .33 * n)); u = out(t, t0, .5); return dict(**rod(A, A.lerp(P(i, t), max(u, .001)), .016 if u > .01 else .0001), color=glow(GOLD, 5 * u))
        s.move(o, pose); q = s.prim("ball", s.lit(name="link"), seg=24); s.move(q, lambda t, i=i, t0=t0: dict(loc=P(i, t), scale=max(.001, .15 * spring(t, t0 + .35, .4, .6)), color=glow(GOLD, 7)))
    s.mark("rows", lambda t: e.matrix_world @ Vector((-.85, -.1, -.35)))
    s.camera(lambda t: path(t, [(a, (-1.2, -11.6, 3.0)), (b + .2, (.6, -12.6, 3.3))]), lambda t: path(t, [(a, (-.6, -4, 2.95)), (b, (-.1, -4, 3.0))]), 38, 2.0, focus=lambda t: path(t, [(know, (-1.9, -4.7, 3)), (know + .7, (.2, -2.6, 3))]))
@scene
def web(s, a, b):
    s.floor(0, rough=.15); studio(s, .7, .7, .8, 3.); s.area((0, -9, 6.5), (0, -3, 3), (8, 1), 260, (1., .5, .38)); pull = W("23", "pull"); P, w, k = graph(s, a, b, pull, None); led = W("24", "led")
    s.camera(lambda t: path(t, [(a, (-1.5, -9.4, 3.0)), (pull, (-.6, -8.8, 3.5)), (led, (-.8, -15.4, 3.35)), (b + .3, (.5, -15.8, 3.15))]), lambda t: path(t, [(a, (.2, 0, 3.3)), (pull, (.2, -1.0, 3.6)), (led, (0, -3, 3.05)), (b, (0, -3, 3.0))]), 40, lambda t: path(t, [(a, 1.8), (pull, 1.6), (led, 2.4)]), focus=lambda t: path(t, [(a, tuple(P(w.me, a))), (pull, tuple(P(w.me, pull))), (led, (0, -3.6, 3.3))]))
@scene
def end(s, a, b):
    s.floor(0, rough=.13); studio(s, .7, .9, .9, 3.); s.area((0, -10, 6.5), (0, -3, 3), (8, 1), 300, (1., .5, .38)); P, w, k = graph(s, a, b, W("23", "pull"), W("25", "use") - .25); nx = W("26", "next") - .12
    g, _ = s.letters("Sheaf", 2.5, .5, s.lit((.42, .006, .010), .26, name="sheaf", coat=1.)); s.area((-5, -16, 5), (0, -8, 1), (3, 2), 520, (1., .5, .4), f=lambda t: sm(t, nx - .3, nx + .2))
    for i, (o, at) in enumerate(g): s.move(o, lambda t, at=at, i=i: dict(loc=(at.x, -8.2, .03 - 2.4 * (1 - spring(t, nx + .05 * i, .6, .75))), color=glow(RED, .35 * sm(t, nx, nx + .4)), scale=1 if t > nx - .02 else .001))
    s.mark("sheaf", (0, -8.7, 0)); s.mark("me", lambda t: P(w.me, t) + Vector((0, 0, 1.0)))
    s.camera(lambda t: path(t, [(a, (.5, -15.8, 3.15)), (W("25", "Finally"), (-1.6, -16.8, 4.4)), (nx + .7, (-.3, -19.0, 6.9)), (b + .3, (.5, -19.8, 7.1))]), lambda t: path(t, [(a, (0, -3, 3.0)), (W("25", "Finally"), (0, -2, 2.6)), (nx + .7, (0, -5, 1.9)), (b, (0, -5, 1.85))]), lambda t: path(t, [(nx - .1, 40), (nx + .8, 35)]), lambda t: path(t, [(a, 2.4), (nx, 2.8), (nx + .6, 4.5)]), focus=lambda t: path(t, [(a, (0, -3.6, 3)), (nx - .2, (0, -3.6, 3)), (nx + .5, (0, -8.4, 1))]))
