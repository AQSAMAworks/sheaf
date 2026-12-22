//! Folder order, nesting by placement, and each folder's colour and icon (schema version 4).

use sheaf_core::NoteStore;
use std::sync::Arc;

fn store() -> (tempfile::TempDir, Arc<NoteStore>) {
    let dir = tempfile::tempdir().unwrap();
    let store = NoteStore::open(path(&dir)).unwrap();
    (dir, store)
}

fn path(dir: &tempfile::TempDir) -> String {
    dir.path().to_string_lossy().into_owned()
}

/// The names of the folders inside `parent`, in their order.
fn names(store: &NoteStore, parent: Option<&str>) -> Vec<String> {
    store
        .list_folders()
        .unwrap()
        .into_iter()
        .filter(|f| f.parent.as_deref() == parent)
        .map(|f| f.name)
        .collect()
}

#[test]
fn new_folders_go_last_and_keep_their_place() {
    let (_dir, store) = store();
    for name in ["Zebra", "apple", "Mango"] {
        store.create_folder(name.into(), None).unwrap();
    }
    // Placed, not sorted: the newest goes to the end.
    assert_eq!(names(&store, None), ["Zebra", "apple", "Mango"]);
    let positions: Vec<u32> = store
        .list_folders()
        .unwrap()
        .iter()
        .map(|f| f.position)
        .collect();
    assert_eq!(positions, [0, 1, 2]);
}

#[test]
fn placing_a_folder_reorders_and_nests_it() {
    let (_dir, store) = store();
    let a = store.create_folder("A".into(), None).unwrap();
    let b = store.create_folder("B".into(), None).unwrap();
    let c = store.create_folder("C".into(), None).unwrap();

    // C to the top.
    store.place_folder(c.clone(), None, 0).unwrap();
    assert_eq!(names(&store, None), ["C", "A", "B"]);
    // A to the end, with an index past it.
    store.place_folder(a.clone(), None, 99).unwrap();
    assert_eq!(names(&store, None), ["C", "B", "A"]);

    // B into A: it leaves the top and becomes A's first folder.
    store.place_folder(b.clone(), Some(a.clone()), 0).unwrap();
    assert_eq!(names(&store, None), ["C", "A"]);
    assert_eq!(names(&store, Some(&a)), ["B"]);
    // C into A, before B.
    store.place_folder(c.clone(), Some(a.clone()), 0).unwrap();
    assert_eq!(names(&store, Some(&a)), ["C", "B"]);
    // And back out to the top, after A.
    store.place_folder(c, None, 1).unwrap();
    assert_eq!(names(&store, None), ["A", "C"]);
    assert_eq!(names(&store, Some(&a)), ["B"]);

    // A folder moved with move_folder goes after the folders already there.
    let d = store.create_folder("D".into(), None).unwrap();
    store.move_folder(d, Some(a.clone())).unwrap();
    assert_eq!(names(&store, Some(&a)), ["B", "D"]);
}

#[test]
fn a_folder_can_never_go_inside_itself() {
    let (_dir, store) = store();
    let top = store.create_folder("Top".into(), None).unwrap();
    let middle = store
        .create_folder("Middle".into(), Some(top.clone()))
        .unwrap();
    let bottom = store
        .create_folder("Bottom".into(), Some(middle.clone()))
        .unwrap();

    assert!(
        store
            .place_folder(top.clone(), Some(top.clone()), 0)
            .is_err()
    );
    assert!(
        store
            .place_folder(top.clone(), Some(middle.clone()), 0)
            .is_err()
    );
    assert!(
        store
            .place_folder(top.clone(), Some(bottom.clone()), 0)
            .is_err()
    );
    assert!(
        store
            .move_folder(top.clone(), Some(bottom.clone()))
            .is_err()
    );
    assert!(store.place_folder("nope".into(), None, 0).is_err());
    assert!(
        store
            .place_folder(top.clone(), Some("nope".into()), 0)
            .is_err()
    );
    // Nothing moved.
    assert_eq!(names(&store, None), ["Top"]);
    assert_eq!(names(&store, Some(&top)), ["Middle"]);
    assert_eq!(names(&store, Some(&middle)), ["Bottom"]);

    // The other way round is fine: the bottom folder up to the top.
    store.place_folder(bottom, None, 0).unwrap();
    assert_eq!(names(&store, None), ["Bottom", "Top"]);
}

#[test]
fn deleting_a_folder_puts_its_folders_in_its_place() {
    let (_dir, store) = store();
    store.create_folder("Zebra".into(), None).unwrap();
    let old = store.create_folder("Old".into(), None).unwrap();
    store.create_folder("Work".into(), None).unwrap();
    // Named so that falling back to the name would put Yak before Zebra.
    store
        .create_folder("Yak".into(), Some(old.clone()))
        .unwrap();
    let archive = store
        .create_folder("Archive".into(), Some(old.clone()))
        .unwrap();
    store
        .place_folder(archive.clone(), Some(old.clone()), 1)
        .unwrap();
    store
        .create_folder("Inside".into(), Some(archive.clone()))
        .unwrap();
    assert_eq!(names(&store, Some(&old)), ["Yak", "Archive"]);

    store.delete_folder(old).unwrap();
    // Where Old was, in their own order, and every position in the row its own.
    assert_eq!(names(&store, None), ["Zebra", "Yak", "Archive", "Work"]);
    let positions: Vec<u32> = store
        .list_folders()
        .unwrap()
        .iter()
        .filter(|f| f.parent.is_none())
        .map(|f| f.position)
        .collect();
    assert_eq!(positions, [0, 1, 2, 3]);
    // A folder deeper down stays where it was.
    assert_eq!(names(&store, Some(&archive)), ["Inside"]);

    // A new folder still goes last.
    store.create_folder("New".into(), None).unwrap();
    assert_eq!(
        names(&store, None),
        ["Zebra", "Yak", "Archive", "Work", "New"]
    );
}

#[test]
fn a_folder_keeps_its_colour_and_icon() {
    let (_dir, store) = store();
    let id = store.create_folder("Recipes".into(), None).unwrap();
    let folder = &store.list_folders().unwrap()[0];
    assert_eq!((folder.color.clone(), folder.icon.clone()), (None, None));

    store
        .set_folder_look(id.clone(), Some("amber".into()), Some("restaurant".into()))
        .unwrap();
    let folder = &store.list_folders().unwrap()[0];
    assert_eq!(folder.color.as_deref(), Some("amber"));
    assert_eq!(folder.icon.as_deref(), Some("restaurant"));

    // Blank clears; names outside the app's plain set are refused.
    store
        .set_folder_look(id.clone(), Some("  ".into()), Some("work".into()))
        .unwrap();
    let folder = &store.list_folders().unwrap()[0];
    assert_eq!(folder.color, None);
    assert_eq!(folder.icon.as_deref(), Some("work"));
    assert!(
        store
            .set_folder_look(id.clone(), Some("red; DROP".into()), None)
            .is_err()
    );
    assert!(
        store
            .set_folder_look(id, None, Some("x".repeat(40)))
            .is_err()
    );
    assert!(store.set_folder_look("nope".into(), None, None).is_err());
}

#[test]
fn opening_a_version_3_database_orders_folders_by_name() {
    let dir = tempfile::tempdir().unwrap();
    let store = NoteStore::open(path(&dir)).unwrap();
    let b = store.create_folder("banana".into(), None).unwrap();
    store.create_folder("Apple".into(), None).unwrap();
    store.create_folder("cherry".into(), None).unwrap();
    store.create_folder("zest".into(), Some(b.clone())).unwrap();
    store.create_folder("Peel".into(), Some(b.clone())).unwrap();
    drop(store);

    // Turn it back into a version 3 database: no order, no colours, no icons.
    let db = rusqlite::Connection::open(dir.path().join("sheaf.db")).unwrap();
    db.execute_batch(
        "DROP TRIGGER sync_folder_new;
         DROP TRIGGER sync_folder_changed;
         DROP TRIGGER sync_folder_gone;
         DROP INDEX folders_by_parent;
         ALTER TABLE folders DROP COLUMN position;
         ALTER TABLE folders DROP COLUMN color;
         ALTER TABLE folders DROP COLUMN icon;
         PRAGMA user_version = 3;",
    )
    .unwrap();
    drop(db);

    let store = NoteStore::open(path(&dir)).unwrap();
    assert_eq!(names(&store, None), ["Apple", "banana", "cherry"]);
    assert_eq!(names(&store, Some(&b)), ["Peel", "zest"]);
    let top: Vec<u32> = store
        .list_folders()
        .unwrap()
        .iter()
        .filter(|f| f.parent.is_none())
        .map(|f| f.position)
        .collect();
    assert_eq!(top, [0, 1, 2]);
    // New folders still go last, and the old ones can be reordered.
    store.create_folder("Aardvark".into(), None).unwrap();
    assert_eq!(
        names(&store, None),
        ["Apple", "banana", "cherry", "Aardvark"]
    );
    store.place_folder(b, None, 0).unwrap();
    assert_eq!(
        names(&store, None),
        ["banana", "Apple", "cherry", "Aardvark"]
    );
}
