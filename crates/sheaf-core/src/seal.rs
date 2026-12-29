// SPDX-License-Identifier: GPL-3.0-or-later
//! The key that comes of a password somebody can remember.

use argon2::{Algorithm, Argon2, Params, Version};

/// The 32-byte key [password] gives with [salt], by Argon2id. The costs come from a file on somebody's server, so what
/// would keep this device busy for ever, or fill its memory, gives none.
#[uniffi::export]
pub fn password_key(
    password: String,
    salt: Vec<u8>,
    memory_kib: u32,
    rounds: u32,
) -> Option<Vec<u8>> {
    if !(8 * 1024..=256 * 1024).contains(&memory_kib) || !(1..=16).contains(&rounds) {
        return None;
    }
    let params = Params::new(memory_kib, rounds, 1, Some(32)).ok()?;
    let mut key = vec![0; 32];
    Argon2::new(Algorithm::Argon2id, Version::V0x13, params)
        .hash_password_into(password.as_bytes(), &salt, &mut key)
        .ok()?;
    Some(key)
}

#[cfg(test)]
mod tests {
    use super::password_key;

    #[test]
    fn the_same_password_gives_the_same_key_and_no_other() {
        let key = |password: &str, salt: u8| {
            password_key(password.into(), vec![salt; 16], 8 * 1024, 1).unwrap()
        };
        assert_eq!(key("a", 1), key("a", 1));
        assert_ne!(key("a", 1), key("b", 1));
        assert_ne!(key("a", 1), key("a", 2));
    }

    #[test]
    fn costs_from_a_stranger_are_bounded() {
        assert!(password_key("a".into(), vec![1; 16], u32::MAX, 1).is_none());
        assert!(password_key("a".into(), vec![1; 16], 8 * 1024, 1000).is_none());
        assert!(password_key("a".into(), vec![], 8 * 1024, 1).is_none());
    }
}
