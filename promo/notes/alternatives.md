# Instead of Bloodshot

Looked up and tried on 27 December 2026. The question: what should draw the next film like this one, with glowing type, the
app's screens in perspective, a voice, and usually no graphics card? For a film in three dimensions like part two, see
[alternatives-3d.md](alternatives-3d.md).

## In short

- **Next film: [HyperFrames](https://github.com/heygen-com/hyperframes).** A film is an HTML page. It drew our test shot
  about twice as fast as Bloodshot, and eight to ten times as fast with motion blur. It has a preview in the browser and
  brings its own skills for agents.
- **When speed or identical frames matter most: Skia with a small script.** It was the fastest here, with and without
  motion blur, and two runs gave the same pixels. There is no timeline, preview or sound; that has to be written.
- **Keep Bloodshot for what the others don't do**: path-traced 3D, simulation and real film glow, on a Mac or a machine with
  a graphics card. This film stays in it; there is no reason to rewrite it.

## What was measured

One shot like the film's "2,000 notes": two seconds, 1920×1080 at 60 frames a second, on four cores (Xeon, 2.1 GHz) without
a graphics card. The two rebuilds are in `bench/`.

| | Frames a second, no motion blur | With motion blur | Two runs alike? |
| --- | --- | --- | --- |
| Bloodshot 0.1.0 | 2.5 | 0.75 (4 samples) | Yes, all frames |
| HyperFrames 0.10.78, 4 workers | 5.7 | 5.9 to 7.5 (its own filter) | No: 43 of 120 differed, too little to see (51 dB or better) |
| skia-python 144.1, 4 processes | 18 | 8 to 9 (4 samples) | Yes, all frames |

![The same moment: Bloodshot, HyperFrames, Skia](bench/compare.jpg)

Read it with care. It is one shot, timed once or twice. Bloodshot's is the film's real shot, with a richer glow and more on
the screen, so part of the gap is the picture and not the tool. HyperFrames' blur only softens turns and zooms. The times of
the other two include starting up and encoding. With a graphics card the order could change.

## The candidates

| Tool | Licence | For | Against |
| --- | --- | --- | --- |
| [HyperFrames](https://github.com/heygen-com/hyperframes) | Apache-2.0 | HTML, CSS and GSAP; clips, sound mix, Three.js, shader transitions; preview, checks and skills for agents; [splits a render over AWS Lambda](https://hyperframes.heygen.com/deploy/aws-lambda) | Runs a whole Chrome; since March 2026 only; sends usage data unless `HYPERFRAMES_NO_TELEMETRY=1` |
| [Skia](https://pypi.org/project/skia-python/) ([skia-canvas](https://www.npmjs.com/package/skia-canvas) in JavaScript) | BSD, MIT | Fast on a processor, exact, the same engine Compose draws with | Only draws. Layout, timing, sound and preview are yours |
| [Remotion](https://www.remotion.dev/docs/license) | Its own | The most established; React; large library of parts | Not open source. Free for individuals, non-profits and companies of up to three people |
| [fframes](https://github.com/dmtrKovalenko/fframes) | MIT | Rust and SVG, no browser, sound included; far ahead of Remotion in [one test on a Mac](https://voyager.so/blog/fframes-vs-remotion) | Its speed is the graphics card's; that article quotes the processor path as about ten times slower |
| [Revideo](https://github.com/midrender/revideo) | MIT | TypeScript, made to render without a window; still updated (0.11.0, July 2026) | Small; tied to Midrender's product; telemetry on by default |
| [Motion Canvas](https://github.com/motion-canvas/motion-canvas) | MIT | Pleasant to time to a voice, good editor | Last full release December 2024 |
| [Manim](https://pypi.org/project/manim/) | MIT | Explaining mathematics | Wrong look and tools for a product film |
| [Blender](https://pypi.org/project/bpy/) | GPL-3.0 | Real 3D, scripted in Python, mature | Slow without a graphics card, in EEVEE as in Cycles ([measured](alternatives-3d.md)); much work for flat type |
| [Cavalry](https://cavalry.studio/) | Closed, [free since April 2026](https://www.cgchannel.com/2026/04/canva-makes-motion-graphics-and-animation-app-cavalry-free/) | The best of these for a person designing by hand | macOS and Windows only; an app, not code |

Young engines without a browser, worth another look in half a year; none was tried:

- [agentfx](https://github.com/agentfxhq/agentfx) (Apache-2.0, 0.1.0): falls back to the processor by itself, has true motion
  blur and simple 3D. It doesn't say it takes video clips, which this film needs.
- [rust-motion](https://github.com/rust-motion/rust-motion) (Apache-2.0 or MIT, 2.0.0): draws on the processor by default,
  takes clips and sound. No word on motion blur.
- [nakkash](https://github.com/lefinehq/nakkash) (Apache-2.0 or MIT, 1.2.0): scenes as data, opens After Effects projects in
  part. No word on sound.
- [ONDA](https://www.onda.video/): clips, bloom, 3D layers and motion blur, the closest on paper. Its licence (FSL) is not an
  open-source one until two years after each release.

## Something different altogether

- **Compose itself.** `footage/Footage.kt` already draws Sheaf's real screens frame by frame without a window. The whole film
  could be a Compose scene in Kotlin: the live app instead of recordings, the project's own language, fonts and motion.
  Not tried as a film; the tools for timing, sound and glow would have to be written. The most interesting experiment here.
- **Video models** (Veo, Kling, Seedance; [LTX](https://ltx.io/blog/best-open-source-video-generation-models) with open
  weights). Good for a background or a mood shot. Not for this film: it shows the app's real screens and exact words, and a
  model would invent them. LTX's own guide asks for a large graphics card.

## Trying the test again

The assets are those `promo/build.sh` prepares, in one folder `a/`: `bg.png`, `newsreader_bold.ttf`, a monospaced
`mono.ttf`, `clips/search.mp4`, and `gsap.min.js` from npm.

```sh
# HyperFrames: index.html and a/ in a folder named film
HYPERFRAMES_NO_TELEMETRY=1 npx hyperframes@0.10.78 render film -o hf.mp4 -f 60 --crf 14 -w 4
# Skia: needs libegl1
pip install skia-python==144.1 numpy av && python shot.py film/a skia.mp4 4 4
```

## How far to trust this

Licences and features are from each project's own pages, versions from npm and PyPI. Most comparisons on the web are written
by someone selling one of the tools, and they contradict each other about speed, so only our own numbers are used above
unless a link says otherwise. Blender's manual refused to load, so its row rests on search results.
