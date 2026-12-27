"""Whether a film flashes in a way that may harm someone with photosensitive epilepsy: flash.py <film.mp4> [...]

After WCAG 2.3.1: a flash is two opposing changes of a tenth of full light, or of a strong red. It prints how much of the
picture flashes more than three times in the worst second, which should stay under a quarter. Every point is counted by
itself, so small things that move count too: a little over a quarter asks for a look, and is not yet a fault.
"""
import subprocess, sys
import numpy as np
W, H = 192, 108
def linear(c): return np.where(c <= .04045, c / 12.92, ((c + .055) / 1.055) ** 2.4)
def light(c): return c @ [.2126, .7152, .0722]
def red(c): return np.maximum(0, c[..., 0] - c[..., 1] - c[..., 2]) * 320 * (c[..., 0] >= .8 * (c.sum(-1) + 1e-6))
for film in sys.argv[1:]:
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", film, "-vf", f"fps=60,scale={W}:{H}:flags=area", "-pix_fmt", "rgb24", "-f", "rawvideo", "-"], stdout=subprocess.PIPE, check=True).stdout
    v = np.frombuffer(raw, np.uint8).reshape(-1, H, W, 3)
    for name, of, step, dark in (("light", light, .1, .8), ("red", red, 20, 1e9)):
        changes = np.zeros((len(v) + 1, H, W), np.int32); way = np.zeros((H, W), int); low = high = of(linear(v[0] / 255.))
        for i in range(1, len(v)):
            x = of(linear(v[i] / 255.)); high = np.maximum(high, x); low = np.minimum(low, x)
            up = (way <= 0) & (x - low >= step) & (low < dark); down = (way >= 0) & ~up & (high - x >= step) & (x < dark)
            changes[i + 1] = up | down; way[up] = 1; way[down] = -1; high = np.where(up, x, high); low = np.where(down, x, low)
        total = np.cumsum(changes, 0); worst = max((((total[min(len(v), i + 60)] - total[i]) > 6).mean(), i) for i in range(0, max(1, len(v) - 59), 3))
        print(f"{film}: {name}: {worst[0]:.0%} of the picture, from {worst[1] / 60:.1f} s")
