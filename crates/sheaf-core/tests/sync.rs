//! Two devices editing the same note offline must end up with the same note.

use sheaf_core::{BlockKind, NoteDoc, Style};

fn sync(a: &NoteDoc, b: &NoteDoc) {
    let from_a = a.export_updates(b.version()).unwrap();
    let from_b = b.export_updates(a.version()).unwrap();
    b.import(from_a).unwrap();
    a.import(from_b).unwrap();
}

#[test]
fn snapshot_and_updates_round_trip() {
    let a = NoteDoc::new(1).unwrap();
    a.set_title("Plan".into()).unwrap();
    let x = a
        .insert_block(None, 0, BlockKind::Paragraph, "one".into())
        .unwrap();
    let snapshot = a.export_snapshot().unwrap();
    let mark = a.version();
    a.insert_text(x, 3, " two".into()).unwrap();
    let update = a.export_updates(mark).unwrap();

    let b = NoteDoc::open(2, snapshot, vec![update]).unwrap();
    assert_eq!(b.blocks(), a.blocks());
    assert_eq!(b.title(), "Plan");
}

#[test]
fn concurrent_edits_converge() {
    let a = NoteDoc::new(1).unwrap();
    let p = a
        .insert_block(None, 0, BlockKind::Paragraph, "shared text".into())
        .unwrap();
    let q = a
        .insert_block(None, 1, BlockKind::Paragraph, "second".into())
        .unwrap();
    let b = NoteDoc::open(2, a.export_snapshot().unwrap(), vec![]).unwrap();

    // Offline on both devices.
    a.insert_text(p.clone(), 0, "A: ".into()).unwrap();
    a.add_style(p.clone(), 3, 9, Style::Bold).unwrap();
    a.set_title("From A".into()).unwrap();
    a.split_block(q.clone(), 3).unwrap();

    b.insert_text(p.clone(), 11, " (b)".into()).unwrap();
    b.set_kind(
        q.clone(),
        BlockKind::Todo {
            checked: true,
            done_at: None,
        },
    )
    .unwrap();
    b.insert_block(Some(p.clone()), 0, BlockKind::Bullet, "nested by b".into())
        .unwrap();

    sync(&a, &b);
    assert_eq!(a.blocks(), b.blocks());
    assert_eq!(a.title(), b.title());
    let p_text: String = a
        .block(p)
        .unwrap()
        .spans
        .iter()
        .map(|s| s.text.as_str())
        .collect();
    assert_eq!(p_text, "A: shared text (b)");
}

#[test]
fn concurrent_moves_never_make_a_cycle() {
    let a = NoteDoc::new(1).unwrap();
    let x = a
        .insert_block(None, 0, BlockKind::Paragraph, "x".into())
        .unwrap();
    let y = a
        .insert_block(None, 1, BlockKind::Paragraph, "y".into())
        .unwrap();
    let b = NoteDoc::open(2, a.export_snapshot().unwrap(), vec![]).unwrap();

    a.move_block(x.clone(), Some(y.clone()), 0).unwrap();
    b.move_block(y.clone(), Some(x.clone()), 0).unwrap();
    sync(&a, &b);

    let blocks = a.blocks();
    assert_eq!(blocks, b.blocks());
    assert_eq!(blocks.len(), 2, "both blocks stay visible");
    assert_eq!(blocks[0].depth, 0);
}

#[test]
fn delete_against_edit_converges() {
    let a = NoteDoc::new(1).unwrap();
    let x = a
        .insert_block(None, 0, BlockKind::Paragraph, "gone".into())
        .unwrap();
    let b = NoteDoc::open(2, a.export_snapshot().unwrap(), vec![]).unwrap();
    a.delete_block(x.clone()).unwrap();
    b.insert_text(x, 4, " soon".into()).unwrap();
    sync(&a, &b);
    assert_eq!(a.blocks(), b.blocks());
    assert!(a.blocks().is_empty());
}
