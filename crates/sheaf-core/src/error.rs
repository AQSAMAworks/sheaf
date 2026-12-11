/// Errors that cross the FFI boundary.
#[derive(Debug, thiserror::Error, uniffi::Error)]
pub enum SheafError {
    #[error("no block with id {id}")]
    UnknownBlock { id: String },
    #[error("invalid argument: {reason}")]
    InvalidArgument { reason: String },
    #[error("document engine error: {reason}")]
    Engine { reason: String },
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
