# Changelog

All notable changes to this project will be documented here.

## 1.1.0 - Pending release

- Replaced the version 1 upgrade with a transactional rebuild that preserves event rows, accounts, and event ID history.
- Added schema checks and an index for each user's date-ordered event list.
- Handled rejected writes and blocked upgrades in the screens and reminder receiver.
- Removed a duplicate event-list query on launch. The list loads in onResume.
- Added Android tests for migration, rollback, constraints, ownership, and index measurement.

## 1.0.0 - 2026-06-28

- Imported Android EventTracker source from ZIP package.
- Added GitHub-ready repository metadata.
- Added CI for format checks, unit tests, lint, APK build, dependency review, and release artifacts.
- Added contribution, security, issue, and pull request documentation.
- Added local unit tests for SMS destination validation.
