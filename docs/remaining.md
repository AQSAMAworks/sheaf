# What is left before other people use Sheaf

The one list of it. Tick a line when it was seen to work, with the date; delete this file when nothing is left. Written on
29 December 2026, when the release key, PostHog, Convex and Google Drive had been set up ([services.md](services.md)).

## 1. The owner's, by hand

- [ ] Two copies of `sheaf-release.p12` off the computer it was made on, on different media, and its password apart from
      them. Open one copy with the `keytool -list` command in [RELEASING.md](RELEASING.md), then delete `~/sheaf-key`.
      Doppler (`sheaf/dev`) has a copy too, but whoever loses that account must not lose the key.
- [x] PostHog tells of a new crash by an issue in the private `sheaf-crashes` (29 December, tried with its test).
- [ ] Optional: a GitHub Sponsors address in `donate.url`.

## 2. On a phone, with Sheaf Preview

- [x] A message with a picture, part of it painted over, arrives as an issue (29 December, Android 16).
- [x] The answer to it (`/reply`) shows in the app (29 December).
- [ ] A label on the issue changes the message's state in the app.
- [x] *Settings > Developer > For a report > Break the app* (or search the settings for "crash"), then reopen: the crash arrives in PostHog, with nothing of a note in it (29 December).
- [x] Google Drive: sign in, send, remove the app, install it, sign in again, and the notes come back (29 December).
- [ ] The same with the faster transfers made after that: a first sync of many notes, sending and receiving.
- [ ] The widget: add, resize, dark theme, Arabic; it shows no locked note, and no note at all while the app lock is on.
- [ ] Encrypted sync between two phones on a real WebDAV server or Drive, and turning it on where plain files already are.
      Trial notes first: a lost password can't be recovered.
- [ ] A real Google Keep export (Takeout, ZIP), through *From Google Keep…*.
- [ ] Every new page in Arabic, and the welcome screen with TalkBack.

## 3. The first beta

- [ ] Merge #42. That publishes nothing.
- [ ] Copy `scripts/ship.py`, `scripts/test_ship.py` and `.github/actions/setup` to curiosity and FAndroidTerminal: they
      changed in #42 and must be the same in all three.
- [ ] *Actions > Prepare release > beta*, read its notes over in both languages, merge its pull request. The release
      workflows have never run: watch the first one to its end.
- [ ] Check that the crash reports' names were given back: *Error tracking > Symbol sets* in PostHog has the mapping.
- [ ] Move the notes from Sheaf Preview: a backup there, a restore in Sheaf.
- [ ] Install a second beta over the first by hand: the key is right.

## 4. Public, and 0.1.0

- [ ] A week of beta without losing a note.
- [ ] Scan the whole history for secrets; only a quick look was done.
- [ ] Make the repository public. Until then no installed copy finds an update, and the home page and privacy policy that
      Google's sign-in shows open for nobody.
- [ ] An update from one version to the next inside the app, also by itself on Android 12 and later.
- [ ] Store pictures.
- [ ] Release `0.1.0`, then the merge request to F-Droid ([fdroid.md](fdroid.md)).

## Known, and can wait

- A crash of Sheaf Preview keeps R8's short names (`j90`), since only a release's mapping goes to PostHog. The same crash
  in two previews is two issues.
- The six steps of *Get to know Sheaf* are to-dos, so a new person's to-do badge says 6 before they wrote anything.
- Encryption can't be turned off again, only left by choosing another place. Two devices that turn it on at the same
  moment with different passwords leave one of them asking for the other's.
- Nobody outside has reviewed the cryptography.

## Has a date

- 29 December 2027: the token that turns messages into issues ends. Until it is replaced, they stay in Convex.
