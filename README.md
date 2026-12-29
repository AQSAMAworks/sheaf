<div align="center">

<img src="docs/pictures/icon.svg" width="112" alt="">

# Sheaf

**Notes that open before the thought is gone, and stay yours.**

For Android, in English and Arabic. Free, open source, and without an account.

[![Beta](https://img.shields.io/github/v/release/AQSAMAworks/sheaf?include_prereleases&filter=v*&label=beta&color=1b6b55)](https://github.com/AQSAMAworks/sheaf/releases/tag/v0.1.0-beta.1)
[![Checks](https://img.shields.io/github/actions/workflow/status/AQSAMAworks/sheaf/ci.yml?branch=main&label=checks)](https://github.com/AQSAMAworks/sheaf/actions/workflows/ci.yml)
[![Licence](https://img.shields.io/badge/licence-GPL--3.0--or--later-4f8a75)](LICENSE)

### [Download for Android](https://github.com/AQSAMAworks/sheaf/releases/tag/v0.1.0-beta.1)

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/pictures/hero-dark.webp">
  <img src="docs/pictures/hero-light.webp" alt="Three phones: the list of notes, an open note about a week in Lisbon with a cover of pictures, and the map of the notes">
</picture>

</div>

> *sheaf* (n.): a bundle of pages gathered together.

## Write anything

Words with real formatting, to-dos, tables, quotes and code. Pictures in a mosaic, a voice recording, a place on a map.
Draw on a page of its own, or write by hand over anything in a note. Type `12 × 4 =` and Sheaf fills in the rest.

<p align="center">
  <img src="docs/pictures/media-en-light.webp" width="31%" alt="A recording, a small map and two pictures inside a note">
  <img src="docs/pictures/work-en-light.webp" width="31%" alt="A note about work with a table and to-dos">
  <img src="docs/pictures/gallery-en-dark.webp" width="31%" alt="The notes as a gallery of cards, in the dark theme">
</p>

## Find it again

Notes lie on a map, near the ones they are linked to. A calendar shows what each day held, and every to-do from every
note is in one place. Search forgives accents, diacritics and the many ways Arabic is spelled. Folders, tags and pins are
there too.

<p align="center">
  <img src="docs/pictures/map-chosen-en-light.webp" width="31%" alt="The map of the notes, with one note chosen and its links drawn">
  <img src="docs/pictures/calendar-en-light.webp" width="31%" alt="A month of notes, each day in the colour of what was written">
  <img src="docs/pictures/todos-en-light.webp" width="31%" alt="To-dos from every note">
</p>

## At home in Arabic

<p align="center">
  <img src="docs/pictures/list-ar-light.webp" width="31%" alt="قائمة الملاحظات بالعربية">
  <img src="docs/pictures/note-ar-light.webp" width="31%" alt="ملاحظة عن أسبوع في لشبونة">
  <img src="docs/pictures/map-chosen-ar-light.webp" width="31%" alt="خريطة الملاحظات">
</p>

<div dir="rtl">

واجهة عربية كاملة من اليمين إلى اليسار، وتسعة خطوط عربية، وبحث يفهم الهمزات والتشكيل.

</div>

## Your notes are yours

- **Everything works offline**, without an account. There is no Sheaf server for notes.
- **Sync is optional**, through a place you already have: Google Drive, WebDAV (Nextcloud) or a folder. With a password of
  your own it is end-to-end encrypted. Edits made on two devices at once are both kept.
- **Take them out whenever you like**, as Markdown, PDF or a picture. Backups can make themselves.
- **No ads.** The copy from here sends anonymous usage numbers and crash reports, never anything from a note.
  [PRIVACY.md](PRIVACY.md) says exactly what, the app shows you every word it sent, and one switch turns it off.

## Get it

| | What it is | Where |
|---|---|---|
| **Beta** | The first version, nearly done. It updates itself. | [Download](https://github.com/AQSAMAworks/sheaf/releases/tag/v0.1.0-beta.1) |
| **Nightly** | Last night’s work, for the curious. It is an app of its own, *Sheaf Preview*, beside Sheaf and with notes of its own. | [Releases](https://github.com/AQSAMAworks/sheaf/releases) |
| **Stable** and **F-Droid** | After the beta. | |

Take the `arm64` file; it is the right one for nearly every phone. Until 0.1.0 is out, keep a backup of anything you
can't lose.

## On a wider screen

The same code runs on the desktop. It has no download yet, but [it can be built](docs/architecture.md#building-and-testing).

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/pictures/desktop-dark.webp">
  <img src="docs/pictures/desktop-light.webp" alt="Sheaf in a desktop window: folders, the list and an open note side by side">
</picture>

## For developers

Sheaf is Kotlin Multiplatform with Compose, over a core in Rust where every note is a CRDT document.

- [How it is built](docs/architecture.md), and how to build and test it
- [How it reaches people](docs/RELEASING.md): nightlies, betas and releases
- [AGENTS.md](AGENTS.md): the rules of the code, for people and coding agents alike
- [What is left before 0.1.0](docs/remaining.md)

Found a fault, or missing something? *Settings > Feedback* in the app, or an [issue](https://github.com/AQSAMAworks/sheaf/issues).

## Thank you

Sheaf stands on other people's work.

- [**June**](https://github.com/DenserMeerkat/June), whose care for pictures, places and voice in a journal was a constant
  inspiration.
- [**RikkaHub**](https://github.com/rikkahub/rikkahub), which showed how good a Material app can feel. A great deal here
  was inspired by it.
- [**T3 Code**](https://github.com/pingdotgg/t3code), where Sheaf is built, day after day, from a computer and a phone.
- [**Claude**](https://claude.com/claude-code), which wrote it with me.

And the libraries it could not be without:

- [Loro](https://github.com/loro-dev/loro), the CRDT that lets two devices edit one note
- [Kotlin](https://kotlinlang.org) and [Compose Multiplatform](https://github.com/JetBrains/compose-multiplatform), with
  Google's [Jetpack Compose](https://developer.android.com/compose) and Material 3
- [UniFFI](https://github.com/mozilla/uniffi-rs), between Kotlin and Rust
- [SQLite](https://sqlite.org) through [rusqlite](https://github.com/rusqlite/rusqlite), where the notes are kept
- [Coil](https://github.com/coil-kt/coil), [OkHttp](https://github.com/lysine-dev/okhttp),
  [MaterialKolor](https://github.com/jordond/materialkolor) and
  [Backdrop](https://github.com/Kyant0/AndroidLiquidGlass)
- [tiny-skia](https://github.com/linebender/tiny-skia), which draws, and
  [Symphonia](https://github.com/pdeljanov/Symphonia), which listens
- [OpenStreetMap](https://www.openstreetmap.org/copyright) and its volunteers, for the maps
- The makers of the eighteen open fonts, from Amiri to Vazirmatn

*Settings > About* in the app lists every one of them with its licence. The skills for coding agents in
[`.agents/skills`](.agents/skills) come mostly from [Google](https://github.com/android/skills),
[Theo Browne](https://github.com/t3dotgg/tstack) and [Matt Pocock](https://github.com/mattpocock/skills).

## Licence

[GPL-3.0-or-later](LICENSE). Use it, study it, change it and share it, and keep it free for the next person.
