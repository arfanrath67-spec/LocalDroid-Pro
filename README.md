# LocalDroid Pro

Early Android local-network assistance MVP.

## Current milestone
This first milestone is a local Wi-Fi file-transfer prototype. It does **not** yet provide live screen sharing, remote touch control, or unattended/background operation. Those require explicit owner consent and additional implementation/testing.

## Build APK from a phone
1. Open the **Actions** tab in this repository.
2. Select **Build Android debug APK** and tap **Run workflow**, or push a commit to `main`.
3. Wait for the workflow to finish.
4. Open the successful run and download the `LocalDroid-Pro-debug` artifact.
5. Extract the ZIP and install `app-debug.apk` on an Android phone.

The workflow compiles the Android project in GitHub's cloud runner. A successful build is not proof of compatibility with every phone; test on the intended devices.
