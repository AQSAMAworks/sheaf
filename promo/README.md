# The promo film

Two parts: the story, below, and [how it is made](#part-two), in `two/`.

A 67.6 second film about looking for a notes app and ending up making one. It is code: the picture is drawn by
[Bloodshot](https://github.com/anomalyco/bloodshot) (MIT) from `film/main.blood`, and the music and sound effects are
written in `sound/music.py`.

| Path | What it is |
| --- | --- |
| `film/main.blood` | Every shot. Its times are seconds in the film, set on the words of the narration. |
| `film/bake.py` | The backdrop, the glowing rims of the devices and the pages of the last shot, drawn once. |
| `clips/` | The app itself, recorded at 60 frames a second and graded red. |
| `sound/narration.flac`, `timeline.json` | The voice, and when each word is said. |
| `sound/music.py` | Score, effects and mix. The film's words get the room: everything else ducks under them. |
| `footage/Footage.kt`, `blood_lut.py` | How the clips were made. |
| `notes/` | What went wrong while making each part, and what to draw the next one with. |
| `segments.txt` | How the film is cut up to render, and how many shutter samples each piece gets. |

## Rendering

On GitHub, put the label `render-promo` on a pull request, or run the **Promo film** workflow. The run's page links the
film, `sheaf-promo.mp4`, for 14 days.

On an Ubuntu 24.04 machine (`setup.sh` installs packages and copies libraries into `/usr/local`):

```sh
promo/setup.sh ~/promo && promo/build.sh ~/promo
promo/render.sh ~/promo all && promo/join.sh ~/promo sheaf-promo.mp4
```

Without a graphics card that takes over an hour. To look at single frames:
`cd ~/promo/bloodshot && ./target/sheaf --stills out --at f2100,f3978`.

## Recording the app again

`footage/Footage.kt` drives the real screens with Compose's test rule. Copy it into `app/shared/src/jvmTest/kotlin/app/sheaf/app/`,
run `./gradlew :app:shared:jvmTest --tests '*Footage*'`, and take the copy out again. The red is partly the app's own
dark theme with pure black, with one accent's colour swapped for red as a red wallpaper would do on Android, and partly
`blood_lut.py`, applied with FFmpeg's `lut3d`.

## What it claims

- The voice is synthetic (Qwen3-TTS) and can be replaced: keep the times in `timeline.json`, or move the film's.
- "2.1 ms" is the median of one search among 2,000 notes in the project's own benchmark, on a 2.3 GHz server processor.
- What it says of other apps is the maker's own experience, and the film says so where it is about speed.
- The font is Newsreader (OFL), from the app's own fonts. The effects in `music.py` that are samples come from Bloodshot.

## Part two

A 107 second film about how Sheaf is built: its layers, the note as a tree with its history, one line redrawn, two edits
woven together, sync as a folder, search in Arabic, and the choices behind the dock and the motion. Then where it is
better than the others, where it isn't, and a sketch of the graph view that comes next.

Its pictures are three-dimensional, drawn by [Blender](https://www.blender.org) (GPL) as a Python module on a graphics
card. The type, voice and instruments are the first part's.

| Path | What it is |
| --- | --- |
| `two/scenes.py`, `stage.py` | Every shot, and what they are made with. All motion is a function of the film's time. |
| `two/cues.py`, `timeline.json` | When each word is said. Scenes, titles and sound all hang on it, so moving a word moves everything. |
| `two/render.py`, `farm.py`, `pieces.py`, `grade.py` | One run of frames; the whole film on one card, or cut up for many machines; light, tone and grain. |
| `two/titles.py`, `marks.py`, `marks.json` | The words over the pictures, and where the things they point at are. |
| `two/sound.py` | Score, effects and mix. |
| `two/narrate.py`, `script.json`, `narration.flac` | The script, and the takes of it put in a row. |
| `two/clips/`, `footage/FootageTwo.kt` | The app itself, recorded and graded as for part one. |

On GitHub, the label `render-promo-2` on a pull request renders all of it on some seventy machines without a graphics card,
and links `sheaf-promo-2.mp4` from the run's page; `render-promo-2:tree+open` only draws the pictures of those scenes. On
a machine with a card that Cycles can use through OptiX (a free T4 on Google Colab takes over an hour):

```sh
promo/two/setup.sh ~/two ~/bloodshot && source ~/two/bin/activate
python promo/two/farm.py ~/plates                # --step 1 for sixty pictures a second instead of thirty
promo/two/join.sh ~/plates ~/bloodshot sheaf-promo-2.mp4
```

After changing a camera or the timeline, run `python marks.py` again, and `python flash.py film.mp4` on the result: it
measures flashing that may harm people with photosensitive epilepsy. To look at single frames without a card:
`python render.py web 0 1 look --frames 5600 --size 640x360 --spp 10`, then `python grade.py look/*.exr sheet.png`.

What it claims:

- "One line redraws" is `TypingRedrawTest`; 1.2 is `PACE` in `Motion.kt`; eight milliseconds is a frame at 120 a second,
  a limit and not a measurement of Sheaf.
- Joplin's conflict copy is from [its own help](https://joplinapp.org/help/apps/conflict). Obsidian's 10,683 plugins are
  [a count of 21 November 2026](https://forum.obsidian.md/t/there-are-10-683-plugins-as-of-2026-11-21-feeling-sad-and-overwhelmed/118891).
- What Sheaf lacks is said as it is: no iPhone app, no encryption of its own in sync, no writing together live, no plugins.
- The tangled graph is drawn for the film, not taken from Obsidian. The tidy one is a sketch and says so. It was drawn before
  the Map (`Experiment.NoteMap`) came into the app, an experiment that is off by default: the Map gathers what a note goes
  with and says why, as the sketch does, but it is paper on islands and not points on lines.
- IBM Plex Mono is by IBM (OFL), unchanged.
