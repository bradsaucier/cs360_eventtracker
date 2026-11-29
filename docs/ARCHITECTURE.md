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

### Version 2 Upgrade

SQLiteOpenHelper opens the upgrade transaction. EventMigration checks older rows and their foreign keys, creates a replacement events table, and verifies the copied values in both directions before swapping tables. An exception rolls the transaction back, including schema changes and the database version. [SQLiteOpenHelper upgrade contract](https://developer.android.com/reference/android/database/sqlite/SQLiteOpenHelper#onUpgrade(android.database.sqlite.SQLiteDatabase,%20int,%20int))

The replacement table keeps the existing user foreign key and cascade behavior. The migration restores the events AUTOINCREMENT sequence to at least its former value. An old alarm that refers to a deleted event therefore cannot resolve to a newly generated ID as a result of the migration. [SQLite AUTOINCREMENT](https://www.sqlite.org/autoinc.html)

EventsSchema supplies the table definition for both install paths and the predicates for the legacy checks. Titles must contain more than ASCII whitespace. Dates use four-digit years from 0001 through 9999 and must be valid calendar dates. Times must be valid 24-hour values with two digits for each component. A reminder flag is 0 or 1. An enabled reminder requires a text destination of at least five characters after trimming ASCII whitespace. The explicit NULL check matters because SQLite accepts a CHECK whose result is NULL. The form and SMS sender also check the allowed characters and digit count. Notes and destinations for disabled reminders can retain NULL or empty text. [SQLite CHECK constraints](https://www.sqlite.org/lang_createtable.html#ckconst)

The event-list index starts with `user_id` and continues with `event_date` and `event_time`. The list uses `_id` to break ties between events at the same time. The index adds storage and maintenance work on writes. The instrumented index test reports the query plan, ordered result equality, read timings, write timings, and page counts for equivalent databases. [SQLite query plan documentation](https://www.sqlite.org/eqp.html)

### Blocked Upgrades

If legacy values or foreign keys fail validation, the app leaves the database at version 1. The user sees a short message. The app log records the number of affected events and a sample of up to 20 record IDs with rule codes. A failed insert or update returns control to the form without changing the alarm. Event and account writes use `insertOrThrow` to avoid the framework's `insert` error log, which includes the values it tried to store. [Android SQLiteDatabase implementation](https://android.googlesource.com/platform/frameworks/base/+/master/core/java/android/database/sqlite/SQLiteDatabase.java)

If a reminder fires while the upgrade is blocked, the receiver finishes without sending an SMS. That alarm is consumed, so recovering the database will not replay it.

For a debuggable installation, a developer can stop the app, back up the database and any journal or WAL sidecars, and inspect a working copy. Use the recorded IDs and rule codes to locate the rows. Confirm the correct values with the owner before making changes. Check the repaired copy and retry the upgrade on a test installation before replacing data. Keep the original backup until the upgrade and account access have been verified.

On an ordinary non-debuggable installation, the app's private storage makes that recovery procedure unavailable to the user. A repair update would need to recover the stored data from within the app. Local password hashing and alarm restoration after reboot are separate limitations.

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
- Dependency review covers pull request supply-chain risk.
- Release workflow builds an unsigned release APK for inspection.
