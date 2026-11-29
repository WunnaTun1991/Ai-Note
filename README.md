# AI Note – Smart Myanmar Note & Calculator

**AI Note** is a complete Android application built with Kotlin, Jetpack Compose, Material 3, Room, and Firebase (Authentication, Cloud Firestore, App Check, and Firebase AI Logic) designed primarily for **Myanmar (Burmese) Unicode** users with **English** secondary language support.

## Core Capabilities

1. **Myanmar-First Bilingual UI & Material 3 Design**
   - Full Myanmar (Burmese) Unicode interface powered by bundled `Noto Sans Myanmar`, `Plus Jakarta Sans`, and `JetBrains Mono` typography.
   - Instant runtime toggle between **မြန်မာ (Burmese)** and **English**.
   - Light, Dark, and System themes with adaptive layouts (`NavigationBar` on phones, `NavigationRail` on tablets/foldables).

2. **Google Account Integration & Offline-First Cloud Sync**
   - Sign in with Google via Jetpack **Credential Manager** (`GetSignInWithGoogleOption`) + Firebase Auth.
   - Offline-first **Room** local database (`AiNoteDatabase`) paired with **Cloud Firestore** real-time snapshot listeners and **WorkManager** (`SyncWorker`) automatic background synchronization.
   - Deterministic UUID document keys prevent duplicate notes; conflict resolution ensures newer updates are never overwritten by older backups.
   - Automatic cloud restore upon fresh install / sign-in on a new device, plus manual **Backup Now** and **Restore Now** actions on the Backup Dashboard.
   - Zero-trust `firestore.rules` restricting every collection (`/users/{userId}/notes`, `noteVersions`, `deletionLogs`, `folders`, `meta`) strictly to the authenticated owner (`request.auth.uid == userId`).

3. **Smart Myanmar Note & Safe Automatic Calculator (`SmartCalculatorEngine`)**
   - Pure-Kotlin `BigDecimal` recursive-descent expression parser (never uses `eval()`).
   - Supports `+`, `-`, `*` / `×`, `/` / `÷`, parentheses `( )`, decimal numbers, and Myanmar Unicode numerals (`၀-၉`).
   - Automatically ignores calendar dates and day/entry tags (`29D➡️`, `30D➡️`, `1D➡️`) as well as numbers embedded in labels/names:
     - `ဟိန်းဇာနည် 29D➡️1000+1000` → `2,000`
     - `ဟိန်းဇာနည် 29D➡️1000+30D➡️1000+1D➡️2000` → `4,000`
   - Safely skips incomplete expressions while typing, preserves original writing, supports live preview, one-tap `= result` insertion, and Undo/Redo history.

4. **Trash, Version History & Recovery System**
   - Every deleted note moves to **Trash** with its original content, formatting, timestamps, and calculation metadata preserved.
   - **Recover All**, individual note restore, and explicit-confirmation permanent deletion.
   - Automatic edit **Version History** snapshots (`NoteVersionEntity`), single-line deleted text recovery (`LineDiffHelper`), and a synced **Deletion & Recovery Log** (`DeletionLogEntity`).

5. **Productivity, Export, Security & AI Tools**
   - Folders/categories, Pin, Favorite, color coding, tags, sorting (Modified, Created, Title).
   - Checklists, bullet points, auto date/time & day-tag insertion, voice-to-text (`RecognizerIntent` in `my-MM` / `en-US`), Photo Picker attachments, SAF document attachments, and scheduled reminders (`WorkManager` + notifications).
   - Export notes to **TXT**, **PDF** (with Myanmar Unicode rendering), and **CSV** (UTF-8 BOM), plus quick Share/Copy.
   - **App Lock** with salted SHA-256 PIN and **BiometricPrompt** (fingerprint/face unlock).
   - Optional **Firebase AI Logic** (`gemini-3.8-flash` via App Check) for Note Summarization, Myanmar/English Proofreading, Smart Categorization, and AI Smart Search.

## Project Structure

- `app/src/main/java/com/example/MainActivity.kt` – App Check initialization, Credential Manager auth gate, App Lock gate, theme/locale root.
- `app/src/main/java/com/example/calc/SmartCalculatorEngine.kt` – Safe `BigDecimal` arithmetic & Myanmar day-label parser + `LineDiffHelper`.
- `app/src/main/java/com/example/data/local/` – Room database, entities, DAOs, and DataStore preferences.
- `app/src/main/java/com/example/data/remote/` – Google Auth manager, Firestore sync data source, and Firebase AI Logic repository.
- `app/src/main/java/com/example/data/repo/NoteRepository.kt` – Offline-first sync coordinator, version snapshots, and recovery logic.
- `app/src/main/java/com/example/ui/screens/` – All Jetpack Compose Material 3 screens & adaptive navigation shell.
- `firestore.rules` & `firestore.test.js` – Zero-trust security rules and emulator verification suite.

## Building & Testing

### Run Unit & Robolectric Tests
```bash
gradle :app:testDebugUnitTest
```

### Run Firestore Security Rules Tests (with Emulator)
```bash
firebase emulators:exec --only firestore "node --test firestore.test.js"
```

### Build Debug APK
```bash
gradle :app:assembleDebug
```
Output APK: `app/build/outputs/apk/debug/app-debug.apk`

### Build Release APK
Configure `KEYSTORE_PATH`, `STORE_PASSWORD`, and `KEY_PASSWORD` environment variables (with key alias `upload`), then run:
```bash
gradle :app:assembleRelease
```
