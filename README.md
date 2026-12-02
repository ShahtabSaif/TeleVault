# TeleVault

[![Latest Release](https://img.shields.io/github/v/release/ShahtabSaif/TeleVault?label=Download%20APK&color=2ea44f)](https://github.com/ShahtabSaif/TeleVault/releases/latest)
![Platform](https://img.shields.io/badge/Platform-Android%207.0%2B-blue)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF)

**Minimalist cloud storage for Android, powered by your own Telegram Saved Messages.**

TeleVault turns your Telegram *Saved Messages* into a file manager. Your files live in Telegram (up to 2 GB each, with no storage fee). TeleVault adds the organisation layer on top: folders, tags, stars, trash, search, categories and previews. That metadata is kept in Cloud Firestore and tied to your Google account.

> Files never pass through a TeleVault server. The app talks to Telegram directly from your device using TDLib. Only file *metadata* (name, size, tags, folder, Telegram message ID) is stored in Firestore.

## Download

You can install the latest prebuilt Android APK directly from the [GitHub Releases](https://github.com/ShahtabSaif/TeleVault/releases/latest) page:

1. Open the [**Latest Release**](https://github.com/ShahtabSaif/TeleVault/releases/latest) page and download the `.apk` file under **Assets**.
2. Open the downloaded file on your Android device (Android 7.0 / API 24 or higher) and allow **Install from unknown sources** if prompted.
3. Launch **TeleVault** and sign in with your Google account (or explore **Demo mode** right away).
4. Go to **Settings** and enter your personal Telegram **API ID**, **API hash** (from [my.telegram.org](https://my.telegram.org)), and phone number to link your Saved Messages.

*(Want to compile it yourself? Follow the [Build from source](#build-from-source) instructions below.)*

## Features

- **Telegram as the storage backend**: upload, download and delete files in your Saved Messages
- **Sync**: import files already in Saved Messages into your vault
- **Folders, tags, stars and trash**: restore or permanently delete, with bulk select, move and tag
- **Smart categories**: Documents, Images, Videos, Audio, Archives (auto-detected from MIME type and extension)
- **Home dashboard**: storage usage, quick shortcuts, recent files and per-category stats
- **Grid and list views**, with sorting by date, name or size
- **In-app preview** drawer for supported file types
- **Google Sign-In** through Firebase Auth and Android Credential Manager
- **Light and dark theme**
- **Demo mode** with sample files, so you can try the app before connecting Telegram

## Tech stack

| Area | Technology |
| --- | --- |
| Language / UI | Kotlin, Jetpack Compose, Material 3 |
| Architecture | MVVM (`ViewModel` + repository + `StateFlow`) |
| Telegram | [TDLib](https://core.telegram.org/tdlib) via `tdl-coroutines` |
| Auth | Firebase Authentication, Google Sign-In (Credential Manager) |
| Database | Cloud Firestore, with locked-down security rules |
| Local settings | Jetpack DataStore |
| Images | Coil |
| Min / target SDK | 24 / 36 |

## Project structure

```
app/src/main/java/com/example/
├── auth/        Google / Firebase sign-in
├── data/        Telegram client, Firestore repository, settings store, demo data
├── model/       Data models (VaultFile, VaultFolder, auth steps, ...)
├── ui/          Compose screens: dashboard, file workspace, sidebar, settings, preview
├── util/        File staging and formatting helpers
└── viewmodel/   VaultViewModel
firestore.rules        Firestore security rules
firestore.test.js      Rules unit tests (Firebase emulator)
```

## Build from source

### Prerequisites

- Android Studio (recent stable) and JDK 11+
- A Firebase project
- A Telegram API ID and API hash from <https://my.telegram.org> → *API development tools*

### 1. Clone

```bash
git clone https://github.com/ShahtabSaif/TeleVault.git
cd TeleVault
```

### 2. Firebase

1. Create a Firebase project and add an Android app. Use your own package name, and change `applicationId` in `app/build.gradle.kts` to match.
2. Enable **Authentication → Google** and **Firestore**.
3. Download `google-services.json` into `app/`. The file is gitignored; see `app/google-services.json.example` for the shape.
4. Deploy the security rules:
   ```bash
   firebase deploy --only firestore:rules
   ```
   Update the database name in `firebase.json` if you use something other than the default.
5. In Google Cloud Console → Credentials, **restrict your API key** to your Android package name and SHA-1 fingerprint.

### 3. Signing key

The debug build expects a keystore at the project root (gitignored). Create one:

```bash
keytool -genkey -v -keystore debug.keystore -storepass android \
  -alias androiddebugkey -keypass android -keyalg RSA -keysize 2048 -validity 10000
```

Release builds read `KEYSTORE_PATH`, `STORE_PASSWORD` and `KEY_PASSWORD` from the environment.

### 4. Build and run

Open the project in Android Studio and run the `app` configuration, or from the command line:

```bash
./gradlew assembleDebug
```

### 5. Connect Telegram

1. Launch the app and sign in with Google.
2. Open **Settings** and enter your Telegram **API ID**, **API hash** and **phone number**.
3. Enter the login code Telegram sends you, plus your 2FA password if you have one.
4. Tap **Sync** to import existing Saved Messages files, or start uploading.

Until you sign in to Telegram, the app runs in **Demo mode** with sample data.

## Security and privacy

- Firestore rules deny everything by default. Each user can only read or write documents under `users/{their-uid}/…`, and writes are validated for shape, types and size limits.
- Rules are covered by tests:
  ```bash
  npm install @firebase/rules-unit-testing firebase-tools
  npx firebase emulators:exec --only firestore "node --test firestore.test.js"
  ```
- Your Telegram API credentials and session stay on your device.
- Never commit `google-services.json`, keystores or `.env` files. They are already in `.gitignore`.

## Limitations

- Telegram caps single-file uploads at **2 GB**.
- Your files are only as safe as your Telegram account. Enable 2FA there.
- Deleting a file in TeleVault also deletes the message from Saved Messages.

## Contributing

Issues and pull requests are welcome. Please open an issue first for larger changes.

## Disclaimer

TeleVault is an independent project and is not affiliated with or endorsed by Telegram.
