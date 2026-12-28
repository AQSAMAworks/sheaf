// SPDX-License-Identifier: GPL-3.0-or-later
// Single integration test binary so Cargo links sheaf-core (and Loro, SQLite, tiny-skia) once
// instead of once per file, and runs all integration tests in parallel across CPU cores.

#[path = "backup.rs"]
mod backup;
#[path = "devices.rs"]
mod devices;
#[path = "drawing.rs"]
mod drawing;
#[path = "folders.rs"]
mod folders;
#[path = "ink.rs"]
mod ink;
#[path = "library.rs"]
mod library;
#[path = "links.rs"]
mod links;
#[path = "map.rs"]
mod map;
#[path = "markdown.rs"]
mod markdown;
#[path = "media.rs"]
mod media;
#[path = "note_doc.rs"]
mod note_doc;
#[path = "random_sync.rs"]
mod random_sync;
#[path = "save_while_editing.rs"]
mod save_while_editing;
#[path = "slim_rows.rs"]
mod slim_rows;
#[path = "sound.rs"]
mod sound;
#[path = "store.rs"]
mod store;
#[path = "sync.rs"]
mod sync;
#[path = "table.rs"]
mod table;
#[path = "todo.rs"]
mod todo;
#[path = "undo.rs"]
mod undo;
