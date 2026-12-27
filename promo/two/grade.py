"""Turns a linear picture into the film's: light that spills, one tone curve, dark corners and a little grain.

    python grade.py --film <folder of EXR> <step> <out.mp4>     every frame there is, as 4:4:4 10 bit video
    python grade.py a.exr b.exr ... sheet.png                    a contact sheet
"""
import pathlib, subprocess, sys
from concurrent.futures import ProcessPoolExecutor
import cv2, numpy as np
cv2.setNumThreads(2)

def spill(x, k):
    """A glow in five widths. What is brighter than white spills, and a little of everything does."""
    h, w = x.shape[:2]; m = x.max(2, keepdims=True); hot = x * np.clip((m - .55) / np.maximum(m, 1e-4), 0, 1); hot *= np.minimum(1, 5 / np.maximum(hot.max(2, keepdims=True), 1e-4)); acc = np.zeros_like(x); p = hot
    for i, g in enumerate((.30, .26, .20, .14, .10)):
        p = cv2.resize(p, (max(2, w >> (i + 1)), max(2, h >> (i + 1))), interpolation=cv2.INTER_AREA); b = cv2.GaussianBlur(p, (0, 0), 2.6 * w / 1920 * 1.0 + .6)
        acc += g * cv2.resize(b, (w, h), interpolation=cv2.INTER_CUBIC)
    return x + k * np.maximum(acc, 0)

_v = {}
def vignette(h, w):
    if (h, w) not in _v:
        y, x = np.mgrid[0:h, 0:w]; d = ((x / w - .5) * 1.15) ** 2 + ((y / h - .5) * .95) ** 2; _v[h, w] = np.clip(1.04 - 1.05 * d, 0, 1)[..., None].astype(np.float32)
    return _v[h, w]

def grade(x, seed=0, exposure=1.35, glow=.85):
    """Linear RGB in, display RGB out, 0 to 1. Colours keep their hue on the way up, and only the very bright go pale."""
    x = np.nan_to_num(x, posinf=50, neginf=0).clip(0, 200).astype(np.float32) * exposure; x = spill(x, glow) * vignette(*x.shape[:2])
    m = x.max(2, keepdims=True); t = np.where(m < .6, m, .6 + .4 * (1 - np.exp(-(m - .6) / .75))); y = x * (t / np.maximum(m, 1e-6)); hot = np.clip((m - 2.2) / 9, 0, .62); y = y + (t - y) * hot * np.array([1, .80, .70], np.float32)
    y = np.where(y <= .0031308, 12.92 * y, 1.055 * np.maximum(y, 1e-7) ** (1 / 2.4) - .055)
    g = np.random.default_rng(seed).normal(size=x.shape[:2] + (1,)).astype(np.float32); return np.clip(y + g * (.006 + .010 * y.mean(2, keepdims=True)), 0, 1)

def read(p):
    import OpenEXR
    with OpenEXR.File(str(p)) as f: c = f.channels(); return (c["RGB"].pixels if "RGB" in c else np.dstack([c[k].pixels for k in "RGB"])).astype(np.float32)
def _one(p): cv2.setNumThreads(1); return (grade(read(p), int(pathlib.Path(p).stem)) * 65535 + .5).astype(np.uint16).tobytes()
def film(folder, step, out):
    ps = sorted(p for p in pathlib.Path(folder).glob("[0-9]*.exr")); h, w = read(ps[0]).shape[:2]
    ff = subprocess.Popen(["ffmpeg", "-y", "-v", "error", "-f", "rawvideo", "-pix_fmt", "rgb48le", "-s", f"{w}x{h}", "-r", str(60 // step), "-i", "-", "-vf", "scale=out_color_matrix=bt709:out_range=tv,format=yuv444p10le", "-colorspace", "bt709", "-color_primaries", "bt709", "-color_trc", "bt709", "-c:v", "libx264", "-preset", "veryfast", "-crf", "9", out], stdin=subprocess.PIPE)
    with ProcessPoolExecutor() as ex:
        for i in range(0, len(ps), 24):
            for b in ex.map(_one, ps[i:i + 24]): ff.stdin.write(b)
    ff.stdin.close(); assert ff.wait() == 0; print(out, len(ps), "frames", w, h)
if __name__ == "__main__":
    if sys.argv[1] == "--film": film(sys.argv[2], int(sys.argv[3]), sys.argv[4]); sys.exit()
    ps = sys.argv[1:-1]; ims = [cv2.resize((grade(read(p)) * 255).astype(np.uint8)[..., ::-1], (640, 360)) for p in ps]; n = 3
    while len(ims) % n: ims.append(np.zeros_like(ims[0]))
    cv2.imwrite(sys.argv[-1], np.vstack([np.hstack(ims[i:i + n]) for i in range(0, len(ims), n)]))
