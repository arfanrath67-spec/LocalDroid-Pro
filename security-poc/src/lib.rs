//! Isolated OPAQUE interoperability proof of concept.
//!
//! This crate is deliberately not linked to the Android app or network transport.
//! It verifies the library's client/server login flow only. It is not production
//! pairing code and does not establish a complete LocalDroid security protocol.

use opaque_ke::{
    ClientLogin, ClientLoginFinishParameters, ClientRegistration,
    ClientRegistrationFinishParameters, CipherSuite, ServerLogin, ServerLoginParameters,
    ServerRegistration, ServerSetup,
};
use rand::rngs::OsRng;

struct LocalDroidSuite;

impl CipherSuite for LocalDroidSuite {
    type OprfCs = opaque_ke::Ristretto255;
    type KeyExchange = opaque_ke::TripleDh<opaque_ke::Ristretto255, sha2::Sha512>;
    type Ksf = opaque_ke::argon2::Argon2<'static>;
}

/// Runs a complete in-memory registration and login exchange for test purposes.
fn login_with_pins(registration_pin: &[u8], login_pin: &[u8]) -> Result<bool, Box<dyn std::error::Error>> {
    let identity = b"localdroid-pairing-session";
    let mut server_rng = OsRng;
    let server_setup = ServerSetup::<LocalDroidSuite>::new(&mut server_rng);

    // Registration creates a temporary password file for this isolated test.
    let mut client_rng = OsRng;
    let registration_start = ClientRegistration::<LocalDroidSuite>::start(&mut client_rng, registration_pin)?;
    let registration_response = ServerRegistration::<LocalDroidSuite>::start(
        &server_setup,
        registration_start.message,
        identity,
    )?;
    let registration_finish = registration_start.state.finish(
        &mut client_rng,
        registration_pin,
        registration_response.message,
        ClientRegistrationFinishParameters::default(),
    )?;
    let password_file = ServerRegistration::<LocalDroidSuite>::finish(registration_finish.message);

    // Login: the client and server independently derive the same session key.
    let login_start = ClientLogin::<LocalDroidSuite>::start(&mut client_rng, login_pin)?;
    let server_login = ServerLogin::start(
        &mut server_rng,
        &server_setup,
        Some(password_file),
        login_start.message,
        identity,
        ServerLoginParameters::default(),
    )?;
    let client_finish = match login_start.state.finish(
        &mut client_rng,
        login_pin,
        server_login.message,
        ClientLoginFinishParameters::default(),
    ) {
        Ok(result) => result,
        Err(_) => return Ok(false),
    };
    let server_finish = server_login.state.finish(
        client_finish.message,
        ServerLoginParameters::default(),
    )?;

    Ok(client_finish.session_key == server_finish.session_key)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn matching_pin_completes_mutual_key_exchange() {
        assert!(login_with_pins(b"482951", b"482951").expect("OPAQUE exchange should run"));
    }

    #[test]
    fn wrong_pin_does_not_complete_login() {
        assert!(!login_with_pins(b"482951", b"123456").expect("OPAQUE exchange should run"));
    }
}
