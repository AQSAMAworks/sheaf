//! Taking a backup back: into an empty library, one that has moved on, and one that shares notes with other devices.
use std::collections::HashMap;
use std::sync::Arc;

use sheaf_core::{
    BlockKind, CaptionStyle, FolderState, NoteStore, NoteView, OutgoingNote, PictureLayout,
    RestorePlan, Restored,
};

struct Device {
    _dir: tempfile::TempDir,
    store: Arc<NoteStore>,
}

fn device() -> Device {
    let dir = tempfile::tempdir().unwrap();
    let store = NoteStore::open(dir.path().to_string_lossy().into_owned()).unwrap();
    Device { _dir: dir, store }
}

struct Backup {
    folders: Vec<FolderState>,
    notes: Vec<(String, OutgoingNote)>,
}

fn back_up(from: &Device) -> Backup {
    let folders = from.store.library_state().unwrap().folders;
    let notes = from
        .store
        .list_notes(false)
        .unwrap()
        .into_iter()
        // The oldest first, as the app writes them, so notes changed at the same moment keep their order.
        .rev()
        .map(|n| {
            let whole = from.store.outgoing_note(n.id.clone()).unwrap().unwrap();
            (n.id, whole)
        })
        .collect();
    Backup { folders, notes }
}

fn restore(to: &Device, backup: &Backup) -> (RestorePlan, Vec<Restored>) {
    let ids = backup.notes.iter().map(|(id, _)| id.clone()).collect();
    let plan = to
        .store
        .prepare_restore(backup.folders.clone(), ids)
        .unwrap();
    let done = backup
        .notes
        .iter()
        .map(|(id, n)| {
            to.store
                .restore_from_backup(
                    id.clone(),
                    n.bytes.clone(),
                    n.created_at,
                    n.updated_at,
                    plan.clone(),
                )
                .unwrap()
        })
        .collect();
    (plan, done)
}

fn add_line(device: &Device, id: &str, text: &str) {
    static NEXT: std::sync::atomic::AtomicU64 = std::sync::atomic::AtomicU64::new(500_000);
    let peer = NEXT.fetch_add(1, std::sync::atomic::Ordering::Relaxed);
    let note = device.store.load_note(id.into(), peer).unwrap();
    note.insert_block(None, 0, BlockKind::Paragraph, text.into())
        .unwrap();
    device.store.save_note(id.into(), note).unwrap();
}

fn text(device: &Device, id: &str) -> String {
    device.store.export_markdown(id.into()).unwrap()
}

#[test]
fn an_empty_library_gets_everything_as_it_was() {
    let (a, b) = (device(), device());
    let work = a.store.create_folder("Work".into(), None).unwrap();
    let plans = a
        .store
        .create_folder("Plans".into(), Some(work.clone()))
        .unwrap();
    a.store.create_folder("Home".into(), None).unwrap();
    a.store
        .set_folder_look(work.clone(), Some("teal".into()), Some("star".into()))
        .unwrap();
    let trip = a
        .store
        .import_markdown("# Trip\n\n**Tickets** #travel".into())
        .unwrap();
    let list = a
        .store
        .import_markdown(format!("# List\n\nSee [Trip](sheaf://note/{trip})"))
        .unwrap();
    a.store
        .move_note(trip.clone(), Some(plans.clone()))
        .unwrap();
    a.store.set_pinned(list.clone(), true).unwrap();
    let backup = back_up(&a);
    std::thread::sleep(std::time::Duration::from_millis(5));

    let (plan, done) = restore(&b, &backup);
    assert_eq!(plan, RestorePlan::default());
    assert_eq!(done, [Restored::Added, Restored::Added]);
    assert_eq!(
        b.store.list_folders().unwrap(),
        a.store.list_folders().unwrap()
    );
    assert_eq!(
        b.store.list_notes(false).unwrap(),
        a.store.list_notes(false).unwrap()
    );
    assert_eq!(text(&b, &trip), text(&a, &trip));
    assert_eq!(b.store.backlinks(trip.clone()).unwrap()[0].id, list);

    // Twice is as good as once.
    let (_, again) = restore(&b, &backup);
    assert_eq!(again, [Restored::Same, Restored::Same]);
    assert_eq!(b.store.list_folders().unwrap().len(), 3);
}

#[test]
fn what_was_written_since_stays() {
    let a = device();
    let work = a.store.create_folder("Work".into(), None).unwrap();
    let kept = a.store.import_markdown("# Kept\n\nFirst".into()).unwrap();
    let thrown = a.store.import_markdown("# Thrown\n\nWords".into()).unwrap();
    let backup = back_up(&a);

    add_line(&a, &kept, "Since then");
    a.store
        .rename_folder(work.clone(), "Projects".into())
        .unwrap();
    a.store.move_note(kept.clone(), Some(work.clone())).unwrap();
    a.store.trash_note(thrown.clone()).unwrap();
    let new = a.store.import_markdown("# New".into()).unwrap();
    let before = a.store.note(kept.clone()).unwrap();

    let (_, done) = restore(&a, &backup);
    assert_eq!(done, [Restored::Same, Restored::OutOfTrash]);
    assert_eq!(a.store.note(kept.clone()).unwrap(), before);
    assert!(text(&a, &kept).contains("Since then"));
    assert_eq!(a.store.list_folders().unwrap()[0].name, "Projects");
    assert_eq!(a.store.list_notes(false).unwrap().len(), 3);
    assert!(a.store.note(new).unwrap().is_some());

    // A backup from another device, edited there meanwhile, is merged.
    let b = device();
    restore(&b, &backup);
    add_line(&b, &kept, "Written there");
    let (_, done) = restore(&a, &back_up(&b));
    assert!(done.contains(&Restored::Merged));
    let both = text(&a, &kept);
    assert!(both.contains("Since then") && both.contains("Written there"));
}

#[test]
fn what_was_deleted_for_good_comes_back_and_no_device_deletes_it_again() {
    let (a, b) = (device(), device());
    let old = a.store.create_folder("Old".into(), None).unwrap();
    let inner = a
        .store
        .create_folder("Inner".into(), Some(old.clone()))
        .unwrap();
    let gone = a.store.import_markdown("# Gone\n\nWords".into()).unwrap();
    let friend = a
        .store
        .import_markdown(format!(
            "# Friend\n\n🙂 See [**Gone** too](sheaf://note/{gone})"
        ))
        .unwrap();
    let stays = a
        .store
        .import_markdown(format!("# Stays\n\nAnd [Gone](sheaf://note/{gone})"))
        .unwrap();
    a.store
        .move_note(gone.clone(), Some(inner.clone()))
        .unwrap();
    let backup = back_up(&a);
    for id in [&gone, &friend] {
        a.store.trash_note(id.clone()).unwrap();
        a.store.delete_note(id.clone()).unwrap();
    }
    a.store.delete_folder(inner.clone()).unwrap();
    a.store.delete_folder(old.clone()).unwrap();
    b.store
        .merge_library(a.store.library_state().unwrap())
        .unwrap();
    let before = a.store.note(stays.clone()).unwrap().unwrap();

    let (plan, done) = restore(&a, &backup);
    assert_eq!(done.iter().filter(|r| **r == Restored::Added).count(), 2);
    let gone_now = plan.notes[&gone].clone();
    assert_ne!(gone_now, gone);
    let folders: HashMap<String, _> = a
        .store
        .list_folders()
        .unwrap()
        .into_iter()
        .map(|f| (f.name.clone(), f))
        .collect();
    assert_eq!(folders["Inner"].parent, Some(folders["Old"].id.clone()));
    let note = a.store.note(gone_now.clone()).unwrap().unwrap();
    assert_eq!(note.folder, Some(folders["Inner"].id.clone()));
    assert_eq!(folders["Inner"].note_count, 1);

    // The links to it follow, in the note that came back with it and in the one that never left.
    let mut linking: Vec<String> = a
        .store
        .backlinks(gone_now.clone())
        .unwrap()
        .into_iter()
        .map(|l| l.title)
        .collect();
    linking.sort();
    assert_eq!(linking, ["Friend", "Stays"]);
    let friend_now = text(&a, &plan.notes[&friend]);
    assert!(friend_now.contains("🙂 See [**Gone** too]"), "{friend_now}");
    assert!(!friend_now.contains(&gone), "{friend_now}");
    assert_eq!(
        a.store.note(stays).unwrap().unwrap().updated_at,
        before.updated_at
    );

    // Neither device's news takes it away again.
    a.store
        .merge_library(b.store.library_state().unwrap())
        .unwrap();
    assert!(a.store.note(gone_now.clone()).unwrap().is_some());
    assert_eq!(a.store.list_folders().unwrap().len(), 2);
    b.store
        .merge_library(a.store.library_state().unwrap())
        .unwrap();
    assert_eq!(b.store.list_folders().unwrap().len(), 2);

    // Again makes no copies, and another device restoring the same backup gets the same ids.
    let (_, again) = restore(&a, &backup);
    assert!(again.iter().all(|r| *r == Restored::Same));
    let (there, _) = restore(&b, &backup);
    assert_eq!(there.notes[&gone], gone_now);

    // Deleted once more, it still comes back.
    a.store.delete_note(gone_now.clone()).unwrap();
    let (third, _) = restore(&a, &backup);
    assert_ne!(third.notes[&gone], gone_now);
    assert!(a.store.note(third.notes[&gone].clone()).unwrap().is_some());
}

#[test]
fn a_backup_from_a_stranger_can_do_no_harm() {
    let a = device();
    let real = a.store.create_folder("Real".into(), None).unwrap();
    let id = |c: char| c.to_string().repeat(32);
    let folder = |id: String, name: &str, parent: Option<String>| FolderState {
        id,
        name: name.into(),
        parent,
        position: 0,
        color: Some("../../x".into()),
        icon: None,
        created_at: 0,
        stamp: i64::MAX,
        deleted: false,
    };
    let plan = a
        .store
        .prepare_restore(
            vec![
                // Two inside each other, one inside itself, one without a name, one with a path for an id.
                folder(id('a'), "A", Some(id('b'))),
                folder(id('b'), "B", Some(id('a'))),
                folder(id('c'), "C", Some(id('c'))),
                folder(id('d'), "  ", None),
                folder("../../etc".into(), "E", None),
                folder(id('f'), "F", Some(id('e'))),
                folder(real.clone(), "Taken over", Some(id('a'))),
            ],
            vec!["../x".into()],
        )
        .unwrap();
    assert_eq!(plan, RestorePlan::default());
    let folders = a.store.list_folders().unwrap();
    let mut names: Vec<_> = folders.iter().map(|f| f.name.as_str()).collect();
    names.sort();
    assert_eq!(names, ["A", "B", "C", "F", "Real"]);
    let parent = |name: &str| {
        folders
            .iter()
            .find(|f| f.name == name)
            .unwrap()
            .parent
            .clone()
    };
    assert!(parent("A").is_none() || parent("B").is_none());
    assert_eq!(
        (parent("C"), parent("F"), parent("Real")),
        (None, None, None)
    );

    // Bytes that aren't a note change nothing.
    for (id, bytes) in [
        (id('1'), b"not a note".to_vec()),
        (id('1'), Vec::new()),
        ("x".into(), Vec::new()),
    ] {
        a.store
            .restore_from_backup(id, bytes, 0, 0, RestorePlan::default())
            .unwrap_err();
    }
    assert!(a.store.list_notes(false).unwrap().is_empty());
}

#[test]
fn a_restored_note_goes_to_the_other_devices() {
    let (a, b) = (device(), device());
    let id = a.store.import_markdown("# Trip\n\nTickets".into()).unwrap();
    let picture = a
        .store
        .put_attachment(b"\x89PNG".to_vec(), "image/png".into())
        .unwrap();
    let note = a.store.load_note(id.clone(), 5).unwrap();
    note.insert_block(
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
    a.store.save_note(id.clone(), note).unwrap();
    let uses = a.store.attachments_of(vec![id.clone()]).unwrap();
    assert_eq!((uses.len(), &uses[0].hash), (1, &picture));

    restore(&b, &back_up(&a));
    assert_eq!(
        b.store.notes_to_send("dav".into()).unwrap(),
        std::slice::from_ref(&id)
    );
    assert_eq!(b.store.missing_attachments().unwrap(), [picture]);
    assert!(b.store.attachments_of(vec![id]).unwrap().is_empty());
    assert_eq!(
        b.store
            .list_view(NoteView::All, sheaf_core::NoteSort::Edited)
            .unwrap()
            .len(),
        1
    );
}
