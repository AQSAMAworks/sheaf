//! Three devices make random edits and sync in random pairs; at the end every copy must match.

use sheaf_core::{BlockKind, InkColor, InkTool, NoteDoc, Stroke, Style};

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
    match rng.below(12) {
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
                    },
                )
                .unwrap();
            }
        }
        _ => {
            let _ = doc.set_kind(
                pick(rng),
                BlockKind::Todo {
                    checked: rng.below(2) == 0,
                },
            );
        }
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
        for _ in 0..60 {
            let i = rng.below(3);
            random_edit(&docs[i], &mut rng);
            if rng.below(4) == 0 {
                let j = rng.below(3);
                if i != j {
                    sync(&docs[i], &docs[j]);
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
