"""Puts the chosen takes in a row: narration.flac, and timeline.json with the time of every word.

    python narrate.py <folder of takes and align.json>

A take is NN_S.wav: line NN, seed S. `align.json` is what faster-whisper heard, word by word. The words written here are
the ones in `script.json`, so a word it spelled its own way still has the script's name.
"""
import json, pathlib, sys
import numpy as np, soundfile as sf
HERE = pathlib.Path(__file__).parent; SR = 24000
# (line, seed, the breath after it)
CUT = [("01", 1, .55), ("02", 4, 1.35), ("04", 4, .85), ("05", 3, .60), ("03", 1, 1.30), ("06", 3, .85), ("07", 1, .90), ("08", 1, .50), ("09", 4, 1.20), ("10", 4, .45), ("11", 1, .95), ("12", 1, 1.10),
       ("13", 3, .90), ("14", 4, 1.05), ("15", 0, 1.05), ("16", 2, .95), ("17", 4, .55), ("18", 0, .85), ("19", 3, 1.20), ("20", 3, .60), ("21", 1, 1.0), ("22", 2, .75), ("23", 2, 1.35), ("24", 4, 1.35), ("25", 2, 1.0), ("26", 1, 4.9)]
HEAD = 1.15
def n(s): return "".join(c for c in s.lower() if c.isalnum())
def words(script, heard):
    """The script's words with the times that were heard; a run that was heard differently shares its time by length."""
    import difflib
    a, b = script.split(), heard; m = difflib.SequenceMatcher(None, [n(x) for x in a], [n(x[0]) for x in b], False); r = []
    for op, i0, i1, j0, j1 in m.get_opcodes():
        if op == "equal": r += [[a[i0 + k], b[j0 + k][1], b[j0 + k][2]] for k in range(i1 - i0)]
        elif i1 > i0:
            t0 = b[j0][1] if j1 > j0 else (r[-1][2] if r else b[0][1]); t1 = b[j1 - 1][2] if j1 > j0 else (b[j0][1] if j0 < len(b) else t0 + .1); L = [len(x) + 1 for x in a[i0:i1]]; c = np.cumsum([0] + L) / sum(L)
            r += [[a[i0 + k], t0 + (t1 - t0) * c[k], t0 + (t1 - t0) * c[k + 1]] for k in range(i1 - i0)]
    return r
if __name__ == "__main__":
    src = pathlib.Path(sys.argv[1]); al = json.loads((src / "align.json").read_text()); script = json.loads((HERE / "script.json").read_text()); t = HEAD; parts = []; lines = []
    for k, seed, gap in CUT:
        take = al[k][seed]; x, sr = sf.read(src / "takes" / take["f"]); assert sr == SR; w = words(script[k], take["w"])
        e = np.abs(x); on = np.flatnonzero(np.convolve(e, np.ones(240) / 240, "same") > .008); i0, i1 = max(0, on[0] - 720), min(len(x), on[-1] + 2400); x = x[i0:i1].copy()
        x[:240] *= np.linspace(0, 1, 240); x[-1200:] *= np.linspace(1, 0, 1200) ** 2; v = x[np.abs(x) > .02]; x *= .13 / np.sqrt((v ** 2).mean()); off = t - i0 / SR
        W = [[a, round(b + off, 3), round(c + off, 3)] for a, b, c in w]; W[0][1] = max(W[0][1], round(t + .02, 3)); lines.append(dict(n=k, text=script[k], start=round(t + .03, 3), end=round(t + len(x) / SR - .06, 3), words=W)); parts.append((t, x)); t += len(x) / SR + gap
    total = round(t, 3); y = np.zeros(int(total * SR) + 1)
    for at, x in parts: i = int(at * SR); y[i:i + len(x)] += x
    sf.write(HERE / "narration.flac", y, SR, subtype="PCM_16"); (HERE / "timeline.json").write_text(json.dumps(dict(total=total, lines=lines), indent=1)); print(total)
    for l in lines: print(l["n"], l["start"], l["end"], " ".join(f"{a}@{b:.2f}" for a, b, c in l["words"]))
