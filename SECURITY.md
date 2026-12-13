# Security Policy

## Supported Versions

The `main` branch is the supported development line.

## Reporting a Vulnerability

Use GitHub private vulnerability reporting when available. If it is not enabled, use the Bug report template to request a private reporting channel. Keep reproduction details and logs for the private report.

Include:

- Affected commit or release.
- Device and Android version.
- Steps to reproduce.
- Impact.
- Whether SMS permission, local storage, account handling, or alarm scheduling is involved.

## Security Notes

- The app stores accounts and events locally in SQLite.
- Passwords are stored with a single round of salted SHA-256. This is weaker than a dedicated password-hashing function.
- The app requests `SEND_SMS` only for optional reminders.
- SMS sending must stay permission-gated.
- Signing keys and release credentials must never be committed.
