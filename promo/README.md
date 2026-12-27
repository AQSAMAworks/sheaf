# The promo film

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
| `notes/` | What went wrong while making it, and what to draw the next one with. |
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
