# Instead of Bloodshot, for a film in three dimensions

Looked up and tried on 27 December 2026, after part two. [alternatives.md](alternatives.md) answers the same question for a
flat film like part one, and its answer, HyperFrames, still stands.

## In short

- **Nothing found is better than Bloodshot at everything.** On a machine without a graphics card three tools together are.
- **Next 3D film: draw it twice.** First all of it in [three.js](https://threejs.org) inside HyperFrames, with its titles
  and sound, for the owner to see and for `flash.py`. Then only the shots that need real light in
  [Blender](https://www.blender.org)'s Cycles. Graphs, glowing lines and flat screens can stay as three.js drew them.
- **Keep part two's way of cutting the film into pieces.** It works on any machine and with any of these tools.
- **With a modern graphics card, try [vork](https://github.com/voyager-so/vork) next to Bloodshot.** It is the closest thing
  to it, and is not open source.

## What was measured

Two of part two's own pictures, 1600×900, on four cores without a graphics card. Seconds a frame:

| | Letters on a shiny floor | The tangled graph |
| --- | --- | --- |
| Cycles, as the film uses it (16 samples, motion blur) | 7.8 to 9.2 | 14 to 16 |
| Cycles, no motion blur | 7.6 to 10 | 20 (without the film's saving on lamps) |
| Blender's EEVEE, no motion blur | 18 to 37 | not tried |
| three.js 0.188 in Chrome, no motion blur | 0.22 | 0.14 |
| Mitsuba 3.10, 16 samples, not denoised | 1.4 to 2.0 | not tried |

![Cycles on the left, three.js on the right](bench/three/compare.jpg)

- **The graph looks nearly the same and costs about a hundredth.** Motion blur would take back part of that: eight pictures
  for each frame is still over ten times quicker, by reckoning.
- **The letters don't.** three.js gives a hard mirror where Cycles gives a soft one, and its colours and glow would need
  setting by hand. For a rough film that is enough.
- three.js needs about 0.05 seconds more to take each picture out of Chrome.
- EEVEE does run without a graphics card, against what is often said, but slower than Cycles.
  [Someone else found the same](https://github.com/xolopup/factorio-avatar-baker/issues/93): 70.6 seconds against 36.3.
- Mitsuba's figure is the most surprising and the least settled. Its picture was noisy, its lamps stood in view, and the
  materials were only roughly the same. Taking the noise out was not tried.

One picture of each, two to twenty frames, one machine. With a graphics card the order would change.

## Tools that draw in three dimensions

Stars are GitHub's on that day. "Tried" means here; the rest is from each project's own pages or a search's summary of them.

| Tool | Stars | Licence | For | Against |
| --- | --- | --- | --- | --- |
| [Blender](https://www.blender.org) (tried) | | GPL | Has everything, no window needed, and a person can open the file and go on by hand. [vork's own makers](https://voyager.so/blog/best-3d-engines-for-ai-agents) recommend it first | Slow without a card; agents write calls from old versions |
| [three.js](https://threejs.org) (tried), in [HyperFrames](https://hyperframes.heygen.com/concepts/frame-adapters) | 114,945 (HyperFrames) | MIT, Apache-2.0 | Quick without a card; one timeline with titles, clips and sound | Light is an imitation; needs Chrome; HyperFrames calls the part that joins them experimental |
| [Mitsuba 3](https://github.com/mitsuba-renderer/mitsuba3) (tried) | 3,093 | BSD | Real light, quick on a processor, scripted in Python | Made for research: no text, no animation tools, no compositing |
| [vork](https://github.com/voyager-so/vork) | 2,869 | Source available, free while a preview | 2D, 3D, clips and sound in one scene written as code; path traced | Needs a card with ray tracing; its makers say large scenes and dense transparency can fail |
| [three-gpu-pathtracer](https://github.com/gkjohnson/three-gpu-pathtracer) | 2,238 | MIT | Real light for a three.js scene | Its present version asks for WebGPU; it did not start here with WebGL |
| [Godot](https://docs.godotengine.org/en/stable/classes/class_moviewriter.html), Unreal, Unity | | MIT; their own | Strong for games | Godot saves no film without a screen; the others want their editor |

## Small and young ones

None was tried. All are weeks or months old, so this is a list to look at again, not to build on.

| Tool | Stars | Licence | Why look |
| --- | --- | --- | --- |
| [jolteon](https://github.com/wrong-nebula/jolteon) | 332 | MIT | A 1 MB path tracer in Rust that runs on a processor. Its makers measure it at seven times Cycles' speed, on a Mac's graphics card. No word found on animation |
| [brainfish motion](https://github.com/brainfish-ai/motion) | 32 | Apache-2.0 | 3D from TypeScript, true motion blur, saves films without a window; new version every few days |
| [kinetograph](https://github.com/0xS4N4TG/kinetograph) | 594 | Apache-2.0 | Remotion's way of writing without Chrome, with 3D models and motion blur; beta |
| [cine](https://github.com/xuwid/cine) | 5 | GPL-3.0 | Path traced on a processor from one JSON file a shot; no letters found |
| [MotionRust](https://github.com/sabine33/MotionRust) | 2 | MIT | 2D and simple 3D on a processor from YAML; six days old, its films are silent |
| [genmotion](https://github.com/Afnanksalal/genmotion) | 4 | MIT | Draws without a browser, with motion blur and glow; still since September |
| [veylvik](https://github.com/davidkodar/veylvik) | 0 | GPL-3.0 | After Effects as code, with 3D; needs a graphics card |
| [kyne](https://github.com/bary-lab/kyne) | 0 | MIT | A 2.4 MB engine for a graphics card, by its own account 26 times faster than Remotion |

## Other ways of working

- **Skills that teach an agent Blender.** [blender-film-making](https://github.com/manfye/blender-film-making) (40 stars, MIT)
  and [blender-code-film](https://github.com/vargHQ/skills/blob/main/blender-code-film/README.md) hold what part two learnt
  by itself: stills first, shots as data, a limit on render time. Worth reading before the next one.
- **Blender on GitHub's machines.** [Brunotet/blender-render](https://github.com/Brunotet/blender-render) (no stars) cuts a
  film over many machines just as `pieces.py` does. [Another project](https://github.com/lizardpeter/blender-render) warns
  that GitHub's terms don't allow Actions as a general render farm; a film about the repository's own app, now and then, is
  a smaller matter, but read the terms before making it a habit.
- **A graphics card by the second.** [Modal](https://modal.com/pricing) gives 30 dollars a month and asks about 0.00015 a
  second for a T4, so fifty hours at most, less with the processor and memory it also bills. It needs an account and its
  key in Doppler. It would replace Colab, which stops when nobody is watching.
- **Free cards.** Kaggle [gives about thirty hours a week](https://fastero.com/blog/kaggle-gpu), though
  [people report far fewer](https://gist.github.com/instax-dutta/aad8f0036ea34af9169c0473f24833ec).
  [SheepIt](https://www.sheepit-renderfarm.com/faq) lends out its members' machines for Blender files; whether it runs a film
  that is a Python script was not settled.

## Trying the test again

With Blender's Python module from `two/setup.sh`, Node and Playwright, in a folder of its own:

```sh
B=promo/notes/bench/three; mkdir try && cp $B/index.html $B/run.js try/ && (cd try && npm i three@0.188.0)
python $B/export.py better 3640 try/better.json && python $B/export.py wool 4900 try/wool.json
(cd try && node run.js better wool)
python $B/still.py better 3640 BLENDER_EEVEE try/eevee       # or CYCLES
python promo/two/render.py wool 4900 4906 try/frames --size 1600x900 --spp 16 --step 2
```

## How far to trust this

The numbers under "What was measured" are ours. No page was found that compares Bloodshot with any of these. Many of the
small projects were read about through a search's summary, not run and not read as code. Speeds in the makers' own words are
claims.
