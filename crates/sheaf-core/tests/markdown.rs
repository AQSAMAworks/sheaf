use sheaf_core::{
    Block, BlockKind, CaptionLook, CaptionPlace, CaptionStyle, InkColor, InkFill, NoteDetails,
    NoteDoc, NoteSort, NoteStore, NoteView, PictureLayout, Span, Style,
};

/// Blocks without their ids, which a round trip can't keep.
fn shape(blocks: &[Block]) -> Vec<(u32, BlockKind, Vec<Span>)> {
    blocks
        .iter()
        .map(|b| (b.depth, b.kind.clone(), b.spans.clone()))
        .collect()
}

fn sample() -> std::sync::Arc<NoteDoc> {
    let note = NoteDoc::new(1).unwrap();
    note.set_title("Trip to Basra".into()).unwrap();
    let add = |parent: Option<String>, index: u32, kind: BlockKind, text: &str| {
        note.insert_block(parent, index, kind, text.into()).unwrap()
    };
    let intro = add(
        None,
        0,
        BlockKind::Paragraph,
        "Leave early, the road is long.",
    );
    note.add_style(intro.clone(), 0, 11, Style::Bold).unwrap();
    note.add_style(intro.clone(), 6, 11, Style::Italic).unwrap();
    add(None, 1, BlockKind::Heading { level: 1 }, "Packing");
    let todo = add(
        None,
        2,
        BlockKind::Todo {
            checked: false,
            done_at: None,
        },
        "Passport",
    );
    add(
        Some(todo),
        0,
        BlockKind::Todo {
            checked: true,
            done_at: None,
        },
        "Copy of it",
    );
    add(None, 3, BlockKind::Bullet, "Water");
    add(
        None,
        4,
        BlockKind::Numbered {
            start: None,
            goes_on: false,
        },
        "Fuel",
    );
    add(
        None,
        5,
        BlockKind::Numbered {
            start: None,
            goes_on: false,
        },
        "Tyres",
    );
    let link = add(None, 6, BlockKind::Quote, "See the map");
    note.add_style(
        link,
        8,
        11,
        Style::Link {
            url: "https://maps.example/basra".into(),
        },
    )
    .unwrap();
    add(
        None,
        7,
        BlockKind::Callout,
        "Fuel is cheaper before Nasiriyah",
    );
    add(
        None,
        8,
        BlockKind::Code {
            language: "sh".into(),
        },
        "echo `date`\necho done",
    );
    add(None, 9, BlockKind::Divider, "");
    let arabic = add(None, 10, BlockKind::Paragraph, "رحلة سعيدة 👋 #سفر");
    note.add_style(arabic, 0, 4, Style::Highlight).unwrap();
    add(
        None,
        11,
        BlockKind::Paragraph,
        "# not a heading, 2*3, snake_case",
    );
    note
}

const EXPECTED: &str = "# Trip to Basra

**Leave *early***, the road is long.

## Packing

- [ ] Passport
    - [x] Copy of it
- Water
1. Fuel
2. Tyres

> See the [map](https://maps.example/basra)

> [!NOTE]
> Fuel is cheaper before Nasiriyah

```sh
echo `date`
echo done
```

---

==رحلة== سعيدة 👋 #سفر

\\# not a heading, 2\\*3, snake_case
";

#[test]
fn a_note_writes_as_markdown() {
    assert_eq!(sample().to_markdown(), EXPECTED);
}

#[test]
fn markdown_reads_back_into_the_same_note() {
    let original = sample();
    let copy = NoteDoc::new(2).unwrap();
    copy.append_markdown(original.to_markdown()).unwrap();
    assert_eq!(copy.title(), "Trip to Basra");
    assert_eq!(shape(&copy.blocks()), shape(&original.blocks()));
    assert_eq!(copy.to_markdown(), EXPECTED);
}

#[test]
fn markdown_from_other_apps_reads_sensibly() {
    let note = NoteDoc::new(3).unwrap();
    note.append_markdown(
        "# Notes\n\nA paragraph that\nwraps over lines.\n\n* star item\n  continued\n  * nested\n\n1) first\n\n### Deep\n\n~~~\nraw *text*\n~~~\n\n***\n"
            .into(),
    )
    .unwrap();
    assert_eq!(note.title(), "Notes");
    let blocks = note.blocks();
    let text = |b: &Block| b.spans.iter().map(|s| s.text.as_str()).collect::<String>();
    assert_eq!(text(&blocks[0]), "A paragraph that wraps over lines.");
    assert_eq!(blocks[1].kind, BlockKind::Bullet);
    assert_eq!(text(&blocks[1]), "star item continued");
    assert_eq!((blocks[2].depth, &blocks[2].kind), (1, &BlockKind::Bullet));
    assert_eq!(
        blocks[3].kind,
        BlockKind::Numbered {
            start: None,
            goes_on: false
        }
    );
    assert_eq!(blocks[4].kind, BlockKind::Heading { level: 2 });
    assert_eq!(
        blocks[5].kind,
        BlockKind::Code {
            language: String::new()
        }
    );
    assert_eq!(text(&blocks[5]), "raw *text*");
    assert_eq!(blocks[6].kind, BlockKind::Divider);
}

#[test]
fn the_store_imports_and_exports_markdown() {
    let dir = tempfile::tempdir().unwrap();
    let store = NoteStore::open(dir.path().to_string_lossy().into_owned()).unwrap();
    let id = store
        .import_markdown("# Shared\n\n- [ ] call the garage #car\n".into())
        .unwrap();
    let summary = store.note(id.clone()).unwrap().unwrap();
    assert_eq!(summary.title, "Shared");
    assert_eq!(summary.open_todos, 1);
    assert_eq!(summary.tags, vec!["car".to_owned()]);
    assert_eq!(
        store
            .list_view(NoteView::Todos, NoteSort::Edited)
            .unwrap()
            .len(),
        1
    );
    assert_eq!(store.search("garage".into(), 10).unwrap().len(), 1);
    assert_eq!(
        store.export_markdown(id).unwrap(),
        "# Shared\n\n- [ ] call the garage #car\n"
    );
}

#[test]
fn a_drawing_round_trips_through_markdown() {
    use sheaf_core::{InkColor, InkTool, Stroke};
    let note = NoteDoc::new(4).unwrap();
    note.set_title("Sketch".into()).unwrap();
    let list = note
        .insert_block(None, 0, BlockKind::Bullet, "Under a list".into())
        .unwrap();
    let nested = note
        .insert_block(
            Some(list),
            0,
            BlockKind::Drawing {
                strokes: Vec::new(),
            },
            String::new(),
        )
        .unwrap();
    note.add_stroke(
        nested,
        Stroke {
            id: "s1".into(),
            tool: InkTool::Pen,
            color: InkColor::Blue,
            width: 8,
            points: vec![100, 120, 104, 118, 110, 121],
            pressure: vec![40, 60, 55],
            fill: InkFill::None,
            dashed: false,
            text: String::new(),
        },
    )
    .unwrap();
    let top = note
        .insert_block(
            None,
            1,
            BlockKind::Drawing {
                strokes: Vec::new(),
            },
            String::new(),
        )
        .unwrap();
    note.add_stroke(
        top,
        Stroke {
            id: String::new(),
            tool: InkTool::Marker,
            color: InkColor::Yellow,
            width: 40,
            points: vec![0, 0, 2000, 900],
            pressure: Vec::new(),
            fill: InkFill::None,
            dashed: false,
            text: String::new(),
        },
    )
    .unwrap();
    note.insert_block(None, 2, BlockKind::Paragraph, "After it".into())
        .unwrap();

    let markdown = note.to_markdown();
    let lines: Vec<&str> = markdown.lines().collect();
    assert!(lines[4].starts_with("    ![Drawing](sheaf:"), "{markdown}");
    assert!(
        lines[4].ends_with("<!-- sheaf-drawing s1|pen|blue|8|100,120,4,-2,6,3|40,20,-5 -->"),
        "{markdown}"
    );

    let copy = NoteDoc::new(5).unwrap();
    copy.append_markdown(markdown.clone()).unwrap();
    assert_eq!(shape(&copy.blocks()), shape(&note.blocks()));
    assert_eq!(copy.to_markdown(), markdown);

    // A drawing's picture link alone, as another app might keep it, is a picture.
    let other = NoteDoc::new(6).unwrap();
    let hash = "ab".repeat(32);
    other
        .append_markdown(format!("![Drawing](sheaf:{hash})\n"))
        .unwrap();
    assert_eq!(
        other.blocks()[0].kind,
        BlockKind::Image {
            attachment: hash,
            width: 0,
            side: 50,
            layout: PictureLayout::Grid,
            caption: CaptionStyle::default(),
            original: String::new(),
            cut: String::new(),
        }
    );
}

/// A table's cells, by row.
fn cells(block: &Block) -> Vec<Vec<String>> {
    match &block.kind {
        BlockKind::Table { rows, .. } => rows.iter().map(|r| r.cells.clone()).collect(),
        other => panic!("not a table: {other:?}"),
    }
}

fn table(cells: &[Vec<String>]) -> BlockKind {
    BlockKind::Table {
        columns: vec![String::new(); cells[0].len()],
        rows: cells
            .iter()
            .map(|row| sheaf_core::TableRow {
                id: String::new(),
                cells: row.clone(),
            })
            .collect(),
    }
}

fn strings(rows: &[&[&str]]) -> Vec<Vec<String>> {
    rows.iter()
        .map(|r| r.iter().map(|c| (*c).to_owned()).collect())
        .collect()
}

#[test]
fn a_table_writes_as_a_pipe_table_and_reads_back() {
    let note = NoteDoc::new(7).unwrap();
    let list = note
        .insert_block(None, 0, BlockKind::Bullet, "Under a list".into())
        .unwrap();
    let nested = strings(&[&["one"], &[""]]);
    note.insert_block(Some(list), 0, table(&nested), String::new())
        .unwrap();
    let costs = strings(&[
        &["Item", "Cost | tax", "ملاحظة"],
        &["Tent\n2 people", "C:\\new\\", ""],
        &["*big* <br> ", " a_b _c_", "&#32;`x`"],
    ]);
    note.insert_block(None, 1, table(&costs), String::new())
        .unwrap();
    note.insert_block(None, 2, BlockKind::Paragraph, "After it".into())
        .unwrap();
    let markdown = note.to_markdown();
    assert_eq!(
        markdown,
        "- Under a list

    | one |
    | --- |
    |  |

| Item | Cost \\| tax | ملاحظة |
| --- | --- | --- |
| Tent<br>2 people | C:\\\\new\\\\ |  |
| \\*big\\* \\<br>&#32; | &#32;a_b \\_c\\_ | \\&#32;\\`x\\` |

After it
"
    );
    let copy = NoteDoc::new(8).unwrap();
    copy.append_markdown(markdown.clone()).unwrap();
    let blocks = copy.blocks();
    assert_eq!(blocks.len(), 4);
    assert_eq!((blocks[1].depth, cells(&blocks[1])), (1, nested));
    assert_eq!((blocks[2].depth, cells(&blocks[2])), (0, costs));
    assert_eq!(copy.to_markdown(), markdown);
}

/// Cells made of everything Markdown gives a meaning come back letter for letter.
#[test]
fn any_cell_text_survives_the_round_trip() {
    let pieces = [
        "|", "\\", "\n", " ", "\t", "*", "_", "`", "~", "~~", "=", "==", "[", "]", "(u)", "<br>",
        "<BR/>", "<u>", "</u>", "&#32;", "&#9;", "&", "-", ":", "#tag", "a", "B1", "é", "شاي",
        "🙂", "\u{a0}",
    ];
    let mut seed = 0x9E37_79B9_7F4A_7C15u64;
    let mut below = |n: usize| {
        seed ^= seed << 13;
        seed ^= seed >> 7;
        seed ^= seed << 17;
        (seed % n as u64) as usize
    };
    for _ in 0..300 {
        let (width, height) = (1 + below(4), 1 + below(4));
        let rows: Vec<Vec<String>> = (0..height)
            .map(|_| {
                (0..width)
                    .map(|_| (0..below(7)).map(|_| pieces[below(pieces.len())]).collect())
                    .collect()
            })
            .collect();
        let note = NoteDoc::new(9).unwrap();
        note.insert_block(None, 0, table(&rows), String::new())
            .unwrap();
        let markdown = note.to_markdown();
        let copy = NoteDoc::new(10).unwrap();
        copy.append_markdown(markdown.clone()).unwrap();
        assert_eq!(copy.blocks().len(), 1, "{markdown}");
        assert_eq!(cells(&copy.blocks()[0]), rows, "{markdown}");
        assert_eq!(copy.to_markdown(), markdown);
    }
}

#[test]
fn pipe_tables_from_elsewhere_read_sensibly() {
    let note = NoteDoc::new(11).unwrap();
    note.append_markdown(
        "Prices:\nItem | **Cost** \n:--- | ---:\n[Tent](https://x.y) | 120\nFood | 40 | cheap |\nWater\n\n| a | b |\n| --- |\n\n| only |\n|:-:|\n> not a | row\n"
            .into(),
    )
    .unwrap();
    let blocks = note.blocks();
    let text = |b: &Block| b.spans.iter().map(|s| s.text.as_str()).collect::<String>();
    assert_eq!(text(&blocks[0]), "Prices:");
    assert_eq!(
        cells(&blocks[1]),
        strings(&[
            &["Item", "Cost", ""],
            &["Tent (https://x.y)", "120", ""],
            &["Food", "40", "cheap"],
        ])
    );
    assert_eq!(text(&blocks[2]), "Water");
    assert_eq!(
        text(&blocks[3]),
        "| a | b | | --- |",
        "the dashes must match the header"
    );
    assert_eq!(cells(&blocks[4]), strings(&[&["only"]]));
    assert_eq!(blocks[5].kind, BlockKind::Quote);

    // One bigger than a table gets keeps every line, as written.
    let huge = format!("| n |\n| --- |\n{}", "| 1 |\n".repeat(300));
    let note = NoteDoc::new(12).unwrap();
    note.append_markdown(huge.clone()).unwrap();
    assert!(matches!(note.blocks()[0].kind, BlockKind::Code { .. }));
    assert_eq!(text(&note.blocks()[0]), huge.trim_end());
}

fn numbered(start: Option<u32>) -> BlockKind {
    BlockKind::Numbered {
        start,
        goes_on: false,
    }
}

#[test]
fn a_list_keeps_the_numbers_it_was_given() {
    let note = NoteDoc::new(1).unwrap();
    let mut index = 0;
    let mut add = |parent: Option<String>, kind: BlockKind, text: &str| {
        let at = if parent.is_some() { 0 } else { index };
        if parent.is_none() {
            index += 1;
        }
        note.insert_block(parent, at, kind, text.into()).unwrap()
    };
    add(None, numbered(None), "one");
    let two = add(None, numbered(None), "two");
    add(Some(two), numbered(Some(5)), "five inside");
    add(None, BlockKind::Paragraph, "a long aside");
    add(
        None,
        BlockKind::Numbered {
            start: None,
            goes_on: true,
        },
        "three",
    );
    add(None, numbered(None), "four");
    // A list that begins again right after another, and one that begins again on the same number.
    add(None, numbered(Some(1)), "one again");
    add(None, numbered(Some(1)), "and again");
    add(None, numbered(None), "two");
    add(None, BlockKind::Divider, "");
    add(None, numbered(Some(40)), "forty");
    let markdown = note.to_markdown();
    assert_eq!(
        markdown,
        "1. one\n2. two\n    5. five inside\n\na long aside\n\n3. three\n4. four\n1) one again\n1. and again\n2. two\n\n---\n\n40. forty\n"
    );
    let back = NoteDoc::new(2).unwrap();
    back.append_markdown(markdown.clone()).unwrap();
    assert_eq!(shape(&back.blocks()), shape(&note.blocks()));
    assert_eq!(back.to_markdown(), markdown);
}

#[test]
fn a_list_from_elsewhere_counts_as_it_was_meant_to() {
    let starts = |markdown: &str| -> Vec<Option<u32>> {
        let note = NoteDoc::new(1).unwrap();
        note.append_markdown(markdown.into()).unwrap();
        note.blocks()
            .into_iter()
            .filter_map(|b| match b.kind {
                BlockKind::Numbered { start, .. } => Some(start),
                _ => None,
            })
            .collect()
    };
    // The habit of writing 1 before every item.
    assert_eq!(starts("1. a\n1. b\n1. c\n"), [None, None, None]);
    assert_eq!(starts("4. a\n4. b\n"), [Some(4), None]);
    assert_eq!(
        starts("1. a\n2. b\n\ntext\n\n3. c\n4. d\n"),
        [None, None, None, None]
    );
    assert_eq!(starts("1. a\n\ntext\n\n5. c\n"), [None, Some(5)]);
    assert_eq!(starts("1. a\n1) b\n"), [None, Some(1)]);
    assert_eq!(starts("7. a\n9. b\n10. c\n"), [Some(7), Some(9), None]);
    assert_eq!(starts("999999999. a\n"), [Some(999_999_999)]);
}

#[test]
fn a_picture_keeps_its_size_and_its_side() {
    let note = NoteDoc::new(1).unwrap();
    let picture = |width, side| BlockKind::Image {
        attachment: "ab12".into(),
        width,
        side,
        layout: PictureLayout::Grid,
        caption: CaptionStyle::default(),
        original: String::new(),
        cut: String::new(),
    };
    for (i, kind) in [
        picture(0, 50),
        picture(50, 0),
        picture(100, 50),
        picture(0, 100),
        picture(40, 27),
    ]
    .into_iter()
    .enumerate()
    {
        note.insert_block(None, i as u32, kind, "The [map]".into())
            .unwrap();
    }
    let markdown = note.to_markdown();
    assert!(markdown.contains("](sheaf:ab12)<!-- sheaf-picture 50 left -->\n"));
    assert!(markdown.contains("](sheaf:ab12)<!-- sheaf-picture 0 right -->\n"));
    let back = NoteDoc::new(2).unwrap();
    back.append_markdown(markdown.clone()).unwrap();
    assert_eq!(shape(&back.blocks()), shape(&note.blocks()));
    assert_eq!(back.to_markdown(), markdown);

    let id = note.blocks()[1].id.clone();
    assert!(note.set_kind(id.clone(), picture(3, 0)).is_err());
    assert!(note.set_kind(id.clone(), picture(120, 0)).is_err());
    note.set_kind(id, picture(0, 50)).unwrap();
    assert_eq!(note.blocks()[1].kind, picture(0, 50));

    // What can't be read as a size is no reason to lose the picture.
    let odd = NoteDoc::new(3).unwrap();
    odd.append_markdown("![](sheaf:ab12)<!-- sheaf-picture 900 up -->\n".into())
        .unwrap();
    assert_eq!(odd.blocks()[0].kind, picture(0, 50));
}

#[test]
fn covers_stand_under_the_title_and_come_back_to_the_cover() {
    let (one, two) = ("1".repeat(64), "2".repeat(64));
    let note = NoteDoc::new(1).unwrap();
    note.set_title("Basra".into()).unwrap();
    note.insert_block(None, 0, BlockKind::Paragraph, "The river".into())
        .unwrap();
    note.set_details(NoteDetails {
        covers: vec![one.clone(), two.clone(), one.clone()],
        cover_look: Some("whole".into()),
        ..Default::default()
    })
    .unwrap();
    let markdown = note.to_markdown();
    assert_eq!(
        markdown,
        format!(
            "# Basra\n\n![](sheaf:{one})<!-- sheaf-cover whole -->\n![](sheaf:{two})<!-- sheaf-cover whole -->\n\nThe river\n"
        )
    );
    let back = NoteDoc::new(2).unwrap();
    back.append_markdown(markdown.clone()).unwrap();
    assert_eq!(back.details(), note.details());
    assert_eq!(shape(&back.blocks()), shape(&note.blocks()));
    assert_eq!(back.to_markdown(), markdown);
    assert!(
        note.set_details(NoteDetails {
            covers: vec!["../../etc".into()],
            ..Default::default()
        })
        .is_err()
    );
}

#[test]
fn a_picture_keeps_its_caption_layout_and_what_stands_beside_it() {
    let hash = "ab".repeat(32);
    let doc = NoteDoc::new(1).unwrap();
    let add = |parent: Option<&String>, index, kind, text: &str| {
        doc.insert_block(parent.cloned(), index, kind, text.into())
            .unwrap()
    };
    let list = add(None, 0, BlockKind::Bullet, "Trip");
    let picture = add(
        None,
        1,
        BlockKind::Image {
            attachment: hash.clone(),
            width: 40,
            side: 0,
            layout: PictureLayout::Stack,
            caption: CaptionStyle {
                place: CaptionPlace::Bottom,
                look: CaptionLook::Halo,
                color: InkColor::Blue,
                size: 2,
            },
            original: "cd".repeat(32),
            cut: String::new(),
        },
        "By the sea",
    );
    let beside = add(Some(&picture), 0, BlockKind::Bullet, "Warm");
    add(Some(&beside), 0, BlockKind::Paragraph, "even at night");
    add(
        Some(&picture),
        1,
        BlockKind::Paragraph,
        "We came back twice",
    );
    add(None, 2, BlockKind::Paragraph, "After it");
    let markdown = doc.to_markdown();
    assert!(markdown.contains(
        "<!-- sheaf-picture 40 left layout=stack caption=bottom,halo,blue,2 beside=2 original="
    ));
    let back = NoteDoc::new(2).unwrap();
    back.append_markdown(markdown.clone()).unwrap();
    let shape = |doc: &NoteDoc| -> Vec<_> {
        doc.blocks()
            .into_iter()
            .map(|b| (b.depth, b.kind, b.spans))
            .collect()
    };
    assert_eq!(shape(&back), shape(&doc));
    assert_eq!(back.to_markdown(), markdown);
    // Taking the picture away from the line under it leaves what stood beside it.
    let last = doc.blocks().last().unwrap().id.clone();
    doc.move_block(beside.clone(), None, 0).unwrap();
    doc.move_block(last.clone(), None, 3).unwrap();
    doc.merge_into_previous(last).unwrap();
    assert!(doc.block(list).is_ok());
    assert_eq!(doc.blocks().len(), 5);
}

/// Lines beside a picture that hold lines of their own, and a picture beside a picture that has lines beside it.
#[test]
fn what_stands_beside_pictures_comes_back_beside_them() {
    let picture = |hash: &str| BlockKind::Image {
        attachment: hash.repeat(32),
        width: 40,
        side: 0,
        layout: PictureLayout::Grid,
        caption: CaptionStyle::default(),
        original: "ef".repeat(32),
        cut: "120000,-5,100000,0,0,100000,75000000".to_owned(),
    };
    let doc = NoteDoc::new(1).unwrap();
    let add = |parent: Option<&String>, index, kind, text: &str| {
        doc.insert_block(parent.cloned(), index, kind, text.to_owned())
            .unwrap()
    };
    let first = add(None, 0, picture("ab"), "");
    let second = add(Some(&first), 0, picture("cd"), "");
    add(Some(&second), 0, BlockKind::Paragraph, "x");
    let list = add(Some(&first), 1, BlockKind::Bullet, "y");
    add(Some(&list), 0, BlockKind::Paragraph, "in the list");
    let nested = add(Some(&list), 1, picture("aa"), "");
    add(Some(&nested), 0, BlockKind::Paragraph, "beside the third");
    add(Some(&first), 2, BlockKind::Paragraph, "z");
    add(None, 1, BlockKind::Paragraph, "after");
    let shape = |doc: &NoteDoc| -> Vec<_> {
        doc.blocks()
            .into_iter()
            .map(|b| (b.depth, b.kind, b.spans))
            .collect()
    };
    let markdown = doc.to_markdown();
    let back = NoteDoc::new(2).unwrap();
    back.append_markdown(markdown.clone()).unwrap();
    assert_eq!(shape(&back), shape(&doc), "{markdown}");
    assert_eq!(back.to_markdown(), markdown);

    // Text nested in text has no place of its own in Markdown, and still stands beside the picture.
    let doc = NoteDoc::new(3).unwrap();
    let add = |parent: Option<&String>, index, text: &str| {
        doc.insert_block(
            parent.cloned(),
            index,
            BlockKind::Paragraph,
            text.to_owned(),
        )
        .unwrap()
    };
    let first = doc
        .insert_block(None, 0, picture("ab"), String::new())
        .unwrap();
    let a = add(Some(&first), 0, "A");
    add(Some(&a), 0, "A1");
    add(Some(&first), 1, "B");
    let back = NoteDoc::new(4).unwrap();
    back.append_markdown(doc.to_markdown()).unwrap();
    assert_eq!(
        back.blocks().iter().map(|b| b.depth).collect::<Vec<_>>(),
        [0, 1, 1, 1]
    );
}

#[test]
fn text_for_another_app_does_not_say_when_things_were_done() {
    let doc = NoteDoc::new(1).unwrap();
    let kind = BlockKind::Todo {
        checked: true,
        done_at: Some(1_777_000_000_000),
    };
    doc.insert_block(None, 0, kind, "Milk".to_owned()).unwrap();
    assert!(doc.to_markdown().contains("1777000000000"));
    assert_eq!(doc.to_shared_markdown().trim(), "- [x] Milk");
}
