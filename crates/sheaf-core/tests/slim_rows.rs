//! Version 8 of the store: slim list rows, with bodies, snapshots and the search index's backlog beside them.

use rusqlite::Connection;
use sheaf_core::{
    BlockKind, COMPACT_AFTER, CaptionStyle, NoteDetails, NoteSort, NoteStore, NoteView,
    PictureLayout,
};
use std::sync::Arc;

fn store() -> (tempfile::TempDir, Arc<NoteStore>) {
    let dir = tempfile::tempdir().unwrap();
    let store = NoteStore::open(path(&dir)).unwrap();
    (dir, store)
}

fn path(dir: &tempfile::TempDir) -> String {
    dir.path().to_string_lossy().into_owned()
}

/// Opens a closed store's database and gives its notes the wide rows they had before version 8, so a test can turn
/// it further back. The caller sets the version it wants.
pub(crate) fn with_wide_rows(dir: &tempfile::TempDir) -> Connection {
    let db = Connection::open(dir.path().join("sheaf.db")).unwrap();
    db.execute_batch(
        "ALTER TABLE notes ADD COLUMN body TEXT NOT NULL DEFAULT '';
         ALTER TABLE notes ADD COLUMN snapshot BLOB;
         UPDATE notes SET
             body = coalesce((SELECT b.body FROM note_bodies b WHERE b.note = notes.rowid), ''),
             snapshot = (SELECT s.data FROM note_snapshots s WHERE s.note = notes.rowid);
         ALTER TABLE notes DROP COLUMN preview;
         DROP TABLE note_bodies;
         DROP TABLE note_snapshots;
         DROP TABLE search_pending;
         PRAGMA user_version = 7;",
    )
    .unwrap();
    db
}

fn version(dir: &tempfile::TempDir) -> i64 {
    Connection::open(dir.path().join("sheaf.db"))
        .unwrap()
        .pragma_query_value(None, "user_version", |r| r.get(0))
        .unwrap()
}

#[test]
fn a_version_7_library_opens_with_everything_in_it() {
    let (dir, store) = store();
    let short = store
        .import_markdown("# Trip\n\nPack   the #bags\n\n- [ ] book ferry\n".into())
        .unwrap();
    // Saved often enough for its log to have been folded into a snapshot, with more written after it.
    let long = store.create_note().unwrap();
    let doc = store.load_note(long.clone(), 1).unwrap();
    let line = doc
        .insert_block(None, 0, BlockKind::Paragraph, "صباح".into())
        .unwrap();
    for _ in 0..COMPACT_AFTER + 3 {
        doc.insert_text(line.clone(), 0, "x".into()).unwrap();
        store.save_note(long.clone(), doc.clone()).unwrap();
    }
    let untouched = store.create_note().unwrap();
    let everything = |store: &NoteStore| {
        let mut read: Vec<(String, String)> = [&short, &long, &untouched]
            .into_iter()
            .map(|id| {
                let blocks = store.load_note(id.clone(), 9).unwrap().to_markdown();
                (id.clone(), blocks)
            })
            .collect();
        read.sort();
        (
            read,
            store.list_view(NoteView::All, NoteSort::Edited).unwrap(),
            store.search("bags".into(), 10).unwrap(),
            store.search("صب".into(), 10).unwrap(),
        )
    };
    let before = everything(&store);
    assert_eq!(before.2.len(), 1);
    assert_eq!(before.3.len(), 1);
    drop((store, doc));

    drop(with_wide_rows(&dir));
    let store = NoteStore::open(path(&dir)).unwrap();
    assert_eq!(everything(&store), before);
    assert_eq!(version(&dir), 11);
    let summary = store.note(short.clone()).unwrap().unwrap();
    assert_eq!(summary.preview, "Pack the #bags\nbook ferry");

    // It goes on as before: saved, folded again, and read back after another opening.
    let doc = store.load_note(long.clone(), 3).unwrap();
    for _ in 0..COMPACT_AFTER + 1 {
        doc.insert_text(line.clone(), 0, "y".into()).unwrap();
        store.save_note(long.clone(), doc.clone()).unwrap();
    }
    let written = doc.to_markdown();
    drop(store);
    let store = NoteStore::open(path(&dir)).unwrap();
    assert_eq!(store.load_note(long, 4).unwrap().to_markdown(), written);
}

#[test]
fn an_upgrade_that_stopped_part_way_is_finished() {
    let (dir, store) = store();
    let id = store.import_markdown("# Kept\n\nwords".into()).unwrap();
    drop(store);
    // The rows are split already, but the version was never written.
    let db = Connection::open(dir.path().join("sheaf.db")).unwrap();
    db.execute_batch("PRAGMA user_version = 7;").unwrap();
    drop(db);
    let store = NoteStore::open(path(&dir)).unwrap();
    assert_eq!(store.note(id.clone()).unwrap().unwrap().preview, "words");
    assert_eq!(store.search("words".into(), 10).unwrap().len(), 1);
    assert_eq!(version(&dir), 11);
}

#[test]
fn deleting_a_note_leaves_none_of_its_text_behind() {
    let (dir, store) = store();
    for purge in [false, true] {
        let id = store.create_note().unwrap();
        let doc = store.load_note(id.clone(), 1).unwrap();
        let line = doc
            .insert_block(None, 0, BlockKind::Paragraph, "secret".into())
            .unwrap();
        for _ in 0..COMPACT_AFTER + 1 {
            doc.insert_text(line.clone(), 0, "x".into()).unwrap();
            store.save_note(id.clone(), doc.clone()).unwrap();
        }
        if purge {
            store.trash_note(id.clone()).unwrap();
            assert_eq!(store.purge_trash(i64::MAX).unwrap(), 1);
        } else {
            store.delete_note(id.clone()).unwrap();
        }
        let db = Connection::open(dir.path().join("sheaf.db")).unwrap();
        for table in [
            "notes",
            "note_bodies",
            "note_snapshots",
            "search_pending",
            "updates",
            "notes_fts",
        ] {
            let left: i64 = db
                .query_row(&format!("SELECT count(*) FROM {table}"), [], |r| r.get(0))
                .unwrap();
            assert_eq!(left, 0, "{table}");
        }
    }
}

#[test]
fn a_search_finds_what_an_editor_saved_a_moment_ago() {
    let (_dir, store) = store();
    let id = store.create_note().unwrap();
    let doc = store.load_note(id.clone(), 1).unwrap();
    let line = doc
        .insert_block(None, 0, BlockKind::Paragraph, "walnut".into())
        .unwrap();
    store.save_note(id.clone(), doc.clone()).unwrap();
    for query in ["walnut", "wa", "nut"] {
        assert_eq!(store.search(query.into(), 10).unwrap().len(), 1, "{query}");
    }
    // Nor does it find what was taken out again.
    doc.delete_text(line.clone(), 0, 6).unwrap();
    doc.insert_text(line, 0, "hazel".into()).unwrap();
    doc.set_title("Trees".into()).unwrap();
    store.save_note(id, doc).unwrap();
    assert!(store.search("walnut".into(), 10).unwrap().is_empty());
    assert!(store.search("wa".into(), 10).unwrap().is_empty());
    assert_eq!(store.search("tree hazel".into(), 10).unwrap().len(), 1);
}

#[test]
fn the_search_index_catches_up_when_asked_and_only_then_has_nothing_left() {
    let (_dir, store) = store();
    // What arrives whole is indexed as it arrives.
    store.import_markdown("imported".into()).unwrap();
    assert_eq!(store.catch_up_search().unwrap(), 0);
    let id = store.create_note().unwrap();
    let doc = store.load_note(id.clone(), 1).unwrap();
    for word in ["one", "two"] {
        doc.insert_block(None, 0, BlockKind::Paragraph, word.into())
            .unwrap();
        store.save_note(id.clone(), doc.clone()).unwrap();
    }
    assert_eq!(store.catch_up_search().unwrap(), 1);
    assert_eq!(store.catch_up_search().unwrap(), 0);
    assert_eq!(store.search("one two".into(), 10).unwrap().len(), 1);
}

#[test]
fn a_search_index_made_anew_finds_what_it_did_and_keeps_locked_words_out() {
    let (_dir, store) = store();
    let open = store.import_markdown("walnut".into()).unwrap();
    let locked = store.import_markdown("hazel".into()).unwrap();
    let doc = store.load_note(locked.clone(), 1).unwrap();
    doc.set_details(NoteDetails {
        locked: true,
        ..doc.details()
    })
    .unwrap();
    store.save_note(locked, doc).unwrap();
    assert_eq!(store.rebuild_search().unwrap(), 2);
    assert_eq!(store.catch_up_search().unwrap(), 0);
    let found = store.search("walnut".into(), 10).unwrap();
    assert_eq!(found.len(), 1);
    assert_eq!(found[0].id, open);
    assert!(store.search("hazel".into(), 10).unwrap().is_empty());
}

#[test]
fn locking_a_note_takes_its_words_out_of_the_database_index_at_once() {
    let (dir, store) = store();
    let id = store.create_note().unwrap();
    let doc = store.load_note(id.clone(), 1).unwrap();
    doc.insert_block(None, 0, BlockKind::Paragraph, "diary words".into())
        .unwrap();
    store.save_note(id.clone(), doc.clone()).unwrap();
    assert_eq!(store.search("diary".into(), 10).unwrap().len(), 1);
    doc.set_details(NoteDetails {
        locked: true,
        ..doc.details()
    })
    .unwrap();
    store.save_note(id, doc).unwrap();
    // Looked at in the database itself: no search has had the chance to catch up.
    let db = Connection::open(dir.path().join("sheaf.db")).unwrap();
    let held = |sql: &str| -> i64 { db.query_row(sql, [], |r| r.get(0)).unwrap() };
    assert_eq!(
        held("SELECT count(*) FROM notes_fts WHERE body LIKE '%diary%'"),
        0
    );
    assert_eq!(
        held("SELECT count(*) FROM note_bodies WHERE body LIKE '%diary%'"),
        0
    );
    assert_eq!(held("SELECT count(*) FROM notes WHERE preview != ''"), 0);
    assert!(store.search("diary".into(), 10).unwrap().is_empty());
}

#[test]
fn short_words_are_found_newest_first_and_only_as_many_as_asked_for() {
    let (_dir, store) = store();
    for title in ["ox one", "ox two", "cat", "ox three"] {
        store.import_markdown(format!("# {title}\n")).unwrap();
        std::thread::sleep(std::time::Duration::from_millis(3));
    }
    let titles = |query: &str, limit| -> Vec<String> {
        store
            .search(query.into(), limit)
            .unwrap()
            .into_iter()
            .map(|h| h.title)
            .collect()
    };
    assert_eq!(titles("ox", 10), ["ox three", "ox two", "ox one"]);
    assert_eq!(titles("ox", 2), ["ox three", "ox two"]);
    // What stands for something else in a pattern is only itself here.
    assert!(titles("o_", 10).is_empty());
    assert!(titles("%", 10).is_empty());
    // A short word narrows a long one.
    assert_eq!(titles("ox three", 10), ["ox three"]);
}

#[test]
fn the_pictures_view_holds_the_notes_whose_list_shows_one() {
    let (_dir, store) = store();
    let picture = "a".repeat(64);
    let shown = store.create_note().unwrap();
    let locked = store.create_note().unwrap();
    let trashed = store.create_note().unwrap();
    store.create_note().unwrap();
    for id in [&shown, &locked, &trashed] {
        let doc = store.load_note(id.clone(), 1).unwrap();
        doc.insert_block(
            None,
            0,
            BlockKind::Image {
                attachment: picture.clone(),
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
        doc.set_details(NoteDetails {
            locked: id == &locked,
            ..doc.details()
        })
        .unwrap();
        store.save_note(id.clone(), doc).unwrap();
    }
    store.trash_note(trashed).unwrap();
    let listed: Vec<String> = store
        .list_view(NoteView::Pictures, NoteSort::Edited)
        .unwrap()
        .into_iter()
        .map(|n| n.id)
        .collect();
    assert_eq!(listed, [shown]);
    assert_eq!(store.library_counts().unwrap().pictures, 1);
}
