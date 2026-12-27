"""Renders the whole film on one GPU: farm.py <folder> [--step 2] [--workers 2] [--spp 24] [--only a,b]

Scenes are cut into short runs that a few Blender processes take in turn, since one alone leaves the GPU waiting. Frames
that exist are left alone, so it can be stopped and started. As soon as a scene is whole it is graded into
<folder>/<scene>-<step>.mp4, 4:4:4 and 10 bit, which is all that has to leave the machine.
"""
import argparse, json, pathlib, queue, subprocess, sys, threading, time
HERE = pathlib.Path(__file__).parent; sys.path.insert(0, str(HERE))
from cues import CUTS
a = argparse.ArgumentParser(); a.add_argument("out"); a.add_argument("--step", type=int, default=2); a.add_argument("--workers", type=int, default=2); a.add_argument("--spp", default="24"); a.add_argument("--size", default="1920x1080"); a.add_argument("--run", type=int, default=120); a.add_argument("--full", default="open,pair,arabic,thumb,linked", help="scenes whose small print needs every pixel; the rest are drawn at 1600x900"); a.add_argument("--only")
a = a.parse_args(); out = pathlib.Path(a.out); todo = queue.Queue(); names = a.only.split(",") if a.only else list(CUTS); left = {}; lock = threading.Lock(); graded = queue.Queue()
for n in names:
    f, e = CUTS[n]; f += f % a.step; runs = [(n, i, min(e, i + a.run)) for i in range(f, e, a.run)]; left[n] = len(runs)
    for r in runs: todo.put(r)
def work():
    while True:
        try: n, f, e = todo.get_nowait()
        except queue.Empty: return
        for _ in range(3):
            t = time.time(); r = subprocess.run([sys.executable, str(HERE / "render.py"), n, str(f), str(e), str(out / n), "--step", str(a.step), "--spp", a.spp, "--size", a.size if n in a.full.split(",") else "1600x900", "--gpu", "--blur", ".9"], capture_output=True, text=True)
            k = len(range(f, e, a.step)); done = sum((out / n / f"{i:05d}.exr").exists() for i in range(f, e, a.step)); print(f"{n} {f}-{e} {done}/{k} {(time.time() - t) / k:.2f}s a frame", flush=True)
            if done == k: break
            print(r.stdout[-600:], r.stderr[-600:], flush=True)
        with lock:
            left[n] -= 1
            if not left[n]: graded.put(n)
W = [threading.Thread(target=work) for _ in range(a.workers)]; [w.start() for w in W]
for _ in names:
    n = graded.get(); r = subprocess.run([sys.executable, str(HERE / "grade.py"), "--film", str(out / n), str(a.step), str(out / f"{n}-{a.step}.mp4")], capture_output=True, text=True); print("graded", n, r.stdout[-200:], r.stderr[-300:], flush=True)
print("ALL DONE", flush=True)
