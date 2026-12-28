use sheaf_core::{BlockKind, NoteDoc, NoteStore, UNDO_MERGE_MS};
use std::time::Duration;

fn text(note: &NoteDoc) -> Vec<String> {
    note.blocks()
        .into_iter()
        .map(|b| b.spans.into_iter().map(|s| s.text).collect())
        .collect()
}

/// Waits long enough that the next edit starts an undo step of its own.
fn pause() {
    std::thread::sleep(Duration::from_millis(UNDO_MERGE_MS as u64 + 100));
}

#[test]
fn quick_typing_undoes_as_one_step_and_redoes() {
    let note = NoteDoc::new(1).unwrap();
    assert!(!note.can_undo() && !note.can_redo());
    note.set_title("Plan".into()).unwrap();
    let block = note
        .insert_block(None, 0, BlockKind::Paragraph, String::new())
        .unwrap();
    for (i, c) in "hello".chars().enumerate() {
        note.insert_text(block.clone(), i as u32, c.to_string())
            .unwrap();
    }
    let typed = (note.title(), note.blocks());
    assert!(note.can_undo());

    assert!(note.undo().unwrap());
    assert_eq!(note.title(), "");
    assert!(note.blocks().is_empty());
    assert!(!note.can_undo());
    assert!(note.can_redo());

    assert!(note.redo().unwrap());
    assert_eq!(note.title(), typed.0);
    assert_eq!(text(&note), vec!["hello"]);
    assert!(!note.can_redo());
    assert!(!note.redo().unwrap(), "nothing left to redo");
}

#[test]
fn a_new_step_or_a_pause_splits_undo() {
    let note = NoteDoc::new(1).unwrap();
    let block = note
        .insert_block(None, 0, BlockKind::Paragraph, "one".into())
        .unwrap();
    note.new_undo_step().unwrap();
    note.insert_text(block.clone(), 3, " two".into()).unwrap();
    pause();
    note.insert_text(block.clone(), 7, " three".into()).unwrap();

    assert!(note.undo().unwrap());
    assert_eq!(text(&note), vec!["one two"]);
    assert!(note.undo().unwrap());
    assert_eq!(text(&note), vec!["one"]);
    assert!(note.undo().unwrap());
    assert!(note.blocks().is_empty());
    assert!(!note.undo().unwrap());
}

#[test]
fn an_edit_after_undo_clears_redo() {
    let note = NoteDoc::new(1).unwrap();
    note.set_title("first".into()).unwrap();
    note.undo().unwrap();
    assert!(note.can_redo());
    note.set_title("second".into()).unwrap();
    assert!(!note.can_redo());
    assert_eq!(note.title(), "second");
}

#[test]
fn undo_leaves_changes_from_other_copies_alone() {
    let mine = NoteDoc::new(1).unwrap();
    let theirs = NoteDoc::new(2).unwrap();
    let block = mine
        .insert_block(None, 0, BlockKind::Paragraph, "shared".into())
        .unwrap();
    theirs.import(mine.export_updates(vec![]).unwrap()).unwrap();
    pause();

    // They retitle the note and add a line; I add a word. Then their changes reach me.
    theirs.set_title("Their title".into()).unwrap();
    theirs
        .insert_block(
            None,
            1,
            BlockKind::Todo {
                checked: false,
                done_at: None,
            },
            "theirs".into(),
        )
        .unwrap();
    mine.insert_text(block.clone(), 6, " mine".into()).unwrap();
    mine.import(theirs.export_updates(mine.version()).unwrap())
        .unwrap();

    assert!(mine.undo().unwrap());
    assert_eq!(mine.title(), "Their title", "their title stays");
    assert_eq!(text(&mine), vec!["shared", "theirs"]);
    assert!(mine.undo().unwrap());
    assert_eq!(text(&mine), vec!["theirs"], "only my block goes");
    assert!(!mine.can_undo());

    // A copy that only received changes has nothing to undo.
    let watcher = NoteDoc::new(3).unwrap();
    watcher
        .import(mine.export_updates(vec![]).unwrap())
        .unwrap();
    assert!(!watcher.can_undo());
    assert!(!watcher.undo().unwrap());
    assert_eq!(watcher.title(), "Their title");
}

#[test]
fn pins_and_folders_are_not_undone() {
    let note = NoteDoc::new(1).unwrap();
    note.set_pinned(true).unwrap();
    note.set_folder(Some("f".into())).unwrap();
    assert!(!note.can_undo());
    note.set_title("Title".into()).unwrap();
    assert!(note.undo().unwrap());
    assert!(note.pinned());
    assert_eq!(note.folder().as_deref(), Some("f"));
    assert_eq!(note.title(), "");
}

#[test]
fn a_loaded_note_starts_with_nothing_to_undo_and_saves_undone_edits() {
    let dir = tempfile::tempdir().unwrap();
    let store = NoteStore::open(dir.path().to_string_lossy().into_owned()).unwrap();
    let id = store.create_note().unwrap();
    let first = store.load_note(id.clone(), 1).unwrap();
    first.set_title("Saved".into()).unwrap();
    store.save_note(id.clone(), first).unwrap();

    let note = store.load_note(id.clone(), 2).unwrap();
    assert!(
        !note.can_undo(),
        "saved history is not this session's to undo"
    );
    note.set_title("Saved, then changed".into()).unwrap();
    store.save_note(id.clone(), note.clone()).unwrap();
    assert!(note.undo().unwrap());
    assert!(
        store.save_note(id.clone(), note.clone()).unwrap(),
        "an undo is a change to save"
    );
    assert_eq!(store.note(id).unwrap().unwrap().title, "Saved");
}
