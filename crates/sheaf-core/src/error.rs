/// Errors that cross the FFI boundary.
#[derive(Debug, thiserror::Error, uniffi::Error)]
pub enum SheafError {
    #[error("no block with id {id}")]
    UnknownBlock { id: String },
    #[error("no note with id {id}")]
    UnknownNote { id: String },
    #[error("invalid argument: {reason}")]
    InvalidArgument { reason: String },
    #[error("document engine error: {reason}")]
    Engine { reason: String },
    #[error("storage error: {reason}")]
    Storage { reason: String },
}

impl SheafError {
    pub(crate) fn invalid(message: impl Into<String>) -> Self {
        Self::InvalidArgument {
            reason: message.into(),
        }
    }
}

impl From<loro::LoroError> for SheafError {
    fn from(e: loro::LoroError) -> Self {
        Self::Engine {
            reason: e.to_string(),
        }
    }
}

impl From<loro::LoroEncodeError> for SheafError {
    fn from(e: loro::LoroEncodeError) -> Self {
        Self::Engine {
            reason: e.to_string(),
        }
    }
}

impl From<rusqlite::Error> for SheafError {
    fn from(e: rusqlite::Error) -> Self {
        Self::Storage {
            reason: e.to_string(),
        }
    }
}

impl From<std::io::Error> for SheafError {
    fn from(e: std::io::Error) -> Self {
        Self::Storage {
            reason: e.to_string(),
        }
    }
}
