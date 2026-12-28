//! Three devices make random edits and sync in random pairs; at the end every copy must match.

use std::collections::HashMap;

use sheaf_core::{Block, BlockKind, InkColor, InkFill, InkTool, NoteDoc, Stroke, Style};

struct Rng(u64);
impl Rng {
    fn next(&mut self) -> u64 {
        self.0 ^= self.0 << 13;
        self.0 ^= self.0 >> 7;
        self.0 ^= self.0 << 17;
        self.0
    }
    fn below(&mut self, n: usize) -> usize {
        if n == 0 {
            0
        } else {
            (self.next() % n as u64) as usize
        }
    }
}

fn utf16_len(doc: &NoteDoc, id: &str) -> u32 {
    doc.block(id.into())
        .unwrap()
        .spans
        .iter()
        .map(|s| s.text.encode_utf16().count() as u32)
        .sum()
}

fn random_edit(doc: &NoteDoc, rng: &mut Rng) {
    let blocks = doc.blocks();
    let pick = |rng: &mut Rng| blocks[rng.below(blocks.len())].id.clone();
    match rng.below(20) {
        _ if blocks.is_empty() => {
            doc.insert_block(None, 0, BlockKind::Paragraph, "start".into())
                .unwrap();
        }
        0 => {
            let words = ["note", "é", "🙂", "list", " "];
            let id = pick(rng);
            let at = rng.below(utf16_len(doc, &id) as usize + 1) as u32;
            // Offsets inside an emoji are refused, which this also exercises.
            let ok = doc.insert_text(id, at, words[rng.below(words.len())].into());
            let _ = ok;
        }
        1 => {
            let id = pick(rng);
            let len = utf16_len(doc, &id);
            if len > 0 {
                let at = rng.below(len as usize) as u32;
                let _ = doc.delete_text(id, at, 1);
            }
        }
        2 => {
            let id = pick(rng);
            let len = utf16_len(doc, &id);
            let a = rng.below(len as usize + 1) as u32;
            let b = rng.below(len as usize + 1) as u32;
            let _ = doc.add_style(id, a.min(b), a.max(b), Style::Bold);
        }
        3 => {
            let parent = if rng.below(2) == 0 {
                None
            } else {
                Some(pick(rng))
            };
            let _ = doc.insert_block(parent, 0, BlockKind::Bullet, "new".into());
        }
        4 if blocks.len() > 2 => {
            doc.delete_block(pick(rng)).unwrap();
        }
        5 => {
            let (id, target) = (pick(rng), pick(rng));
            let _ = doc.move_block(id, Some(target), 0);
        }
        6 => {
            let id = pick(rng);
            let at = rng.below(utf16_len(doc, &id) as usize + 1) as u32;
            let _ = doc.split_block(id, at);
        }
        7 => {
            let _ = doc.merge_into_previous(pick(rng));
        }
        9 => {
            let _ = doc.insert_block(
                None,
                0,
                BlockKind::Drawing {
                    strokes: Vec::new(),
                },
                String::new(),
            );
        }
        10 | 11 => {
            // Draw on a drawing, or erase one of its strokes; other blocks refuse both.
            let id = pick(rng);
            let existing = match doc.block(id.clone()).map(|b| b.kind) {
                Ok(BlockKind::Drawing { strokes }) => strokes,
                _ => return,
            };
            if rng.below(3) == 0 && !existing.is_empty() {
                let gone = existing[rng.below(existing.len())].id.clone();
                doc.erase_strokes(id, vec![gone]).unwrap();
            } else {
                let x = rng.below(2000) as i32;
                let y = rng.below(1500) as i32;
                doc.add_stroke(
                    id,
                    Stroke {
                        id: String::new(),
                        tool: InkTool::Pen,
                        color: InkColor::Ink,
                        width: 6,
                        points: vec![x, y, x + 5, y + 3],
                        pressure: Vec::new(),
                        fill: InkFill::None,
                        dashed: false,
                        text: String::new(),
                    },
                )
                .unwrap();
            }
        }
        12 => {
            let kind = BlockKind::Table {
                columns: Vec::new(),
                rows: Vec::new(),
            };
            // A new table, or a block made one (again).
            if rng.below(2) == 0 {
                let _ = doc.insert_block(None, 0, kind, String::new());
            } else {
                doc.set_kind(pick(rng), kind).unwrap();
            }
        }
        13..=17 => edit_table(doc, rng),
        18 | 19 => {
            // A place that moves, or a recording.
            let kind = if rng.below(3) > 0 {
                BlockKind::Place {
                    latitude: rng.below(1000) as i32,
                    longitude: -(rng.below(1000) as i32),
                    zoom: 12,
                    address: "Old Town".into(),
                    attachment: String::new(),
                }
            } else {
                BlockKind::Audio {
                    attachment: "ab".into(),
                    duration_ms: 900,
                    levels: "0z".into(),
                }
            };
            if rng.below(2) == 0 {
                let _ = doc.insert_block(None, 0, kind, "Named".into());
            } else {
                doc.set_kind(pick(rng), kind).unwrap();
            }
        }
        _ => {
            let _ = doc.set_kind(
                pick(rng),
                BlockKind::Todo {
                    done_at: None,
                    checked: rng.below(2) == 0,
                },
            );
        }
    }
}

/// Changes a table's cell, rows or columns, or undoes this device's last step.
fn edit_table(doc: &NoteDoc, rng: &mut Rng) {
    if rng.below(8) == 0 {
        let _ = if rng.below(3) == 0 {
            doc.redo()
        } else {
            doc.undo()
        };
        return;
    }
    let tables: Vec<_> = doc
        .blocks()
        .into_iter()
        .filter_map(|b| match b.kind {
            BlockKind::Table { columns, rows } => Some((b.id, columns, rows)),
            _ => None,
        })
        .collect();
    if tables.is_empty() {
        return;
    }
    let (id, columns, rows) = tables[rng.below(tables.len())].clone();
    let row = rows[rng.below(rows.len())].id.clone();
    let column = columns[rng.below(columns.len())].clone();
    let (to_row, to_column) = (rng.below(rows.len()), rng.below(columns.len()));
    match rng.below(9) {
        0 => drop(doc.insert_table_row(id, to_row as u32).unwrap()),
        1 => drop(doc.insert_table_column(id, to_column as u32).unwrap()),
        // Refused for the last one.
        2 | 3 => assert_eq!(doc.delete_table_row(id, row).is_ok(), rows.len() > 1),
        4 => assert_eq!(
            doc.delete_table_column(id, column).is_ok(),
            columns.len() > 1
        ),
        5 => doc.move_table_row(id, row, to_row as u32).unwrap(),
        6 => doc.move_table_column(id, column, to_column as u32).unwrap(),
        _ => {
            let words = ["tent", "", "é 🙂", "a longer line"];
            let text = words[rng.below(words.len())].to_owned();
            doc.set_table_cell(id.clone(), row.clone(), column.clone(), text.clone())
                .unwrap();
            let BlockKind::Table { columns, rows } = doc.block(id).unwrap().kind else {
                panic!("still a table");
            };
            let at = columns.iter().position(|c| *c == column).unwrap();
            let held = rows.iter().find(|r| r.id == row).unwrap();
            assert_eq!(held.cells[at], text);
        }
    }
}

/// Whatever merged, a table is a full grid: a row, a column, no id twice and a cell for every column.
fn check_tables(doc: &NoteDoc) {
    for block in doc.blocks() {
        let BlockKind::Table { columns, rows } = block.kind else {
            continue;
        };
        assert!(!columns.is_empty() && !rows.is_empty());
        assert!(rows.iter().all(|r| r.cells.len() == columns.len()));
        let mut ids: Vec<&String> = columns.iter().chain(rows.iter().map(|r| &r.id)).collect();
        ids.sort();
        let count = ids.len();
        ids.dedup();
        // The row and the column an empty table stands on may share a number.
        assert!(ids.len() + 1 >= count);
    }
}

fn sync(a: &NoteDoc, b: &NoteDoc) {
    let from_a = a.export_updates(b.version()).unwrap();
    let from_b = b.export_updates(a.version()).unwrap();
    b.import(from_a).unwrap();
    a.import(from_b).unwrap();
}

#[test]
fn random_edits_on_three_devices_converge() {
    for seed in 1..=40u64 {
        let mut rng = Rng(seed.wrapping_mul(0x9E37_79B9_7F4A_7C15));
        let first = NoteDoc::new(seed * 10).unwrap();
        first
            .insert_block(None, 0, BlockKind::Paragraph, "hello".into())
            .unwrap();
        let snapshot = first.export_snapshot().unwrap();
        let docs = [
            first,
            NoteDoc::open(seed * 10 + 1, snapshot.clone(), vec![]).unwrap(),
            NoteDoc::open(seed * 10 + 2, snapshot, vec![]).unwrap(),
        ];
        for _ in 0..120 {
            let i = rng.below(3);
            random_edit(&docs[i], &mut rng);
            if rng.below(4) == 0 {
                let j = rng.below(3);
                if i != j {
                    sync(&docs[i], &docs[j]);
                    check_tables(&docs[i]);
                }
            }
        }
        sync(&docs[0], &docs[1]);
        sync(&docs[1], &docs[2]);
        sync(&docs[0], &docs[1]);
        assert_eq!(docs[0].blocks(), docs[1].blocks(), "seed {seed}");
        assert_eq!(docs[1].blocks(), docs[2].blocks(), "seed {seed}");
        assert_eq!(docs[0].plain_text(), docs[2].plain_text(), "seed {seed}");
    }
}

/// The blocks as an app has them that only ever asks what changed.
#[derive(Default)]
struct Told {
    blocks: Vec<Block>,
}

impl Told {
    /// Asks, and returns how many blocks were read for it.
    fn ask(&mut self, doc: &NoteDoc) -> usize {
        let changes = doc.changes();
        let read = changes.blocks.len();
        let mut fresh: HashMap<String, Block> = changes
            .blocks
            .into_iter()
            .map(|b| (b.id.clone(), b))
            .collect();
        let range = changes.from as usize..(changes.from + changes.gone) as usize;
        let stood: HashMap<String, Block> = self.blocks[range.clone()]
            .iter()
            .map(|b| (b.id.clone(), b.clone()))
            .collect();
        let lines: Vec<Block> = changes
            .lines
            .iter()
            .map(|id| fresh.remove(id).unwrap_or_else(|| stood[id].clone()))
            .collect();
        self.blocks.splice(range, lines);
        for block in &mut self.blocks {
            if let Some(now) = fresh.remove(&block.id) {
                *block = now;
            }
        }
        assert!(fresh.is_empty(), "blocks the note doesn't have");
        read
    }

    fn check(&mut self, doc: &NoteDoc, what: &str) {
        self.ask(doc);
        assert_eq!(self.blocks, doc.blocks(), "{what}");
    }
}

/// What [`random_edit`] leaves out: undo at any time, moves anywhere, the title, the pin, ink, ticks and pastes.
fn another_edit(doc: &NoteDoc, rng: &mut Rng) {
    let blocks = doc.blocks();
    let pick = |rng: &mut Rng| blocks[rng.below(blocks.len())].id.clone();
    match rng.below(10) {
        0 | 1 => drop(doc.undo().unwrap()),
        2 => drop(doc.redo().unwrap()),
        3 => doc.new_undo_step().unwrap(),
        4 => doc.set_title(format!("Title {}", rng.below(9))).unwrap(),
        5 => doc.set_pinned(!doc.pinned()).unwrap(),
        6 => doc
            .append_markdown("# T\n\n- one\n    - two\n- [ ] three".into())
            .unwrap(),
        _ if blocks.is_empty() => {}
        7 => {
            let _ = doc.tick(pick(rng), rng.below(2) == 0, rng.below(9_000) as i64);
        }
        8 => {
            let (id, parent) = (pick(rng), (rng.below(2) == 0).then(|| pick(rng)));
            let _ = doc.move_block(id, parent, rng.below(4) as u32);
        }
        _ => {
            let stroke = Stroke {
                id: String::new(),
                tool: InkTool::Pen,
                color: InkColor::Ink,
                width: 6,
                points: vec![1, 2, 3, 4],
                pressure: Vec::new(),
                fill: InkFill::None,
                dashed: false,
                text: String::new(),
            };
            let _ = doc.add_ink(pick(rng), stroke);
        }
    }
}

#[test]
fn what_changed_says_all_that_changed() {
    for seed in 1..=60u64 {
        let mut rng = Rng(seed.wrapping_mul(0x9E37_79B9_7F4A_7C15));
        let docs = [
            NoteDoc::new(seed * 10).unwrap(),
            NoteDoc::new(seed * 10 + 1).unwrap(),
        ];
        let mut told = [Told::default(), Told::default()];
        for step in 0..150 {
            let i = rng.below(2);
            if rng.below(2) == 0 {
                random_edit(&docs[i], &mut rng);
            } else {
                another_edit(&docs[i], &mut rng);
            }
            if rng.below(6) == 0 {
                sync(&docs[0], &docs[1]);
            }
            // Sometimes several edits come before it is asked.
            if rng.below(3) > 0 {
                told[i].check(&docs[i], &format!("seed {seed}, step {step}"));
            }
        }
        for (told, doc) in told.iter_mut().zip(&docs) {
            told.check(doc, &format!("seed {seed}, end"));
        }
    }
}

#[test]
fn a_small_change_reads_only_the_lines_it_touches() {
    let doc = NoteDoc::new(1).unwrap();
    let ids: Vec<String> = (0..500)
        .map(|i| {
            let kind = BlockKind::Todo {
                checked: false,
                done_at: None,
            };
            doc.insert_block(None, i, kind, format!("line {i}"))
                .unwrap()
        })
        .collect();
    doc.new_undo_step().unwrap();
    let mut told = Told::default();
    assert_eq!(told.ask(&doc), 500, "at first everything is read");
    assert_eq!(told.ask(&doc), 0);

    doc.tick(ids[250].clone(), true, 1).unwrap();
    assert_eq!(told.ask(&doc), 1, "a tick");
    doc.undo().unwrap();
    assert_eq!(told.ask(&doc), 1, "its undo");
    doc.split_block(ids[10].clone(), 3).unwrap();
    assert_eq!(told.ask(&doc), 2, "Enter");
    doc.move_block(ids[400].clone(), None, 2).unwrap();
    let changes = doc.changes();
    assert!(changes.blocks.is_empty(), "a line moved says what it said");
    assert_eq!((changes.from, changes.gone), (2, 400));
}
