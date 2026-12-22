use std::sync::Arc;

use sheaf_core::{BlockKind, MAX_TABLE_COLUMNS, MAX_TABLE_ROWS, NoteDoc, NoteStore, TableRow};

fn blank() -> BlockKind {
    BlockKind::Table {
        columns: Vec::new(),
        rows: Vec::new(),
    }
}

/// A table holding `cells`, its first row the header.
fn filled(cells: &[&[&str]]) -> BlockKind {
    BlockKind::Table {
        columns: vec![String::new(); cells[0].len()],
        rows: cells
            .iter()
            .map(|row| TableRow {
                id: String::new(),
                cells: row.iter().map(|c| (*c).to_owned()).collect(),
            })
            .collect(),
    }
}

fn add(note: &NoteDoc, kind: BlockKind) -> String {
    note.insert_block(None, 0, kind, String::new()).unwrap()
}

fn parts(note: &NoteDoc, id: &str) -> (Vec<String>, Vec<TableRow>) {
    match note.block(id.into()).unwrap().kind {
        BlockKind::Table { columns, rows } => (columns, rows),
        other => panic!("not a table: {other:?}"),
    }
}

fn cells(note: &NoteDoc, id: &str) -> Vec<Vec<String>> {
    parts(note, id).1.into_iter().map(|r| r.cells).collect()
}

fn set(note: &NoteDoc, id: &str, row: usize, column: usize, text: &str) {
    let (columns, rows) = parts(note, id);
    note.set_table_cell(
        id.into(),
        rows[row].id.clone(),
        columns[column].clone(),
        text.into(),
    )
    .unwrap();
}

fn sync(a: &NoteDoc, b: &NoteDoc) {
    b.import(a.export_updates(b.version()).unwrap()).unwrap();
    a.import(b.export_updates(a.version()).unwrap()).unwrap();
    assert_eq!(a.blocks(), b.blocks());
}

fn fork(note: &NoteDoc) -> Arc<NoteDoc> {
    NoteDoc::open(2, note.export_snapshot().unwrap(), vec![]).unwrap()
}

#[test]
fn a_new_table_is_blank_with_a_header_and_two_rows() {
    let note = NoteDoc::new(1).unwrap();
    let id = add(&note, blank());
    assert_eq!(cells(&note, &id), vec![vec!["", ""]; 3]);
    let (columns, rows) = parts(&note, &id);
    assert_ne!(columns[0], columns[1]);
    assert_ne!(rows[0].id, rows[1].id);
}

/// Each change, with what the table holds after it. Undo walks back through them one at a time, redo forward.
#[test]
fn every_change_is_one_undo_step() {
    let note = NoteDoc::new(1).unwrap();
    let id = add(
        &note,
        filled(&[&["Item", "Cost"], &["Tent", "120"], &["Food", "40"]]),
    );
    let (columns, rows) = parts(&note, &id);
    let mut states = vec![parts(&note, &id)];
    let changes: Vec<Box<dyn Fn()>> = vec![
        Box::new(|| {
            note.insert_table_row(id.clone(), 1).unwrap();
        }),
        Box::new(|| {
            note.move_table_row(id.clone(), rows[2].id.clone(), 0)
                .unwrap();
        }),
        Box::new(|| {
            note.delete_table_row(id.clone(), rows[1].id.clone())
                .unwrap();
        }),
        Box::new(|| {
            note.insert_table_column(id.clone(), 2).unwrap();
        }),
        Box::new(|| {
            note.move_table_column(id.clone(), columns[0].clone(), 2)
                .unwrap();
        }),
        Box::new(|| {
            note.delete_table_column(id.clone(), columns[1].clone())
                .unwrap();
        }),
    ];
    for change in &changes {
        change();
        states.push(parts(&note, &id));
    }
    assert_eq!(
        cells(&note, &id),
        vec![vec!["", "Food"], vec!["", "Item"], vec!["", ""]]
    );
    for state in states.iter().rev().skip(1) {
        assert!(note.undo().unwrap());
        assert_eq!(parts(&note, &id), *state);
    }
    for state in &states[1..] {
        assert!(note.redo().unwrap());
        assert_eq!(parts(&note, &id), *state);
    }
}

#[test]
fn typing_in_a_cell_undoes_together() {
    let note = NoteDoc::new(1).unwrap();
    let id = add(&note, blank());
    note.new_undo_step().unwrap();
    for text in ["T", "Te", "Ten", "Tent 🏕"] {
        set(&note, &id, 1, 0, text);
    }
    assert_eq!(cells(&note, &id)[1][0], "Tent 🏕");
    assert!(note.undo().unwrap());
    assert_eq!(cells(&note, &id)[1][0], "");
    assert!(note.redo().unwrap());
    assert_eq!(cells(&note, &id)[1][0], "Tent 🏕");
    // Undoing the table itself and doing it again keeps its words.
    note.undo().unwrap();
    note.undo().unwrap();
    assert!(note.blocks().is_empty());
    note.redo().unwrap();
    note.redo().unwrap();
    let id = note.blocks()[0].id.clone();
    assert_eq!(cells(&note, &id)[1][0], "Tent 🏕");
}

#[test]
fn a_table_keeps_a_row_and_a_column_and_stays_within_its_limits() {
    let note = NoteDoc::new(1).unwrap();
    let id = add(&note, filled(&[&["only"]]));
    let (columns, rows) = parts(&note, &id);
    assert!(
        note.delete_table_row(id.clone(), rows[0].id.clone())
            .is_err()
    );
    assert!(
        note.delete_table_column(id.clone(), columns[0].clone())
            .is_err()
    );
    assert!(note.insert_table_row(id.clone(), 2).is_err());
    assert!(
        note.move_table_row(id.clone(), rows[0].id.clone(), 1)
            .is_err()
    );
    assert!(note.delete_table_row(id.clone(), "gone".into()).is_err());
    let nowhere = note.set_table_cell(id.clone(), "gone".into(), columns[0].clone(), String::new());
    assert!(nowhere.is_err());

    for i in 1..MAX_TABLE_ROWS {
        note.insert_table_row(id.clone(), i as u32).unwrap();
    }
    assert!(note.insert_table_row(id.clone(), 0).is_err());
    for i in 1..MAX_TABLE_COLUMNS {
        note.insert_table_column(id.clone(), i as u32).unwrap();
    }
    assert!(note.insert_table_column(id.clone(), 0).is_err());
    assert_eq!(cells(&note, &id).len(), MAX_TABLE_ROWS);

    let text = note
        .insert_block(None, 0, BlockKind::Paragraph, "words".into())
        .unwrap();
    assert!(note.insert_table_row(text.clone(), 0).is_err());
    let too_wide = vec![""; MAX_TABLE_COLUMNS + 1];
    assert!(note.set_kind(text.clone(), filled(&[&too_wide])).is_err());
    let ragged = BlockKind::Table {
        columns: vec![String::new()],
        rows: vec![TableRow {
            id: String::new(),
            cells: vec!["a".into(), "b".into()],
        }],
    };
    assert!(note.set_kind(text, ragged).is_err());
}

#[test]
fn rows_columns_and_cells_changed_on_two_devices_merge() {
    let a = NoteDoc::new(1).unwrap();
    let id = add(
        &a,
        filled(&[&["Item", "Cost"], &["Tent", "120"], &["Food", "40"]]),
    );
    let b = fork(&a);
    let (columns, rows) = parts(&a, &id);

    // Here a row goes in and another moves; there a cell of the moved row changes and a column goes in.
    a.insert_table_row(id.clone(), 1).unwrap();
    a.move_table_row(id.clone(), rows[2].id.clone(), 1).unwrap();
    set(&b, &id, 2, 1, "45");
    b.insert_table_column(id.clone(), 0).unwrap();
    // Both write in one cell: neither loses what they wrote.
    set(&a, &id, 0, 0, "Item name");
    b.set_table_cell(
        id.clone(),
        rows[0].id.clone(),
        columns[0].clone(),
        "The Item".into(),
    )
    .unwrap();
    sync(&a, &b);
    assert_eq!(
        cells(&a, &id),
        vec![
            vec!["", "The Item name", "Cost"],
            vec!["", "Food", "45"],
            vec!["", "", ""],
            vec!["", "Tent", "120"],
        ]
    );
}

#[test]
fn a_row_deleted_while_its_cell_is_edited_stays_deleted() {
    let a = NoteDoc::new(1).unwrap();
    let id = add(&a, filled(&[&["Item", "Cost"], &["Tent", "120"]]));
    let b = fork(&a);
    let tent = parts(&a, &id).1[1].id.clone();
    a.delete_table_row(id.clone(), tent).unwrap();
    set(&b, &id, 1, 1, "130");
    sync(&a, &b);
    assert_eq!(cells(&a, &id), vec![vec!["Item", "Cost"]]);
    assert!(!a.plain_text().contains("130"));
    // Undoing the delete brings the whole row back, with the other device's edit.
    assert!(a.undo().unwrap());
    assert_eq!(cells(&a, &id)[1], vec!["Tent", "130"]);
}

#[test]
fn a_table_whose_rows_were_all_deleted_apart_has_one_blank_row() {
    let a = NoteDoc::new(1).unwrap();
    let id = add(&a, filled(&[&["one"], &["two"]]));
    let b = fork(&a);
    let rows = parts(&a, &id).1;
    a.delete_table_row(id.clone(), rows[0].id.clone()).unwrap();
    b.delete_table_row(id.clone(), rows[1].id.clone()).unwrap();
    sync(&a, &b);
    assert_eq!(cells(&a, &id), vec![vec![""]]);
    // Both write in it before they meet again: it is the same row for each.
    set(&a, &id, 0, 0, "left");
    b.insert_table_row(id.clone(), 1).unwrap();
    sync(&a, &b);
    assert_eq!(cells(&a, &id), vec![vec!["left"], vec![""]]);
}

#[test]
fn a_row_both_devices_brought_back_shows_once_and_moves_whole() {
    let a = NoteDoc::new(1).unwrap();
    let id = add(&a, filled(&[&["one"], &["two"], &["three"]]));
    let b = fork(&a);
    let two = parts(&a, &id).1[1].id.clone();
    for note in [&a, &b] {
        note.delete_table_row(id.clone(), two.clone()).unwrap();
    }
    sync(&a, &b);
    a.undo().unwrap();
    b.undo().unwrap();
    sync(&a, &b);
    assert_eq!(
        cells(&a, &id),
        vec![vec!["one"], vec!["two"], vec!["three"]]
    );
    a.move_table_row(id.clone(), two.clone(), 2).unwrap();
    assert_eq!(
        cells(&a, &id),
        vec![vec!["one"], vec!["three"], vec!["two"]]
    );
    a.delete_table_row(id.clone(), two).unwrap();
    assert_eq!(cells(&a, &id), vec![vec!["one"], vec!["three"]]);
}

#[test]
fn a_table_made_another_kind_of_block_and_back_keeps_its_cells() {
    let note = NoteDoc::new(1).unwrap();
    let id = note
        .insert_block(None, 0, BlockKind::Paragraph, "a line".into())
        .unwrap();
    note.set_kind(id.clone(), blank()).unwrap();
    set(&note, &id, 0, 1, "Cost");
    let table = note.block(id.clone()).unwrap().kind;
    note.set_kind(id.clone(), BlockKind::Paragraph).unwrap();
    assert_eq!(note.block(id.clone()).unwrap().spans[0].text, "a line");
    note.set_kind(id.clone(), blank()).unwrap();
    assert_eq!(note.block(id).unwrap().kind, table);
}

#[test]
fn backspace_below_a_table_never_takes_its_words() {
    let note = NoteDoc::new(1).unwrap();
    let table = add(&note, filled(&[&["a", "b"]]));
    let line = note
        .insert_block(None, 1, BlockKind::Paragraph, "below".into())
        .unwrap();
    let before = note.blocks();
    let caret = note.merge_into_previous(line.clone()).unwrap().unwrap();
    assert_eq!(caret.block, line);
    assert_eq!(note.blocks(), before);
    assert!(note.merge_into_previous(table.clone()).unwrap().is_none());
    // A blank one goes, like an empty drawing.
    set(&note, &table, 0, 0, "");
    set(&note, &table, 0, 1, "");
    note.merge_into_previous(line.clone()).unwrap();
    assert_eq!(note.blocks().len(), 1);
    let last = note.insert_block(None, 1, blank(), String::new()).unwrap();
    assert!(note.merge_into_previous(last).is_err());
}

fn store() -> (tempfile::TempDir, Arc<NoteStore>) {
    let dir = tempfile::tempdir().unwrap();
    let store = NoteStore::open(dir.path().to_string_lossy().into_owned()).unwrap();
    (dir, store)
}

#[test]
fn the_library_reads_a_tables_words() {
    let (_dir, store) = store();
    let id = store.create_note().unwrap();
    let note = store.load_note(id.clone(), 1).unwrap();
    add(
        &note,
        filled(&[
            &["Item", "Cost"],
            &["Tent\nand poles", "120"],
            &["", "#camping"],
        ]),
    );
    store.save_note(id.clone(), note.clone()).unwrap();
    let summary = store.note(id.clone()).unwrap().unwrap();
    assert_eq!(
        summary.preview,
        "Item · Cost · Tent and poles · 120 · #camping"
    );
    assert_eq!(summary.tags, vec!["camping"]);
    assert_eq!(summary.word_count, 7);
    let hits = store.search("poles".into(), 5).unwrap();
    assert_eq!(hits.len(), 1);
    assert_eq!(hits[0].snippet_highlights.len(), 1);

    let copy = store.duplicate_note(id).unwrap();
    let copied = store.load_note(copy, 2).unwrap();
    assert_eq!(copied.blocks()[0].kind, note.blocks()[0].kind);
}

#[test]
fn a_copy_leaves_deleted_rows_behind_and_takes_a_table_grown_past_the_limit() {
    let (_dir, store) = store();
    let id = store.create_note().unwrap();
    let a = store.load_note(id.clone(), 1).unwrap();
    let table = add(&a, filled(&[&["kept"], &["secretword"]]));
    for i in 2..MAX_TABLE_ROWS - 1 {
        a.insert_table_row(table.clone(), i as u32).unwrap();
    }
    let b = fork(&a);
    a.insert_table_row(table.clone(), 0).unwrap();
    b.insert_table_row(table.clone(), 0).unwrap();
    b.insert_table_row(table.clone(), 0).unwrap_err();
    sync(&a, &b);
    a.insert_table_row(table.clone(), 0).unwrap_err();
    let secret = parts(&a, &table)
        .1
        .into_iter()
        .find(|r| r.cells[0] == "secretword")
        .unwrap();
    a.delete_table_row(table.clone(), secret.id).unwrap();
    a.undo().unwrap();
    assert_eq!(cells(&a, &table).len(), MAX_TABLE_ROWS + 1);
    a.redo().unwrap();
    store.save_note(id.clone(), a.clone()).unwrap();
    let copy = store.duplicate_note(id).unwrap();
    let copied = store.load_note(copy, 3).unwrap();
    assert_eq!(copied.blocks()[0].kind, a.blocks()[0].kind);
    let bytes = copied.export_updates(Vec::new()).unwrap();
    assert!(!bytes.windows(10).any(|w| w == b"secretword"));
}

#[test]
fn only_a_blank_table_leaves_a_note_empty() {
    let (_dir, store) = store();
    let mut ids = Vec::new();
    for words in ["", "x"] {
        let id = store.create_note().unwrap();
        let note = store.load_note(id.clone(), 1).unwrap();
        let table = add(&note, blank());
        set(&note, &table, 2, 1, words);
        store.save_note(id.clone(), note).unwrap();
        ids.push(id);
    }
    assert_eq!(
        store.remove_empty_notes(i64::MAX, Vec::new()).unwrap(),
        [ids[0].clone()]
    );
}

#[test]
fn a_paste_fills_cells_and_grows_the_table_in_one_undo_step() {
    let note = NoteDoc::new(1).unwrap();
    let id = add(&note, filled(&[&["a", "b"], &["1", "2"]]));
    let before = cells(&note, &id);
    let (columns, rows) = parts(&note, &id);
    let fill = |values: Vec<Vec<String>>| {
        note.fill_table(id.clone(), rows[1].id.clone(), columns[1].clone(), values)
    };
    let text = |s: &str| s.to_owned();
    fill(vec![vec![text("x"), text("y")], vec![text("z")]]).unwrap();
    assert_eq!(
        cells(&note, &id),
        [["a", "b", ""], ["1", "x", "y"], ["", "z", ""]]
    );
    note.undo().unwrap();
    assert_eq!(cells(&note, &id), before);

    // Too big in either direction: nothing changes.
    assert!(fill(vec![vec![text("x"); MAX_TABLE_COLUMNS]]).is_err());
    assert!(fill(vec![vec![text("x")]; MAX_TABLE_ROWS]).is_err());
    assert_eq!(cells(&note, &id), before);
    assert!(
        note.fill_table(id.clone(), text("nope"), columns[0].clone(), vec![])
            .is_err()
    );
}
