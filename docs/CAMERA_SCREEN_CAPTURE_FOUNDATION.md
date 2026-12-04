# Camera and screen capture foundation

This branch adds device-local capture consent foundations only.

- Camera preview uses CameraX and requests Android CAMERA permission at runtime.
- Screen capture uses the Android MediaProjection system consent dialog.
- An ongoing foreground-service notification displays while screen capture is active and includes a Stop action.
- Captured frames are immediately closed; no image/video is stored or transmitted.
- This is not remote camera or remote screen sharing yet. There is no network streaming, peer session, PAKE integration, authenticated encryption, or remote viewer.
- Keep Android consent dialogs and the ongoing indicator. A new MediaProjection consent is required for every capture session.
