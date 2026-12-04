# LocalDroid Pro

Early Android local-network assistance MVP.

## Current milestone
This milestone is a local Wi-Fi file-transfer prototype. It does **not** yet provide remote camera streaming, live screen sharing, remote touch control, or unattended/background operation. Remote media is blocked until an authenticated encrypted channel and explicit per-session owner consent are implemented. See [the remote media security plan](docs/REMOTE_MEDIA_SECURITY_PLAN.md).

## Build APK from a phone
1. Open the **Actions** tab in this repository.
2. Select **Build Android debug APK** and tap **Run workflow**, or push a commit to `main`.
3. Wait for the workflow to finish.
4. Open the successful run and download the `LocalDroid-Pro-debug` artifact.
5. Extract the ZIP and install `app-debug.apk` on an Android phone.

The workflow compiles the Android project in GitHub's cloud runner. A successful build is not proof of compatibility with every phone; test on the intended devices.

## Security status (current prototype)

- Pairing code expires after 5 minutes and is accepted for one upload only; start the receiver again for another transfer.
- Failed pairing attempts are rate-limited per peer address; upload size is capped at 100 MB and incomplete temporary files are removed.
- The receiver still uses plain HTTP on the local network. Pairing codes and file contents are not encrypted in transit. Do not use this prototype for confidential or sensitive files, and use only on a trusted private Wi-Fi/hotspot network.
- The planned end-to-end encrypted file-transfer upgrade, PAKE evaluation, protocol requirements, and test gates are documented in [the file-transfer security plan](docs/FILE_TRANSFER_SECURITY_PLAN.md). This is a plan, not an implemented security feature.
- This is not a security-certified product. Authenticated peer identity, secure key lifecycle, replay protection, and independent security review remain necessary before claiming high security.
