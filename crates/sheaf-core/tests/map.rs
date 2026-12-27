use std::sync::Arc;
use std::time::Instant;

use sheaf_core::{NoteDetails, NoteStore, RelatedBy, RelatedNotes, Style};

fn store() -> (tempfile::TempDir, Arc<NoteStore>) {
    let dir = tempfile::tempdir().unwrap();
    let store = NoteStore::open(dir.path().to_string_lossy().into_owned()).unwrap();
    (dir, store)
}

fn note(store: &NoteStore, markdown: &str) -> String {
    store.import_markdown(markdown.into()).unwrap()
}

fn marked(snippet: &str, start: u32, end: u32) -> String {
    let units: Vec<u16> = snippet.encode_utf16().collect();
    String::from_utf16(&units[start as usize..end as usize]).unwrap()
}

fn between<'a>(all: &'a [RelatedNotes], a: &str, b: &str) -> Option<&'a RelatedNotes> {
    all.iter()
        .find(|r| (r.from == a && r.to == b) || (r.from == b && r.to == a))
}

/// Notes that have nothing to do with one another, so a word two others share is rare.
fn others(store: &NoteStore) {
    for text in [
        "# Laundry\n\nDarks on cold, towels on hot.",
        "# Wifi\n\nThe router sits behind the sofa.",
        "# Bike\n\nPump the tyres and oil the chain.",
        "# Garden\n\nTomatoes go outside in spring.",
        "# Guitar\n\nPractise the bridge slowly.",
        "# مقاسات\n\nعرض الباب تسعون سنتيمترا.",
        "# Taxes\n\nReceipts live in the blue box.",
        "# Running\n\nFive kilometres without stopping.",
    ] {
        note(store, text);
    }
}

#[test]
fn links_are_those_between_two_live_notes() {
    let (_dir, store) = store();
    let trip = note(&store, "# Trip\n\nPack light.");
    let plan = note(
        &store,
        &format!(
            "# Plan\n\nFirst. See [Trip](sheaf://note/{trip}) for dates. Again [Trip](sheaf://note/{trip})."
        ),
    );
    let own = store.create_note().unwrap();
    store.trash_note(own.clone()).unwrap();
    note(
        &store,
        &format!(
            "# Old\n\n[gone](sheaf://note/{own}) and [never](sheaf://note/{})",
            "0".repeat(32)
        ),
    );
    let links = store.map_links().unwrap();
    assert_eq!(links.len(), 1);
    let link = &links[0];
    assert_eq!((&link.from, &link.to), (&plan, &trip));
    assert_eq!(link.snippet, "See Trip for dates.");
    assert_eq!(
        marked(&link.snippet, link.link.start, link.link.end),
        "Trip"
    );

    // A locked note tells of no links; one in the trash neither gives nor takes any.
    let locked = NoteDetails {
        locked: true,
        ..Default::default()
    };
    store.set_details(plan.clone(), locked).unwrap();
    assert!(store.map_links().unwrap().is_empty());
    store.set_details(plan, NoteDetails::default()).unwrap();
    assert_eq!(store.map_links().unwrap().len(), 1);
    store.trash_note(trip).unwrap();
    assert!(store.map_links().unwrap().is_empty());
}

#[test]
fn a_note_that_says_anothers_title_is_related_to_it() {
    let (_dir, store) = store();
    others(&store);
    let trip = note(&store, "# رحلة إسطنبول\n\nأربعة أيام، والفندق قرب البرج.");
    let budget = note(
        &store,
        "# ميزانية\n\nالإيجار أولا. خصصت مبلغا لرحلة ثم رِحلة اسطنبول في الربيع. وبعدها الباقي.",
    );
    let related = store.related_notes(3).unwrap();
    let found =
        between(&related, &trip, &budget).expect("the title is said, whatever its spelling");
    assert_eq!((&found.from, &found.to), (&budget, &trip));
    let RelatedBy::Named { snippet, at } = &found.by else {
        panic!("{:?}", found.by)
    };
    assert_eq!(snippet, "خصصت مبلغا لرحلة ثم رِحلة اسطنبول في الربيع.");
    assert_eq!(marked(snippet, at.start, at.end), "رِحلة اسطنبول");
    assert_eq!(related[0], *found, "the surest comes first");
}

#[test]
fn rare_words_and_tags_in_common_relate_two_notes() {
    let (_dir, store) = store();
    others(&store);
    let sourdough = note(
        &store,
        "# Sourdough\n\nFeed the starter twice, then flour and salt. #baking",
    );
    let pizza = note(
        &store,
        "# Pizza night\n\nUse the starter, strong flour and a hot stone. #baking",
    );
    let book = note(&store, "# Reading\n\nA book on bread and nothing else.");
    let related = store.related_notes(3).unwrap();
    let found = between(&related, &sourdough, &pizza).unwrap();
    let RelatedBy::Shared { tags, words } = &found.by else {
        panic!("{:?}", found.by)
    };
    assert_eq!(tags, &["baking"]);
    assert_eq!(words, &["flour", "starter"]);
    assert!(
        between(&related, &book, &pizza).is_none(),
        "one word by chance isn't enough"
    );
    assert_eq!(related.len(), 1, "{related:#?}");

    // Once linked, or locked, or thrown away, there is nothing to suggest.
    let doc = store.load_note(pizza.clone(), 7).unwrap();
    doc.link_note(sourdough.clone(), "Sourdough".into())
        .unwrap();
    store.save_note(pizza.clone(), doc).unwrap();
    assert!(store.related_notes(3).unwrap().is_empty());
    let tea = note(&store, "# Focaccia\n\nStarter, flour, olive oil. #baking");
    assert!(between(&store.related_notes(3).unwrap(), &tea, &pizza).is_some());
    let locked = NoteDetails {
        locked: true,
        ..Default::default()
    };
    store.set_details(tea.clone(), locked).unwrap();
    assert!(store.related_notes(3).unwrap().is_empty());
    store
        .set_details(tea.clone(), NoteDetails::default())
        .unwrap();
    store.trash_note(tea).unwrap();
    assert!(store.related_notes(3).unwrap().is_empty());
}

#[test]
fn everyday_words_relate_nothing() {
    let (_dir, store) = store();
    others(&store);
    let plan = note(
        &store,
        "# Q1 plan\n\nStart with a question for the customer, daily.",
    );
    let app = note(
        &store,
        "# The app\n\nStart from that Question. Ask a customer.",
    );
    let list = note(&store, "# قائمة القراءة\n\nخمسة كتب هذا العام، يوميا.");
    let things = note(&store, "# الأشياء اليومية\n\nقائمة طويلة من كتاب.");
    let related = store.related_notes(3).unwrap();
    assert!(between(&related, &plan, &app).is_none(), "{related:#?}");
    assert!(between(&related, &list, &things).is_none(), "{related:#?}");

    // What one is about and the other speaks of, twice over, is something else, and it is written as in the middle of a sentence.
    let kitchen = note(&store, "# Kitchen lamps\n\nBrass ones, over the sink.");
    let shop = note(
        &store,
        "# Saturday\n\nLook for lamps, and the Kitchen paint, too.",
    );
    let related = store.related_notes(3).unwrap();
    let found = between(&related, &kitchen, &shop).unwrap();
    let RelatedBy::Shared { words, .. } = &found.by else {
        panic!("{:?}", found.by)
    };
    assert_eq!(words, &["Kitchen", "lamps"]);
}

/// Notes made to one pattern, and a title so short that everyone says it.
#[test]
fn a_series_and_a_word_of_a_title_are_not_offered() {
    let (_dir, store) = store();
    others(&store);
    note(&store, "# Sleep\n\nThe phone stays outside the room.");
    for n in 1..=8 {
        note(
            &store,
            &format!("# Week {n} in numbers\n\nWeight, hours of sleep, and kilometres walked."),
        );
    }
    assert!(store.related_notes(6).unwrap().is_empty());
}

#[test]
fn linking_uses_the_words_that_are_there_and_can_be_taken_back() {
    let (_dir, store) = store();
    let trip = note(&store, "# Trip v2 👋\n\nPack light.");
    let plan = note(
        &store,
        "# Plan\n\n`trip v2 👋` in code. Then trip V2 👋, twice: Trip v2 👋.\n\n- done",
    );
    let before = store.export_markdown(plan.clone()).unwrap();
    let doc = store.load_note(plan.clone(), 9).unwrap();
    let placed = doc.link_note(trip.clone(), "Trip v2 👋".into()).unwrap();
    assert!(!placed.added);
    let url = format!("sheaf://note/{trip}");
    let linked = |doc: &sheaf_core::NoteDoc| -> Vec<String> {
        doc.blocks()
            .iter()
            .flat_map(|b| b.spans.iter())
            .filter(|s| s.styles.contains(&Style::Link { url: url.clone() }))
            .map(|s| s.text.clone())
            .collect()
    };
    assert_eq!(linked(&doc), ["trip V2 👋"]);
    // The next one takes the words after it, and then there are none left to take.
    let second = doc.link_note(trip.clone(), "Trip v2 👋".into()).unwrap();
    assert_eq!((second.added, linked(&doc).len()), (false, 2));
    let third = doc.link_note(trip.clone(), "Trip v2 👋".into()).unwrap();
    assert!(third.added);
    assert_eq!(doc.blocks().last().unwrap().spans[0].text, "Trip v2 👋");
    for placed in [third.clone(), second, placed.clone()] {
        assert!(doc.unlink_note(trip.clone(), placed).unwrap());
    }
    assert!(
        !doc.unlink_note(trip.clone(), third).unwrap(),
        "it has gone already"
    );
    store.save_note(plan.clone(), doc.clone()).unwrap();
    assert_eq!(store.export_markdown(plan).unwrap(), before);

    // Written over since, a line that was added stays.
    let added = doc.link_note(trip.clone(), "Not said here".into()).unwrap();
    doc.insert_text(added.block.clone(), 0, "See ".into())
        .unwrap();
    assert!(!doc.unlink_note(trip.clone(), added).unwrap());
    // As does one that something was put under.
    let added = doc.link_note(trip.clone(), "Nor here".into()).unwrap();
    doc.insert_block(
        Some(added.block.clone()),
        0,
        sheaf_core::BlockKind::Paragraph,
        "Kept".into(),
    )
    .unwrap();
    assert!(!doc.unlink_note(trip.clone(), added).unwrap());
    // And one undo takes a link back as a whole.
    assert_eq!(linked(&doc).len(), 2);
    doc.link_note(trip.clone(), "Trip v2 👋".into()).unwrap();
    assert!(doc.undo().unwrap());
    assert_eq!(linked(&doc).len(), 2);
}

#[test]
fn a_large_library_is_read_quickly() {
    let (_dir, store) = store();
    let mut seed = 7u64;
    let mut next = |n: u64| {
        seed = seed
            .wrapping_mul(6364136223846793005)
            .wrapping_add(1442695040888963407);
        (seed >> 33) % n
    };
    for i in 0..400 {
        let words: Vec<String> = (0..180)
            .map(|_| {
                let n = next(6000);
                (0..5)
                    .map(|p| char::from(b'a' + ((n >> (p * 3)) % 23) as u8))
                    .collect()
            })
            .collect();
        note(
            &store,
            &format!("# Title {} {i}\n\n{}", words[0], words.join(" ")),
        );
    }
    let start = Instant::now();
    let related = store.related_notes(3).unwrap();
    // Far under this in a release build; a debug one on a busy machine still isn't minutes.
    assert!(start.elapsed().as_secs() < 20, "{:?}", start.elapsed());
    let mut given = std::collections::HashMap::new();
    for r in &related {
        *given.entry(r.from.clone()).or_insert(0) += 1;
        *given.entry(r.to.clone()).or_insert(0) += 1;
    }
    assert!(given.values().all(|&n| n <= 3));
}
