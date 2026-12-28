use sheaf_core::{
    BlockKind, COMPACT_AFTER, CaptionStyle, NoteDoc, NoteSort, NoteStore, NoteView, PictureLayout,
    Style,
};
use std::sync::Arc;

fn store() -> (tempfile::TempDir, Arc<NoteStore>) {
    let dir = tempfile::tempdir().unwrap();
    let store = NoteStore::open(dir.path().to_string_lossy().into_owned()).unwrap();
    (dir, store)
}

fn write(note: &NoteDoc, title: &str, lines: &[&str]) {
    note.set_title(title.into()).unwrap();
    let start = note.blocks().len() as u32;
    for (i, line) in lines.iter().enumerate() {
        note.insert_block(None, start + i as u32, BlockKind::Paragraph, (*line).into())
            .unwrap();
    }
}

#[test]
fn a_saved_note_reloads_with_its_blocks_and_styles() {
    let (dir, store) = store();
    let id = store.create_note().unwrap();
    let note = store.load_note(id.clone(), 1).unwrap();
    write(&note, "Groceries", &["milk", "bread"]);
    let first = note.blocks()[0].id.clone();
    note.add_style(first, 0, 4, Style::Bold).unwrap();
    assert!(store.save_note(id.clone(), note.clone()).unwrap());
    assert!(
        !store.save_note(id.clone(), note.clone()).unwrap(),
        "nothing new to save"
    );
    drop(store);

    let reopened = NoteStore::open(dir.path().to_string_lossy().into_owned()).unwrap();
    let again = reopened.load_note(id, 2).unwrap();
    assert_eq!(again.title(), "Groceries");
    assert_eq!(again.blocks(), note.blocks());
}

#[test]
fn many_saves_compact_into_a_snapshot_without_losing_anything() {
    let (_dir, store) = store();
    let id = store.create_note().unwrap();
    let note = store.load_note(id.clone(), 1).unwrap();
    let block = note
        .insert_block(None, 0, BlockKind::Paragraph, String::new())
        .unwrap();
    let rounds = COMPACT_AFTER as u32 * 2 + 5;
    for i in 0..rounds {
        note.insert_text(block.clone(), i, "x".into()).unwrap();
        store.save_note(id.clone(), note.clone()).unwrap();
    }
    let again = store.load_note(id, 2).unwrap();
    let len: usize = again.blocks()[0]
        .spans
        .iter()
        .map(|s| s.text.chars().count())
        .sum();
    assert_eq!(len, rounds as usize);
}

#[test]
fn two_copies_of_one_note_both_keep_their_edits() {
    let (_dir, store) = store();
    let id = store.create_note().unwrap();
    let a = store.load_note(id.clone(), 1).unwrap();
    let b = store.load_note(id.clone(), 2).unwrap();
    write(&a, "From A", &["a line"]);
    store.save_note(id.clone(), a).unwrap();
    b.insert_block(None, 0, BlockKind::Paragraph, "b line".into())
        .unwrap();
    store.save_note(id.clone(), b).unwrap();

    let merged = store.load_note(id.clone(), 3).unwrap();
    let text = merged.plain_text();
    assert!(text.contains("a line") && text.contains("b line"), "{text}");
    // The index has both copies' text too.
    assert_eq!(store.search("b line".into(), 10).unwrap().len(), 1);
    assert_eq!(store.search("a line".into(), 10).unwrap().len(), 1);
}

#[test]
fn remote_changes_merge_and_create_unknown_notes() {
    let (_dir, phone) = store();
    let (_dir2, laptop) = store();
    let id = phone.create_note().unwrap();
    let note = phone.load_note(id.clone(), 1).unwrap();
    write(&note, "Trip", &["passport"]);
    phone.save_note(id.clone(), note).unwrap();

    let all = phone.export_note(id.clone(), Vec::new()).unwrap();
    assert!(laptop.merge_remote(id.clone(), all.clone()).unwrap());
    assert!(
        !laptop.merge_remote(id.clone(), all).unwrap(),
        "already merged"
    );
    assert_eq!(laptop.note(id.clone()).unwrap().unwrap().title, "Trip");
    assert_eq!(
        laptop.load_note(id, 2).unwrap().plain_text(),
        "Trip\npassport"
    );
}

#[test]
fn listing_trash_restore_and_delete() {
    let (_dir, store) = store();
    let keep = store.create_note().unwrap();
    let gone = store.create_note().unwrap();
    let note = store.load_note(keep.clone(), 1).unwrap();
    write(&note, "Keep", &["a   long\n\nbody"]);
    // Times are in milliseconds; this save is later than both notes.
    std::thread::sleep(std::time::Duration::from_millis(3));
    store.save_note(keep.clone(), note).unwrap();

    let listed = store.list_notes(false).unwrap();
    assert_eq!(listed.len(), 2);
    assert_eq!(listed[0].id, keep, "most recently changed first");
    assert_eq!(
        listed[0].preview, "a long\nbody",
        "lines stay apart, spaces inside them are squeezed"
    );

    store.trash_note(gone.clone()).unwrap();
    assert_eq!(store.list_notes(false).unwrap().len(), 1);
    assert_eq!(store.list_notes(true).unwrap()[0].id, gone);
    store.restore_note(gone.clone()).unwrap();
    assert_eq!(store.list_notes(true).unwrap().len(), 0);

    store.delete_note(gone.clone()).unwrap();
    assert!(store.note(gone.clone()).unwrap().is_none());
    assert!(store.load_note(gone, 1).is_err());
}

#[test]
fn search_finds_arabic_and_english_substrings_regardless_of_spelling() {
    let (_dir, store) = store();
    let notes = [
        (
            "مذكرة الصيدلة",
            vec!["كَتَبَ أحمدُ الدرسَ عن الأدوية المضادة للالتهاب"],
        ),
        ("Pharmacology", vec!["Aspirin and NSAIDs", "Café notes"]),
        ("Shopping", vec!["milk, eggs"]),
    ];
    for (title, lines) in &notes {
        let id = store.create_note().unwrap();
        let note = store.load_note(id.clone(), 1).unwrap();
        write(&note, title, lines);
        store.save_note(id, note).unwrap();
    }

    let hits = store.search("احمد الدرس".into(), 10).unwrap();
    assert_eq!(hits.len(), 1);
    let hit = &hits[0];
    let units: Vec<u16> = hit.snippet.encode_utf16().collect();
    let shown: Vec<String> = hit
        .snippet_highlights
        .iter()
        .map(|h| String::from_utf16(&units[h.start as usize..h.end as usize]).unwrap())
        .collect();
    assert_eq!(shown, ["أحمدُ", "الدرسَ"]);

    // Substring, case and accents.
    assert_eq!(
        store.search("nsaid".into(), 10).unwrap()[0].title,
        "Pharmacology"
    );
    assert_eq!(
        store.search("cafe".into(), 10).unwrap()[0].title,
        "Pharmacology"
    );
    // Title matches rank above body matches.
    assert_eq!(
        store.search("pharma".into(), 10).unwrap()[0].title,
        "Pharmacology"
    );
    // Short words still work, through LIKE.
    assert_eq!(store.search("eg".into(), 10).unwrap()[0].title, "Shopping");
    // Quotes in queries are just characters.
    assert!(store.search("\"milk".into(), 10).unwrap().is_empty());
    assert!(store.search("   ".into(), 10).unwrap().is_empty());

    // Trashed notes don't show up.
    let shopping = store.search("milk".into(), 10).unwrap()[0].id.clone();
    store.trash_note(shopping).unwrap();
    assert!(store.search("milk".into(), 10).unwrap().is_empty());
}

#[test]
fn title_highlights_mark_the_match_in_the_whole_title() {
    let (_dir, store) = store();
    let id = store.create_note().unwrap();
    let note = store.load_note(id.clone(), 1).unwrap();
    write(&note, "Launch plan", &["Beta on Sunday"]);
    store.save_note(id, note).unwrap();

    let hit = &store.search("plan".into(), 10).unwrap()[0];
    let units: Vec<u16> = hit.title.encode_utf16().collect();
    let shown: Vec<String> = hit
        .title_highlights
        .iter()
        .map(|h| String::from_utf16(&units[h.start as usize..h.end as usize]).unwrap())
        .collect();
    assert_eq!(shown, ["plan"]);
}

#[test]
fn attachments_are_stored_once_and_cleaned_up_when_unused() {
    let (_dir, store) = store();
    let hash = store
        .put_attachment(b"png bytes".to_vec(), "image/png".into())
        .unwrap();
    assert_eq!(hash.len(), 64);
    assert_eq!(
        store
            .put_attachment(b"png bytes".to_vec(), "image/png".into())
            .unwrap(),
        hash
    );
    let path = store.attachment_path(hash.clone()).unwrap();
    assert_eq!(std::fs::read(&path).unwrap(), b"png bytes");
    assert!(store.attachment_path("../../etc/passwd".into()).is_none());

    let id = store.create_note().unwrap();
    let note = store.load_note(id.clone(), 1).unwrap();
    note.insert_block(
        None,
        0,
        BlockKind::Image {
            attachment: hash.clone(),
            width: 0,
            side: 50,
            layout: PictureLayout::Grid,
            caption: CaptionStyle::default(),
            original: String::new(),
            cut: String::new(),
        },
        String::new(),
    )
    .unwrap();
    store.save_note(id, note).unwrap();
    // Young or used attachments stay.
    assert_eq!(store.remove_unused_attachments().unwrap(), 0);
    assert!(store.attachment_path(hash).is_some());
}

#[test]
fn hashtags_and_todos_are_indexed_and_filterable() {
    let (_dir, store) = store();
    let id = store.create_note().unwrap();
    let note = store.load_note(id.clone(), 1).unwrap();
    write(
        &note,
        "Trip #Travel",
        &["pack for #سفر", "no #tags in code"],
    );
    let code = note.blocks()[1].id.clone();
    note.set_kind(
        code,
        BlockKind::Code {
            language: String::new(),
        },
    )
    .unwrap();
    note.insert_block(
        None,
        2,
        BlockKind::Todo {
            checked: false,
            done_at: None,
        },
        "passport".into(),
    )
    .unwrap();
    note.insert_block(
        None,
        3,
        BlockKind::Todo {
            checked: true,
            done_at: None,
        },
        "tickets #travel".into(),
    )
    .unwrap();
    store.save_note(id.clone(), note.clone()).unwrap();
    let other = store.create_note().unwrap();

    let summary = store.note(id.clone()).unwrap().unwrap();
    assert_eq!(summary.tags, ["Travel", "سفر"]);
    assert_eq!((summary.open_todos, summary.done_todos), (1, 1));

    let ids = |view| -> Vec<String> {
        store
            .list_view(view, NoteSort::Edited)
            .unwrap()
            .into_iter()
            .map(|n| n.id)
            .collect()
    };
    assert_eq!(
        ids(NoteView::Tagged {
            tag: "#travel".into()
        }),
        [id.as_str()]
    );
    assert_eq!(
        ids(NoteView::Tagged {
            tag: "سفر".into()
        }),
        [id.as_str()]
    );
    assert!(
        ids(NoteView::Tagged { tag: "tags".into() }).is_empty(),
        "code blocks hold no tags"
    );
    assert_eq!(ids(NoteView::Todos), [id.as_str()]);
    assert_eq!(ids(NoteView::All).len(), 2);
    assert!(ids(NoteView::Unfiled).contains(&other));

    let tags = store.list_tags().unwrap();
    assert_eq!(tags.len(), 2);
    assert!(tags.iter().all(|t| t.note_count == 1));

    store.trash_note(id.clone()).unwrap();
    assert!(
        store.list_tags().unwrap().is_empty(),
        "trashed notes don't count"
    );
}

#[test]
fn pins_and_folders_live_in_the_note_and_sync() {
    let (_dir, store) = store();
    let id = store.create_note().unwrap();
    let work = store.create_folder("  Work   stuff ".into(), None).unwrap();
    let projects = store
        .create_folder("Projects".into(), Some(work.clone()))
        .unwrap();
    store.set_pinned(id.clone(), true).unwrap();
    store.move_note(id.clone(), Some(projects.clone())).unwrap();

    let summary = store.note(id.clone()).unwrap().unwrap();
    assert!(summary.pinned);
    assert_eq!(summary.folder.as_deref(), Some(projects.as_str()));
    let folders = store.list_folders().unwrap();
    assert_eq!(folders.len(), 2);
    let projects_info = folders.iter().find(|f| f.id == projects).unwrap();
    assert_eq!(projects_info.parent.as_deref(), Some(work.as_str()));
    assert_eq!(projects_info.note_count, 1);
    assert_eq!(
        folders.iter().find(|f| f.id == work).unwrap().name,
        "Work stuff"
    );
    assert_eq!(
        store
            .list_view(NoteView::Pinned, NoteSort::Edited)
            .unwrap()
            .len(),
        1
    );

    // The pin and folder travel with the note.
    let (_dir2, phone) = store_pair();
    phone
        .merge_remote(id.clone(), store.export_note(id.clone(), vec![]).unwrap())
        .unwrap();
    let copy = phone.load_note(id.clone(), 9).unwrap();
    assert!(copy.pinned());
    assert_eq!(copy.folder(), Some(projects.clone()));
    // The phone doesn't know the folder, so it lists the note as unfiled.
    assert_eq!(
        phone
            .list_view(NoteView::Unfiled, NoteSort::Edited)
            .unwrap()
            .len(),
        1
    );

    // A folder can't move inside its own child.
    assert!(
        store
            .move_folder(work.clone(), Some(projects.clone()))
            .is_err()
    );

    // Deleting a folder moves what it held up a level.
    store.delete_folder(projects.clone()).unwrap();
    let summary = store.note(id.clone()).unwrap().unwrap();
    assert_eq!(summary.folder.as_deref(), Some(work.as_str()));
    store.delete_folder(work).unwrap();
    assert_eq!(store.note(id.clone()).unwrap().unwrap().folder, None);
    assert!(store.list_folders().unwrap().is_empty());

    assert!(store.create_folder("   ".into(), None).is_err());
    assert!(store.move_note(id, Some("nope".into())).is_err());
}

#[test]
fn an_open_copy_keeps_its_edits_when_the_store_pins_the_note() {
    let (_dir, store) = store();
    let id = store.create_note().unwrap();
    let open = store.load_note(id.clone(), 1).unwrap();
    store.set_pinned(id.clone(), true).unwrap();
    write(&open, "Still here", &[]);
    store.save_note(id.clone(), open).unwrap();
    let summary = store.note(id).unwrap().unwrap();
    assert!(summary.pinned, "the pin survives the older copy's save");
    assert_eq!(summary.title, "Still here");
}

fn store_pair() -> (tempfile::TempDir, Arc<NoteStore>) {
    store()
}
