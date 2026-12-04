# LocalDroid OPAQUE proof of concept

This isolated Rust crate pins `opaque-ke = 4.0.1` and exercises an in-memory OPAQUE registration/login exchange with Argon2 and Ristretto255. It checks that both sides derive the same session key and that a wrong PIN does not complete login.

## Important limitations

- This is a library/API feasibility test only. It is not integrated with the Android app, JNI, sockets, file transfer, or media capture.
- The test uses an in-memory registration flow to exercise the API. It is not the intended one-time pairing protocol or persistent peer identity design.
- It does not define authenticated application framing, transcript/purpose binding, AEAD record encryption, replay protection, downgrade protection, rate limiting, or device approval.
- A six-digit PIN still has low entropy. A real design must follow the selected PAKE protocol's security requirements and threat model.
- Do not use this crate as production security code or send real files/media through it.

Run with Rust 1.85+:

```sh
cargo test --locked
```

The exact dependency is pinned in Cargo.toml; commit Cargo.lock after generating it with the supported toolchain. Android NDK/JNI compatibility is a separate gate.
