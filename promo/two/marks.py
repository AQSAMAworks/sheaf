"""Where the things that words hang on are in the picture, for every fourth frame: marks.py [scene ...] writes marks.json."""
import json, pathlib, sys
HERE = pathlib.Path(__file__).parent; sys.path.insert(0, str(HERE))
import bpy, scenes, stage
from cues import CUTS
at = HERE / "marks.json"; old = json.loads(at.read_text()) if at.exists() else {}
for n in sys.argv[1:] or ["open", "tunnel", "merge", "folder", "yes", "no", "plugins"]:
    a, b = CUTS[n]; s = scenes.build(n); fr = list(range(a, b + 4, 4)); s.bake(fr); res = {k: [] for k in s.marks}
    for f in fr:
        s.scene.frame_set(f)
        for k, v in s.project(f / stage.FPS).items(): res[k].append([round(q, 4) for q in v[:2]] if v else None)
    old[n] = dict(first=a, step=4, at=res); print(n, len(fr), {k: (v[0], v[-1]) for k, v in res.items()})
at.write_text(json.dumps(old, separators=(",", ":")))
