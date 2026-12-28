//! An editor saves a note on another thread while it is typed in.

use std::sync::Arc;
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::mpsc;
use std::thread;
use std::time::Duration;

use sheaf_core::{BlockKind, NoteStore};

/// A save reads the note between two edits, never in the middle of one: that would cut an undo step in two (undoing
/// a new line would leave half of it), or stop both threads for good, each waiting for what the other has.
#[test]
fn a_save_never_cuts_an_edit_in_two_nor_stops_it() {
    let dir = tempfile::tempdir().unwrap();
    let store = NoteStore::open(dir.path().to_string_lossy().into_owned()).unwrap();
    let id = store.create_note().unwrap();
    let note = store.load_note(id.clone(), 11).unwrap();
    note.insert_block(None, 0, BlockKind::Paragraph, "first".into())
        .unwrap();

    let going = Arc::new(AtomicBool::new(true));
    let saving = {
        let (going, note, id) = (going.clone(), note.clone(), id.clone());
        thread::spawn(move || {
            while going.load(Ordering::Relaxed) {
                store.save_note(id.clone(), note.clone()).unwrap();
            }
            // What the last edit left is saved too, and reads back the same.
            store.save_note(id.clone(), note.clone()).unwrap();
            store.load_note(id, 12).unwrap().blocks()
        })
    };
    let (done, finished) = mpsc::channel();
    let editing = note.clone();
    thread::spawn(move || {
        let left = (0..400)
            .filter(|_| {
                editing.new_undo_step().unwrap();
                editing
                    .insert_block(
                        None,
                        1,
                        BlockKind::Todo {
                            checked: true,
                            done_at: None,
                        },
                        "second".into(),
                    )
                    .unwrap();
                editing.new_undo_step().unwrap();
                editing.undo().unwrap();
                let blocks = editing.blocks();
                for block in &blocks[1..] {
                    editing.delete_block(block.id.clone()).unwrap();
                }
                blocks.len() > 1
            })
            .count();
        done.send(left).unwrap();
    });
    let left = finished
        .recv_timeout(Duration::from_secs(60))
        .expect("the editor and the save wait for each other");
    assert_eq!(left, 0, "undo took back only a part of an edit");
    going.store(false, Ordering::Relaxed);
    assert_eq!(saving.join().unwrap(), note.blocks());
}
