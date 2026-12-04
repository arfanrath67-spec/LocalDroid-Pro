//! Android JNI feasibility bridge for the isolated OPAQUE proof of concept.
//! This deliberately exposes only a boolean self-test. It does not expose keys,
//! accept user PINs, establish peer sessions, or connect to any transport.

use jni::objects::JClass;
use jni::sys::{jboolean, JNI_FALSE, JNI_TRUE};
use jni::JNIEnv;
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

fn self_test() -> Result<bool, Box<dyn std::error::Error>> {
    let identity = b"localdroid-android-jni-self-test";
    let test_password = b"test-only-not-a-user-pin";
    let mut server_rng = OsRng;
    let setup = ServerSetup::<LocalDroidSuite>::new(&mut server_rng);
    let mut client_rng = OsRng;

    let registration = ClientRegistration::<LocalDroidSuite>::start(&mut client_rng, test_password)?;
    let response = ServerRegistration::<LocalDroidSuite>::start(
        &setup, registration.message, identity,
    )?;
    let finish = registration.state.finish(
        &mut client_rng, test_password, response.message,
        ClientRegistrationFinishParameters::default(),
    )?;
    let password_file = ServerRegistration::<LocalDroidSuite>::finish(finish.message);

    let login = ClientLogin::<LocalDroidSuite>::start(&mut client_rng, test_password)?;
    let server = ServerLogin::start(
        &mut server_rng, &setup, Some(password_file), login.message, identity,
        ServerLoginParameters::default(),
    )?;
    let client_finish = login.state.finish(
        &mut client_rng, test_password, server.message,
        ClientLoginFinishParameters::default(),
    )?;
    let server_finish = server.state.finish(
        client_finish.message, ServerLoginParameters::default(),
    )?;
    Ok(client_finish.session_key == server_finish.session_key)
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_id_localdroid_pro_security_OpaqueBridge_nativeOpaqueSelfTest(
    _env: JNIEnv,
    _class: JClass,
) -> jboolean {
    match std::panic::catch_unwind(self_test) {
        Ok(Ok(true)) => JNI_TRUE,
        _ => JNI_FALSE,
    }
}
