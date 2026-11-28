# PulseChat

**PulseChat** is a guest-mode real-time Android messaging application built with **Kotlin** and **Jetpack Compose (Material 3)**, backed by **Firebase Realtime Database** for live chat rooms/typing/presence and **Firebase Cloud Messaging (FCM)** for push notifications.

---

## Features

- **Instant Guest Mode (No Account Login Required)**: Open the app, enter your preferred display name (2–30 characters), pick an avatar badge color, and start chatting right away. Your guest profile (`guestId`, display name, and avatar color) persists locally via Jetpack DataStore and can be edited or reset anytime in **Settings**.
- **Real-Time Chat (`Firebase Realtime Database`)**:
  - Live-synced chat rooms (`rooms/{roomId}`), message streams (`messages/{roomId}`), typing indicators (`typing/{roomId}/{guestId}`), and online user presence (`presence/{guestId}`).
  - Create new chat rooms with custom icons and descriptions.
  - Adaptive List-Detail layout for tablets/foldables (`>= 720dp`) and single-pane navigation with `BackHandler` on phones.
- **Push Notifications (`Firebase Cloud Messaging`)**:
  - Runtime `POST_NOTIFICATIONS` permission flow (Android 13+).
  - High-priority `NotificationChannel` (`pulsechat_messages`) with deep-link tap navigation straight into the target chat room.
  - Per-room FCM topic subscription toggle (`room_<roomId>`) and copyable FCM device token inside **Settings**.

---

## Tech Stack

- **Language & UI**: Kotlin, Jetpack Compose, Material Design 3, Adaptive `BoxWithConstraints`
- **Architecture**: MVVM + Repository pattern (`ViewModel`, `StateFlow`, `collectAsStateWithLifecycle`)
- **Backend & Messaging**:
  - Firebase Realtime Database (real-time chat rooms, messages, typing state, online presence, and guest FCM tokens)
  - Firebase Cloud Messaging (`PulseMessagingService`)
- **Local Persistence**: Jetpack DataStore (`AppPreferences`)

---

## Firebase Console Setup

Firebase configuration and API key (`app/google-services.json`) are already configured for project `gen-lang-client-0202924361` (no Gemini API key or Google Sign-In setup is required). To enable Realtime Database and test server-triggered push notifications:

1. **Enable Realtime Database (Guest Mode Rules)**:
   - Open [Firebase Console](https://console.firebase.google.com/project/gen-lang-client-0202924361/database) → **Build** → **Realtime Database** → **Create Database**.
   - Paste the guest-mode validation rules from [`database.rules.json`](./database.rules.json) into the **Rules** tab and publish.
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
1. Verifies guest-mode configuration (`app/google-services.json` present, no Google Sign-In or anonymous-auth code).
2. Configures Android SDK (`platforms;android-36.1`, `build-tools;36.0.0`, licenses) and installs Gradle `9.3.1` with JDK 21.
3. Restores `debug.keystore` from `debug.keystore.base64` (or `DEBUG_KEYSTORE_BASE64` secret), compiles tests, and runs `:app:assembleDebug`.
4. Uploads `PulseChat-debug.apk` as a workflow artifact and publishes it to **GitHub Releases** on pushes to `main` / `master`, `v*` tags, or manual `workflow_dispatch`.

> If the Release upload step returns a `403` permission error on a new GitHub repository, open **Settings → Actions → General → Workflow permissions**, select **Read and write permissions**, and re-run the workflow.
