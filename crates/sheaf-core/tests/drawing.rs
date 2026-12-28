use std::sync::Arc;

use sheaf_core::{
    BlockKind, InkColor, InkFill, InkTool, NoteDoc, NoteStore, Stroke, drawing_height,
};

fn stroke(points: &[i32]) -> Stroke {
    Stroke {
        id: String::new(),
        tool: InkTool::Pen,
        color: InkColor::Ink,
        width: 8,
        points: points.to_vec(),
        pressure: Vec::new(),
        fill: InkFill::None,
        dashed: false,
        text: String::new(),
    }
}

fn strokes(note: &NoteDoc, id: &str) -> Vec<Stroke> {
    match note.block(id.into()).unwrap().kind {
        BlockKind::Drawing { strokes } => strokes,
        other => panic!("not a drawing: {other:?}"),
    }
}

fn drawing(note: &NoteDoc) -> String {
    note.insert_block(
        None,
        0,
        BlockKind::Drawing {
            strokes: Vec::new(),
        },
        String::new(),
    )
    .unwrap()
}

#[test]
fn strokes_are_added_and_erased_one_change_at_a_time() {
    let note = NoteDoc::new(1).unwrap();
    let id = drawing(&note);
    let first = note
        .add_stroke(id.clone(), stroke(&[10, 10, 50, 60, 90, 80]))
        .unwrap();
    let second = note
        .add_stroke(
            id.clone(),
            Stroke {
                tool: InkTool::Marker,
                color: InkColor::Yellow,
                width: 40,
                pressure: Vec::new(),
                ..stroke(&[100, 100, 300, 100])
            },
        )
        .unwrap();
    assert_ne!(first, second);
    let now = strokes(&note, &id);
    assert_eq!(
        now.iter().map(|s| s.id.as_str()).collect::<Vec<_>>(),
        [first.as_str(), second.as_str()]
    );
    assert_eq!(now[1].tool, InkTool::Marker);
    assert_eq!(now[1].points, vec![100, 100, 300, 100]);

    // Quick strokes still undo one at a time.
    assert!(note.undo().unwrap());
    assert_eq!(strokes(&note, &id).len(), 1);
    assert!(note.redo().unwrap());
    assert_eq!(strokes(&note, &id).len(), 2);

    assert_eq!(
        note.erase_strokes(id.clone(), vec![first.clone(), "gone".into()])
            .unwrap(),
        1
    );
    assert_eq!(strokes(&note, &id)[0].id, second);
    assert!(note.undo().unwrap());
    assert_eq!(strokes(&note, &id).len(), 2);

    note.clear_drawing(id.clone()).unwrap();
    assert!(strokes(&note, &id).is_empty());
    assert!(note.undo().unwrap());
    assert_eq!(strokes(&note, &id).len(), 2);
}

#[test]
fn bad_strokes_and_wrong_blocks_are_refused() {
    let note = NoteDoc::new(1).unwrap();
    let id = drawing(&note);
    assert!(note.add_stroke(id.clone(), stroke(&[1, 2, 3])).is_err());
    assert!(
        note.add_stroke(
            id.clone(),
            Stroke {
                width: 0,
                ..stroke(&[1, 2])
            }
        )
        .is_err()
    );
    let text = note
        .insert_block(None, 1, BlockKind::Paragraph, "words".into())
        .unwrap();
    assert!(note.add_stroke(text, stroke(&[1, 2])).is_err());
    // Points past the canvas stay on its edge.
    note.add_stroke(id.clone(), stroke(&[-50, 20, 99_999, 99_999]))
        .unwrap();
    assert_eq!(strokes(&note, &id)[0].points, vec![0, 20, 2000, 8000]);
    assert_eq!(drawing_height(&strokes(&note, &id)), 8000);
}

#[test]
fn drawing_on_two_devices_merges() {
    let a = NoteDoc::new(1).unwrap();
    let id = drawing(&a);
    let shared = a.add_stroke(id.clone(), stroke(&[1, 1, 2, 2])).unwrap();
    let b = NoteDoc::open(2, a.export_snapshot().unwrap(), vec![]).unwrap();

    let from_a = a.add_stroke(id.clone(), stroke(&[5, 5, 6, 6])).unwrap();
    let from_b = b.add_stroke(id.clone(), stroke(&[7, 7, 8, 8])).unwrap();
    b.erase_strokes(id.clone(), vec![shared.clone()]).unwrap();
    // Both erase the same stroke: it goes once, nothing else does.
    a.erase_strokes(id.clone(), vec![shared]).unwrap();

    b.import(a.export_updates(b.version()).unwrap()).unwrap();
    a.import(b.export_updates(a.version()).unwrap()).unwrap();
    assert_eq!(a.blocks(), b.blocks());
    let mut ids: Vec<String> = strokes(&a, &id).into_iter().map(|s| s.id).collect();
    ids.sort();
    let mut expected = vec![from_a, from_b];
    expected.sort();
    assert_eq!(ids, expected);
}

#[test]
fn a_duplicate_keeps_the_strokes() {
    let dir = tempfile::tempdir().unwrap();
    let store = NoteStore::open(dir.path().to_string_lossy().into_owned()).unwrap();
    let id = store.create_note().unwrap();
    let note = store.load_note(id.clone(), 1).unwrap();
    let block = drawing(&note);
    note.add_stroke(block, stroke(&[10, 10, 400, 300])).unwrap();
    store.save_note(id.clone(), note.clone()).unwrap();
    let copy = store.duplicate_note(id).unwrap();
    let copied = store.load_note(copy, 2).unwrap();
    assert_eq!(copied.blocks()[0].kind, note.blocks()[0].kind);
}

#[test]
fn a_drawing_gives_the_note_its_thumbnail() {
    let dir = tempfile::tempdir().unwrap();
    let store: Arc<NoteStore> = NoteStore::open(dir.path().to_string_lossy().into_owned()).unwrap();
    let id = store.create_note().unwrap();
    let note = store.load_note(id.clone(), 1).unwrap();
    let block = drawing(&note);
    note.add_stroke(block.clone(), stroke(&[10, 10, 400, 300]))
        .unwrap();
    store.save_note(id.clone(), note.clone()).unwrap();

    let thumbnail = store.note(id.clone()).unwrap().unwrap().thumbnail.unwrap();
    let path = store.attachment_path(thumbnail.clone()).unwrap();
    let png = std::fs::read(path).unwrap();
    assert!(png.starts_with(b"\x89PNG"));

    // Another stroke makes another picture; the old one is no longer used and can go.
    note.add_stroke(block, stroke(&[600, 600, 900, 900]))
        .unwrap();
    store.save_note(id.clone(), note).unwrap();
    let next = store.note(id.clone()).unwrap().unwrap().thumbnail.unwrap();
    assert_ne!(next, thumbnail);
    assert!(store.attachment_path(next).is_some());

    // A note holding only a drawing is not empty.
    assert!(
        store
            .remove_empty_notes(i64::MAX, Vec::new())
            .unwrap()
            .is_empty()
    );
}

#[test]
fn a_note_with_only_a_blank_drawing_is_empty() {
    let dir = tempfile::tempdir().unwrap();
    let store = NoteStore::open(dir.path().to_string_lossy().into_owned()).unwrap();
    let remote = NoteDoc::new(9).unwrap();
    let block = drawing(&remote);
    let id = remote
        .add_stroke(block.clone(), stroke(&[20, 20, 200, 200]))
        .unwrap();
    remote.erase_strokes(block, vec![id]).unwrap();
    store
        .merge_remote("blank".into(), remote.export_updates(Vec::new()).unwrap())
        .unwrap();
    // No white rectangle stands in for it in the list, and the sweep takes it like any empty note.
    assert_eq!(store.note("blank".into()).unwrap().unwrap().thumbnail, None);
    assert_eq!(
        store.remove_empty_notes(i64::MAX, Vec::new()).unwrap(),
        ["blank"]
    );
}

#[test]
fn a_drawing_from_another_device_gets_its_picture() {
    let dir = tempfile::tempdir().unwrap();
    let store = NoteStore::open(dir.path().to_string_lossy().into_owned()).unwrap();
    let remote = NoteDoc::new(9).unwrap();
    let block = drawing(&remote);
    remote
        .add_stroke(block, stroke(&[20, 20, 200, 200, 300, 100]))
        .unwrap();
    store
        .merge_remote("remote".into(), remote.export_updates(Vec::new()).unwrap())
        .unwrap();
    let thumbnail = store.note("remote".into()).unwrap().unwrap().thumbnail;
    assert!(store.attachment_path(thumbnail.unwrap()).is_some());
}

#[test]
fn a_shape_is_moved_in_its_place_and_brought_to_the_front() {
    let doc = NoteDoc::new(1).unwrap();
    let kind = BlockKind::Drawing { strokes: vec![] };
    let id = doc.insert_block(None, 0, kind, String::new()).unwrap();
    let shape = |name: &str, points: Vec<i32>| Stroke {
        id: name.into(),
        tool: InkTool::Rectangle,
        color: InkColor::Blue,
        width: 8,
        points,
        pressure: vec![],
        fill: InkFill::Tint,
        dashed: false,
        text: String::new(),
    };
    let read = |doc: &NoteDoc| match doc.block(id.clone()).unwrap().kind {
        BlockKind::Drawing { strokes } => strokes,
        _ => unreachable!(),
    };
    doc.change_strokes(
        id.clone(),
        vec![],
        vec![
            shape("a", vec![0, 0, 10, 10]),
            shape("b", vec![5, 5, 20, 20]),
        ],
    )
    .unwrap();
    doc.change_strokes(id.clone(), vec![], vec![shape("a", vec![50, 0, 60, 10])])
        .unwrap();
    let ids = |s: &[Stroke]| s.iter().map(|s| s.id.clone()).collect::<Vec<_>>();
    assert_eq!(ids(&read(&doc)), ["a", "b"]);
    assert_eq!(read(&doc)[0].points, [50, 0, 60, 10]);
    let front = read(&doc)[0].clone();
    doc.change_strokes(id.clone(), vec!["a".into()], vec![front])
        .unwrap();
    assert_eq!(ids(&read(&doc)), ["b", "a"]);
    // Each of those was one step.
    doc.undo().unwrap();
    doc.undo().unwrap();
    assert_eq!(read(&doc)[0].points, [0, 0, 10, 10]);
    doc.undo().unwrap();
    assert!(read(&doc).is_empty());
}

#[test]
fn a_shape_moved_on_two_devices_is_there_once() {
    let a = NoteDoc::new(1).unwrap();
    let kind = BlockKind::Drawing { strokes: vec![] };
    let id = a.insert_block(None, 0, kind, String::new()).unwrap();
    let shape = |x: i32| Stroke {
        id: "s".into(),
        tool: InkTool::Ellipse,
        color: InkColor::Red,
        width: 8,
        points: vec![x, 0, x + 10, 10],
        pressure: vec![],
        fill: InkFill::None,
        dashed: true,
        text: String::new(),
    };
    a.change_strokes(id.clone(), vec![], vec![shape(0)])
        .unwrap();
    let b = NoteDoc::open(2, a.export_snapshot().unwrap(), vec![]).unwrap();
    a.change_strokes(id.clone(), vec![], vec![shape(100)])
        .unwrap();
    b.change_strokes(id.clone(), vec![], vec![shape(200)])
        .unwrap();
    a.import(b.export_snapshot().unwrap()).unwrap();
    b.import(a.export_snapshot().unwrap()).unwrap();
    let read = |doc: &NoteDoc| match doc.block(id.clone()).unwrap().kind {
        BlockKind::Drawing { strokes } => strokes,
        _ => unreachable!(),
    };
    assert_eq!(read(&a).len(), 1);
    assert_eq!(read(&a), read(&b));
}
