# File-transfer security upgrade plan

## Current security status

The current Android file-transfer prototype is functional, but it is **not safe for confidential files**. The sender and receiver use plain HTTP on the local network. The six-digit PIN is sent in an HTTP header, and file bytes are transmitted without transport encryption. Local Wi-Fi or hotspot access is not equivalent to peer authentication.

Existing protections in `MainActivity.kt` include a five-minute PIN lifetime, one-use PIN state, per-peer failed-attempt throttling, local-subnet checks, request-header limits, a 100 MiB upload cap, filename sanitization, and temporary-file cleanup. These controls reduce some abuse cases but do not provide confidentiality or cryptographic peer identity.

## Required security properties

Before calling file transfer secure, the implementation must provide:

1. **Mutual peer authentication:** both phones prove possession of the same one-time pairing secret through a vetted PAKE; neither side sends the PIN itself.
2. **Fresh session keys:** derive new session keys for every pairing. Never reuse keys across sessions or devices.
3. **Authenticated encryption:** encrypt and authenticate every application record with a standard AEAD construction and unique nonces.
4. **Transcript binding:** authenticate protocol version, both peer identities, roles (sender/receiver), purpose (`file-transfer`), negotiated algorithms, and fresh nonces.
5. **Replay and downgrade protection:** reject duplicated, reordered, stale, malformed, or downgraded records; fail closed.
6. **Safe file handling:** retain size limits, sanitized names, temporary writes, atomic promotion where supported, and cleanup on failure.
7. **Abuse resistance:** bounded concurrent sessions, rate limits, short pairing expiry, and clear session cancellation.
8. **No insecure fallback:** never retry or silently downgrade to the current plain-HTTP upload after secure negotiation fails.

## Candidate PAKE integration

Evaluate the upstream Rust project `facebook/opaque-ke` at an exact stable release. It implements OPAQUE (RFC 9807), but it does not provide a first-party Android Kotlin API. A Rust/NDK/JNI integration is therefore a separate engineering and security boundary, not a drop-in dependency.

Before adoption:
- Pin the exact crate version, source revision, Cargo.lock, feature set, and transitive dependencies.
- Review license, upstream maintenance, security advisories, release provenance, supported Rust toolchain, and Android ABI build reproducibility.
- Confirm RFC 9807 test vectors and upstream tests run in CI.
- Review the exact cryptographic suite and key-exchange configuration; do not enable experimental or prerelease features for production.
- Define the PAKE server/client roles and safe provisioning for a one-time pairing. Do not turn the PIN into a raw AES key, TLS key, hash, or bearer token.
- Review JNI memory ownership, error handling, zeroization limits, and logging so secrets never enter logs or crash reports.
- Require independent review of the Android integration before claiming production security.

OPAQUE is a candidate for a proof of concept, **not yet an approved production dependency**. If the NDK integration cannot be maintained and reviewed, stop and evaluate a maintained, interoperable alternative rather than implementing PAKE primitives manually.

## Proposed protocol flow

1. Receiver creates a short-lived pairing offer and displays a random six-digit PIN.
2. Sender enters the PIN; both sides execute the selected PAKE protocol over a bounded handshake framing.
3. Both sides verify key confirmation over the complete transcript, including peer roles, identities, protocol version, purpose, and fresh nonces.
4. Derive independent sender-to-receiver and receiver-to-sender AEAD keys with a standard KDF.
5. Transfer file metadata and bytes only inside authenticated encrypted records. Use sequence numbers and unique nonces; reject replay and invalid tags.
6. Receiver writes decrypted plaintext only to a private temporary file, enforces the maximum size while streaming, then atomically moves it into the received-files directory only after final authentication and length checks succeed.
7. On success, failure, timeout, cancellation, process death, or network loss, close sockets and erase in-memory session material as far as the platform permits. Delete partial files.
8. Expire and consume the pairing offer. Require a fresh pairing for another transfer session.

## Test gates

### Cryptographic and protocol tests
- Correct PIN succeeds and both peers derive matching session keys.
- Wrong PIN fails without revealing which side or transcript element differed.
- Replay of a prior handshake or data record is rejected.
- Modified, truncated, reordered, duplicated, or oversized records are rejected.
- Peer role, identity, purpose, protocol-version, and algorithm downgrade mismatches fail.
- Expired and already-consumed offers fail.
- Concurrent pairing attempts cannot consume or race the same offer incorrectly.
- No plaintext file bytes or PIN appear in logs.

### Android and file tests
- Two physical Android devices on a private Wi-Fi network and on a hotspot.
- Wi-Fi loss, app backgrounding, process death, and receiver stop during transfer.
- Empty, maximum-size, oversized, and interrupted files.
- Storage full, duplicate filenames, Unicode filenames, and malicious path-like names.
- Verify partial files are removed and incomplete files are never presented as successful transfers.

### Release gate
- CI builds debug and release variants reproducibly with dependency verification.
- Static analysis and dependency vulnerability review pass.
- Independent review covers the PAKE/JNI boundary and record protocol.
- User-facing documentation accurately states remaining limitations.
- Do not label the feature secure or use it for confidential data until all gates pass.

## Relationship to remote camera and screen sharing

Remote camera and screen-sharing traffic must use the same authenticated encrypted channel, with a distinct session purpose and capability authorization. Do not add camera frames, screen frames, microphone audio, or control messages to the legacy HTTP endpoint. Per-session target-owner approval and Android system permissions remain mandatory.
