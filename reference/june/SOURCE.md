# June, trimmed, to read from

June is a journal for Android with fine work on pictures, places, voice and music. These are the parts of its source
worth having at hand while the same things are built here. **Nothing here is compiled**: no module includes this folder.

- Upstream: https://github.com/DenserMeerkat/June
- Version: commit `49e4501a8ec4dd6ae3f33c8c8b1bab385dbf1df7` (14 December 2026)
- Licence: GNU General Public License, version 3, in `LICENSE`. The project doesn't say "or any later version".
- Files are copied byte for byte. Only their folders are shorter: `app/` was `app/src/main/java/com/denser/june/presentation/`
  and `core/` was `core/src/main/java/com/denser/june/core/`.

## Before using any of it

Sheaf is GPL-3.0-**or-later**. A file with code copied from here stays under version 3 only, says so in its header and
names June. Write the idea anew instead, as everything taken from June so far has been, and Sheaf keeps its own licence.
June's look, icons, names and pictures are its own and none of them are here.

## What to look for where

| Topic | Read |
| --- | --- |
| Several pictures as one mosaic | `app/screens/editor/components/JournalItemsPreview.kt`, `app/components/journal/JournalMediaItem.kt`, `JournalMosaicCard.kt` |
| Pictures full screen, their details | `app/components/JuneMediaLightbox.kt`, `app/components/lightbox/`, `core/media/exif/` |
| Making pictures and videos smaller | `core/media/compress/`, `app/screens/settings/MediaCompressionTiles.kt` |
| Colours out of a picture | `core/media/color/` |
| A place and its map | `app/components/JuneMap.kt`, `app/screens/editor/components/JournalMapItem.kt`, `components/dialogs/AddLocationDialog.kt`, `app/utils/Map*.kt` |
| Recording and playing sound | `app/utils/AudioRecordManager.kt`, `app/screens/editor/screens/RecordAudioScreen.kt`, `app/screens/editor/components/audio/` |
| Songs: search, links, a trimmed clip | `app/screens/editor/components/song/`, `core/data/remote/`, `core/data/repository/` |
| A timeline of days, media, places | `app/screens/timeline/` |
| Tags with icons and colours | `app/components/tags/` |
| Search with filters | `core/domain/search/`, `app/screens/search/` |
| Automatic backup | `core/domain/backup/AutoBackupManager.kt`, `core/data/backup/`, `app/screens/settings/AutoBackupOptionsBottomSheet.kt` |
| Import from Day One, Daily You, Diarium, StoryPad | `core/data/importers/` |

## Left out

Billing and everything behind "June Plus", the Play and F-Droid flavours, Google Drive, its sync engine, locks, settings
and theme screens, navigation, tests, resources, translations, fonts, artwork, store texts, build files and schemas; and
the icon and emoji pickers, whose list was taken from another project whose licence wasn't looked into.

To update: check out the new version, copy the same files, and change the commit above.
