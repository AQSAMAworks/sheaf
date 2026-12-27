"""When each word of the narration is said, and where the film cuts."""
import json, pathlib
HERE = pathlib.Path(__file__).parent
_t = json.loads((HERE / "timeline.json").read_text()); LINES = {l["n"]: l for l in _t["lines"]}; TOTAL = _t["total"]
def _n(s): return "".join(c for c in s.lower() if c.isalnum())
def S(n): return LINES[n]["start"]
def E(n): return LINES[n]["end"]
def W(n, word, nth=0):
    """When `word` of line `n` starts."""
    m = [w for w in LINES[n]["words"] if _n(w[0]) == _n(word)]
    if len(m) <= nth: raise KeyError(f"line {n} has no {word!r}: {[w[0] for w in LINES[n]['words']]}")
    return m[nth][1]
f = lambda t: round(t * 60)
# scene: the first cut is at 0; every other scene starts a little before the line it belongs to.
_order = [("open", None), ("pair", "05"), ("tree", "03"), ("line", "06"), ("tunnel", "07"), ("merge", "08"), ("folder", "10"), ("arabic", "12"), ("thumb", "13"),
          ("pace", "14"), ("better", "15"), ("yes", "16"), ("no", "17"), ("plugins", "19"), ("wool", "20"), ("linked", "22"), ("web", "23"), ("end", "25")]
_at = [0 if l is None else f(S(l) - .16) for _, l in _order] + [f(TOTAL)]
CUTS = {n: (_at[i], _at[i + 1]) for i, (n, _) in enumerate(_order)}
