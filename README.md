# EventTracker

[![Android CI](https://github.com/bradsaucier/EventTracker/actions/workflows/android-ci.yml/badge.svg)](https://github.com/bradsaucier/EventTracker/actions/workflows/android-ci.yml)
[![CodeQL](https://github.com/bradsaucier/EventTracker/actions/workflows/codeql.yml/badge.svg)](https://github.com/bradsaucier/EventTracker/actions/workflows/codeql.yml)

EventTracker is an Android app for logging upcoming events, keeping them tied to a local account, and optionally sending an SMS reminder when an event time arrives.

From a retired Combat Controller's lens, the job is simple: know the objective, keep accountability, and remove avoidable friction before it costs you time. This app does that for personal event tracking. It keeps the schedule local, validates the critical fields, and only asks for SMS access when the mission calls for a reminder.

## Mission

- Create a local account.
- Add, edit, and delete events.
- Track event date, time, notes, reminder state, and SMS destination.
- Store data on-device with SQLite.
- Schedule inexact alarms for future reminders.
- Send SMS reminders only when permission is granted and the destination is valid.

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
|   `-- src/test/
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

## Quality Gates

GitHub Actions run the following checks:

- Format hygiene script.
- Unit tests.
- Android lint with warnings treated as errors.
- Debug APK assembly.
- APK artifact validation.
- Lint report upload.
- Dependency review on pull requests.
- CodeQL security analysis for Java and Kotlin.
- Release APK build on published releases.

## Security Posture

EventTracker has no network client and keeps data on-device. It does request `SEND_SMS` for optional reminders. Treat that permission as sensitive:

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

## Field Standard

The app is small by design. Keep it that way. Make every permission earn its place. Keep validation close to user input. Keep storage logic centralized. Keep CI strict enough that a broken build never gets called ready.

## License

MIT. See [LICENSE](LICENSE).
