//! Where the core broke, for a report of it.
//!
//! A panic is a mistake in the core. UniFFI catches it at the boundary and the app goes on, but what a panic says may
//! quote a note ("byte index 3 is not a char boundary; it is inside 'é' of `…`"), so only its place is kept: a file of
//! the source and a line.

use std::cell::RefCell;
use std::panic;
use std::sync::Once;

thread_local! {
    static LAST: RefCell<Option<String>> = const { RefCell::new(None) };
}

/// Starts noting where the core breaks, and stops it from printing what the panic says.
#[uniffi::export]
pub fn watch_faults() {
    static ONCE: Once = Once::new();
    ONCE.call_once(|| {
        panic::set_hook(Box::new(|info| {
            let place = info
                .location()
                .map(|at| format!("{}:{}", short(at.file()), at.line()));
            LAST.with_borrow_mut(|last| *last = place);
        }));
    });
}

/// Where the last call from this thread broke, told once.
#[uniffi::export]
pub fn take_fault() -> Option<String> {
    LAST.with_borrow_mut(Option::take)
}

/// Breaks on purpose, to try that a fault in the core is caught and reported.
#[uniffi::export]
pub fn raise_fault() {
    panic!("on purpose");
}

/// The path without the machine it was built on: `loro-internal-1.20.0/src/state.rs`, `crates/sheaf-core/src/doc.rs`.
fn short(path: &str) -> &str {
    let path = match path.split_once("/registry/src/") {
        Some((_, inside)) => inside.split_once('/').map_or(inside, |(_, rest)| rest),
        None => path,
    };
    path.find("crates/sheaf-core/")
        .or_else(|| path.find("library/"))
        .map_or(path, |at| &path[at..])
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_path_says_nothing_of_the_machine() {
        for (whole, kept) in [
            (
                "/home/me/.cargo/registry/src/index.crates.io-19/loro-internal-1.2.0/src/a.rs",
                "loro-internal-1.2.0/src/a.rs",
            ),
            (
                "/home/me/sheaf/crates/sheaf-core/src/doc.rs",
                "crates/sheaf-core/src/doc.rs",
            ),
            (
                "/rustc/ab12/library/core/src/str/mod.rs",
                "library/core/src/str/mod.rs",
            ),
            ("src/doc.rs", "src/doc.rs"),
        ] {
            assert_eq!(short(whole), kept);
        }
    }
}
