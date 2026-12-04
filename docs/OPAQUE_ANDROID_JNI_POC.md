# OPAQUE Android JNI feasibility bridge

This change adds a Rust `cdylib` using the pinned `opaque-ke = 4.0.1` crate and a Kotlin JNI declaration. CI attempts cross-compilation for Android arm64-v8a and x86_64.

## Strict scope

- The JNI entry point runs a synthetic, in-memory OPAQUE self-test and returns only a boolean.
- The password is a test-only constant; no real pairing PIN or user data is accepted.
- No session key is exported to Kotlin or Java.
- CI stages arm64-v8a and x86_64 shared libraries into `app/src/main/jniLibs`; Gradle packages them into the debug APK.
- The app loads the native library and exposes a local-only button to run the self-test. The APK still needs a successful CI build and physical-device verification.
- There is no network, peer discovery, identity enrollment, transcript/purpose binding, key schedule, AEAD integration, owner approval, camera, or screen streaming.

This is deliberately a feasibility seam, not a connected pairing channel. Do not change it into a real PIN or session-key API until a reviewed OPAQUE protocol profile, persistent credential lifecycle, authenticated transcript binding, key confirmation, and device approval are specified and tested. JNI ABI compatibility and execution on physical Android devices remain unverified until device testing.
