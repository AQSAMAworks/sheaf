use sheaf_core::{BlockKind, Caret, NoteDoc, SheafError, Span, Style};

fn plain(text: &str) -> Vec<Span> {
    if text.is_empty() {
        vec![]
    } else {
        vec![Span {
            text: text.into(),
            styles: vec![],
        }]
    }
}

fn texts(doc: &NoteDoc) -> Vec<String> {
    doc.blocks()
        .iter()
        .map(|b| b.spans.iter().map(|s| s.text.as_str()).collect())
        .collect()
}

#[test]
fn blocks_keep_order_nesting_and_kind() {
    let doc = NoteDoc::new(1).unwrap();
    doc.set_title("Groceries".into()).unwrap();
    let a = doc
        .insert_block(None, 0, BlockKind::Heading { level: 2 }, "Market".into())
        .unwrap();
    let b = doc
        .insert_block(
            None,
            1,
            BlockKind::Todo {
                checked: false,
                done_at: None,
            },
            "Eggs".into(),
        )
        .unwrap();
    let c = doc
        .insert_block(Some(b.clone()), 0, BlockKind::Bullet, "free range".into())
        .unwrap();

    let blocks = doc.blocks();
    assert_eq!(doc.title(), "Groceries");
    assert_eq!(
        blocks.iter().map(|b| b.id.clone()).collect::<Vec<_>>(),
        vec![a.clone(), b.clone(), c.clone()]
    );
    assert_eq!(blocks[0].kind, BlockKind::Heading { level: 2 });
    assert_eq!(blocks[2].parent.as_deref(), Some(b.as_str()));
    assert_eq!(blocks[2].depth, 1);
    assert_eq!(blocks[2].spans, plain("free range"));

    doc.set_kind(
        b.clone(),
        BlockKind::Todo {
            checked: true,
            done_at: None,
        },
    )
    .unwrap();
    assert_eq!(
        doc.block(b).unwrap().kind,
        BlockKind::Todo {
            checked: true,
            done_at: None
        }
    );
    assert_eq!(doc.plain_text(), "Groceries\nMarket\nEggs\nfree range");
}

#[test]
fn bad_input_is_an_error_not_a_crash() {
    let doc = NoteDoc::new(1).unwrap();
    let a = doc
        .insert_block(None, 0, BlockKind::Paragraph, "hi".into())
        .unwrap();
    assert!(matches!(
        doc.insert_text(a.clone(), 5, "x".into()),
        Err(SheafError::InvalidArgument { .. })
    ));
    assert!(matches!(
        doc.insert_block(None, 7, BlockKind::Paragraph, "".into()),
        Err(SheafError::InvalidArgument { .. })
    ));
    assert!(matches!(
        doc.set_kind(a.clone(), BlockKind::Heading { level: 9 }),
        Err(SheafError::InvalidArgument { .. })
    ));
    let e = doc
        .insert_block(None, 1, BlockKind::Paragraph, "🙂".into())
        .unwrap();
    assert!(matches!(
        doc.insert_text(e.clone(), 1, "x".into()),
        Err(SheafError::InvalidArgument { .. })
    ));
    assert!(matches!(
        doc.delete_text(e, 0, 1),
        Err(SheafError::InvalidArgument { .. })
    ));
    assert!(matches!(
        doc.block("nope".into()),
        Err(SheafError::UnknownBlock { .. })
    ));
    doc.delete_block(a.clone()).unwrap();
    assert!(matches!(
        doc.insert_text(a, 0, "x".into()),
        Err(SheafError::UnknownBlock { .. })
    ));
}

#[test]
fn styles_use_utf16_offsets_and_come_back_as_spans() {
    let doc = NoteDoc::new(1).unwrap();
    // "🙂" is two UTF-16 units, as in a Kotlin string.
    let a = doc
        .insert_block(None, 0, BlockKind::Paragraph, "🙂 bold link".into())
        .unwrap();
    doc.add_style(a.clone(), 3, 7, Style::Bold).unwrap();
    doc.add_style(
        a.clone(),
        8,
        12,
        Style::Link {
            url: "https://loro.dev".into(),
        },
    )
    .unwrap();
    let spans = doc.block(a.clone()).unwrap().spans;
    assert_eq!(
        spans,
        vec![
            Span {
                text: "🙂 ".into(),
                styles: vec![]
            },
            Span {
                text: "bold".into(),
                styles: vec![Style::Bold]
            },
            Span {
                text: " ".into(),
                styles: vec![]
            },
            Span {
                text: "link".into(),
                styles: vec![Style::Link {
                    url: "https://loro.dev".into()
                }]
            },
        ]
    );

    // Typing after bold stays bold; typing after a link does not join the link.
    doc.insert_text(a.clone(), 7, "er".into()).unwrap();
    doc.insert_text(a.clone(), 14, "!".into()).unwrap();
    let spans = doc.block(a.clone()).unwrap().spans;
    assert_eq!(
        spans[1],
        Span {
            text: "bolder".into(),
            styles: vec![Style::Bold]
        }
    );
    assert_eq!(
        spans.last().unwrap(),
        &Span {
            text: "!".into(),
            styles: vec![]
        }
    );

    doc.remove_style(a.clone(), 3, 9, Style::Bold).unwrap();
    assert_eq!(
        doc.block(a).unwrap().spans[0],
        Span {
            text: "🙂 bolder ".into(),
            styles: vec![]
        }
    );
}

#[test]
fn enter_splits_and_keeps_styles() {
    let doc = NoteDoc::new(1).unwrap();
    let a = doc
        .insert_block(
            None,
            0,
            BlockKind::Heading { level: 1 },
            "Hello world".into(),
        )
        .unwrap();
    doc.add_style(a.clone(), 6, 11, Style::Italic).unwrap();

    let caret = doc.split_block(a.clone(), 5).unwrap();
    let blocks = doc.blocks();
    assert_eq!(texts(&doc), vec!["Hello", " world"]);
    assert_eq!(
        blocks[1].kind,
        BlockKind::Paragraph,
        "a heading continues as a paragraph"
    );
    assert_eq!(
        blocks[1].spans[1],
        Span {
            text: "world".into(),
            styles: vec![Style::Italic]
        }
    );
    assert_eq!(
        caret,
        Caret {
            block: blocks[1].id.clone(),
            offset: 0
        }
    );

    // At the start of a block, an empty block opens above and the caret stays.
    let caret = doc.split_block(a.clone(), 0).unwrap();
    assert_eq!(texts(&doc), vec!["", "Hello", " world"]);
    assert_eq!(
        caret,
        Caret {
            block: a,
            offset: 0
        }
    );
}

#[test]
fn todo_continues_unchecked() {
    let doc = NoteDoc::new(1).unwrap();
    let a = doc
        .insert_block(
            None,
            0,
            BlockKind::Todo {
                checked: true,
                done_at: None,
            },
            "milk".into(),
        )
        .unwrap();
    doc.split_block(a, 4).unwrap();
    assert_eq!(
        doc.blocks()[1].kind,
        BlockKind::Todo {
            checked: false,
            done_at: None
        }
    );
}

#[test]
fn backspace_merges_and_lifts_children() {
    let doc = NoteDoc::new(1).unwrap();
    let a = doc
        .insert_block(None, 0, BlockKind::Paragraph, "Hi ".into())
        .unwrap();
    let b = doc
        .insert_block(None, 1, BlockKind::Paragraph, "there".into())
        .unwrap();
    doc.add_style(b.clone(), 0, 5, Style::Bold).unwrap();
    let child = doc
        .insert_block(Some(b.clone()), 0, BlockKind::Bullet, "kid".into())
        .unwrap();
    let after = doc
        .insert_block(None, 2, BlockKind::Paragraph, "end".into())
        .unwrap();

    let caret = doc.merge_into_previous(b).unwrap().unwrap();
    assert_eq!(
        caret,
        Caret {
            block: a.clone(),
            offset: 3
        }
    );
    let blocks = doc.blocks();
    assert_eq!(
        blocks.iter().map(|b| b.id.clone()).collect::<Vec<_>>(),
        vec![a.clone(), child, after]
    );
    assert_eq!(
        blocks[1].depth, 0,
        "the child takes the merged block's place"
    );
    assert_eq!(
        blocks[0].spans[1],
        Span {
            text: "there".into(),
            styles: vec![Style::Bold]
        }
    );

    assert_eq!(doc.merge_into_previous(a).unwrap(), None);
}

#[test]
fn backspace_after_a_divider_removes_it() {
    let doc = NoteDoc::new(1).unwrap();
    doc.insert_block(None, 0, BlockKind::Divider, "".into())
        .unwrap();
    let b = doc
        .insert_block(None, 1, BlockKind::Paragraph, "x".into())
        .unwrap();
    assert_eq!(
        doc.merge_into_previous(b.clone()).unwrap(),
        Some(Caret {
            block: b,
            offset: 0
        })
    );
    assert_eq!(doc.blocks().len(), 1);
}

#[test]
fn moving_a_block_carries_its_children_and_refuses_cycles() {
    let doc = NoteDoc::new(1).unwrap();
    let a = doc
        .insert_block(None, 0, BlockKind::Paragraph, "a".into())
        .unwrap();
    let b = doc
        .insert_block(None, 1, BlockKind::Toggle, "b".into())
        .unwrap();
    let b1 = doc
        .insert_block(Some(b.clone()), 0, BlockKind::Paragraph, "b1".into())
        .unwrap();
    doc.move_block(b.clone(), None, 0).unwrap();
    assert_eq!(texts(&doc), vec!["b", "b1", "a"]);
    assert!(matches!(
        doc.move_block(b.clone(), Some(b1), 0),
        Err(SheafError::InvalidArgument { .. })
    ));
    doc.move_block(a, Some(b), 1).unwrap();
    assert_eq!(
        doc.blocks().iter().map(|b| b.depth).collect::<Vec<_>>(),
        vec![0, 1, 1]
    );
}

#[test]
fn reading_does_not_write() {
    let doc = NoteDoc::new(1).unwrap();
    doc.insert_block(None, 0, BlockKind::Divider, "".into())
        .unwrap();
    let before = doc.version();
    doc.blocks();
    doc.plain_text();
    assert_eq!(doc.version(), before);
}
