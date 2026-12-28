//! Pictures with captions, places and recordings: how they are kept, merged, written as Markdown and listed.

use sheaf_core::{Block, BlockKind, CaptionStyle, NoteDetails, NoteDoc, NoteStore, PictureLayout};

fn hash(letter: &str) -> String {
    letter.repeat(64)
}

fn place(attachment: &str) -> BlockKind {
    BlockKind::Place {
        latitude: 35_468_050,
        longitude: -44_392_220,
        zoom: 15,
        address: "Mutanabbi Street, Old Town -- by the river -->, Baghdad".into(),
        attachment: attachment.into(),
    }
}

fn audio() -> BlockKind {
    BlockKind::Audio {
        attachment: hash("b"),
        duration_ms: 245_300,
        levels: "09az4".into(),
    }
}

fn shape(blocks: &[Block]) -> Vec<(u32, BlockKind, String)> {
    blocks
        .iter()
        .map(|b| {
            let text = b.spans.iter().map(|s| s.text.as_str()).collect();
            (b.depth, b.kind.clone(), text)
        })
        .collect()
}

fn note(blocks: &[(BlockKind, &str)]) -> std::sync::Arc<NoteDoc> {
    let note = NoteDoc::new(1).unwrap();
    for (i, (kind, text)) in blocks.iter().enumerate() {
        note.insert_block(None, i as u32, kind.clone(), (*text).into())
            .unwrap();
    }
    note
}

#[test]
fn they_survive_markdown_whatever_they_are_called() {
    let picture = BlockKind::Image {
        attachment: hash("a"),
        width: 0,
        side: 50,
        layout: PictureLayout::Grid,
        caption: CaptionStyle::default(),
        original: String::new(),
        cut: String::new(),
    };
    let original = note(&[
        (picture.clone(), "The bridge [at noon](really) *hot*"),
        (picture.clone(), ""),
        (place(&hash("c")), "شارع المتنبي"),
        (place(""), ""),
        (audio(), "Interview - part 1"),
        (audio(), ""),
        (BlockKind::Paragraph, "After them"),
    ]);
    let markdown = original.to_markdown();
    let copy = NoteDoc::new(2).unwrap();
    copy.append_markdown(markdown.clone()).unwrap();
    assert_eq!(
        shape(&copy.blocks()),
        shape(&original.blocks()),
        "{markdown}"
    );
    assert_eq!(copy.to_markdown(), markdown);

    // Elsewhere they are a picture and links that lead somewhere.
    assert!(
        markdown.contains(
            "[شارع المتنبي](https://www.openstreetmap.org/?mlat=35.468050&mlon=-44.392220#map=15/35.468050/-44.392220)<!--"
        ),
        "{markdown}"
    );
    assert!(
        markdown.contains(&format!("[4:05](sheaf:{})<!--", hash("b"))),
        "{markdown}"
    );
}

#[test]
fn a_comment_that_makes_no_sense_is_text() {
    let note = NoteDoc::new(1).unwrap();
    note.append_markdown(
        "[a](sheaf:zz)<!-- sheaf-audio 5 - -->\n\n[b](https://x.example)<!-- sheaf-place 91000000,0,3 - -->\n\n[c](sheaf:ab)<!-- sheaf-audio -4 - -->"
            .into(),
    )
    .unwrap();
    assert!(note.blocks().iter().all(|b| b.kind == BlockKind::Paragraph));
}

#[test]
fn what_is_nowhere_on_the_map_or_no_recording_is_refused() {
    let note = NoteDoc::new(1).unwrap();
    let refused = |kind: BlockKind| {
        assert!(note.insert_block(None, 0, kind, String::new()).is_err());
    };
    let at = |latitude, longitude, zoom| BlockKind::Place {
        latitude,
        longitude,
        zoom,
        address: String::new(),
        attachment: String::new(),
    };
    refused(at(90_000_001, 0, 10));
    refused(at(0, -180_000_001, 10));
    refused(at(0, 0, 0));
    refused(BlockKind::Audio {
        attachment: String::new(),
        duration_ms: 1,
        levels: String::new(),
    });
    refused(BlockKind::Audio {
        attachment: hash("b"),
        duration_ms: 1,
        levels: "a b".into(),
    });
}

/// Two devices that move one place at once both end at one of the two, never at the crossing of both.
#[test]
fn a_place_moved_on_two_devices_is_at_one_of_them() {
    let a = note(&[(place(""), "Home")]);
    let b = NoteDoc::new(2).unwrap();
    b.import(a.export_snapshot().unwrap()).unwrap();
    let id = a.blocks()[0].id.clone();
    let moved = |latitude, longitude| BlockKind::Place {
        latitude,
        longitude,
        zoom: 12,
        address: String::new(),
        attachment: String::new(),
    };
    a.set_kind(id.clone(), moved(1, 2)).unwrap();
    b.set_kind(id.clone(), moved(30, 40)).unwrap();
    a.import(b.export_snapshot().unwrap()).unwrap();
    b.import(a.export_snapshot().unwrap()).unwrap();
    let kind = a.blocks()[0].kind.clone();
    assert_eq!(kind, b.blocks()[0].kind);
    assert!(kind == moved(1, 2) || kind == moved(30, 40), "{kind:?}");
}

#[test]
fn backspace_after_one_removes_it_and_never_takes_its_name() {
    let doc = note(&[
        (BlockKind::Paragraph, "First"),
        (audio(), "Interview"),
        (BlockKind::Paragraph, "Last"),
    ]);
    let ids: Vec<String> = doc.blocks().into_iter().map(|b| b.id).collect();
    assert!(doc.merge_into_previous(ids[1].clone()).is_err());
    let caret = doc.merge_into_previous(ids[2].clone()).unwrap().unwrap();
    assert_eq!((caret.block, caret.offset), (ids[2].clone(), 0));
    assert_eq!(doc.plain_text(), "\nFirst\nLast");
}

#[test]
fn the_store_keeps_their_files_and_finds_their_words() {
    let dir = tempfile::tempdir().unwrap();
    let store = NoteStore::open(dir.path().to_string_lossy().into_owned()).unwrap();
    let put = |bytes: &[u8], mime: &str| store.put_attachment(bytes.to_vec(), mime.into()).unwrap();
    let (map, sound, picture) = (
        put(b"map", "image/png"),
        put(b"sound", "audio/mp4"),
        put(b"picture", "image/jpeg"),
    );
    let id = store.create_note().unwrap();
    let doc = store.load_note(id.clone(), 1).unwrap();
    let sound = BlockKind::Audio {
        attachment: sound.clone(),
        duration_ms: 1000,
        levels: String::new(),
    };
    doc.insert_block(None, 0, sound, String::new()).unwrap();
    store.save_note(id.clone(), doc.clone()).unwrap();
    let shown = || store.note(id.clone()).unwrap().unwrap().thumbnail;
    assert_eq!(shown(), None, "a recording has no picture");
    // Nothing is written in it, and still it isn't empty.
    assert_eq!(
        store.remove_empty_notes(i64::MAX, Vec::new()).unwrap(),
        Vec::<String>::new()
    );

    doc.insert_block(None, 1, place(&map), "Café".into())
        .unwrap();
    store.save_note(id.clone(), doc.clone()).unwrap();
    assert_eq!(shown(), Some(map), "a map, while there is no picture");
    doc.insert_block(
        None,
        2,
        BlockKind::Image {
            attachment: picture.clone(),
            width: 0,
            side: 50,
            layout: PictureLayout::Grid,
            caption: CaptionStyle::default(),
            original: String::new(),
            cut: String::new(),
        },
        "The bridge at noon".into(),
    )
    .unwrap();
    store.save_note(id.clone(), doc).unwrap();
    assert_eq!(shown(), Some(picture));
    assert_eq!(store.attachments_to_send().unwrap().len(), 3);

    for words in ["Mutanabbi", "Café", "bridge"] {
        assert_eq!(store.search(words.into(), 10).unwrap().len(), 1, "{words}");
    }
}

#[test]
fn the_number_of_a_house_is_no_tag() {
    let dir = tempfile::tempdir().unwrap();
    let store = NoteStore::open(dir.path().to_str().unwrap().into()).unwrap();
    let id = store.create_note().unwrap();
    let doc = store.load_note(id.clone(), 1).unwrap();
    let kind = BlockKind::Place {
        latitude: 0,
        longitude: 0,
        zoom: 15,
        address: "12 River Road, #B4".into(),
        attachment: String::new(),
    };
    doc.insert_block(None, 0, kind, "Home #family".into())
        .unwrap();
    store.save_note(id, doc).unwrap();
    let tags: Vec<_> = store.list_tags().unwrap();
    assert_eq!(tags.len(), 1);
    assert_eq!(tags[0].label, "family");
}

#[test]
fn a_note_that_came_before_the_app_knew_places_and_recordings_is_read_again() {
    let dir = tempfile::tempdir().unwrap();
    let path = || dir.path().to_str().unwrap().to_string();
    let store = NoteStore::open(path()).unwrap();
    let (map, sound) = (hash("c"), hash("b"));
    let id = store.create_note().unwrap();
    let doc = store.load_note(id.clone(), 1).unwrap();
    doc.insert_block(None, 0, place(&map), "Café".into())
        .unwrap();
    doc.insert_block(None, 1, audio(), String::new()).unwrap();
    store.save_note(id.clone(), doc).unwrap();
    let before = store.note(id.clone()).unwrap().unwrap();
    assert!(before.voice_ms > 0);
    drop(store);

    // What the version before made of the same note, sent to it by a device that was updated first.
    let db = rusqlite::Connection::open(dir.path().join("sheaf.db")).unwrap();
    db.execute_batch(
        "ALTER TABLE notes DROP COLUMN voice_ms;
         ALTER TABLE notes DROP COLUMN arrived_at;
         UPDATE notes SET thumbnail = NULL, word_count = 1, preview = 'Café';
         UPDATE note_bodies SET body = 'Café';
         UPDATE notes_fts SET body = 'cafe';
         DELETE FROM search_pending;
         DELETE FROM note_attachments;
         INSERT INTO sync_sent (remote, note, version) SELECT 'folder', id, version FROM notes;
         PRAGMA user_version = 8;",
    )
    .unwrap();
    drop(db);

    let store = NoteStore::open(path()).unwrap();
    assert_eq!(store.note(id).unwrap().unwrap(), before);
    assert_eq!(store.search("Mutanabbi".into(), 10).unwrap().len(), 1);
    let mut wanted = store.missing_attachments().unwrap();
    wanted.sort();
    assert_eq!(wanted, [sound, map]);
}

#[test]
fn a_cover_is_the_picture_a_list_shows_and_its_files_are_kept() {
    let dir = tempfile::tempdir().unwrap();
    let store = NoteStore::open(dir.path().to_string_lossy().into_owned()).unwrap();
    let cover = store
        .put_attachment(b"cover".to_vec(), "image/png".into())
        .unwrap();
    let inside = store
        .put_attachment(b"inside".to_vec(), "image/png".into())
        .unwrap();
    let id = store
        .import_markdown(format!("# Trip\n\n![](sheaf:{inside})\n"))
        .unwrap();
    let summary = || store.note(id.clone()).unwrap().unwrap();
    assert_eq!(summary().thumbnail.as_deref(), Some(inside.as_str()));

    let covered = NoteDetails {
        covers: vec![cover.clone()],
        cover_look: Some("whole".into()),
        ..Default::default()
    };
    store.set_details(id.clone(), covered.clone()).unwrap();
    assert_eq!(summary().thumbnail.as_deref(), Some(cover.as_str()));
    assert_eq!(summary().details, covered);
    let sent: Vec<String> = store
        .attachments_to_send()
        .unwrap()
        .into_iter()
        .map(|a| a.hash)
        .collect();
    assert!(sent.contains(&cover) && sent.contains(&inside));

    // Locked, the list shows nothing of it, and what the note carries is still there to be changed.
    store
        .set_details(
            id.clone(),
            NoteDetails {
                locked: true,
                ..covered.clone()
            },
        )
        .unwrap();
    assert_eq!(summary().thumbnail, None);
    assert_eq!(summary().details.covers, covered.covers);

    let copy = store.duplicate_note(id).unwrap();
    assert_eq!(
        store.note(copy).unwrap().unwrap().details.covers,
        covered.covers
    );
}

/// What a picture was before stays with it no longer than the kind says.
#[test]
fn a_picture_put_back_forgets_how_it_was_cut() {
    let picture = |original: String, cut: &str| BlockKind::Image {
        attachment: hash("a"),
        width: 0,
        side: 50,
        layout: PictureLayout::Grid,
        caption: CaptionStyle::default(),
        original,
        cut: cut.into(),
    };
    let note = NoteDoc::new(1).unwrap();
    let cut = picture(hash("c"), "1,2,100000,0,0,100000,200000000");
    let id = note
        .insert_block(None, 0, cut.clone(), String::new())
        .unwrap();
    assert_eq!(note.blocks()[0].kind, cut);
    let plain = picture(String::new(), "");
    note.set_kind(id, plain.clone()).unwrap();
    assert_eq!(note.blocks()[0].kind, plain);
}
