//! Reading a recording's sound on a desktop. `files/tone.m4a` is two seconds of one note, as a phone would record it.

use sheaf_core::SoundReader;

fn tone() -> String {
    concat!(env!("CARGO_MANIFEST_DIR"), "/tests/files/tone.m4a").to_owned()
}

fn rest(sound: &SoundReader) -> Vec<i16> {
    let mut samples = Vec::new();
    loop {
        let piece = sound.next().unwrap();
        if piece.is_empty() {
            return samples;
        }
        samples.extend(
            piece
                .chunks_exact(2)
                .map(|b| i16::from_le_bytes([b[0], b[1]])),
        );
    }
}

#[test]
fn a_phones_recording_is_heard_whole_and_from_the_middle() {
    let sound = SoundReader::open(tone()).unwrap();
    assert_eq!(sound.sample_rate().unwrap(), 22_050);
    assert_eq!(sound.channels().unwrap(), 1);
    let whole = rest(&sound);
    let seconds = whole.len() as f64 / 22_050.0;
    assert!((1.9..2.2).contains(&seconds), "{seconds}");
    // 440 Hz crosses zero 880 times a second.
    let middle = &whole[22_050 / 2..22_050 * 3 / 2];
    let crossings = middle
        .windows(2)
        .filter(|w| (w[0] < 0) != (w[1] < 0))
        .count();
    assert!((870..890).contains(&crossings), "{crossings}");

    sound.seek(1_500).unwrap();
    let left = rest(&sound).len() as f64 / 22_050.0;
    assert!((0.4..0.7).contains(&left), "{left}");
    // Past the end there is nothing, and from there it can start over.
    sound.seek(60_000).unwrap();
    assert!(rest(&sound).is_empty());
    sound.seek(0).unwrap();
    assert!(rest(&sound).len() > 40_000);
}

#[test]
fn a_wav_is_heard_as_it_was_kept() {
    let samples: Vec<i16> = (0..4_000).map(|i| (i % 200) * 100 - 10_000).collect();
    let data: Vec<u8> = samples.iter().flat_map(|s| s.to_le_bytes()).collect();
    let mut file = Vec::new();
    file.extend(b"RIFF");
    file.extend((36 + data.len() as u32).to_le_bytes());
    file.extend(b"WAVEfmt ");
    file.extend(16u32.to_le_bytes());
    file.extend(1u16.to_le_bytes());
    file.extend(1u16.to_le_bytes());
    file.extend(24_000u32.to_le_bytes());
    file.extend(48_000u32.to_le_bytes());
    file.extend(2u16.to_le_bytes());
    file.extend(16u16.to_le_bytes());
    file.extend(b"data");
    file.extend((data.len() as u32).to_le_bytes());
    file.extend(&data);
    let dir = tempfile::tempdir().unwrap();
    let path = dir.path().join("a.wav");
    std::fs::write(&path, file).unwrap();
    let sound = SoundReader::open(path.to_string_lossy().into_owned()).unwrap();
    assert_eq!(sound.sample_rate().unwrap(), 24_000);
    assert_eq!(rest(&sound), samples);
}

#[test]
fn what_is_no_recording_is_refused() {
    let dir = tempfile::tempdir().unwrap();
    let path = dir.path().join("a.m4a");
    std::fs::write(&path, b"not a sound at all").unwrap();
    assert!(SoundReader::open(path.to_string_lossy().into_owned()).is_err());
    assert!(SoundReader::open("/nowhere/at/all".into()).is_err());
}
