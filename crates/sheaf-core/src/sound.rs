//! Reads a recording's sound, for a desktop, which has no player of its own for what a phone records.
//!
//! Android has one, so there this is only its shape: the bindings are the same everywhere, and the decoder stays out
//! of the app.

use std::sync::Arc;

use crate::SheafError;

/// A recording read from its file piece by piece, as signed 16-bit little-endian samples.
#[derive(uniffi::Object)]
pub struct SoundReader {
    #[cfg(not(target_os = "android"))]
    inner: std::sync::Mutex<decoder::Decoder>,
}

#[uniffi::export]
impl SoundReader {
    /// Opens an AAC (`m4a`) or WAV file. Fails for anything else.
    #[uniffi::constructor]
    pub fn open(path: String) -> Result<Arc<Self>, SheafError> {
        #[cfg(not(target_os = "android"))]
        return Ok(Arc::new(Self {
            inner: std::sync::Mutex::new(decoder::Decoder::open(&path)?),
        }));
        #[cfg(target_os = "android")]
        {
            let _ = path;
            Err(unsupported())
        }
    }

    pub fn sample_rate(&self) -> Result<u32, SheafError> {
        self.with(|d| Ok(d.rate))
    }

    pub fn channels(&self) -> Result<u32, SheafError> {
        self.with(|d| Ok(d.channels as u32))
    }

    /// The next samples, or nothing at the end.
    pub fn next(&self) -> Result<Vec<u8>, SheafError> {
        self.with(|d| d.next())
    }

    /// Goes on from `ms` after the start.
    pub fn seek(&self, ms: u32) -> Result<(), SheafError> {
        self.with(|d| d.seek(ms))
    }
}

#[cfg(target_os = "android")]
fn unsupported() -> SheafError {
    SheafError::invalid("Android plays recordings itself")
}

#[cfg(target_os = "android")]
impl SoundReader {
    fn with<T>(
        &self,
        _: impl FnOnce(&mut Never) -> Result<T, SheafError>,
    ) -> Result<T, SheafError> {
        Err(unsupported())
    }
}

/// What a decoder looks like where there is none.
#[cfg(target_os = "android")]
struct Never {
    rate: u32,
    channels: usize,
}

#[cfg(target_os = "android")]
impl Never {
    fn next(&mut self) -> Result<Vec<u8>, SheafError> {
        Err(unsupported())
    }

    fn seek(&mut self, _: u32) -> Result<(), SheafError> {
        Err(unsupported())
    }
}

#[cfg(not(target_os = "android"))]
impl SoundReader {
    fn with<T>(
        &self,
        work: impl FnOnce(&mut decoder::Decoder) -> Result<T, SheafError>,
    ) -> Result<T, SheafError> {
        let mut inner = self
            .inner
            .lock()
            .map_err(|_| SheafError::invalid("the recording can't be read any more"))?;
        work(&mut inner)
    }
}

#[cfg(not(target_os = "android"))]
mod decoder {
    use std::fs::File;
    use std::io::ErrorKind;

    use symphonia::core::audio::SampleBuffer;
    use symphonia::core::codecs::{CODEC_TYPE_NULL, DecoderOptions};
    use symphonia::core::errors::Error;
    use symphonia::core::formats::{FormatOptions, FormatReader, SeekMode, SeekTo};
    use symphonia::core::io::MediaSourceStream;
    use symphonia::core::meta::MetadataOptions;
    use symphonia::core::probe::Hint;
    use symphonia::core::units::Time;

    use crate::SheafError;

    /// About this many samples are handed over at a time, so playing asks a few times a second and not a thousand.
    const PIECE: usize = 8 * 1024;

    pub(super) struct Decoder {
        reader: Box<dyn FormatReader>,
        decoder: Box<dyn symphonia::core::codecs::Decoder>,
        track: u32,
        pub(super) rate: u32,
        pub(super) channels: usize,
        /// Samples decoded to learn the format, before anyone asked for them.
        ready: Vec<i16>,
        /// It was asked to go on from past its end.
        over: bool,
    }

    fn failed(e: impl std::fmt::Display) -> SheafError {
        SheafError::invalid(format!("the recording can't be read: {e}"))
    }

    impl Decoder {
        pub(super) fn open(path: &str) -> Result<Self, SheafError> {
            let source = MediaSourceStream::new(
                Box::new(File::open(path).map_err(failed)?),
                Default::default(),
            );
            let reader = symphonia::default::get_probe()
                .format(
                    &Hint::new(),
                    source,
                    &FormatOptions::default(),
                    &MetadataOptions::default(),
                )
                .map_err(failed)?
                .format;
            let track = reader
                .tracks()
                .iter()
                .find(|t| t.codec_params.codec != CODEC_TYPE_NULL)
                .ok_or_else(|| failed("it has no sound"))?;
            let decoder = symphonia::default::get_codecs()
                .make(&track.codec_params, &DecoderOptions::default())
                .map_err(failed)?;
            let mut opened = Self {
                track: track.id,
                reader,
                decoder,
                rate: 0,
                channels: 0,
                ready: Vec::new(),
                over: false,
            };
            // The file's header may say less than the sound itself: how many channels, or how fast.
            opened.ready = opened.decode()?;
            if opened.rate == 0 || opened.channels == 0 {
                return Err(failed("it has no sound"));
            }
            Ok(opened)
        }

        pub(super) fn next(&mut self) -> Result<Vec<u8>, SheafError> {
            let mut samples = std::mem::take(&mut self.ready);
            while samples.len() < PIECE {
                let more = self.decode()?;
                if more.is_empty() {
                    break;
                }
                samples.extend(more);
            }
            Ok(samples.iter().flat_map(|s| s.to_le_bytes()).collect())
        }

        pub(super) fn seek(&mut self, ms: u32) -> Result<(), SheafError> {
            self.ready.clear();
            self.over = false;
            let time = Time::new(u64::from(ms / 1000), f64::from(ms % 1000) / 1000.0);
            let to = SeekTo::Time {
                time,
                track_id: Some(self.track),
            };
            match self.reader.seek(SeekMode::Accurate, to) {
                Ok(_) => {}
                // Past the end there is nothing left to hear.
                Err(Error::SeekError(_)) => self.over = true,
                Err(Error::IoError(e)) if e.kind() == ErrorKind::UnexpectedEof => self.over = true,
                Err(e) => return Err(failed(e)),
            }
            self.decoder.reset();
            Ok(())
        }

        /// The samples of the next packet that has any; none at the end. A damaged packet is passed over.
        fn decode(&mut self) -> Result<Vec<i16>, SheafError> {
            while !self.over {
                let packet = match self.reader.next_packet() {
                    Ok(packet) => packet,
                    Err(Error::IoError(e)) if e.kind() == ErrorKind::UnexpectedEof => {
                        return Ok(Vec::new());
                    }
                    Err(Error::ResetRequired) => return Ok(Vec::new()),
                    Err(e) => return Err(failed(e)),
                };
                if packet.track_id() != self.track {
                    continue;
                }
                match self.decoder.decode(&packet) {
                    Ok(sound) if sound.frames() > 0 => {
                        let spec = *sound.spec();
                        self.rate = spec.rate;
                        self.channels = spec.channels.count();
                        let mut samples = SampleBuffer::<i16>::new(sound.capacity() as u64, spec);
                        samples.copy_interleaved_ref(sound);
                        return Ok(samples.samples().to_vec());
                    }
                    Ok(_) | Err(Error::DecodeError(_)) => continue,
                    Err(e) => return Err(failed(e)),
                }
            }
            Ok(Vec::new())
        }
    }
}
