//! How long the store takes over a big library: `cargo run --release --example perf [notes] [filter]`.
//!
//! It fills a throwaway library with notes of mixed length in English and Arabic, some very long, then times what the
//! app does most: open the store, list, count, search as someone types, open a note, and save a keystroke. Times are
//! the median of many runs. Compare two builds on one machine; the numbers mean nothing between machines.

use std::sync::Arc;
use std::time::{Duration, Instant};

use sheaf_core::{BlockKind, NoteDoc, NoteSort, NoteStore, NoteView};

const WORDS: &[&str] = &[
    "the",
    "plan",
    "team",
    "meeting",
    "budget",
    "launch",
    "review",
    "design",
    "kitchen",
    "garden",
    "ideas",
    "write",
    "notes",
    "with",
    "from",
    "travel",
    "ticket",
    "coffee",
    "morning",
    "project",
    "client",
    "draft",
    "letter",
    "music",
    "خطة",
    "الفريق",
    "اجتماع",
    "ميزانية",
    "إطلاق",
    "مراجعة",
    "تصميم",
    "المطبخ",
    "حديقة",
    "أفكار",
    "الصباح",
    "كتاب",
];

/// A small generator, so every run fills the same library.
struct Dice(u64);

impl Dice {
    fn next(&mut self, below: usize) -> usize {
        self.0 ^= self.0 << 13;
        self.0 ^= self.0 >> 7;
        self.0 ^= self.0 << 17;
        (self.0 % below as u64) as usize
    }

    fn sentence(&mut self, words: usize) -> String {
        let mut out = String::new();
        for i in 0..words {
            if i > 0 {
                out.push(' ');
            }
            out.push_str(WORDS[self.next(WORDS.len())]);
        }
        out
    }
}

fn main() {
    let mut args = std::env::args().skip(1);
    let count: usize = args.next().and_then(|a| a.parse().ok()).unwrap_or(2_000);
    let filter = args.next().unwrap_or_default();
    let dir = tempfile::tempdir().expect("a temporary folder");
    let path = dir.path().to_string_lossy().into_owned();
    let store = NoteStore::open(path.clone()).expect("the store opens");

    let started = Instant::now();
    let long = fill(&store, count);
    println!("filled {count} notes in {:.1?}\n", started.elapsed());
    drop(store);

    let show = |name: &str, runs: usize, work: &mut dyn FnMut()| {
        if name.contains(&filter) {
            println!(
                "{name:<34} {:>10.3} ms",
                median(runs, work).as_secs_f64() * 1000.0
            );
        }
    };

    show("open store", 20, &mut || {
        NoteStore::open(path.clone()).expect("the store opens");
    });
    let store = NoteStore::open(path.clone()).expect("the store opens");
    show("list all", 20, &mut || {
        store.list_view(NoteView::All, NoteSort::Edited).unwrap();
    });
    show("library counts", 20, &mut || {
        store.library_counts().unwrap();
    });
    show("list folders", 20, &mut || {
        store.list_folders().unwrap();
    });
    show("list tags", 20, &mut || {
        store.list_tags().unwrap();
    });
    for query in [
        "p",
        "pl",
        "pla",
        "plan",
        "zq",
        "plan budget",
        "الفريق",
        "ال",
        "zebra",
    ] {
        show(&format!("search {query:?}"), 20, &mut || {
            store.search(query.into(), 50).unwrap();
        });
    }
    show("load long note", 20, &mut || {
        store.load_note(long.clone(), 7).unwrap();
    });
    let note = store.load_note(long.clone(), 9).unwrap();
    let blocks = note.blocks();
    let middle = blocks[blocks.len() / 2].id.clone();
    show("read long note's blocks", 20, &mut || {
        note.blocks();
    });
    show("keystroke in long note", 50, &mut || {
        note.insert_text(middle.clone(), 0, "x".into()).unwrap();
        note.block(middle.clone()).unwrap();
        note.can_undo();
        note.can_redo();
    });
    note.changes();
    let mut checked = false;
    show("box ticked in long note", 50, &mut || {
        checked = !checked;
        note.tick(middle.clone(), checked, 1).unwrap();
        note.changes();
    });
    show("line moved in long note", 50, &mut || {
        note.move_block(middle.clone(), None, 700).unwrap();
        note.changes();
        note.move_block(middle.clone(), None, 710).unwrap();
        note.changes();
    });
    show("save keystroke, long note", 60, &mut || {
        note.insert_text(middle.clone(), 0, "x".into()).unwrap();
        store.save_note(long.clone(), note.clone()).unwrap();
    });
    let short = store.create_note().unwrap();
    let note = store.load_note(short.clone(), 11).unwrap();
    let line = note
        .insert_block(None, 0, BlockKind::Paragraph, "a short note".into())
        .unwrap();
    show("save keystroke, short note", 60, &mut || {
        note.insert_text(line.clone(), 0, "x".into()).unwrap();
        store.save_note(short.clone(), note.clone()).unwrap();
    });
}

/// Fills the library and returns the id of its longest note.
fn fill(store: &Arc<NoteStore>, count: usize) -> String {
    let mut dice = Dice(0x5eaf);
    let folders: Vec<String> = (0..12)
        .map(|i| store.create_folder(format!("Folder {i}"), None).unwrap())
        .collect();
    let mut long = String::new();
    for i in 0..count {
        let id = store.create_note().unwrap();
        let note = NoteDoc::new(i as u64 + 1).unwrap();
        let title = dice.sentence(4);
        note.set_title(title).unwrap();
        // Most notes are a screen or two; one in fifty runs to a few hundred lines.
        let lines = if i == count / 2 {
            6_000
        } else if i % 50 == 0 {
            200
        } else {
            4 + dice.next(30)
        };
        let mut markdown = String::new();
        for l in 0..lines {
            let words = 6 + dice.next(14);
            let text = dice.sentence(words);
            match l % 9 {
                0 => markdown.push_str(&format!("## {text}\n\n")),
                1 | 2 => markdown.push_str(&format!(
                    "- [{}] {text}\n",
                    if l % 2 == 0 { " " } else { "x" }
                )),
                3 if i % 4 == 0 => markdown.push_str(&format!("{text} #tag{}\n\n", i % 23)),
                4 => markdown.push_str(&format!("{text} **bold words** and more\n\n")),
                _ => markdown.push_str(&format!("{text}\n\n")),
            }
        }
        note.append_markdown(markdown).unwrap();
        if i % 3 == 0 {
            note.set_folder(Some(folders[i % folders.len()].clone()))
                .unwrap();
        }
        if i % 40 == 0 {
            note.set_pinned(true).unwrap();
        }
        store.save_note(id.clone(), note.clone()).unwrap();
        // A few more saves, so notes have the update log a used library has.
        for _ in 0..(i % 5) {
            let first = note.blocks()[0].id.clone();
            note.insert_text(first, 0, "w".into()).unwrap();
            store.save_note(id.clone(), note.clone()).unwrap();
        }
        // Half of them written in often enough to have been folded into a snapshot.
        if i % 2 == 0 && lines < 100 {
            let first = note.blocks()[0].id.clone();
            for _ in 0..33 {
                note.insert_text(first.clone(), 0, "w".into()).unwrap();
                store.save_note(id.clone(), note.clone()).unwrap();
            }
        }
        if i == count / 2 {
            long = id;
        }
    }
    long
}

fn median(runs: usize, work: &mut dyn FnMut()) -> Duration {
    let mut times: Vec<Duration> = (0..runs)
        .map(|_| {
            let started = Instant::now();
            work();
            started.elapsed()
        })
        .collect();
    times.sort();
    times[runs / 2]
}
