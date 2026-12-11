//! Sheaf's note document engine.
//!
//! Each note is one [Loro](https://loro.dev) document. Its blocks live in a movable tree, so moving a block
//! (with its children) is a single conflict-free operation, and every block keeps a stable id across devices.
//! A block's text is a rich `LoroText` with style marks; Kotlin sees it as a list of styled spans.

mod block;
mod doc;
mod error;
mod style;

pub use block::{Block, BlockKind, Span};
pub use doc::{Caret, NoteDoc};
pub use error::SheafError;
pub use style::Style;

uniffi::setup_scaffolding!();
