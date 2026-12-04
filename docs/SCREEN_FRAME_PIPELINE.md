# Screen frame processing foundation

This increment extends the device-local MediaProjection test with a bounded in-memory frame-processing stage.

## Behavior

- MediaProjection still requires the Android system consent dialog for each capture session.
- ImageReader frames are handled on a dedicated HandlerThread, not the main UI thread.
- The service uses acquireLatestImage() and processes at most 5 frames per second.
- ScreenFrameEncoder accepts RGBA_8888 frames, scales the longest edge to at most 1280 pixels, and encodes JPEG at quality 65.
- The encoded byte array is immediately zeroed and discarded. It is not written to disk, exposed to another app, or transmitted.
- The ongoing foreground notification and its Stop action remain required for the lifetime of capture.

## Not implemented

There is still no peer discovery, socket/WebRTC transport, remote viewing, camera streaming, remote approval UX, or authenticated encrypted media channel. Do not connect this byte array to a network sender until the reviewed PAKE/session-key design and authenticated AEAD transport are implemented and tested. A six-digit pairing PIN must not be used directly as an encryption key or bearer token.

## Device validation

Build the debug APK and test on physical Android 11+ devices. Verify consent denial stops capture, consent approval shows the ongoing notification, Stop ends capture, and background frame processing does not freeze the UI. Test Android 14+ separately because MediaProjection consent tokens are single-use and capture must not be restarted with a reused token.
