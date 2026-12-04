# Remote camera and screen-sharing security plan

## Current status

Remote camera streaming and remote screen sharing are **not implemented**. The current receiver in `MainActivity` is plain HTTP and is designed for file upload only. Do not send camera frames, screen frames, microphone audio, or control messages over that transport.

## Security gate before media transport

The project requires a reviewed, interoperable authenticated key-establishment protocol before remote media can be enabled.

- A six-digit pairing PIN is a low-entropy secret. It must never be used directly as an AES key, TLS key, password hash, or bearer token.
- Use a maintained implementation of a published PAKE protocol (evaluate SPAKE2+ / RFC 9383 or OPAQUE / RFC 9807) rather than implementing elliptic-curve or PAKE primitives in app code.
- Verify the implementation's provenance, supported Android/JVM versions, test vectors, constant-time behavior where applicable, maintenance status, and independent security review before selecting it.
- Bind both peer identities, protocol version, session purpose (camera vs screen), and fresh nonces into authenticated key confirmation.
- Derive independent directional encryption keys with a standard KDF. Use an AEAD construction with unique nonces; reject replayed or out-of-order control messages.
- Rate-limit PIN attempts and expire pending sessions. Never fall back to cleartext if secure negotiation fails.
- Keep media unavailable until the secure channel has passed interoperability and negative tests on two physical Android devices.

## Owner-consent state machine

1. The requesting phone asks for one explicit purpose: camera or screen.
2. The target phone shows the requesting device and requested capability.
3. The target owner must tap Allow for that session or Deny. No remembered approval and no unattended access.
4. Camera access additionally requires Android's runtime camera permission. Show a persistent in-app active state and an obvious Stop action.
5. Screen capture additionally requires the Android system MediaProjection consent UI for every session. Run capture only in a foreground service of type `mediaProjection`, with an ongoing notification and Stop action.
6. Deny, Stop, process death, network loss, screen lock, or Android projection revocation must terminate the session and release camera/projection resources and session keys.

## Implementation milestones

- [ ] Select and review a maintained PAKE implementation; document version, license, test vectors, and threat model.
- [ ] Implement encrypted peer handshake and key confirmation; add replay, downgrade, wrong-PIN, timeout, and malformed-message tests.
- [ ] Add one-time per-session owner approval bound to the authenticated peer and requested capability.
- [ ] Add CameraX capture behind runtime permission and the approved session state.
- [ ] Add MediaProjection capture behind the system consent UI and foreground-service lifecycle.
- [ ] Add encrypted media framing, backpressure, bounded buffers, and immediate stop/revocation.
- [ ] Test on two physical Android devices and inspect failure/cleanup behavior before publishing an APK.

## Platform references

- RFC 9383, SPAKE2+: https://www.rfc-editor.org/rfc/rfc9383
- RFC 9807, OPAQUE: https://www.rfc-editor.org/rfc/rfc9807
- Android MediaProjection API: https://developer.android.com/reference/android/media/projection/MediaProjectionManager
- Android foreground-service mediaProjection type: https://developer.android.com/reference/android/content/pm/ServiceInfo#FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
