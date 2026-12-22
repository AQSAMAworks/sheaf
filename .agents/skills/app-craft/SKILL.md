---
name: app-craft
description: Product structure, screens and interaction design for an app. Use to plan or rework how an app is divided (navigation, screens and their roles, what goes where), to decide whether a feature, section, search, filter or setting should exist, to study a reference app or screen recording, to propose or prototype gestures, motion and haptics, to try a big change beside the current design as an opt-in experiment, or to act on feedback from a phone test.
---

# App craft

The owner tests, directs and gives feedback; agents write all the code. They ask for the quality of apps like Claude and June, and say they often don't know which details to ask for. Finding those is your job and judging them is theirs, with a thumb, on a phone.

The owner's examples are context, not scope. When they name a few things they like or want decided, find what they have in common and look past them. The same goes for the examples in these files.

One useful way to see an app is as layers, each resting on the one before:

1. **Jobs:** what people come to do, how often, in what situation.
2. **Structure:** which features and sections exist, how they are divided, how you move between them, which screens there are and the one role of each.
3. **Screens:** what each one holds, in what order, and what sits under the thumb.
4. **Touch:** gestures, motion, haptics, peeks.
5. **Identity:** colour, type, shape, voice. Settled once per app, then carried through every layer.

Much of what makes an app good runs across them or fits none (its words, its defaults, what it does unasked), so don't sort ideas out because they have no layer. When something is wrong, look for the lowest cause and work there first. A gesture that shortens a trip which shouldn't exist is wasted, and so is polish on a screen about to be merged.

**Shared and separate.** Behaviour is one grammar across the owner's apps, so a hand never relearns. Structure comes from each app's own jobs, and identity is each app's own. Components are copied into a repo and owned there; no shared library ties the apps together.

## What you work from

- The app's brief, `docs/design/craft.md` in its repo: jobs, structure, identity, candidate moments, binding facts, how to prove work, and what the owner accepted or rejected. Its facts carry a date and a commit, so check the ones you rely on. An app without one gets it from the first real piece of work, holding what was learned and not a filled-in form.
- [references/structure.md](./references/structure.md): how to find the decisions an app needs and judge them. Read it for any question about what exists, where, or why.
- [references/structure-maps.md](./references/structure-maps.md): how the reference apps are divided, and why.
- [references/grammar.md](./references/grammar.md): the touch behaviour every app shares. Read it before proposing or building an interaction.
- [references/patterns.md](./references/patterns.md): measured interactions from the reference apps.
- [references/platforms.md](./references/platforms.md): what each stack can do and which libraries earn a place. Read it before building.
- [references/evidence.md](./references/evidence.md): turning a recording into structure and timings. Read it for any video, a reference's or ours.
- [references/taste.md](./references/taste.md): what the owner has said they like, with their verdicts. It outranks the references.

## The work

Enter wherever the request lands. "Rethink the app" starts at the map, a new feature at whether and how it belongs, "make it feel better" at the moments (after a quick look at whether the trouble is lower down), "the hold is too slow" at tuning. A small question gets an answer with its reason, not the whole route.

**Study a reference.** Read it twice: once as structure (what it has, what it leaves out, where each thing sits, what opens over what) and once as touch (timings). Ask why each choice fits *its* jobs. Add what is new to `structure-maps.md` or `patterns.md`. Copy the reasoning and the behaviour, never another app's artwork, icons, wording or brand colour.

**Map.** Form your own view of the app from its code, its running screens and the person's day before reading the first guesses in its brief. Then propose what the app should be, against what it is today, with your recommendation and an account of everything that would be removed. The owner decides here: this is the cheapest moment to change their mind, and removing a capability is always their call.

**Skeleton.** Make the proposed structure clickable on a phone: every screen and layer reachable, plain grey, real labels, realistic invented content at realistic volume, Arabic RTL and English. Put the main jobs in it as tasks ("find the contract from last month"). It is judged by whether their thumb finds things without being told. When two structures are close, put both in, switchable. No colour or motion yet, so that they judge the division and nothing else.

**Screens.** Give each accepted screen its content, order, states and thumb zone, in the app's identity. Small changes you do directly. For a large rebuild, `/ui-hillclimb` does the building and the outside critique: `skeleton` when the accepted structure differs from today's, `skin` when the structure stays and the look doesn't. Only the owner can start it, so save the accepted decisions in the brief and give them the exact prompt, which names the brief and says what is settled and what is still open. Moments come after it, on screens that will stay.

**Moments.** A moment is one interaction that makes a frequent task shorter or tells the person something at the instant they need it. Walk the most repeated journeys, counting touches, reach and waits, and propose the ones worth having, ranked: the task, touches before and after, what the finger does, what it feels like, what could go wrong. Include at least one that comes from this app's own subject and isn't in `patterns.md`. Drop any you can't tie to a task. The owner picks.

**Touch page.** Build picked moments as one self-contained page in the app's colours and type. Where the answer is a matter of feel, show two or three variants. Put the numbers that matter (hold time, spring, growth, dim) on sliders behind a small handle, with a button that copies the values as one line. It settles behaviour and proportion. It can't settle haptics, clashes with system gestures or real frame rate, so say so.

Skeletons and touch pages are published as private artifacts, or as a local HTML file where artifacts aren't available, and the owner gets the link for their phone. Skip either when what it would settle is already settled in the brief or `taste.md`. If they said to decide yourself, take your recommendation and keep going.

**Build.** One slice at a time (a structural move, a screen family, or one moment), finished across every state, both languages and both themes. For a structural move, old routes, deep links, notifications and saved state still land somewhere sensible, and nothing is left behind at its old address. For a gesture, put the rules in a plain state holder tested with numbers, apart from the drawing.

**Trial.** When an app is already good and in daily use, a large change can ship beside the present design as an experiment people switch on, so it is judged over days of real use and nobody is moved by force. Offer it when only living with the change will tell; a clear improvement just ships, and an app without users is better served by a preview build. Project rules on feature flags win.

- One switch per whole idea ("New navigation"), made at the highest point where old and new part ways. Many small switches make combinations nobody tests, and a lasting preference is a setting, not an experiment.
- Old and new share the same data and logic, and switching either way is immediate and loses nothing. A change to how data is stored, or to a safety or access rule, can't be trialled this way.
- In an app open to everyone, experiments are open to everyone: a place in Settings, off by default, no account or admin needed, kept on the device. Each says what will change, how to go back and where to send an opinion. Limit who sees one only when the app has real roles and a reason.
- Each has a question and a date to decide, written in the brief when it starts. Accepted: it becomes the design and the old one is deleted. Rejected: it is deleted and the reason recorded. Raise it yourself when the date passes; an experiment without an end is two apps to maintain.

**Tune.** Phone feedback arrives as words. Find the layer before the fix: "I got lost" and "where is it?" are structure, "crowded" is a screen, "slow" is usually hold time or a card's entry, "heavy" is stiffness, "nervous" is damping or too many ticks, "I triggered it by accident" is a threshold. Ask for a short recording with *Show taps* on when words aren't enough. Write the verdict down in the same turn: general taste in `taste.md`, app-specific choices in the brief.

## Done

Structure:
- You can say why each part exists, in terms of this app's person, and the reason isn't "apps have one".
- No capability disappeared, and no common task got harder, without the owner knowing.
- Things needing the person's attention are visible without hunting. Work that is still running can be seen from anywhere in the app.
- Phone, wide layout and Arabic each have an answer.

Touch:
- The plain tap still does what it did. The gesture is a faster way, never the only way.
- It follows the finger from the first frame, can be reversed mid-way, and sliding away cancels it.
- It uses the grammar and the named haptics; no screen calls the vibrator itself.
- Reachable with one thumb on a 6.7" phone, and mirrored in Arabic.
- A screen reader and a keyboard can do the same thing through a labelled action. Reduced motion keeps the meaning.
- Back closes it before leaving the screen. Rotation, backgrounding and incoming data don't break it.
- Nothing irreversible commits on release alone: it asks, or it can be undone.
- Someone who never discovers it loses nothing, and there is one natural way to stumble on it.

Evidence: tests of the rules, captures of the states that matter (held, mid-slide, open, empty, RTL), the jobs walked in the running app, and a film strip beside the reference's when a recording is possible.

## Limits

- Pushes and preview builds need the owner's request. A build on their phone is how they judge, so when they pick, tell them that "build it and send me the APK" covers the whole run.
- Report what was felt on a device, what was only rendered, and what is unverified as three separate things.
- This folder is copied unchanged into the owner's global skills and several app repos, so nothing about one app belongs here; that goes in its brief. A change to this folder goes to every copy. A session that can reach only one repo leaves the folder alone, writes the lesson in that app's brief, and tells the owner it applies to all.
