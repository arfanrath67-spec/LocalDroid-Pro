# Secure media channel foundation

## What this increment provides

- A bounded AES-256-GCM record codec for a session that has already completed authenticated key establishment.
- Separate send and receive keys and 4-byte nonce prefixes. Each record uses a 96-bit nonce (directional prefix + monotonically increasing 64-bit sequence number).
- Protocol version and sequence number are authenticated as additional data together with a 128-bit session identifier.
- Strict in-order receive sequencing rejects replayed and out-of-order records.
- A 1 MiB plaintext record limit and explicit close() key-buffer clearing.
- Unit tests cover peer-direction interoperability, replay rejection, tamper detection, and out-of-order rejection.

## Critical limitation

This is **not yet an operational peer-to-peer channel**. No socket, peer discovery, PAKE exchange, KDF integration, identity binding, or owner approval protocol is connected. The record layer must not be instantiated with a pairing PIN, a password hash, hard-coded keys, or random keys generated independently on each device.

The constructor inputs must come from a reviewed, interoperable PAKE and its authenticated key schedule. The two peers must derive matching opposite-direction keys and nonce prefixes from the same transcript, binding both peer identities, protocol version, capability (camera or screen), fresh nonces, and session identifier. A new PAKE session must produce fresh keys and prefixes. No cleartext fallback is permitted.

## Remaining security gates before sending media

1. Complete the pinned OPAQUE/PAKE Android NDK proof of concept and verify RFC 9807 vectors, dependency provenance, ABI support, and maintenance.
2. Define and test the transcript-bound KDF output layout and key confirmation between two physical devices.
3. Add authenticated peer identity, capability-specific target-side Allow/Deny, expiry, rate limits, and session teardown.
4. Add an authenticated transport (e.g. a reviewed TLS 1.3 socket profile or equivalent) and bind record framing to that transport/session design. Do not expose a listener until the authentication and approval state machine is complete.
5. Test wrong PIN, MITM, replay, downgrade, malformed records, timeout, network loss, Stop, screen lock, and projection revocation on two physical devices.

The existing plain-HTTP file-transfer feature remains file-transfer-only. Do not route camera, screen, audio, or control data through it.
