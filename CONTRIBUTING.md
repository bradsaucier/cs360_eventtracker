# Contributing

Keep contributions disciplined and small enough to review.

## Ground Rules

- Open an issue before large behavior changes.
- Keep application behavior, tests, and documentation in the same pull request when they depend on each other.
- Do not commit generated build output, signing material, local SDK paths, or secrets.
- Preserve local-first behavior unless a future issue explicitly changes that mission.

## Local Checks

Run before opening a pull request:

```bash
bash scripts/check-format.sh
./gradlew test lint assembleDebug
```

On Windows, use:

```powershell
.\gradlew.bat test lint assembleDebug
```

## Pull Request Standard

Every pull request should include:

- What changed.
- Why it changed.
- How it was tested.
- Screenshots or screen recordings for visible UI changes.
- Security or privacy impact when permissions, storage, or reminders change.

## Coding Standard

- Keep UI work in activities and adapters.
- Keep storage work in `DatabaseHelper` unless a migration plan exists.
- Keep permission checks explicit.
- Prefer simple Java over framework-heavy abstractions for this app size.
- Add tests for validation, parsing, and persistence behavior when those areas change.
