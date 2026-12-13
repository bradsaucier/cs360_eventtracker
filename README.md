# EventTracker

EventTracker is an Android app for logging upcoming events, keeping them tied to a local account, and optionally sending an SMS reminder when an event time arrives.

[![Android CI](https://github.com/bradsaucier/cs360_eventtracker/actions/workflows/android-ci.yml/badge.svg)](https://github.com/bradsaucier/cs360_eventtracker/actions/workflows/android-ci.yml)
[![CodeQL](https://github.com/bradsaucier/cs360_eventtracker/actions/workflows/codeql.yml/badge.svg)](https://github.com/bradsaucier/cs360_eventtracker/actions/workflows/codeql.yml)

## Features

- Create a local account.
- Add, edit, and delete events.
- Track event date, time, notes, reminder state, and SMS destination.
- Store data on-device with SQLite.
- Schedule inexact alarms for future reminders.
- Send SMS reminders only when permission is granted and the destination is valid.

## Database Enhancement

CS 499 Milestone Four moves the local database from schema version 1 to version 2. The upgrade rebuilds the events table in one transaction. It verifies copied rows, keeps user accounts and event IDs, and carries forward the highest assigned event ID even if that event was deleted. Fresh and upgraded databases share the same validation rules and event-list index.

Older events that fail the new rules block the upgrade. The app explains the block and keeps the version 1 data available for a developer-assisted recovery. See [Architecture](docs/ARCHITECTURE.md) for the recovery limits and the validation rules.

The [CS 499 case study](https://bradsaucier.com/cs499-show-your-work/artifacts/databases/) shows the forced rollback and retry, including why event ID 90 stays retired and the next event gets 91. It also links the recorded API 24 and API 36 emulator measurements. In those fixtures, the index lowered median read times and added 648 KiB of storage. Indexed writes were slower on API 36, while the API 24 write ranges overlapped.

## Screens

- Sign in and account creation.
- Event grid with empty state.
- Event detail form with date picker, time picker, notes, and SMS reminder controls.
- Delete confirmation for individual events.

## Stack

- Android application module.
- Java source.
- Gradle wrapper with version catalog.
- Android Gradle Plugin 9.2.1.
- Compile SDK 36.1.
- Minimum SDK 24.
- AppCompat, Material Components, ConstraintLayout, RecyclerView, and Activity KTX.
- Local SQLite storage through `SQLiteOpenHelper`.

## Repository Layout

```text
.
|-- app/
|   |-- src/main/java/com/example/bradsaucier_eventtracker/
|   |-- src/main/res/
|   |-- src/test/
|   `-- src/androidTest/
|-- docs/
|-- gradle/
|-- .github/
|   |-- workflows/
|   `-- ISSUE_TEMPLATE/
|-- build.gradle
|-- settings.gradle
`-- README.md
```

## Local Build

Install Android Studio or a compatible Android SDK, then run:

```bash
./gradlew test lint assembleDebug
```

On Windows:

```powershell
.\gradlew.bat test lint assembleDebug
```

The build expects:

- JDK 21.
- Android SDK platform `android-36.1`.
- Android build tools `36.1.0` or newer compatible tools.

Run the database tests with one emulator connected at a time. Use API 24 and API 36 to check the minimum and configured target.

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest
```

The Android tests use disposable databases and synthetic records. Filter logcat by `EVT_EVIDENCE` for the SQLite version, query plans, and index measurements from the run.

## Quality Gates

GitHub Actions run the following checks:

- Format hygiene script.
- Unit tests.
- Android lint with warnings treated as errors.
- Debug APK assembly.
- APK artifact validation.
- Lint report upload.
- Dependency review on pull requests.
- CodeQL analysis.
- Release APK build on published releases.

Migration, constraint, and index instrumented tests run manually on API 24 and API 36 emulators, outside this CI workflow.

## Known Limitations

- Scheduled reminders need to be set again after a device reboot.
- The app has no sign-out action.

## Security Posture

EventTracker stores accounts and events in app-private SQLite without app-level encryption. When you enable an SMS reminder and grant permission, the app sends the event title, date, and time by SMS to the number you enter.

- Explain SMS usage clearly before distribution.
- Keep reminder sending behind explicit user choice.
- Do not store external credentials in the app.
- Do not commit signing keys, `local.properties`, APKs, or private build files.

See [SECURITY.md](SECURITY.md) for vulnerability reporting.

## Release

1. Update `CHANGELOG.md`.
2. Confirm `./gradlew test lint assembleRelease` passes.
3. Create a signed build outside source control if shipping to users.
4. Publish a GitHub release.
5. The release workflow builds and attaches an unsigned release APK for inspection.

## CS 360 Portfolio Reflection

### Requirements and Goals

The goal of EventTracker was to build a functional Android mobile app that helps users create an account, record upcoming events, review their schedule, and optionally receive SMS reminders. The user need was straightforward: keep event information organized on a mobile device and reduce the chance of missing important commitments. The app supports that need with local storage, simple event management, clear validation, and permission-gated reminders.

### User-Centered Screens and Features

The app needed a login and account creation screen, an events list screen, and an event detail screen. The login screen gives each user a local account. The events screen gives a fast view of scheduled items and an empty state when no events exist. The detail screen supports adding, editing, deleting, date selection, time selection, notes, phone number entry, and SMS reminder control. The UI keeps users in mind by using direct labels, visible validation messages, simple navigation, and focused screens that do one job at a time. These designs are successful because the user can move from sign in to event management without extra steps or unclear choices.

### Coding Approach

I approached the coding process by separating responsibilities and keeping the app easy to inspect. Activities handle screen behavior, `DatabaseHelper` owns SQLite storage, `SessionManager` owns the active user state, and `ReminderScheduler` handles alarm setup. I used validation close to the form inputs so problems are caught before data is saved. This same strategy can be used in future projects: define the user flow first, keep each class responsible for one mission, and build small pieces that can be tested and improved without disrupting the full app.

### Testing Process

I tested the app with Gradle unit tests, Android lint, and debug and release assembly checks. The repository also includes CI so the same checks run automatically on GitHub. This process is important because mobile apps can fail in code, resources, manifest configuration, permissions, and packaging. Testing revealed issues worth correcting, including phone number validation, Android backup configuration, lint behavior, and repository formatting. Each fix made the app and repository more reliable.

### Innovation and Challenges

The main challenge was balancing SMS reminders with user trust and Android permission requirements. The app had to support reminders without making SMS mandatory. The solution was to let events save even when SMS permission is denied, request permission only when the user enables reminders, and verify permission again before sending. That kept the feature useful without making the app brittle or intrusive.

### Strongest Component

The event creation and reminder path is the strongest component of the app. It demonstrates form validation, local persistence, date and time handling, permission checks, background scheduling, and user feedback working together. That part of the app shows practical Android development skill because it connects UI decisions with storage, security, and device services.

## License

MIT. See [LICENSE](LICENSE).
