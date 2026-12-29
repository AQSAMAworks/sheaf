//! Sheaf's note document engine.
//!
//! Each note is one [Loro](https://loro.dev) document. Its blocks live in a movable tree, so moving a block
//! (with its children) is a single conflict-free operation, and every block keeps a stable id across devices.
//! A block's text is a rich `LoroText` with style marks; Kotlin sees it as a list of styled spans.
//!
//! [`NoteStore`] keeps notes in SQLite as snapshots plus an update log, with a full-text index, and organizes
//! them with pins, folders and the hashtags written in their text.

mod backup;
mod block;
mod changes;
mod details;
mod digest;
mod doc;
mod drawing;
mod error;
mod fault;
mod ink;
mod links;
mod map;
mod markdown;
mod seal;
mod search;
mod sound;
mod store;
mod style;
mod sync;
mod table;
mod tags;
mod todo;

pub use backup::{RestorePlan, Restored};
pub use block::{
    Block, BlockKind, CaptionLook, CaptionPlace, CaptionStyle, MAX_LIST_NUMBER, PICTURE_WIDTHS,
    PictureLayout, Span,
};
pub use changes::NoteChanges;
pub use details::{MAX_COVERS, NoteDetails};
pub use doc::{Caret, NoteDoc, UNDO_MERGE_MS};
pub use drawing::{
    CANVAS_WIDTH, InkColor, InkFill, InkTool, MAX_HEIGHT, MIN_HEIGHT, Stroke, drawing_height,
};
pub use error::SheafError;
pub use fault::{raise_fault, take_fault, watch_faults};
pub use ink::InkOnBlock;
pub use links::Backlink;
pub use map::{MapLink, PlacedLink, RelatedBy, RelatedNotes};
pub use seal::password_key;
pub use search::Highlight;
pub use sound::SoundReader;
pub use store::{
    COMPACT_AFTER, Folder, LibraryCounts, NoteSort, NoteStore, NoteSummary, NoteView, SearchHit,
    Tag,
};
pub use style::Style;
pub use sync::{AttachmentInfo, FolderState, LibraryState, NoteState, OutgoingNote, SyncOutcome};
pub use table::{MAX_TABLE_COLUMNS, MAX_TABLE_ROWS, TableRow};
pub use todo::SLIP_MS;

uniffi::setup_scaffolding!();
