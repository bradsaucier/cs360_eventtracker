# Architecture

EventTracker is a compact local-first Android application.

## Runtime Flow

1. `MainActivity` handles sign in and account creation.
2. `SessionManager` stores the active user id in shared preferences.
3. `EventsActivity` lists events for the active user.
4. `EventDetailActivity` creates, edits, validates, and deletes one event.
5. `ReminderScheduler` schedules or cancels an inexact alarm for a reminder.
6. `EventReminderReceiver` receives the alarm and delegates SMS sending after permission checks.

## Data Model

`DatabaseHelper` owns the SQLite schema.

- `users` stores local account records with salted password hashes.
- `events` stores event title, date, time, notes, reminder flag, and phone number.
- Events are linked to users through a foreign key.

Dates are stored as `yyyy-MM-dd`. Times are stored as `HH:mm`. Those formats sort cleanly and keep parsing predictable.

## Permission Model

SMS is optional. The app requests `SEND_SMS` only when a user enables reminders. If permission is denied, events still save and SMS reminders remain off.

## Threading

`AppExecutors` runs database work on a single background executor. UI updates return to the main thread with `runOnUiThread`.

## CI Model

The repository uses layered checks:

- Format hygiene catches trailing whitespace and missing final newlines.
- Unit tests cover validation logic.
- Android lint enforces static analysis.
- Debug assembly proves the app can package.
- Dependency review and CodeQL cover supply-chain and code-scanning risk.
- Release workflow builds an unsigned release APK for inspection.
