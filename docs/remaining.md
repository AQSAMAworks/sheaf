# What is left before other people use Sheaf

The one list of it. Tick a line when it was seen to work, with the date; delete this file when nothing is left. Written on
29 December 2026, when the release key, PostHog, Convex and Google Drive had been set up ([services.md](services.md)).

## 1. The owner's, by hand

- [x] A copy of `sheaf-release.p12` off the computer it was made on (30 December). `~/sheaf-key` stays too, by the owner's
      wish: don't delete it. Doppler (`sheaf/dev`) has another, but whoever loses that account must not lose the key.
- [ ] Open the copy once with the `keytool -list` command in [RELEASING.md](RELEASING.md): it is whole, and the password is right.
- [x] PostHog tells of a new crash by an issue in the private `sheaf-crashes` (29 December, tried with its test).
- [ ] Optional: a GitHub Sponsors address in `donate.url`.

## 2. On a phone, with Sheaf Preview

- [x] A message with a picture, part of it painted over, arrives as an issue (29 December, Android 16).
- [x] The answer to it (`/reply`) shows in the app (29 December).
- [ ] A label on the issue changes the message's state in the app.
- [x] *Settings > Developer > For a report > Break the app* (or search the settings for "crash"), then reopen: the crash arrives in PostHog, with nothing of a note in it (29 December).
- [x] Google Drive: sign in, send, remove the app, install it, sign in again, and the notes come back (29 December).
- [x] The same with the faster transfers made after that (30 December).
- [ ] The widget: add, resize, dark theme, Arabic; it shows no locked note, and no note at all while the app lock is on.
- [ ] Encrypted sync between two phones on a real WebDAV server or Drive, and turning it on where plain files already are.
      Trial notes first: a lost password can't be recovered.
- [ ] A real Google Keep export (Takeout, ZIP), through *From Google Keep…*.
- [ ] Every new page in Arabic, and the welcome screen with TalkBack.

## 3. The first beta

- [x] Merge #42 (29 December).
- [x] `scripts/ship.py`, `scripts/test_ship.py` and `.github/actions/setup` are the same in curiosity and FAndroidTerminal
      (30 December).
- [ ] They are again after the nightlies' pull request, which changed the first two.
- [x] `0.1.0-beta.1` is out, from the first run of the release workflows (30 December). Its files were downloaded again and
      their checksums, key and names were right; the run sent the mappings to PostHog.
- [ ] The first nightly: *Actions > Nightly > Run workflow*, then see Sheaf Preview find the one after it by itself.
- [ ] Move the notes from Sheaf Preview: a backup there, a restore in Sheaf.
- [ ] Install a second beta over the first by hand: the key is right.

## 4. Public, and 0.1.0

- [ ] A week of beta without losing a note.
- [x] Scan for secrets: every commit of every branch and pull request, their texts, and the logs of every run (30 December, gitleaks and TruffleHog; nothing found).
- [x] Make the repository public (30 December). Workflows of people outside the organization wait for approval.
- [ ] An update from one version to the next inside the app, also by itself on Android 12 and later.
- [x] Store pictures, in English and Arabic (30 December).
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
