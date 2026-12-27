# What went wrong while making part two

Part two is three-dimensional, 107 seconds long, and was made on 27 December 2026 on the same kind of machine as part one:
four cores and no graphics card. Part one's list is [problems.md](problems.md). In bold is what the next film should do
differently.

## What cost the most

1. **Six and a half hours of waiting.** The cloud machine went to sleep while Google Colab was drawing, and Colab's machine
   was gone when it woke. Three scenes were still missing; Blacksmith drew them.
2. **Judging scenes as stills.** Words that ran into things, titles that outstayed their shot and a tunnel that flashed were
   all found after the pictures were finished, and meant drawing or setting them again.
3. **Finding out what could draw it.** Bloodshot in 3D, then Colab, then Blender on Colab, then Blacksmith.

## Choosing what draws

| Problem | Cause | What was done |
| --- | --- | --- |
| Bloodshot's own 3D sample took 19 seconds for one small still at 16 samples, 50 at 48 | Vulkan ran on the processor | Looked for a graphics card |
| On Colab's T4 Bloodshot did not start: `wgpu: no adapter` | NVIDIA's Vulkan driver there failed (`Could not get 'vkCreateInstance'`); CUDA worked | Changed to Blender's Cycles, which draws through CUDA and OptiX. **Draw one frame on the machine you mean to use before designing for it** |
| OptiX's denoiser failed on Colab | It would not be created there | Used Open Image Denoise |
| The close graph took 4.7 seconds a frame even on the T4 | A thousand small glowing things, each asked for its light at every bounce | They glow but are no longer asked (`emission_sampling = "NONE"`), 16 samples, 1600×900: 1.6 to 4 seconds |

## Blender

| Problem | Cause | What was done |
| --- | --- | --- |
| The app's clips stood still on their first frame | `frame_duration` cuts a clip off, and its default is one | Set it far beyond any clip |
| Letters had holes where their strokes cross | The font's outlines overlap | Joined the strokes first (skia-pathops) |
| Lamps showed as white tiles in shiny floors | An area lamp is a thing a reflection can see | Light linking |
| The mix read part one's narration | `sound.py` runs part one's file, which set the folder back to its own | Set the folder again after it |

## Pictures and words

| Problem | Cause | What was done |
| --- | --- | --- |
| Titles stood on the phone and on cards; red words on gold and on red; one title was missing; some stayed after the cut | The titles were first seen over finished pictures | Moved and recoloured them all. **Make the whole film small and rough, with its titles, before drawing anything for real** |
| The tunnel flashed over 96% of the picture, more than three times a second | Bright frames rushing past a camera. Nobody measured it before it was drawn | Fewer frames, dimmer when near: 17%. **Run `flash.py` on the rough film.** Three other parts read 28 to 30% by its count for red; looked at, they are small things moving, and were left |
| A rough version of the whole film did not finish in ten minutes | Path tracing is slow even when small | Gave up on it, which caused the row above. The way out is in [alternatives-3d.md](alternatives-3d.md) |

## Machines

| Problem | Cause | What was done |
| --- | --- | --- |
| The first Colab machine was lost | A command of mine waited for input, ten minutes long, and Colab took the machine back | Started again. **Bring pictures home as they are made**, which is what saved the rest |
| No second machine: T4 "Allocation refused", L4 the same | The free tier gives what it has | One T4 did what it could, Blacksmith the rest |
| `colab ssh` refused with 429 | It takes one connection at a time | One long command instead of several |
| The estimate for each scene was about twice too high | Timed while eight other renders ran | Timed again on Blacksmith: about five seconds a frame for a simple scene. **Time on a quiet machine of the kind that will do the work** |
| A label naming scenes was refused | GitHub allows no commas in labels, and fifty characters | `render-promo-2:tree+open` |
| Blacksmith's bill is not known | Its command line tool isn't signed in here | Reckoned from the runs: 28 pieces took 323 machine-minutes, so the whole film is about eight hours on four cores. **Look at the usage page before rendering it all again** |
| Setting the titles takes about ten minutes | Every picture is composed in Python | Left as it is |

## What could have been better

- The three-dimensional pictures come thirty a second under type that comes sixty, and most were drawn at 1600×900 and
  enlarged. `farm.py --step 1 --size 1920x1080` is there for whoever has a card.
- Everything was path traced. The graphs need none of it: they glow and cast no shadow. Drawing those the quick way would
  have left time for more pictures a second everywhere.
- The film was made in one go and shown when it was finished. The owner should have seen the rough film first, and the three
  ideas about the graph view, which are proposals and not decisions.

## Still open

- **The ending is already behind the app.** While the film was being finished, the Map came into Sheaf as an experiment (#41).
  It is the idea the film ends on, in another look, and `docs/design/craft.md` rejects the dark sky of dots the film shows.
  The last twenty seconds should be drawn again with the real Map before the film is published, if the Map stays.
- Nobody has listened to the mix. Loudness, peak and a transcript were checked. The voice is synthetic.
- The workflow has drawn pieces of the film on Blacksmith, never the whole film with its last job, which joins it.
- The films are not in the repository. The links on a run's page last fourteen days.
