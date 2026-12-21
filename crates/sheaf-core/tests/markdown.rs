use sheaf_core::{Block, BlockKind, NoteDoc, NoteSort, NoteStore, NoteView, Span, Style};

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
    let todo = add(None, 2, BlockKind::Todo { checked: false }, "Passport");
    add(
        Some(todo),
        0,
        BlockKind::Todo { checked: true },
        "Copy of it",
    );
    add(None, 3, BlockKind::Bullet, "Water");
    add(None, 4, BlockKind::Numbered, "Fuel");
    add(None, 5, BlockKind::Numbered, "Tyres");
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
    assert_eq!(blocks[3].kind, BlockKind::Numbered);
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
        BlockKind::Image { attachment: hash }
    );
}
