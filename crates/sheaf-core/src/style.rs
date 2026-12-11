use loro::{ExpandType, LoroValue, StyleConfig, StyleConfigMap};

/// An inline style on a run of text.
#[derive(Debug, Clone, PartialEq, Eq, Hash, uniffi::Enum)]
pub enum Style {
    Bold,
    Italic,
    Underline,
    Strikethrough,
    Code,
    Highlight,
    Link { url: String },
}

const BOLD: &str = "bold";
const ITALIC: &str = "italic";
const UNDERLINE: &str = "underline";
const STRIKE: &str = "strike";
const CODE: &str = "code";
const HIGHLIGHT: &str = "highlight";
const LINK: &str = "link";

impl Style {
    pub(crate) fn key(&self) -> &'static str {
        match self {
            Style::Bold => BOLD,
            Style::Italic => ITALIC,
            Style::Underline => UNDERLINE,
            Style::Strikethrough => STRIKE,
            Style::Code => CODE,
            Style::Highlight => HIGHLIGHT,
            Style::Link { .. } => LINK,
        }
    }

    pub(crate) fn value(&self) -> LoroValue {
        match self {
            Style::Link { url } => LoroValue::from(url.as_str()),
            _ => LoroValue::from(true),
        }
    }

    /// Reads one mark back. Unknown keys (from a newer app version) and cleared marks give `None`.
    pub(crate) fn from_mark(key: &str, value: &LoroValue) -> Option<Self> {
        if matches!(value, LoroValue::Null | LoroValue::Bool(false)) {
            return None;
        }
        Some(match key {
            BOLD => Style::Bold,
            ITALIC => Style::Italic,
            UNDERLINE => Style::Underline,
            STRIKE => Style::Strikethrough,
            CODE => Style::Code,
            HIGHLIGHT => Style::Highlight,
            LINK => match value {
                LoroValue::String(url) => Style::Link {
                    url: url.to_string(),
                },
                _ => return None,
            },
            _ => return None,
        })
    }

    /// Order used when reporting a span's styles, so equal spans compare equal.
    pub(crate) fn rank(&self) -> u8 {
        match self {
            Style::Bold => 0,
            Style::Italic => 1,
            Style::Underline => 2,
            Style::Strikethrough => 3,
            Style::Code => 4,
            Style::Highlight => 5,
            Style::Link { .. } => 6,
        }
    }
}

/// Typing at the end of bold text continues in bold; typing next to a link does not extend the link.
/// Loro does not store this configuration in the document, so it is applied every time a doc is opened.
pub(crate) fn style_config() -> StyleConfigMap {
    let mut map = StyleConfigMap::new();
    for key in [BOLD, ITALIC, UNDERLINE, STRIKE, HIGHLIGHT] {
        map.insert(
            key.into(),
            StyleConfig {
                expand: ExpandType::After,
            },
        );
    }
    for key in [CODE, LINK] {
        map.insert(
            key.into(),
            StyleConfig {
                expand: ExpandType::None,
            },
        );
    }
    map
}
