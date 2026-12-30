# Privacy

Your notes are on your device. Sheaf has no accounts and no server that holds notes, and shows no advertising.

## What never leaves your device by itself

The text and titles of your notes, the names of folders and tags, your pictures, recordings and drawings, and where you
are. None of it is in the usage numbers or the crash reports.

## Usage numbers and crash reports

They help find out what is used and what breaks. In the app from GitHub they are on, and the welcome screen says so, with
a switch; nothing is sent before you leave that screen. In the app from F-Droid they are off until you turn them on.
**Settings > Privacy and lock** turns each off at any time and shows what was sent.

- **How the app is used:** how long a visit lasted, which features were used and how often, how smoothly pages moved, how
  long opening took, roughly how many notes, folders and tags there are, which settings and experiments are on.
- **Where it broke:** the kind of failure, the place in Sheaf's code, and the names of the last steps, such as "opened
  settings". A failure's own message is left out, because it could quote a note.
- **With both:** the app's version, the Android version, the phone's model and memory, its language and its country.

They are sent to [PostHog](https://posthog.com/privacy), in the European Union. Your copy is known by a random number it
made up. It isn't tied to you, and is thrown away when you turn both off. PostHog is told to keep no profile of you and
not to work out a place from your internet address, which any server you connect to sees. When something breaks for the
first time, PostHog opens an issue in a private repository on GitHub that names the kind of failure and where it broke.

## Messages you send

A message to the makers holds what you wrote, its kind, the picture if you kept it, and the app's version, phone model,
Android version, language and experiments. You see all of it before it goes. A picture is never taken of a locked note.
Messages are kept with [Convex](https://www.convex.dev/legal/privacy) and as issues in a private repository on GitHub,
where the makers read them. Deleting a message in the app deletes it from Convex and empties the issue; GitHub may keep
the earlier text in the issue's history until the makers delete it too.

## Sync, if you turn it on

Your notes go only to the place you choose: your own server, a folder, or a hidden folder in your Google Drive. With
encryption on, that place can't read them. It still sees how many files there are, their sizes and when they change.
Without it, whoever runs the place could read your notes. The password can't be recovered.

## Maps

If you add a place to a note, the map and the search come from OpenStreetMap's servers, which see what you look at and
search for. Nothing is asked of them before you have agreed.

## Updates

The app from GitHub, and Sheaf Preview, look there about once a day for a new version. GitHub sees your internet address, as for any page.
You can turn this off.

## Changes and questions

This page changes with the app, and its history is public. Questions: send a message from the app, or open an issue.
