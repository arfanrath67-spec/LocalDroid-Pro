package id.localdroid.pro.security

/**
 * JNI boundary smoke-test only.
 *
 * The native library is not loaded by the app yet and this method is not used
 * for pairing. It returns only whether the embedded OPAQUE self-test succeeds;
 * it never returns a session key or accepts a user PIN.
 */
internal object OpaqueBridge {
    external fun nativeOpaqueSelfTest(): Boolean
}
