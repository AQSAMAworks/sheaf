/// Errors that cross the FFI boundary.
#[derive(Debug, thiserror::Error, uniffi::Error)]
pub enum SheafError {
    #[error("no block with id {id}")]
    UnknownBlock { id: String },
    #[error("invalid argument: {message}")]
    InvalidArgument { message: String },
    #[error("document engine error: {message}")]
    Engine { message: String },
}

impl SheafError {
    pub(crate) fn invalid(message: impl Into<String>) -> Self {
        Self::InvalidArgument {
            message: message.into(),
        }
    }
}

impl From<loro::LoroError> for SheafError {
    fn from(e: loro::LoroError) -> Self {
        Self::Engine {
            message: e.to_string(),
        }
    }
}

impl From<loro::LoroEncodeError> for SheafError {
    fn from(e: loro::LoroEncodeError) -> Self {
        Self::Engine {
            message: e.to_string(),
        }
    }
}
