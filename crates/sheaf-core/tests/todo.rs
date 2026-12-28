use sheaf_core::{BlockKind, NoteDoc, SLIP_MS};
use std::sync::Arc;

const DAY: i64 = 24 * 60 * 60 * 1000;

fn milk() -> (Arc<NoteDoc>, String) {
    let doc = NoteDoc::new(1).unwrap();
    let kind = BlockKind::Todo {
        checked: false,
        done_at: None,
    };
    let id = doc.insert_block(None, 0, kind, "Milk".into()).unwrap();
    (doc, id)
}

fn done(doc: &NoteDoc, id: &str) -> Option<i64> {
    match doc.block(id.into()).unwrap().kind {
        BlockKind::Todo { done_at, .. } => done_at,
        other => panic!("{other:?}"),
    }
}

#[test]
fn a_ticked_todo_knows_when() {
    let (doc, id) = milk();
    doc.new_undo_step().unwrap();
    doc.tick(id.clone(), true, 5 * DAY).unwrap();
    assert_eq!(done(&doc, &id), Some(5 * DAY));
    // Asked again it stays as it is.
    doc.tick(id.clone(), true, 6 * DAY).unwrap();
    assert_eq!(done(&doc, &id), Some(5 * DAY));
    doc.undo().unwrap();
    assert_eq!(done(&doc, &id), None);
}

#[test]
fn a_box_touched_by_mistake_keeps_its_date() {
    let (doc, id) = milk();
    doc.tick(id.clone(), true, 5 * DAY).unwrap();
    // Weeks later a finger lands on it, and it is put right.
    doc.tick(id.clone(), false, 30 * DAY).unwrap();
    assert_eq!(done(&doc, &id), None);
    doc.tick(id.clone(), true, 30 * DAY + SLIP_MS).unwrap();
    assert_eq!(done(&doc, &id), Some(5 * DAY));
    assert_eq!(doc.tick_dates(id).unwrap(), vec![5 * DAY]);
}

#[test]
fn one_done_again_later_has_the_new_date_and_remembers_the_old() {
    let (doc, id) = milk();
    doc.tick(id.clone(), true, 5 * DAY).unwrap();
    doc.tick(id.clone(), false, 7 * DAY).unwrap();
    doc.tick(id.clone(), true, 9 * DAY).unwrap();
    assert_eq!(done(&doc, &id), Some(9 * DAY));
    assert_eq!(doc.tick_dates(id.clone()).unwrap(), vec![5 * DAY, 9 * DAY]);
    // The first one was the right one after all.
    doc.set_done_at(id.clone(), Some(5 * DAY)).unwrap();
    assert_eq!(done(&doc, &id), Some(5 * DAY));
    doc.set_done_at(id.clone(), None).unwrap();
    assert_eq!(done(&doc, &id), None);
    assert_eq!(doc.tick_dates(id).unwrap().len(), 2);
}

#[test]
fn a_tick_taken_off_at_once_never_happened() {
    let (doc, id) = milk();
    doc.tick(id.clone(), true, 5 * DAY).unwrap();
    doc.tick(id.clone(), false, 5 * DAY + 2000).unwrap();
    doc.tick(id.clone(), true, 8 * DAY).unwrap();
    assert_eq!(doc.tick_dates(id).unwrap(), vec![8 * DAY]);
}

#[test]
fn only_a_ticked_todo_has_a_date() {
    let (doc, id) = milk();
    assert!(doc.set_done_at(id.clone(), Some(DAY)).is_err());
    doc.tick(id.clone(), true, DAY).unwrap();
    doc.set_kind(id.clone(), BlockKind::Paragraph).unwrap();
    doc.tick(id.clone(), false, DAY).unwrap();
    assert_eq!(doc.block(id).unwrap().kind, BlockKind::Paragraph);
}

#[test]
fn the_date_goes_through_markdown() {
    let (doc, id) = milk();
    doc.tick(id, true, 1_700_000_000_000).unwrap();
    let markdown = doc.to_markdown();
    assert_eq!(markdown, "- [x] Milk<!-- sheaf-done 1700000000000 -->\n");
    let back = NoteDoc::new(2).unwrap();
    back.append_markdown(markdown.clone()).unwrap();
    assert_eq!(back.blocks()[0].kind, doc.blocks()[0].kind);
    assert_eq!(back.to_markdown(), markdown);
}
