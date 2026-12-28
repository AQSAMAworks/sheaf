use sheaf_core::{BlockKind, InkColor, InkFill, InkOnBlock, InkTool, NoteDoc, Stroke};

fn stroke(id: &str, points: &[i32]) -> Stroke {
    Stroke {
        id: id.into(),
        tool: InkTool::Pen,
        color: InkColor::Red,
        width: 8,
        points: points.to_vec(),
        pressure: vec![],
        fill: InkFill::None,
        dashed: false,
        text: String::new(),
    }
}

fn note(lines: &[&str]) -> (std::sync::Arc<NoteDoc>, Vec<String>) {
    let note = NoteDoc::new(1).unwrap();
    let ids = lines
        .iter()
        .enumerate()
        .map(|(i, l)| {
            note.insert_block(None, i as u32, BlockKind::Paragraph, (*l).into())
                .unwrap()
        })
        .collect();
    (note, ids)
}

fn ink_ids(note: &NoteDoc) -> Vec<Vec<String>> {
    note.blocks()
        .into_iter()
        .map(|b| b.ink.into_iter().map(|s| s.id).collect())
        .collect()
}

#[test]
fn ink_belongs_to_its_block_and_undoes_a_stroke_at_a_time() {
    let (note, ids) = note(&["one", "two"]);
    note.add_ink(ids[0].clone(), stroke("a", &[-10, -30, 40, 20]))
        .unwrap();
    note.add_ink(ids[1].clone(), stroke("b", &[10, 0])).unwrap();
    let made = note.add_ink(ids[1].clone(), stroke("", &[5, 5])).unwrap();
    // Above its block is a place too, and so is a distance from the right edge, unlike on a drawing's canvas.
    assert_eq!(note.blocks()[0].ink[0].points, [-10, -30, 40, 20]);
    assert_eq!(
        ink_ids(&note),
        [vec!["a".to_string()], vec!["b".into(), made.clone()]]
    );

    note.move_block(ids[1].clone(), None, 0).unwrap();
    assert_eq!(ink_ids(&note)[0], ["b", made.as_str()]);
    note.undo().unwrap();
    note.undo().unwrap();
    assert_eq!(ink_ids(&note), [vec!["a".to_string()], vec!["b".into()]]);

    let all = vec![
        InkOnBlock {
            block: ids[0].clone(),
            strokes: vec!["a".into()],
        },
        InkOnBlock {
            block: ids[1].clone(),
            strokes: vec!["b".into(), "gone".into()],
        },
    ];
    assert_eq!(note.erase_ink(all).unwrap(), 2);
    assert_eq!(ink_ids(&note), [Vec::<String>::new(), vec![]]);
    note.undo().unwrap();
    assert_eq!(ink_ids(&note), [vec!["a".to_string()], vec!["b".into()]]);
    note.clear_ink().unwrap();
    assert!(note.blocks().iter().all(|b| b.ink.is_empty()));
}

#[test]
fn joining_a_line_keeps_what_was_drawn_on_it() {
    let (note, ids) = note(&["one", "two"]);
    note.add_ink(ids[0].clone(), stroke("a", &[1, 1])).unwrap();
    note.add_ink(ids[1].clone(), stroke("b", &[2, 2])).unwrap();
    note.merge_into_previous(ids[1].clone()).unwrap();
    assert_eq!(ink_ids(&note), [vec!["a", "b"]]);
}

#[test]
fn ink_drawn_on_two_devices_is_all_kept() {
    let (a, ids) = note(&["one"]);
    let b = NoteDoc::open(2, a.export_snapshot().unwrap(), vec![]).unwrap();
    a.add_ink(ids[0].clone(), stroke("a", &[1, 1])).unwrap();
    b.add_ink(ids[0].clone(), stroke("b", &[2, 2])).unwrap();
    a.import(b.export_updates(a.version()).unwrap()).unwrap();
    b.import(a.export_updates(b.version()).unwrap()).unwrap();
    assert_eq!(ink_ids(&a), ink_ids(&b));
    assert_eq!(ink_ids(&a)[0].len(), 2);
}

#[test]
fn ink_survives_markdown() {
    let (a, ids) = note(&["one"]);
    let item = a
        .insert_block(None, 1, BlockKind::Bullet, "item".into())
        .unwrap();
    let nested = a
        .insert_block(
            Some(item),
            0,
            BlockKind::Todo {
                checked: false,
                done_at: None,
            },
            "task".into(),
        )
        .unwrap();
    a.insert_block(None, 2, BlockKind::Bullet, "after".into())
        .unwrap();
    a.insert_block(
        None,
        3,
        BlockKind::Code {
            language: String::new(),
        },
        "x\ny".into(),
    )
    .unwrap();
    a.add_ink(ids[0].clone(), stroke("a", &[-10, -30, 40, 20]))
        .unwrap();
    a.add_ink(ids[0].clone(), stroke("b", &[1, 2])).unwrap();
    a.add_ink(nested, stroke("c", &[3, 4])).unwrap();
    let written = a.to_markdown();
    let b = NoteDoc::new(2).unwrap();
    b.append_markdown(written.clone()).unwrap();
    let shape = |n: &NoteDoc| {
        n.blocks()
            .into_iter()
            .map(|b| (b.kind, b.depth, b.spans, b.ink))
            .collect::<Vec<_>>()
    };
    assert_eq!(shape(&a), shape(&b));
    assert_eq!(b.to_markdown(), written);
}

#[test]
fn a_block_and_its_ink_change_in_one_step() {
    let (note, ids) = note(&["one"]);
    note.add_ink(ids[0].clone(), stroke("a", &[10, 30]))
        .unwrap();
    note.change_with_ink(
        ids[0].clone(),
        BlockKind::Heading { level: 1 },
        vec![],
        vec![stroke("a", &[50, 60]), stroke("", &[1, 2])],
    )
    .unwrap();
    let now = &note.blocks()[0];
    assert_eq!(now.kind, BlockKind::Heading { level: 1 });
    assert_eq!(now.ink[0].points, [50, 60]);
    assert_eq!(now.ink.len(), 2);
    note.undo().unwrap();
    let before = &note.blocks()[0];
    assert_eq!(before.kind, BlockKind::Paragraph);
    assert_eq!(before.ink.len(), 1);
    assert_eq!(before.ink[0].points, [10, 30]);
}
