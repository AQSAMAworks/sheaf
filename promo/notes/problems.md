# What went wrong while making the film

Everything that cost time on 27 December 2026, on a cloud machine with four cores, 15 GB of memory and no graphics card.
What each one taught is in bold where the next film should do something differently.

## Bloodshot and Blood

Bloodshot was two days old (0.1.0, Blood 0.0.23), so little is written about it beyond its own repository.

| Problem | Cause | What was done |
| --- | --- | --- |
| Rendering was very slow: 2.5 frames a second at best, 0.75 with four shutter samples | It draws with a graphics card in mind; here Vulkan ran on the processor | Rendered in pieces. Two at a time took over an hour for 67.6 seconds of film |
| The first test crashed with `heap_budget_exceeded` | The default 1080p60 canvas went over the heap limit; `--shutter-samples 1` did not | Set the shutter samples in the film's canvas |
| App screens were cut to a quarter | `LayerEffect.corner_pin` counts device pixels, everything else counts points | Doubled its numbers. **Because of that, `--previs` at 1x shows the devices in the wrong place** |
| Pictures and clips showed only in the first layer of a shot | A panel drawn behind them in a later layer is painted over them | Took the panels out; rims and glows became PNGs (`film/bake.py`) |
| 2,520 shapes were silently left out | `loose: 8.0` on text went over the limit of shapes in a frame | Removed it. **`--lint` prints `dropped`; it has to be 0** |
| The last shot took 5 seconds a frame | Live glow and shadow on five pages | Baked them into PNGs: about half a second |
| The typing caret smeared | It jumps between letters inside one open shutter | Rounded its time to whole frames |
| The monospaced font fell back to another | The film did not name it | Named it in `fonts` |
| The compiler refused closures and mixed number types | Blood is strict and new, and errors are its only teacher | Turned closures into functions, wrote conversions out |
| The check before a render refused the film | It reported 48,703 findings: real ones (weak contrast, trembling text, cuts off the frame grid) among meant ones (a list running off the page) | Fixed the real ones, then rendered with `--no-verify`. **Read the counts by kind, not the total** |

## Recording the app

| Problem | Cause | What was done |
| --- | --- | --- |
| Eight of nine clips were empty files | H.264 needs even width and height | Cropped to even sizes before encoding |
| Two takes stopped halfway | The test looked for labels the screen did not have | Looked the labels up in the string catalogue |
| The app has no red like the film's | None of its six accents is one | Swapped the accent for the recording and graded it with `footage/blood_lut.py`. **The film shows a red a user can't pick yet** |

## Voice, music and mix

| Problem | Cause | What was done |
| --- | --- | --- |
| Making the voice ran the machine out of memory | The speech model, Gradle and Rust ran together | Loaded the model in half precision, and nothing heavy beside it |
| "It keeps both" and "Sheaf" were lost under the music | The music sat in the same range as the voice | Raised the voice, ducked deeper, cut the middle of the music under words |
| The silence before the turn wasn't silent | The tail of a boom ran into it | Cut the tail (−65 dB) |
| Nobody listened to the mix before it was delivered | An agent can't hear | Checked by loudness, voice margin and a transcript of the final file. **A person still has to listen** |
| The transcriber crashed on the reference videos | Its version didn't fit the installed PyAV | Decoded the sound to a file first |

## Rendering on GitHub, and handing the film over

| Problem | Cause | What was done |
| --- | --- | --- |
| Every upload failed, three runs in a row | The organization's 500 MB of artifacts was full; `main` was red for the same reason | Deleted 84 old screenshot artifacts (3.2 GB), with the owner's leave |
| Deleting them didn't help at once | GitHub updates the figure within [6 to 12 hours](https://docs.github.com/en/billing/concepts/product-billing/github-actions) | Builds now go to Cloudflare (`docs/artifacts.md`), which is what fixed it. **After a deletion, wait before running again** |
| Google Colab couldn't be used | It needs a person signed in to Google in a browser | Used Blacksmith |
| Google Drive refused the film | Its connector takes files up to about 7 MB; the film is 75 MB | Put a 720p copy there, and the full film on Cloudflare |
| Time left was guessed too low, twice | Shots differ several times over in cost | **Time one frame of each shot first, then add them up** |
| The merged branch couldn't be deleted | The session's access to GitHub doesn't allow it | Left to the owner |

## Still open

- The address on the last frame, `github.com/AQSAMAworks/sheaf`, opens for others only once the repository is public.
- The voice is synthetic.
- The film rendered on Blacksmith was checked for its number of frames only. The one rendered locally was looked at.
