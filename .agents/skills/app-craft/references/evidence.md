# Evidence from recordings

A model can't watch video, but it can read frames. Work in two passes: contact sheets to find moments, then a dense strip to time one.

```bash
# Whole recording, 2 frames a second, 32 to a sheet, time stamped
ffmpeg -v error -i IN.mp4 -vf "fps=2,scale=270:-2,drawtext=text='%{pts\:hms}':x=6:y=6:fontsize=20:fontcolor=white:box=1:boxcolor=black@0.7,tile=8x4" -q:v 4 sheet-%02d.jpg

# One moment: 1.6 s from START, 20 frames a second (50 ms a frame)
ffmpeg -v error -ss START -t 1.6 -i IN.mp4 -vf "fps=20,scale=270:-2,drawtext=text='%{pts\:hms}':x=6:y=6:fontsize=20:fontcolor=white:box=1:boxcolor=black@0.7,tile=8x4" -frames:v 1 -q:v 4 strip.jpg
```

- Read the sheets for structure first: what it opens on, what is in each bar, drawer and menu, what opens as a page and what as a sheet, and what you expected and didn't find. A recording shows only what was visited, so absence is a hint, not proof.
- Look at every sheet before choosing moments. The interesting ones last under a second and sit between two dull frames.
- After `-ss`, stamps count from the start of the cut.
- Phone recordings have an uneven frame rate, so give timings to the nearest 50 ms. Use `fps=60` over a shorter cut when that isn't enough, and say how fine the measurement is.
- Read from a strip: when the press shows, when the thing appears, when it settles, what dims, what stays, and what cancelling looks like. Frames can't show haptics; ask the owner what they felt.
- Recordings hold private chats and names. Keep frames local.

Ours, for comparison: ask for a phone recording with *Show taps* on (Developer options), or take one with `adb shell screenrecord` when a phone is connected. Cut both strips with the same command and compare them frame by frame.
