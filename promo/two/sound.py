"""The second film's score, effects and mix: sound.py <bloodshot checkout> <out.wav>

It plays the first film's instruments, read from ../sound/music.py down to where that film's own music begins. Every cue
is a word of the narration or the moment something lands in scenes.py.
"""
import pathlib, sys
from cues import CUTS, E as End, LINES, S, TOTAL, W as At
HERE = pathlib.Path(__file__).parent; _m = HERE.parent / "sound" / "music.py"; _s = _m.read_text().split("# ---------- act one")[0]; assert "DUR=67.6" in _s
exec(compile(_s.replace("DUR=67.6", f"DUR={TOTAL}").replace("__file__", "_m"), str(_m), "exec")); HERE = pathlib.Path(__file__).parent
cut = {n: (a / 60, b / 60) for n, (a, b) in CUTS.items()}; C = lambda n: cut[n][0]
def drone(a, b, n, g, c0, c1):
    t = T(b - a); x = np.stack([saw(m(n), t, -.003) + saw(m(n + 12), t, .002) * .4 + saw(m(n + 7), t, .001) * .25, saw(m(n), t, .003) + saw(m(n + 12), t, -.002) * .4 + saw(m(n + 7), t, -.001) * .25], 1) * .3
    k = np.linspace(0, 1, len(t))[:, None]; x = lp(x, c0) * (1 - k) + lp(x, c1) * k; put(music, x * (np.minimum(1, t / .6) * np.clip((b - a - t) / .25, 0, 1) * (.8 + .2 * np.sin(2 * np.pi * .6 * t)))[:, None], a, g, 0, .15)
def hit(at, g=1., d=1.6): put(fx, boom(d), at, .8 * g, 0, .3); put(fx, W["shutter"], at, .45 * g, 0, .2)
def knock(at, r=.7, g=.9, pan=0): put(fx, pitch(W["thock"], r), at, g, pan, .15)
def ring(at, n, g=.28, d=.6, pan=0.): put(fx, bell(n, d), at, g, pan, .5)
def go(at, g=.5, d=.45): put(fx, whoosh(d), at - d + .04, g, 0, .1)
def fall(d, n0, n1): t = T(d); f = m(n0) * 2 ** ((n1 - n0) / 12 * (t / d) ** .7); return lp((2 * ((np.cumsum(f) / SR) % 1) - 1) * .4, 1500) * np.minimum(1, t / .02) * np.exp(-t / (d * .6)) * np.clip((d - t) / .05, 0, 1)

# ── the groove, and who plays when ──────────────────────────
hatch = At("02", "open"); eight = At("07", "eight"); weave = At("09", "weaves") - .18; con = At("09", "conflict"); find = At("12", "finds"); one = End("14") - .35; pull = At("23", "pull"); use = At("25", "use") - .25; nxt = At("26", "next") - .12
D0 = hatch; b = 60 / 111.7; bar = 4 * b; prog = [(34, [58, 62, 65, 69]), (29, [57, 60, 65, 69]), (36, [55, 60, 64, 67]), (38, [57, 62, 65, 69])]
PLAY = [(hatch, (.75, .5, .7, .7, .8)), (C("pair"), (1, 1, .9, .9, 1)), (C("tree"), (0, .3, .8, .8, .3)), (C("line"), (0, .6, 0, .35, .4)), (At("06", "one"), (1, 1, .8, .8, 1)), (C("tunnel"), (1, 1, 1, 0, 1)), (eight - .1, (0,) * 5), (C("merge"), (.8, .6, .4, .5, .8)), (con - .1, (0, 0, 0, 0, .0)), (weave, (1, 1, 1, 1, 1)),
        (C("arabic"), (0, 0, 0, 0, 0)), (C("thumb"), (1, 1, .8, .9, 1)), (C("pace"), (0,) * 5), (C("yes"), (1, 1, 1, 1, 1)), (At("16", "Yes") - .05, (0, 0, 0, .6, 0)), (C("no"), (0,) * 5), (pull + 1.3, (0, .5, .8, .7, .3)), (C("end"), (1, 1, 1, 1, 1)), (nxt - .5, (0,) * 5)]
def lvl(at): return next((v for t0, v in reversed(PLAY) if at >= t0 - .001), (0,) * 5)
KS = []; mu = np.zeros((N, 2)); dr = np.zeros((N, 2)); arp = np.zeros((N, 2))
for i in range(int((nxt - D0) / bar) + 1):
    s = D0 + i * bar; root, ch = prog[i % 4]
    for q in range(16):
        at = s + q * b / 4; K, H, A, P_, Bs = lvl(at)
        if q % 4 == 0 and K: KS.append(at); put(dr, kick(), at, .92 * K)
        if q in (4, 12) and K > .9: put(dr, clap(), at, .28)
        if H: put(dr, hat(.05 if q % 4 == 2 else .018), at, (.10 if q % 4 == 2 else .042) * H, .25 * (-1) ** q)
        if Bs and q % 4: put(mu, bass(root, b / 4 * .92, 520), at, .55 * Bs)
        if A: put(arp, pluck(ch[[0, 2, 1, 3, 2, 0, 3, 1][q % 8]] + (12 if (q // 4) % 2 else 0), .12, 2200 + 2600 * at / TOTAL), at, .48 * A, .55 * (-1) ** q)
        if q % 4 == 0 and P_: put(mu, pad([root + 12] + ch, b * 1.02, 1500 + 2200 * at / TOTAL, .012, .03, .008), at, .80 * P_)
g = np.ones(N)
for k in KS: i = int(k * SR); t = T(.30); n = min(len(t), N - i); g[i:i + n] = np.minimum(g[i:i + n], (1 - .72 * np.exp(-t / .09))[:n])
mu *= g[:, None]; arp *= (.45 + .55 * g)[:, None]; d = int(b * .75 * SR); dl = np.zeros_like(arp)
for k in (1, 2, 3): dl[d * k:] += arp[:-d * k][:, ::(-1 if k % 2 else 1)] * .42 ** k
music += mu * .95 + dr * .9 + arp * .9 + dl * .55; wet += arp * .35 + mu * .12

# ── the shots ───────────────────────────────────────────────
for n in ("pair", "tree", "merge", "folder", "thumb", "plugins", "linked"): go(C(n), .42); put(fx, W["swoosh"], C(n) - .10, .32, 0, .1)
# open: a heart, then the phone comes apart, and each layer wakes
drone(0, hatch, 26, .5, 150, 520)
for k in range(5): at = .30 + k * 60 / 72; put(music, heart(), at, .9); put(music, heart(), at + .23, .55)
put(fx, riser(1.1, 44), hatch - 1.1, .5); hit(hatch, 1.2, 2.4); go(hatch, .7, .6)
for k in range(5): knock(hatch + .10 + .07 * k, .55 + .12 * k, .9, -.6 + .3 * k)
for k in range(8): put(fx, W["click"], At("04", "Kotlin") + .02 + .05 * k, .42, -.5 + .1 * k)
t = T(1.6); whir = bp(rng.normal(size=len(t)), 240, 900) * (.6 + .4 * np.sign(np.sin(2 * np.pi * 17 * t))) * np.minimum(1, t / .1) * np.clip((1.6 - t) / .7, 0, 1); put(fx, whir, At("04", "Rust"), .42, 0, .1); knock(At("04", "Rust"), .5, 1.)
for k in range(5): knock(At("04", "SQLite") + .07 * k, .8 + .1 * k, .55, .4); ring(At("04", "SQLite") + .07 * k, 62 + [0, 3, 7, 10, 12][k], .20, .7, .4)
# pair: the lid
knock(C("pair") + .45, .6, .6, .3); ring(At("05", "phone,"), 74, .2, .5, -.4); ring(At("05", "laptop."), 81, .2, .5, .4)
# tree: blocks part, then the past stretches out behind them
gr = At("03", "tree")
for k in range(7): put(fx, W["click"], C("tree") - .15 + .05 * k, .3); knock(gr + .06 * k, 1. + .08 * k, .5, -.6 + .2 * k); ring(gr + .20 + .08 * k, [62, 65, 69, 72, 74, 77, 81][k], .16, .5, -.6 + .2 * k)
for k in range(9): ring(At("03", "remembers") + .10 * k, 86 - 2 * k, .22 * .86 ** k, .5, -.7 * (k / 8)); put(fx, W["swoosh"], At("03", "remembers") + .10 * k, .16 * .85 ** k, -.6 * k / 8, .3)
# line: something small falls a long way
key(C("line") + .25, .4); [key(C("line") + .4 + .09 * k, .3) for k in range(4)]; lo = At("06", "one"); put(fx, whoosh(lo - At("06", "letter"), True, 500, 5000), At("06", "letter"), .4); hit(lo, 1., 1.6); ring(lo, 86, .3, 1.); ring(lo + .02, 74, .26, 1.2); ring(At("06", "Just"), 81, .2, .6)
# tunnel: frames go by, faster than they can be counted, then one of them is looked at
a0 = C("tunnel"); put(fx, riser(eight - a0 - .1, 50), a0, .62); put(fx, whoosh(eight - a0 - .1, True, 200, 9000), a0, .5); at = a0
while at < eight - .25: put(fx, pitch(W["click"], 1.6), at, .13, .6 * np.sin(at * 9)); at += np.interp(at, [a0, a0 + .8, eight], [.14, .06, .05])
hit(eight, 1.25, 2.4); drone(eight, C("merge"), 26, .4, 300, 160); ring(At("07", "late."), 50, .35, 1.); [put(fx, pitch(W["click"], 1.9), eight + .5 + .25 * k, .12) for k in range(6)]
# merge: letters typed on two devices, a copy dropped on them, and the weave
for k in range(6): key(At("08", "sentence,") + .02 + .11 * k, .5); key(At("08", "sentence,") + .06 + .11 * k, .4)
t = T(.5); put(fx, bp(rng.normal(size=len(t)), 700, 4000) * (rng.random(len(t)) > .6) * np.exp(-t / .2), At("08", "no"), .22); [put(fx, lp(square(m(n), T(.2)) * np.exp(-T(.2) / .08), 1500), At("08", "signal.") + .11 * k, .45, 0, .3) for k, n in enumerate((69, 65, 58))]
go(con, .5, .3); hit(con, 1.1); put(music, pad([49, 50, 56], weave - con - .05, 900, .01, .05, .012), con, .7, 0, .2); knock(con, .4, 1.3)
go(weave, .6, .35)
for k in range(16): put(fx, W["thock"], weave + .012 * k + .36, .30, -.7 + 1.4 * k / 15); ring(weave + .05 * k, [62, 65, 69, 74, 77, 81, 86, 89][k % 8], .10, .4, -.7 + 1.4 * k / 15)
tog = At("09", "together."); put(fx, W["confirm"], tog, .6, 0, .3); ring(tog, 86, .25, 1.2)
# folder: sheets, from the left and the right, never the same side twice
ev = At("11", "Every"); knock(At("10", "folder.") - .05, .45, 1.1); ring(At("10", "Yours."), 74, .28, 1.); ring(At("10", "Yours."), 81, .2, 1.)
for i in range(12):
    at = (ev + .06 + .15 * i) if i > 1 else C("folder") + .30 + .1 * i; p = -.7 if i % 2 == 0 else .7; put(fx, W["swoosh"], at + .05, .24, p, .1); knock(at + .58, 1.15 if p < 0 else .95, .5, p)
# arabic: a hijaz on D; the marks land where the picture bounces them
a0 = C("arabic"); hj = [62, 63, 66, 67, 69, 70, 72, 74]; put(music, pad([38, 50, 57], cut["arabic"][1] - a0 + .1, 700, .5, .4), a0, .62, 0, .3); put(music, pad([62, 66, 69], cut["arabic"][1] - find, 2200, .05, .5), find, .5, 0, .4)
for k, n in enumerate([4, 3, 2, 3, 2, 1, 0, 1, 2, 1, 0]): put(music, pluck(hj[n], .32, 2600), a0 + .15 + k * .24, .62, .25 * (-1) ** k, .45)
for k, n in enumerate([4, 5, 4, 3, 4, 2, 3, 1, 2, 0]): put(music, pluck(hj[n] + 12, .30, 2600), At("12", "it") + k * .2, .42, .3 * (-1) ** k, .45)
lose = At("12", "Lose")
for i, H in ((2, 1.0), (5, 3.2), (7, 3.4)):
    x = lose + .036 * i + (2 * H / 11) ** .5; v = (2 * 11 * H) ** .5 * .42
    for q in range(4): put(fx, bell([93, 98, 101][i % 3], .12), x, .30 * .55 ** q, -.3 + .1 * i, .4); put(fx, pitch(W["thock"], 1.7), x, .5 * .55 ** q, -.3 + .1 * i); x += 2 * v / 11; v *= .42
hit(find, .8); [ring(find + .04 * k, n, .2, 1.4, -.5 + .25 * k) for k, n in enumerate((62, 66, 69, 74, 78))]; [key(At("12", "the", 1) + .02 + .16 * k, .3) for k in range(4)]
# thumb
bo = At("13", "bottom,"); knock(bo, .6, .9); ring(bo, 69, .25, .7)
for i in range(7): ring(At("13", "thumb") - .12 + .055 * i, [62, 65, 69, 72, 74, 77, 81][i], .18, .5, .6 - .15 * i)
# pace: clocks that disagree, until one number is set
a0 = C("pace"); r_ = np.random.default_rng(3)
for c in range(9):
    lag = r_.uniform(-.5, .5); at = a0 + .1 + .6 * (c % 3) / 3
    while at < one - .1: put(fx, pitch(W["click"], 1.1 + .1 * c), at + lag * .6 * (1 - ((at - a0) / (one - a0)) ** 2), .20, -.8 + .2 * c); at += .6
for k in range(21): at = a0 + (one - a0) * (.5 + .5 * (2 * (k + .5) / 21 - 1) ** 1) ; put(fx, pitch(W["click"], .8), at, .22)
drone(a0, one, 26, .4, 200, 700); hit(one, 1.1); [put(fx, W["thock"], one + .6 * k, .8, (-.5, .5)[k % 2], .2) for k in range(3)]; put(music, pad([38, 50, 57, 62], cut["pace"][1] - one, 1500, .01, .3), one, .7, 0, .3)
# better: seven letters, seven weights
q = At("15", "is"); drone(C("better"), cut["better"][1], 26, .4, 160, 420)
for i in range(7): knock(q + .10 + .045 * i, .45 + .03 * i, 1.2, -.6 + .2 * i); put(fx, boom(.5), q + .10 + .045 * i, .30)
ring(q + .42, 74, .3, 1.2, .5)
# yes, and the ticks
for k, at in enumerate((At("16", "account.") + .1, At("16", "No", 1) + .35, At("16", "kept."))): put(fx, W["confirm"], at, .75, -.5 + .5 * k, .2); knock(at, .8, .8, -.5 + .5 * k); ring(at, [74, 78, 81][k], .24, .8, -.5 + .5 * k)
hit(At("16", "Yes."), 1.); put(music, pad([38, 50, 57, 62, 66, 69], 1.9, 2300, .01, .8, .008), At("16", "Yes."), .8, 0, .5)
# no: the power goes, and three tubes light that nobody ticks
put(fx, fall(.8, 50, 26), C("no") - .10, .6, 0, .3); drone(C("no"), C("plugins"), 26, .42, 170, 300)
for at in (At("18", "iPhone"), At("18", "encrypted"), At("18", "write")):
    t = T(1.4); hum = np.tanh(3 * np.sin(2 * np.pi * 100 * t) + 1.5 * np.sin(2 * np.pi * 200 * t)) * .2 * np.exp(-t / .5); fl = np.where((t < .30) & (np.sin(t * 55) < -.3), .15, 1.); put(fx, lp(hum * fl, 2400), at, .6, 0, .2); put(fx, pitch(W["click"], .7), at, .6); knock(at, .4, .6)
for k in range(5): at = C("no") + .5 + 1.6 * k; put(music, heart(), at, .7); put(music, heart(), at + .23, .45)
# plugins: a load of boxes, then one zero
drone(C("plugins"), At("19", "none."), 26, .5, 300, 500); th, pl, none = At("19", "Obsidian"), At("19", "plugins.") + .25, At("19", "none.")
for k in range(150): u = k / 150; put(fx, pitch(W["thock"], rng.uniform(.8, 1.9)), th + u * (pl - th) + rng.uniform(0, .08), rng.uniform(.12, .32), rng.uniform(-.8, .1), .06)
put(fx, lp(rng.normal(size=int((pl - th) * SR)) * np.hanning(int((pl - th) * SR)), 300), th, .9); knock(none + .02, .7, 1.2, .5); ring(none + .02, 62, .4, 1.6, .5)
# wool: lovely, and then too much of it
a0, a1 = C("wool"), cut["wool"][1]; gor = At("21", "gorgeous."); put(music, pad([50, 57, 62, 65, 69], gor + .7 - a0, 1700, .6, .5), a0, .75, 0, .5); put(music, pad([49, 50, 56, 61, 62, 68], a1 - gor - .5, 2400, .8, .06, .014), gor + .5, .75, 0, .4); at = a0 + .3; k = 0
while at < a1 - .08: ring(at, [74, 77, 81, 86, 79, 73, 80, 75][k % 8] - 12 * (k % 3 == 0), float(np.interp(at, [a0, gor, a1], [.10, .13, .20])), .25, rng.uniform(-.9, .9)); at += float(np.interp(at, [a0, gor, a1], [.24, .16, .045])); k += 1
put(fx, riser(1.6, 49), a1 - 1.65, .5)
# linked: one breath, three threads
a0 = C("linked"); put(music, pad([53, 57, 60, 65], cut["linked"][1] - a0 + .5, 1500, .1, .5), a0, .75, 0, .5); put(music, bass(29, 1.6, 260), a0, .5); put(fx, boom(1.2), a0, .5, 0, .2)
for k in range(3): at = At("22", "knows") - .1 + .13 * k; put(fx, whoosh(.4, True, 600, 7000), at, .22, .2); ring(at + .38, [77, 81, 84][k], .30, 1., .1 + .2 * k)
# web: a thread is pulled, the wool lets go, and things find their place
t = T(1.3); put(fx, fall(1.2, 62, 86) * .5, pull - .05, .5, 0, .4); put(fx, pluck(50, .6, 4000), pull, 1.2, 0, .4); put(fx, whoosh(1.4, False, 300, 9000), pull + .05, .5, 0, .2); hit(pull + .28, .7); drone(C("web"), pull, 26, .4, 300, 200); put(music, pad([58, 62, 65, 69], 1.5, 1800, .3, .3), pull + .1, .6, 0, .4)
led, came, forgot = At("24", "led"), At("24", "next."), At("24", "forgot")
for k in range(4): ring(led + .15 + .10 * k, [74, 69, 65, 62][k], .30, .9, -.6); knock(led + .2 + .1 * k, 1.1, .4, -.6); ring(came + .15 + .10 * k, [65, 69, 74, 77][k], .30, .9, .6); knock(came + .2 + .1 * k, 1.1, .4, .6)
for k in range(2): ring(forgot + .2 + .16 * k, [80, 82][k], .24, .7, -.2 + .4 * k)
for k in range(9): put(fx, pitch(W["click"], 1.5), forgot + .42 + .03 * k, .2)
put(fx, W["confirm"], forgot + .75, .8, 0, .3); [ring(forgot + .75 + .03 * k, n, .22, 1.4) for k, n in enumerate((74, 78, 81))]
# end: everything into rows, then home
for k in range(16): put(fx, pitch(W["thock"], 1. + .04 * k), use + .035 * k, .26, -.8 + 1.6 * k / 15); 
go(use + .1, .5, .5); hit(At("25", "Finally."), .8); [ring(At("25", "Finally.") + .05 * k, n, .22, 1.3, -.4 + .27 * k) for k, n in enumerate((74, 78, 81, 86))]; put(fx, riser(1.0, 57), nxt - 1., .6); go(nxt, .7, .8)
hit(nxt, 1.4, 2.8); put(fx, pitch(W["thock"], .55), nxt, 1.2); [knock(nxt + .05 * k, .5 + .05 * k, .9, -.5 + .25 * k) for k in range(5)]; [ring(nxt + .05 + .055 * k, n, .27, 1.6, -.5 + .2 * k) for k, n in enumerate((74, 78, 81, 86, 90, 93))]
put(music, pad([38, 50, 57, 62, 66, 69], 1.4, 2600, .01, .25, .008), nxt, .95, 0, .4); put(music, pad([38, 50, 57, 62, 66, 69, 74], TOTAL - nxt - 1.3, 2300, .02, 2.2, .008), nxt + 1.2, .9, 0, .5); put(music, bass(26, 2.6, 240), nxt + 1.2, .55)
for k, n in enumerate((74, 78, 81, 86)): ring(nxt + 2.0 + .21 * k, n, .24, 1.4, -.3 + .2 * k)
put(fx, heart(), TOTAL - 1.4, .9); put(fx, heart(), TOTAL - 1.17, .55)

# The quiet shots have only a pad or a drone under them: bring those up to the rest.
lift = np.ones(N)
for n, k in (("tree", 1.9), ("tunnel", 1.3), ("pace", 1.8), ("no", 1.7), ("wool", 1.9), ("linked", 1.6), ("web", 1.6), ("arabic", 1.25)): lift[int(cut[n][0] * SR):int(cut[n][1] * SR)] = k
music *= uniform_filter1d(lift, int(.12 * SR))[:, None]

# ── room, voice, mix: as in the first film ──────────────────
t = T(2.4); ir = rng.normal(size=(len(t), 2)) * np.exp(-t / .55)[:, None] * np.minimum(1, t / .012)[:, None]; ir = hp(lp(ir, 5200), 220); ir /= np.sqrt((ir ** 2).sum(0)); rev = np.stack([fftconvolve(wet[:, c], ir[:, c])[:N] for c in (0, 1)], 1) * .55
from scipy.signal import resample_poly
from scipy.ndimage import minimum_filter1d
v, sr = sf.read(HERE / "narration.flac"); v = resample_poly(v, SR, sr)[:N]; v = np.pad(v, (0, N - len(v))); v = hp(v, 75); v = v + .18 * bp(v, 2500, 6000); v *= .178 / np.sqrt(np.mean(v[np.abs(v) > .02] ** 2))
near = np.clip(uniform_filter1d(maximum_filter1d(np.abs(v), int(.2 * SR)), int(.1 * SR)) / .1, 0, 1)[:, None]; music = music - bp(music, 300, 3400) * near * .45; fx = fx - bp(fx, 350, 3400) * near * .45
duck = np.clip(uniform_filter1d(maximum_filter1d(np.abs(v), int(.16 * SR)), int(.10 * SR)) / .10, 0, 1); room = fftconvolve(v, ir[:int(.5 * SR), 0])[:N] * .035
mus = music * (10 ** (-(9.5 * duck) / 20) * (1 + .30 * (1 - duck)))[:, None]; F = fx * (10 ** (-(7 * duck) / 20))[:, None]; R = rev * (10 ** (-(6 * duck) / 20))[:, None]; mix = .56 * mus + .60 * F + .60 * R + (v + room)[:, None]
f = np.ones(N); n = int(.6 * SR); f[-n:] = np.linspace(1, 0, n) ** 1.5; mix = hp(mix * f[:, None], 26)
def limit(x, c=.84):
    g = np.minimum(1, c / np.maximum(np.abs(x).max(1), 1e-9)); w = int(.004 * SR); g = minimum_filter1d(g, 2 * w + 1); r = np.exp(-1 / (.08 * SR)); g = np.minimum(g, 1 - lfilter([1 - r], [1, -r], 1 - g)); return x * uniform_filter1d(g, w)[:, None]
sf.write(sys.argv[2], limit(mix * .97).clip(-.86, .86), SR, subtype="PCM_24"); stems = {"voice": v, "music": .56 * mus, "effects": .6 * F}
for s_, (c0, c1) in cut.items(): i, j = int(c0 * SR), int(c1 * SR); db = lambda x: 20 * np.log10(np.sqrt(np.mean(x[i:j] ** 2)) + 1e-9); print(f"{s_:8s}", " ".join(f"{k} {db(x):6.1f}" for k, x in stems.items()), f" ducked {duck[i:j].mean():.2f}")
