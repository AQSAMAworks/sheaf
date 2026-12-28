use super::slim_rows::with_wide_rows;
use sheaf_core::{
    BlockKind, CaptionStyle, LibraryCounts, NoteDetails, NoteDoc, NoteSort, NoteStore, NoteView,
    PictureLayout, Style,
};
use std::collections::HashMap;
use std::sync::Arc;
use std::time::Duration;

fn store() -> (tempfile::TempDir, Arc<NoteStore>) {
    let dir = tempfile::tempdir().unwrap();
    let store = NoteStore::open(path(&dir)).unwrap();
    (dir, store)
}

fn path(dir: &tempfile::TempDir) -> String {
    dir.path().to_string_lossy().into_owned()
}

fn note(store: &NoteStore, title: &str, lines: &[&str]) -> String {
    let id = store.create_note().unwrap();
    let doc = store.load_note(id.clone(), 1).unwrap();
    doc.set_title(title.into()).unwrap();
    for (i, line) in lines.iter().enumerate() {
        doc.insert_block(None, i as u32, BlockKind::Paragraph, (*line).into())
            .unwrap();
    }
    store.save_note(id.clone(), doc).unwrap();
    id
}

/// Lets the clock move on, so times stored next are later.
fn tick() {
    std::thread::sleep(Duration::from_millis(3));
}

fn titles(store: &NoteStore, view: NoteView, sort: NoteSort) -> Vec<String> {
    store
        .list_view(view, sort)
        .unwrap()
        .into_iter()
        .map(|n| n.title)
        .collect()
}

#[test]
fn lists_sort_by_edit_creation_or_title() {
    let (_dir, store) = store();
    let banana = note(&store, "banana", &[]);
    tick();
    note(&store, "", &["no title, newest"]);
    tick();
    note(&store, "Éclair", &[]);
    tick();
    note(&store, "apple pie", &[]);
    tick();
    note(&store, "Apple", &[]);
    tick();
    note(&store, "أحمد", &[]);
    tick();
    // Editing banana last makes it the most recently changed, not the newest.
    let doc = store.load_note(banana.clone(), 2).unwrap();
    doc.set_title("Banana".into()).unwrap();
    store.save_note(banana, doc).unwrap();

    assert_eq!(
        titles(&store, NoteView::All, NoteSort::Edited),
        ["Banana", "أحمد", "Apple", "apple pie", "Éclair", ""]
    );
    assert_eq!(
        titles(&store, NoteView::All, NoteSort::Created),
        ["أحمد", "Apple", "apple pie", "Éclair", "", "Banana"]
    );
    assert_eq!(
        titles(&store, NoteView::All, NoteSort::Title),
        ["Apple", "apple pie", "Banana", "Éclair", "أحمد", ""]
    );
    // Every order lists the same notes.
    for sort in [NoteSort::Edited, NoteSort::Created, NoteSort::Title] {
        let mut ids: Vec<String> = store
            .list_view(NoteView::All, sort)
            .unwrap()
            .into_iter()
            .map(|n| n.id)
            .collect();
        ids.sort();
        let mut all: Vec<String> = store
            .list_notes(false)
            .unwrap()
            .into_iter()
            .map(|n| n.id)
            .collect();
        all.sort();
        assert_eq!(ids, all);
    }
}

#[test]
fn a_duplicate_has_the_same_content_and_a_life_of_its_own() {
    let (_dir, store) = store();
    let folder = store.create_folder("Recipes".into(), None).unwrap();
    let id = store.create_note().unwrap();
    let doc = store.load_note(id.clone(), 1).unwrap();
    doc.set_title("Bread #baking".into()).unwrap();
    let list = doc
        .insert_block(None, 0, BlockKind::Bullet, "flour".into())
        .unwrap();
    doc.insert_block(Some(list.clone()), 0, BlockKind::Bullet, "rye".into())
        .unwrap();
    doc.insert_block(
        None,
        1,
        BlockKind::Todo {
            checked: false,
            done_at: None,
        },
        "knead 🙂 well".into(),
    )
    .unwrap();
    doc.add_style(list.clone(), 0, 5, Style::Bold).unwrap();
    doc.insert_text(list.clone(), 5, " secret".into()).unwrap();
    doc.delete_text(list, 5, 7).unwrap();
    doc.set_pinned(true).unwrap();
    store.save_note(id.clone(), doc.clone()).unwrap();
    store.move_note(id.clone(), Some(folder.clone())).unwrap();
    tick();

    let copy_id = store.duplicate_note(id.clone()).unwrap();
    assert_ne!(copy_id, id);
    let original = store.note(id.clone()).unwrap().unwrap();
    let copy = store.note(copy_id.clone()).unwrap().unwrap();
    assert_eq!(copy.title, original.title);
    assert_eq!(copy.preview, original.preview);
    assert_eq!(copy.folder.as_deref(), Some(folder.as_str()));
    assert_eq!(copy.tags, ["baking"]);
    assert_eq!((copy.open_todos, copy.word_count), (1, original.word_count));
    assert!(original.pinned && !copy.pinned);
    assert!(copy.created_at > original.created_at);

    let shape = |doc: &NoteDoc| -> Vec<_> {
        doc.blocks()
            .into_iter()
            .map(|b| (b.depth, b.kind, b.spans))
            .collect()
    };
    let copy_doc = store.load_note(copy_id.clone(), 3).unwrap();
    assert_eq!(
        shape(&copy_doc),
        shape(&store.load_note(id.clone(), 4).unwrap())
    );
    assert!(
        copy_doc.blocks()[1].parent.as_deref() == Some(copy_doc.blocks()[0].id.as_str()),
        "nesting is kept"
    );
    // The copy's history starts fresh: text deleted from the original isn't in it.
    let history = store.export_note(copy_id.clone(), vec![]).unwrap();
    assert!(!history.windows(6).any(|w| w == b"secret"));
    assert!(
        store
            .export_note(id.clone(), vec![])
            .unwrap()
            .windows(6)
            .any(|w| w == b"secret")
    );

    // Indexed like any note, and changing one leaves the other alone.
    assert_eq!(store.search("knead".into(), 10).unwrap().len(), 2);
    assert_eq!(
        store
            .list_view(
                NoteView::Tagged {
                    tag: "baking".into()
                },
                NoteSort::Edited
            )
            .unwrap()
            .len(),
        2
    );
    copy_doc.set_title("Rye bread".into()).unwrap();
    store.save_note(copy_id, copy_doc).unwrap();
    assert_eq!(store.note(id).unwrap().unwrap().title, "Bread #baking");
}

#[test]
fn purging_the_trash_deletes_only_notes_trashed_before_the_cutoff() {
    let (dir, store) = store();
    let hash = store
        .put_attachment(b"picture".to_vec(), "image/png".into())
        .unwrap();
    let old = note(&store, "old", &["#gone"]);
    let doc = store.load_note(old.clone(), 2).unwrap();
    doc.insert_block(
        None,
        1,
        BlockKind::Image {
            attachment: hash,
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
    store.save_note(old.clone(), doc).unwrap();
    let recent = note(&store, "recent", &[]);
    let live = note(&store, "live", &[]);

    assert_eq!(store.note(live.clone()).unwrap().unwrap().trashed_at, None);
    store.trash_note(old.clone()).unwrap();
    let old_at = store
        .note(old.clone())
        .unwrap()
        .unwrap()
        .trashed_at
        .unwrap();
    tick();
    store.trash_note(recent.clone()).unwrap();
    let recent_at = store
        .note(recent.clone())
        .unwrap()
        .unwrap()
        .trashed_at
        .unwrap();
    assert!(recent_at > old_at);

    assert_eq!(
        store.purge_trash(old_at).unwrap(),
        0,
        "the cutoff is exclusive"
    );
    assert_eq!(store.purge_trash(old_at + 1).unwrap(), 1);
    assert!(store.note(old).unwrap().is_none());
    assert!(store.search("old".into(), 10).unwrap().is_empty());
    assert_eq!(
        store.note(recent.clone()).unwrap().unwrap().trashed_at,
        Some(recent_at)
    );
    assert!(store.note(live.clone()).unwrap().is_some());

    let db = rusqlite::Connection::open(dir.path().join("sheaf.db")).unwrap();
    let left = |table: &str| -> i64 {
        db.query_row(&format!("SELECT count(*) FROM {table}"), [], |r| r.get(0))
            .unwrap()
    };
    assert_eq!(
        left("note_attachments"),
        0,
        "the picture is no longer in use"
    );
    assert_eq!(left("note_tags"), 0);
    assert_eq!(left("notes_fts"), 2);

    store.restore_note(recent.clone()).unwrap();
    assert_eq!(store.note(recent).unwrap().unwrap().trashed_at, None);
    assert_eq!(
        store.purge_trash(i64::MAX).unwrap(),
        0,
        "live notes are never purged"
    );
}

#[test]
fn summaries_count_words_and_point_at_the_first_picture() {
    let (_dir, store) = store();
    let id = note(
        &store,
        "Hello world",
        &[
            "كَتَبَ أحمدُ الدرسَ",
            "don't stop — well-known, 3.14 and 1,000 🙂",
            "日本語",
            "",
        ],
    );
    // 2 + 3 + 6 + 3.
    assert_eq!(store.note(id.clone()).unwrap().unwrap().word_count, 14);
    assert_eq!(store.note(id.clone()).unwrap().unwrap().thumbnail, None);

    let first = store
        .put_attachment(b"first".to_vec(), "image/png".into())
        .unwrap();
    let second = store
        .put_attachment(b"second".to_vec(), "image/png".into())
        .unwrap();
    let doc = store.load_note(id.clone(), 2).unwrap();
    let parent = doc.blocks()[0].id.clone();
    doc.insert_block(
        None,
        4,
        BlockKind::Image {
            attachment: second.clone(),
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
    let nested = doc
        .insert_block(
            Some(parent),
            0,
            BlockKind::Image {
                attachment: first.clone(),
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
    store.save_note(id.clone(), doc.clone()).unwrap();
    assert_eq!(
        store.note(id.clone()).unwrap().unwrap().thumbnail,
        Some(first),
        "the first picture in reading order"
    );
    doc.delete_block(nested).unwrap();
    store.save_note(id.clone(), doc).unwrap();
    assert_eq!(store.note(id).unwrap().unwrap().thumbnail, Some(second));
}

#[test]
fn library_counts_match_the_views() {
    let (_dir, store) = store();
    let folder = store.create_folder("Work".into(), None).unwrap();
    let todo = store.create_note().unwrap();
    let doc = store.load_note(todo.clone(), 1).unwrap();
    doc.insert_block(
        None,
        0,
        BlockKind::Todo {
            checked: false,
            done_at: None,
        },
        "ship".into(),
    )
    .unwrap();
    store.save_note(todo.clone(), doc).unwrap();
    store.set_pinned(todo.clone(), true).unwrap();
    let filed = note(&store, "filed", &[]);
    store.move_note(filed, Some(folder.clone())).unwrap();
    note(&store, "loose", &[]);
    let trashed = note(&store, "trashed", &[]);
    store.set_pinned(trashed.clone(), true).unwrap();
    store.trash_note(trashed).unwrap();

    let count = |view| store.list_view(view, NoteSort::Edited).unwrap().len() as u32;
    let expected = LibraryCounts {
        all: count(NoteView::All),
        pinned: count(NoteView::Pinned),
        todos: count(NoteView::Todos),
        unfiled: count(NoteView::Unfiled),
        pictures: count(NoteView::Pictures),
        trash: count(NoteView::Trash),
    };
    assert_eq!(
        expected,
        LibraryCounts {
            all: 3,
            pinned: 1,
            todos: 1,
            unfiled: 2,
            pictures: 0,
            trash: 1
        }
    );
    assert_eq!(store.library_counts().unwrap(), expected);

    // A deleted folder's notes count as unfiled.
    store.delete_folder(folder).unwrap();
    assert_eq!(store.library_counts().unwrap().unfiled, 3);

    let (_empty_dir, empty) = self::store();
    assert_eq!(
        empty.library_counts().unwrap(),
        LibraryCounts {
            all: 0,
            pinned: 0,
            todos: 0,
            unfiled: 0,
            pictures: 0,
            trash: 0
        }
    );
}

#[test]
fn settings_are_kept_on_the_device() {
    let (dir, store) = store();
    assert_eq!(store.get_setting("theme".into()).unwrap(), None);
    store.set_setting("theme".into(), "Dark".into()).unwrap();
    store.set_setting("theme".into(), "Light".into()).unwrap();
    store
        .set_settings(HashMap::from([
            ("sort".into(), "Title".into()),
            ("trashDays".into(), "7".into()),
        ]))
        .unwrap();
    assert!(
        store
            .set_settings(HashMap::from([
                ("paper".into(), "Grid".into()),
                (String::new(), "x".into()),
            ]))
            .is_err()
    );
    assert_eq!(
        store.get_setting("paper".into()).unwrap(),
        None,
        "all or nothing"
    );
    drop(store);

    let reopened = NoteStore::open(path(&dir)).unwrap();
    assert_eq!(
        reopened.get_setting("theme".into()).unwrap().as_deref(),
        Some("Light")
    );
    assert_eq!(
        reopened.all_settings().unwrap(),
        HashMap::from([
            ("theme".to_string(), "Light".to_string()),
            ("sort".to_string(), "Title".to_string()),
            ("trashDays".to_string(), "7".to_string()),
        ])
    );
}

#[test]
fn a_note_says_how_long_it_speaks_unless_it_is_locked() {
    let dir = tempfile::tempdir().unwrap();
    let store = NoteStore::open(path(&dir)).unwrap();
    let hash = store
        .put_attachment(b"voice".to_vec(), "audio/mp4".into())
        .unwrap();
    let id = note(&store, "Call", &["Notes"]);
    drop(store);

    // A database from before notes could speak.
    let db = rusqlite::Connection::open(dir.path().join("sheaf.db")).unwrap();
    db.execute_batch(
        "ALTER TABLE notes DROP COLUMN voice_ms;
         ALTER TABLE notes DROP COLUMN arrived_at;
         PRAGMA user_version = 7;",
    )
    .unwrap();
    drop(db);

    let store = NoteStore::open(path(&dir)).unwrap();
    let voice = || store.note(id.clone()).unwrap().unwrap().voice_ms;
    assert_eq!(voice(), 0);
    let doc = store.load_note(id.clone(), 2).unwrap();
    for duration_ms in [61_000, 5_000] {
        let kind = BlockKind::Audio {
            attachment: hash.clone(),
            duration_ms,
            levels: "09az".into(),
        };
        doc.insert_block(None, 0, kind, String::new()).unwrap();
    }
    store.save_note(id.clone(), doc.clone()).unwrap();
    assert_eq!(voice(), 66_000);
    let media = || store.library_counts().unwrap().pictures;
    assert_eq!(media(), 1);
    let shown = store.list_view(NoteView::Pictures, NoteSort::Edited);
    assert_eq!(shown.unwrap().len(), 1);
    store
        .set_details(
            id.clone(),
            NoteDetails {
                locked: true,
                ..Default::default()
            },
        )
        .unwrap();
    assert_eq!(voice(), 0);
    assert_eq!(media(), 0);
}

#[test]
fn opening_an_older_database_fills_in_word_counts_and_thumbnails() {
    let dir = tempfile::tempdir().unwrap();
    let store = NoteStore::open(path(&dir)).unwrap();
    let hash = store
        .put_attachment(b"pic".to_vec(), "image/png".into())
        .unwrap();
    let id = note(&store, "Three word title", &["and four more words"]);
    let doc = store.load_note(id.clone(), 2).unwrap();
    doc.insert_block(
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
    store.save_note(id.clone(), doc).unwrap();
    drop(store);

    // Turn it back into a version 2 database.
    let db = with_wide_rows(&dir);
    db.execute_batch(
        "DROP INDEX notes_by_creation;
         DROP TABLE settings;
         ALTER TABLE notes DROP COLUMN thumbnail;
         ALTER TABLE notes DROP COLUMN word_count;
         PRAGMA user_version = 2;",
    )
    .unwrap();
    drop(db);

    let store = NoteStore::open(path(&dir)).unwrap();
    let summary = store.note(id).unwrap().unwrap();
    assert_eq!(summary.word_count, 7);
    assert_eq!(summary.thumbnail, Some(hash));
    store.set_setting("theme".into(), "Dark".into()).unwrap();
    assert_eq!(
        store.get_setting("theme".into()).unwrap().as_deref(),
        Some("Dark")
    );
}

#[test]
fn a_box_with_no_words_is_no_to_do_in_notes_saved_before_too() {
    let dir = tempfile::tempdir().unwrap();
    let store = NoteStore::open(path(&dir)).unwrap();
    let id = note(&store, "Tomorrow", &["words"]);
    let todo = |checked| BlockKind::Todo {
        checked,
        done_at: None,
    };
    let doc = store.load_note(id.clone(), 2).unwrap();
    let blank = doc.insert_block(None, 0, todo(true), "  ".into()).unwrap();
    doc.insert_block(None, 0, todo(false), String::new())
        .unwrap();
    doc.insert_block(None, 0, todo(false), "Bread".into())
        .unwrap();
    store.save_note(id.clone(), doc.clone()).unwrap();
    let counts = |store: &NoteStore| {
        let note = store.note(id.clone()).unwrap().unwrap();
        (note.open_todos, note.done_todos)
    };
    assert_eq!(counts(&store), (1, 0));
    drop(store);

    let db = rusqlite::Connection::open(dir.path().join("sheaf.db")).unwrap();
    db.execute_batch("UPDATE notes SET open_todos = 2, done_todos = 1; PRAGMA user_version = 10;")
        .unwrap();
    drop(db);
    let store = NoteStore::open(path(&dir)).unwrap();
    assert_eq!(counts(&store), (1, 0));

    // Its tick was kept all along, and counts once there is something it says is done.
    let doc = store.load_note(id.clone(), 3).unwrap();
    doc.insert_text(blank, 0, "Milk".into()).unwrap();
    store.save_note(id.clone(), doc).unwrap();
    assert_eq!(counts(&store), (1, 1));
}

#[test]
fn trashing_a_note_twice_keeps_when_it_first_went() {
    let (_dir, store) = store();
    let id = note(&store, "twice", &["text"]);
    store.trash_note(id.clone()).unwrap();
    let first = store.note(id.clone()).unwrap().unwrap().trashed_at.unwrap();
    tick();
    store.trash_note(id.clone()).unwrap();
    assert_eq!(
        store.note(id.clone()).unwrap().unwrap().trashed_at,
        Some(first),
        "trashing again doesn't restart the retention"
    );
    store.restore_note(id.clone()).unwrap();
    tick();
    store.trash_note(id.clone()).unwrap();
    assert!(store.note(id).unwrap().unwrap().trashed_at.unwrap() > first);
    assert!(store.trash_note("no-such-note".into()).is_err());
}

#[test]
fn only_notes_with_nothing_in_them_are_removed_as_empty() {
    let (dir, store) = store();
    let hash = store
        .put_attachment(b"pic".to_vec(), "image/png".into())
        .unwrap();
    // A note made with + and never touched, and one whose editor added an empty first line.
    let untouched = store.create_note().unwrap();
    let blank_line = note(&store, "", &["  "]);
    let empty_todo = store.create_note().unwrap();
    let doc = store.load_note(empty_todo.clone(), 2).unwrap();
    doc.insert_block(
        None,
        0,
        BlockKind::Todo {
            checked: false,
            done_at: None,
        },
        String::new(),
    )
    .unwrap();
    store.save_note(empty_todo.clone(), doc).unwrap();
    // A pin alone is not content: a note made with + in the pinned view and never written in goes too.
    let pinned = store.create_note().unwrap();
    store.set_pinned(pinned.clone(), true).unwrap();
    // Everything below has something in it, is trashed, open or unreadable, and stays.
    let titled = note(&store, "A title", &[]);
    let text = note(&store, "", &["a line"]);
    let divider = store.create_note().unwrap();
    let doc = store.load_note(divider.clone(), 2).unwrap();
    doc.insert_block(None, 0, BlockKind::Divider, String::new())
        .unwrap();
    store.save_note(divider.clone(), doc).unwrap();
    let picture = store.create_note().unwrap();
    let doc = store.load_note(picture.clone(), 2).unwrap();
    doc.insert_block(
        None,
        0,
        BlockKind::Image {
            attachment: hash,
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
    store.save_note(picture.clone(), doc).unwrap();
    // Text only in a block nested under an empty one.
    let nested = store.create_note().unwrap();
    let doc = store.load_note(nested.clone(), 2).unwrap();
    let outer = doc
        .insert_block(None, 0, BlockKind::Paragraph, String::new())
        .unwrap();
    doc.insert_block(Some(outer), 0, BlockKind::Paragraph, "inside".into())
        .unwrap();
    store.save_note(nested.clone(), doc).unwrap();
    // Its columns say empty, but its saved history can't be read: it may hold more than they show.
    let damaged = store.create_note().unwrap();
    let trashed = store.create_note().unwrap();
    store.trash_note(trashed.clone()).unwrap();
    let open = store.create_note().unwrap();
    tick();
    let cutoff = std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .unwrap()
        .as_millis() as i64;
    tick();
    let recent = store.create_note().unwrap();
    let db = rusqlite::Connection::open(dir.path().join("sheaf.db")).unwrap();
    db.execute(
        "INSERT INTO note_snapshots (note, data)
         SELECT rowid, x'00ff00ff13371337' FROM notes WHERE id = ?1",
        [&damaged],
    )
    .unwrap();
    db.execute(
        "UPDATE updates SET data = x'deadbeef' WHERE note = (SELECT rowid FROM notes WHERE id = ?1)",
        [&damaged],
    )
    .unwrap();
    drop(db);

    let mut removed = store
        .remove_empty_notes(cutoff, vec![open.clone()])
        .unwrap();
    removed.sort();
    let mut expected = vec![
        untouched.clone(),
        blank_line.clone(),
        empty_todo.clone(),
        pinned.clone(),
    ];
    expected.sort();
    assert_eq!(removed, expected);
    for id in &expected {
        assert!(store.note(id.clone()).unwrap().is_none());
    }
    for id in [
        titled, text, divider, picture, nested, damaged, trashed, open, recent,
    ] {
        assert!(store.note(id).unwrap().is_some());
    }
    assert!(
        store.remove_empty_notes(cutoff, vec![]).unwrap().len() == 1,
        "only the open note was left to go"
    );
}

#[test]
fn an_unreadable_note_does_not_stop_an_older_database_from_opening() {
    let dir = tempfile::tempdir().unwrap();
    let store = NoteStore::open(path(&dir)).unwrap();
    let good = note(&store, "Good note", &["four words right here"]);
    let bad = note(&store, "Bad note", &["text"]);
    drop(store);

    // Back to a version 2 database, with one note's saved history damaged.
    let db = with_wide_rows(&dir);
    db.execute_batch(
        "DROP INDEX notes_by_creation;
         DROP TABLE settings;
         ALTER TABLE notes DROP COLUMN thumbnail;
         ALTER TABLE notes DROP COLUMN word_count;
         PRAGMA user_version = 2;",
    )
    .unwrap();
    db.execute(
        "UPDATE notes SET snapshot = x'00ff00ff13371337' WHERE id = ?1",
        [&bad],
    )
    .unwrap();
    db.execute(
        "UPDATE updates SET data = x'deadbeef' WHERE note = (SELECT rowid FROM notes WHERE id = ?1)",
        [&bad],
    )
    .unwrap();
    drop(db);

    let store = NoteStore::open(path(&dir)).unwrap();
    assert_eq!(store.note(good).unwrap().unwrap().word_count, 6);
    let damaged = store.note(bad).unwrap().unwrap();
    assert_eq!(damaged.word_count, 0);
    assert_eq!(damaged.thumbnail, None);
    assert_eq!(damaged.title, "Bad note", "the stored columns stay");
}
