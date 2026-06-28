# Security Policy

## Supported Versions

The `main` branch is the supported development line.

## Reporting a Vulnerability

Use GitHub private vulnerability reporting when available. If it is not enabled, open a minimal public issue that says a vulnerability report is needed, but do not include exploit details.

Include:

- Affected commit or release.
- Device and Android version.
- Steps to reproduce.
- Impact.
- Whether SMS permission, local storage, account handling, or alarm scheduling is involved.

## Security Notes

- The app stores accounts and events locally in SQLite.
- Passwords are salted and hashed before storage.
- The app requests `SEND_SMS` only for optional reminders.
- SMS sending must stay permission-gated.
- Signing keys and release credentials must never be committed.
