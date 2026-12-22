use std::sync::Arc;
use std::time::Duration;

use sheaf_core::{BlockKind, NoteDoc, NoteStore, Style};

fn store() -> (tempfile::TempDir, Arc<NoteStore>) {
    let dir = tempfile::tempdir().unwrap();
    let store = NoteStore::open(path(&dir)).unwrap();
    (dir, store)
}

fn path(dir: &tempfile::TempDir) -> String {
    dir.path().to_string_lossy().into_owned()
}

fn url(id: &str) -> String {
    format!("sheaf://note/{id}")
}

fn note(store: &NoteStore, markdown: String) -> String {
    // Times are in milliseconds; the next note is newer than the last.
    std::thread::sleep(Duration::from_millis(3));
    store.import_markdown(markdown).unwrap()
}

/// Who links to `id`, as (title, snippet, the link's text in the snippet).
fn backlinks(store: &NoteStore, id: &str) -> Vec<(String, String, String)> {
    store
        .backlinks(id.into())
        .unwrap()
        .into_iter()
        .map(|b| {
            let units: Vec<u16> = b.snippet.encode_utf16().collect();
            let link =
                String::from_utf16(&units[b.link.start as usize..b.link.end as usize]).unwrap();
            (b.title, b.snippet, link)
        })
        .collect()
}

#[test]
fn backlinks_follow_the_notes_that_hold_the_links() {
    let (_dir, store) = store();
    let trip = note(&store, "# Trip\n\nPack light.\n".into());
    let link = url(&trip);
    let plan = note(
        &store,
        format!(
            "# Plan\n\nFirst things. See [Tr**ip**]({link}) for dates. Again [Trip]({link}).\n"
        ),
    );
    let diary = note(
        &store,
        format!("# يوميات\n\nراجع [الرحلة]({link}) اليوم.\n"),
    );

    assert_eq!(
        backlinks(&store, &trip),
        [
            (
                "يوميات".into(),
                "راجع الرحلة اليوم.".into(),
                "الرحلة".into()
            ),
            ("Plan".into(), "See Trip for dates.".into(), "Trip".into()),
        ],
        "each note once, newest first, with the first link's sentence"
    );
    assert!(backlinks(&store, &plan).is_empty());

    // The trash hides a note's links, restoring brings them back, and deleting it for good removes them.
    store.trash_note(diary.clone()).unwrap();
    assert_eq!(backlinks(&store, &trip).len(), 1);
    store.restore_note(diary.clone()).unwrap();
    assert_eq!(backlinks(&store, &trip).len(), 2);
    store.trash_note(diary).unwrap();
    assert_eq!(store.purge_trash(i64::MAX).unwrap(), 1);
    assert_eq!(backlinks(&store, &trip).len(), 1);

    // Taking the link out of the text takes the backlink away.
    let doc = store.load_note(plan.clone(), 9).unwrap();
    let block = doc.blocks()[0].id.clone();
    let length: u32 = doc.blocks()[0]
        .spans
        .iter()
        .map(|s| s.text.encode_utf16().count() as u32)
        .sum();
    doc.remove_style(block, 0, length, Style::Link { url: link })
        .unwrap();
    store.save_note(plan, doc).unwrap();
    assert!(backlinks(&store, &trip).is_empty());
}

#[test]
fn only_links_to_notes_count_and_never_to_the_note_itself() {
    let (_dir, store) = store();
    let id = note(&store, "# Self\n".into());
    let doc = store.load_note(id.clone(), 7).unwrap();
    doc.append_markdown(format!("me: [Self]({})\n", url(&id)))
        .unwrap();
    store.save_note(id.clone(), doc).unwrap();
    note(
        &store,
        format!(
            "# Others\n\n[a](https://x.example/{id}) [b](sheaf://note/{id}/x) `[c]({})`\n",
            url(&id)
        ),
    );
    let code = note(&store, "# Code\n".into());
    let doc = store.load_note(code.clone(), 8).unwrap();
    let block = doc
        .insert_block(
            None,
            0,
            BlockKind::Code {
                language: String::new(),
            },
            "link".into(),
        )
        .unwrap();
    doc.add_style(block, 0, 4, Style::Link { url: url(&id) })
        .unwrap();
    store.save_note(code, doc).unwrap();
    assert!(backlinks(&store, &id).is_empty());
}

#[test]
fn note_links_survive_markdown_sync_and_duplicating() {
    let (_dir, store) = store();
    let target = note(&store, "# Budget [draft] (v2)\n".into());
    let link = Style::Link { url: url(&target) };
    let id = note(&store, "# From\n".into());
    let doc = store.load_note(id.clone(), 5).unwrap();
    let text = "See Budget [draft] (v2) today";
    let block = doc
        .insert_block(None, 0, BlockKind::Bullet, text.into())
        .unwrap();
    doc.add_style(block, 4, 23, link.clone()).unwrap();
    store.save_note(id.clone(), doc.clone()).unwrap();
    let spans = doc.blocks()[0].spans.clone();
    assert_eq!(spans[1].text, "Budget [draft] (v2)");
    assert_eq!(spans[1].styles, [link]);

    // Out to Markdown and back in: the same spans, and the same Markdown again.
    let markdown = store.export_markdown(id.clone()).unwrap();
    let copy = NoteDoc::new(6).unwrap();
    copy.append_markdown(markdown.clone()).unwrap();
    assert_eq!(copy.blocks()[0].spans, spans);
    assert_eq!(copy.to_markdown(), markdown);

    // To another device, and into a duplicate.
    let (_other_dir, other) = self::store();
    other
        .merge_remote(
            id.clone(),
            store.export_note(id.clone(), Vec::new()).unwrap(),
        )
        .unwrap();
    assert_eq!(
        backlinks(&other, &target).len(),
        1,
        "even before the linked note itself arrives"
    );
    store.duplicate_note(id).unwrap();
    assert_eq!(backlinks(&store, &target).len(), 2);
}

#[test]
fn opening_a_version_4_database_finds_the_links_already_written() {
    let (dir, store) = store();
    let trip = note(&store, "# Trip\n".into());
    note(&store, format!("# Plan\n\nSee [Trip]({}).\n", url(&trip)));
    drop(store);
    let db = rusqlite::Connection::open(dir.path().join("sheaf.db")).unwrap();
    db.execute_batch("DROP TABLE note_links; PRAGMA user_version = 4;")
        .unwrap();
    drop(db);

    let store = NoteStore::open(path(&dir)).unwrap();
    assert_eq!(
        backlinks(&store, &trip),
        [("Plan".into(), "See Trip.".into(), "Trip".into())]
    );
}

#[test]
fn link_targets_are_the_closest_titles() {
    let (_dir, store) = store();
    let titles = |query: &str, exclude: &str, limit: u32| -> Vec<String> {
        store
            .link_targets(query.into(), exclude.into(), limit)
            .unwrap()
            .into_iter()
            .map(|n| n.title)
            .collect()
    };
    note(&store, "# Launch plan\n".into());
    note(&store, "# Plan\n".into());
    note(&store, "# Airplane\n".into());
    note(&store, "# Planning 100%\n".into());
    note(&store, "# خطة الإطلاق\n\nplan\n".into());
    let trashed = note(&store, "# Plan B\n".into());
    store.trash_note(trashed).unwrap();
    note(&store, "no title, only the word plan\n".into());
    let me = note(&store, "# Plan of mine\n".into());

    assert_eq!(
        titles("plan", &me, 10),
        ["Plan", "Planning 100%", "Launch plan", "Airplane"]
    );
    assert_eq!(
        titles("plan", &me, 1),
        ["Plan"],
        "the closest survive a limit"
    );
    assert_eq!(titles("PLAN laun", &me, 10), ["Launch plan"]);
    assert_eq!(titles("خطه الاطلاق", &me, 10), ["خطة الإطلاق"]);
    assert_eq!(titles("0%", &me, 10), ["Planning 100%"]);
    assert_eq!(
        titles("", &me, 3),
        ["خطة الإطلاق", "Planning 100%", "Airplane"],
        "with nothing typed, the most recent"
    );
}
