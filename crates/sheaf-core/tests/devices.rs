//! Two stores that meet only through what they write for each other, as they do over a WebDAV folder or a Drive.
use std::sync::Arc;

use sheaf_core::{BlockKind, FolderState, LibraryState, NoteDetails, NoteStore, NoteView};

struct Device {
    _dir: tempfile::TempDir,
    store: Arc<NoteStore>,
}

fn device() -> Device {
    let dir = tempfile::tempdir().unwrap();
    let store = NoteStore::open(dir.path().to_string_lossy().into_owned()).unwrap();
    Device { _dir: dir, store }
}

const REMOTE: &str = "dav";

/// Everything `from` has to say, said to `to`. Returns how many notes travelled.
fn send(from: &Device, to: &Device) -> usize {
    to.store
        .merge_library(from.store.library_state().unwrap())
        .unwrap();
    let ids = from.store.notes_to_send(REMOTE.into()).unwrap();
    for id in &ids {
        let note = from.store.outgoing_note(id.clone()).unwrap().unwrap();
        to.store
            .receive_note(
                REMOTE.into(),
                id.clone(),
                note.bytes,
                note.created_at,
                note.updated_at,
            )
            .unwrap();
        from.store
            .mark_sent(REMOTE.into(), id.clone(), note.version)
            .unwrap();
    }
    ids.len()
}

fn add_line(device: &Device, id: &str, text: &str) {
    let note = device.store.load_note(id.into(), rand_peer()).unwrap();
    note.insert_block(None, 0, BlockKind::Paragraph, text.into())
        .unwrap();
    device.store.save_note(id.into(), note).unwrap();
}

fn rand_peer() -> u64 {
    use std::sync::atomic::{AtomicU64, Ordering};
    static NEXT: AtomicU64 = AtomicU64::new(1000);
    NEXT.fetch_add(1, Ordering::Relaxed)
}

fn markdown(device: &Device, id: &str) -> String {
    device.store.export_markdown(id.into()).unwrap()
}

#[test]
fn edits_made_apart_meet_and_then_nothing_is_left_to_send() {
    let (a, b) = (device(), device());
    let id = a.store.import_markdown("# Trip\n\nTickets".into()).unwrap();
    assert_eq!(send(&a, &b), 1);
    assert_eq!(markdown(&b, &id), markdown(&a, &id));
    // Only where it came in from elsewhere is it known to have arrived.
    let arrived = |d: &Device| d.store.note(id.clone()).unwrap().unwrap().arrived_at;
    assert_eq!(arrived(&a), 0);
    assert!(arrived(&b) > 0);
    // The time travels with the note, so both lists sort alike.
    let times = |d: &Device| {
        let n = d.store.note(id.clone()).unwrap().unwrap();
        (n.created_at, n.updated_at)
    };
    assert_eq!(times(&a), times(&b));

    // What b only received, the remote already holds.
    assert_eq!(send(&b, &a), 0);
    add_line(&a, &id, "from a");
    add_line(&b, &id, "from b");
    send(&a, &b);
    assert_eq!(send(&b, &a), 1);
    assert_eq!(markdown(&a, &id), markdown(&b, &id));
    assert!(markdown(&a, &id).contains("from a") && markdown(&a, &id).contains("from b"));
    assert_eq!((send(&a, &b), send(&b, &a)), (0, 0));

    a.store.forget_remote(REMOTE.into()).unwrap();
    assert_eq!(a.store.notes_to_send(REMOTE.into()).unwrap(), [id]);
}

#[test]
fn folders_and_the_trash_follow_the_latest_change() {
    let (a, b) = (device(), device());
    let work = a.store.create_folder("Work".into(), None).unwrap();
    let id = a.store.import_markdown("note".into()).unwrap();
    a.store.move_note(id.clone(), Some(work.clone())).unwrap();
    a.store.trash_note(id.clone()).unwrap();
    // The trash is told before the note itself arrives.
    send(&a, &b);
    assert_eq!(
        b.store
            .list_view(NoteView::Trash, Default::default())
            .unwrap()
            .len(),
        1
    );
    assert_eq!(b.store.list_folders().unwrap()[0].name, "Work");

    b.store.restore_note(id.clone()).unwrap();
    b.store
        .rename_folder(work.clone(), "Office".into())
        .unwrap();
    send(&b, &a);
    assert_eq!(a.store.list_folders().unwrap()[0].name, "Office");
    let note = a.store.note(id.clone()).unwrap().unwrap();
    assert!(!note.trashed);
    assert_eq!(note.folder.as_deref(), Some(work.as_str()));
    assert_eq!(
        a.store.library_state().unwrap(),
        b.store.library_state().unwrap()
    );

    // An old state heard again changes nothing.
    let old = b.store.library_state().unwrap();
    a.store
        .rename_folder(work.clone(), "Studio".into())
        .unwrap();
    assert!(!a.store.merge_library(old).unwrap().changed);
    assert_eq!(a.store.list_folders().unwrap()[0].name, "Studio");

    a.store.delete_folder(work).unwrap();
    send(&a, &b);
    assert!(b.store.list_folders().unwrap().is_empty());
    assert_eq!(b.store.note(id).unwrap().unwrap().folder, None);
}

#[test]
fn a_note_deleted_for_good_stays_deleted_everywhere() {
    let (a, b) = (device(), device());
    let id = a.store.import_markdown("gone".into()).unwrap();
    send(&a, &b);
    a.store.delete_note(id.clone()).unwrap();
    // b edits it before it hears, and the copy reaches a.
    add_line(&b, &id, "still here");
    send(&b, &a);
    assert!(a.store.note(id.clone()).unwrap().is_none());
    let outcome = b
        .store
        .merge_library(a.store.library_state().unwrap())
        .unwrap();
    assert_eq!(outcome.deleted_notes, std::slice::from_ref(&id));
    assert!(b.store.note(id).unwrap().is_none());
    // A note made and left empty never needed a word.
    let empty = a.store.create_note().unwrap();
    a.store.delete_note(empty.clone()).unwrap();
    assert!(
        !a.store
            .library_state()
            .unwrap()
            .notes
            .iter()
            .any(|n| n.id == empty)
    );
}

#[test]
fn folders_put_inside_each_other_apart_end_the_same_on_both() {
    let (a, b) = (device(), device());
    let x = a.store.create_folder("X".into(), None).unwrap();
    let y = a.store.create_folder("Y".into(), None).unwrap();
    send(&a, &b);
    a.store.move_folder(x.clone(), Some(y.clone())).unwrap();
    b.store.move_folder(y.clone(), Some(x.clone())).unwrap();
    for _ in 0..3 {
        send(&a, &b);
        send(&b, &a);
    }
    let shape = |d: &Device| {
        let mut f: Vec<_> = d
            .store
            .list_folders()
            .unwrap()
            .into_iter()
            .map(|f| (f.id, f.parent))
            .collect();
        f.sort();
        f
    };
    assert_eq!(shape(&a), shape(&b));
    assert!(shape(&a).iter().any(|(_, parent)| parent.is_none()));
}

#[test]
fn a_state_from_outside_is_checked() {
    let a = device();
    let bad = FolderState {
        id: "../../etc".into(),
        name: "x".into(),
        parent: None,
        position: 0,
        color: None,
        icon: None,
        created_at: 0,
        stamp: 1,
        deleted: false,
    };
    let state = LibraryState {
        folders: vec![bad],
        notes: vec![],
    };
    assert!(!a.store.merge_library(state).unwrap().changed);
    assert!(a.store.list_folders().unwrap().is_empty());
    assert!(
        a.store
            .receive_note(REMOTE.into(), "../x".into(), vec![1], 0, 0)
            .is_err()
    );
    let id = "0".repeat(32);
    assert!(
        a.store
            .receive_note(REMOTE.into(), id.clone(), b"not a note".to_vec(), 0, 0)
            .is_err()
    );
    assert!(a.store.note(id).unwrap().is_none());
}

#[test]
fn pictures_travel_but_not_the_pictures_of_drawings() {
    let (a, b) = (device(), device());
    let hash = a
        .store
        .put_attachment(vec![1, 2, 3], "image/png".into())
        .unwrap();
    a.store.import_markdown(format!("![](sheaf:{hash})\n\n![Drawing](sheaf:00)<!-- sheaf-drawing s1|pen|ink|8|10,10,50,50| -->")).unwrap();
    let sent = a.store.attachments_to_send().unwrap();
    assert_eq!((sent.len(), &sent[0].hash), (1, &hash));
    send(&a, &b);
    assert_eq!(b.store.missing_attachments().unwrap(), [hash]);
    b.store
        .put_attachment(vec![1, 2, 3], "image/png".into())
        .unwrap();
    assert!(b.store.missing_attachments().unwrap().is_empty());
}

#[test]
fn a_look_travels_and_a_locked_note_keeps_its_words_out_of_the_library() {
    let (a, b) = (device(), device());
    let id = a
        .store
        .import_markdown("# Diary\n\nsecret words #tag\n\n- [ ] hidden task".into())
        .unwrap();
    let details = NoteDetails {
        color: Some("plum".into()),
        emoji: Some("🌿".into()),
        date: Some(1_700_000_000_000),
        locked: true,
        ..Default::default()
    };
    a.store.set_details(id.clone(), details.clone()).unwrap();
    send(&a, &b);
    let note = b.store.note(id.clone()).unwrap().unwrap();
    assert_eq!(note.details, details);
    assert_eq!(
        (note.title.as_str(), note.preview.as_str(), note.open_todos),
        ("Diary", "", 0)
    );
    assert!(b.store.search("secret".into(), 10).unwrap().is_empty());
    assert_eq!(b.store.search("diary".into(), 10).unwrap().len(), 1);
    assert!(b.store.list_tags().unwrap().is_empty());
    // It isn't empty, so housekeeping leaves it alone.
    assert!(
        b.store
            .remove_empty_notes(i64::MAX, vec![])
            .unwrap()
            .is_empty()
    );

    b.store
        .set_details(id.clone(), NoteDetails::default())
        .unwrap();
    assert_eq!(b.store.search("secret".into(), 10).unwrap().len(), 1);
    assert!(
        b.store
            .set_details(
                id.clone(),
                NoteDetails {
                    color: Some("a b".into()),
                    ..Default::default()
                }
            )
            .is_err()
    );

    // A copy looks the same, on a day of its own.
    let copy = a.store.duplicate_note(id).unwrap();
    let copy = a.store.note(copy).unwrap().unwrap().details;
    assert_eq!(
        copy,
        NoteDetails {
            date: None,
            ..details
        }
    );
}

#[test]
fn a_library_from_before_sync_tells_its_folders_and_its_trash() {
    let dir = tempfile::tempdir().unwrap();
    let path = dir.path().to_string_lossy().into_owned();
    let store = NoteStore::open(path.clone()).unwrap();
    let work = store.create_folder("Work".into(), None).unwrap();
    let id = store.import_markdown("old".into()).unwrap();
    store.trash_note(id.clone()).unwrap();
    drop(store);
    // Back to version 5: nothing stamped, no details.
    let db = rusqlite::Connection::open(dir.path().join("sheaf.db")).unwrap();
    db.execute_batch(
        "DROP TRIGGER sync_folder_new;
         DROP TRIGGER sync_folder_changed;
         DROP TRIGGER sync_folder_gone;
         DROP TRIGGER sync_note_trashed;
         DROP TRIGGER sync_note_gone;
         DROP TABLE sync_rows;
         DROP TABLE sync_sent;
         DROP TABLE sync_files;
         ALTER TABLE notes DROP COLUMN color;
         ALTER TABLE notes DROP COLUMN locked;
         PRAGMA user_version = 5;",
    )
    .unwrap();
    drop(db);

    let old = Device {
        store: NoteStore::open(path).unwrap(),
        _dir: dir,
    };
    let b = device();
    assert_eq!(send(&old, &b), 1);
    assert_eq!(b.store.list_folders().unwrap()[0].id, work);
    assert!(b.store.note(id).unwrap().unwrap().trashed);
}

/// Empties the note, as someone who deletes its every word does.
fn clear(device: &Device, id: &str) {
    let note = device.store.load_note(id.into(), rand_peer()).unwrap();
    note.set_title(String::new()).unwrap();
    for block in note.blocks() {
        note.delete_block(block.id).unwrap();
    }
    device.store.save_note(id.into(), note).unwrap();
}

#[test]
fn tidying_an_empty_note_away_never_deletes_what_another_device_writes_in_it() {
    let (a, b) = (device(), device());
    let id = a.store.import_markdown("draft".into()).unwrap();
    clear(&a, &id);
    send(&a, &b);
    assert_eq!(
        b.store.remove_empty_notes(i64::MAX, vec![]).unwrap(),
        std::slice::from_ref(&id)
    );
    assert!(b.store.library_state().unwrap().notes.is_empty());

    add_line(&a, &id, "written meanwhile");
    send(&b, &a);
    assert!(markdown(&a, &id).contains("written meanwhile"));
    send(&a, &b);
    assert_eq!(markdown(&b, &id), markdown(&a, &id));

    // Emptied here and not told yet: it stays until the others know.
    clear(&b, &id);
    assert!(
        b.store
            .remove_empty_notes(i64::MAX, vec![])
            .unwrap()
            .is_empty()
    );
    send(&b, &a);
    assert_eq!(
        b.store.remove_empty_notes(i64::MAX, vec![]).unwrap().len(),
        1
    );
}

#[test]
fn a_note_left_empty_is_deleted_only_while_no_other_device_can_have_it() {
    let (a, b) = (device(), device());
    let alone = a.store.create_note().unwrap();
    assert!(a.store.discard_note(alone.clone()).unwrap());
    assert!(a.store.note(alone).unwrap().is_none());

    let id = a.store.import_markdown("draft".into()).unwrap();
    clear(&a, &id);
    send(&a, &b);
    add_line(&b, &id, "written meanwhile");
    assert!(!a.store.discard_note(id.clone()).unwrap());
    assert!(a.store.note(id.clone()).unwrap().unwrap().trashed);
    send(&a, &b);
    send(&b, &a);
    a.store.restore_note(id.clone()).unwrap();
    assert!(markdown(&a, &id).contains("written meanwhile"));
}

#[test]
fn a_note_trashed_elsewhere_is_kept_from_when_this_device_heard() {
    let (a, b) = (device(), device());
    let id = a.store.import_markdown("old".into()).unwrap();
    send(&a, &b);
    // Another device whose clock is years behind.
    let mut state = a.store.library_state().unwrap();
    state.notes = vec![sheaf_core::NoteState {
        id: id.clone(),
        trashed_at: Some(1_000),
        stamp: 1_000,
        deleted: false,
    }];
    let before = std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .unwrap()
        .as_millis() as i64;
    b.store.merge_library(state).unwrap();
    assert_eq!(b.store.purge_trash(before).unwrap(), 0);
    assert_eq!(b.store.purge_trash(before + 60_000).unwrap(), 1);
}

#[test]
fn a_store_from_before_rows_were_heard_of_is_brought_up_to_date() {
    let dir = tempfile::tempdir().unwrap();
    let path = dir.path().to_string_lossy().into_owned();
    let store = NoteStore::open(path.clone()).unwrap();
    let id = store.import_markdown("old".into()).unwrap();
    store.trash_note(id).unwrap();
    drop(store);
    let db = rusqlite::Connection::open(dir.path().join("sheaf.db")).unwrap();
    db.execute_batch("ALTER TABLE sync_rows DROP COLUMN heard_at; PRAGMA user_version = 6;")
        .unwrap();
    drop(db);
    let store = NoteStore::open(path).unwrap();
    store.merge_library(LibraryState::default()).unwrap();
    assert_eq!(store.purge_trash(i64::MAX).unwrap(), 1);
}
