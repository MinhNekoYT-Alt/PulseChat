# PulseChat

**PulseChat** is a real-time Android messaging application built with **Kotlin** and **Jetpack Compose (Material 3)**, featuring **Google Sign-In**, post-login chat nickname & avatar customization, **Firebase Realtime Database** chat rooms/typing/presence, and **Firebase Cloud Messaging (FCM)** push notifications.

---

## Features

- **Google Sign-In (`CredentialManager`)**: One-tap silent sign-in on startup and interactive Google Sign-In via `GetSignInWithGoogleOption` backed by Firebase Authentication.
- **Post-Login Display Name & Avatar Setup**: Immediately after signing in with Google, users enter their preferred chat display name (2–30 characters) and pick an avatar badge color before entering the chat rooms.
- **Real-Time Chat (`Firebase Realtime Database`)**:
  - Live-synced chat rooms (`rooms/{roomId}`), message streams (`messages/{roomId}`), typing indicators (`typing/{roomId}/{uid}`), and online user presence (`presence/{uid}`).
  - Create new chat rooms with custom icons and descriptions.
  - Adaptive List-Detail layout for tablets/foldables (`>= 720dp`) and single-pane navigation with `BackHandler` on phones.
- **Push Notifications (`Firebase Cloud Messaging`)**:
  - Runtime `POST_NOTIFICATIONS` permission flow (Android 13+).
  - High-priority `NotificationChannel` (`pulsechat_messages`) with deep-link tap navigation straight into the target chat room.
  - Per-room FCM topic subscription toggle (`room_<roomId>`) and copyable FCM device token inside **Settings**.

---

## Tech Stack

- **Language & UI**: Kotlin, Jetpack Compose, Material Design 3, Navigation / Adaptive `BoxWithConstraints`
- **Architecture**: MVVM + Repository pattern (`ViewModel`, `StateFlow`, `collectAsStateWithLifecycle`)
- **Backend & Auth**:
  - Firebase Authentication + Jetpack Credential Manager (`GetSignInWithGoogleOption`)
  - Cloud Firestore (named enterprise database for `/users/{userId}` profile & FCM token metadata, secured by `firestore.rules`)
  - Firebase Realtime Database (real-time chat rooms, messages, typing state, and online presence)
  - Firebase Cloud Messaging (`PulseMessagingService`)
- **Local Preferences**: Jetpack DataStore (`AppPreferences`)

---

## Firebase Console Setup

Google Sign-In, Firebase API key (`app/google-services.json`), and Cloud Firestore security rules (`firestore.rules`) are already configured for project `gen-lang-client-0202924361` (no Gemini API key is required). To enable Realtime Database and test server-triggered push notifications:

1. **Enable Realtime Database**:
   - Open [Firebase Console](https://console.firebase.google.com/project/gen-lang-client-0202924361/database) → **Build** → **Realtime Database** → **Create Database**.
   - Paste the rules from [`database.rules.json`](./database.rules.json) into the **Rules** tab and publish.
   - If your Realtime Database uses a regional URL (e.g., `https://<project>-default-rtdb.asia-southeast1.firebasedatabase.app`), open **Settings** inside PulseChat and paste your URL.
2. **Test / Send Push Notifications (FCM)**:
   - Open **Settings** inside PulseChat and copy your **FCM Device Token**.
   - Go to **Firebase Console → Messaging → New campaign → Notification → Send test message** and paste the token, or trigger FCM messages from a Cloud Function listening to `/messages/{roomId}/{messageId}`.

---

## Building Locally

> Note: This repository uses Gradle `9.3.1` directly (without `gradlew`).

```bash
gradle :app:lintDebug
gradle :app:assembleDebug
```

The generated APK is located at:
`app/build/outputs/apk/debug/app-debug.apk`

---

## CI/CD: Automated APK Build & GitHub Release

The workflow [`.github/workflows/build-and-release-apk.yml`](./.github/workflows/build-and-release-apk.yml) automatically:
1. Configures Android SDK (`platforms;android-36.1`, `build-tools;36.0.0`, licenses) and installs Gradle `9.3.1` with JDK 21.
2. Restores `debug.keystore` from `debug.keystore.base64` (or `DEBUG_KEYSTORE_BASE64` secret) so the CI APK matches the SHA-1 registered in `app/google-services.json`, then compiles tests and runs `:app:assembleDebug`.
3. Uploads `PulseChat-debug.apk` as a workflow artifact and publishes it to **GitHub Releases** on pushes to `main` / `master`, `v*` tags, or manual `workflow_dispatch`.

> If the Release upload step returns a `403` permission error on a new GitHub repository, open **Settings → Actions → General → Workflow permissions**, select **Read and write permissions**, and re-run the workflow.

