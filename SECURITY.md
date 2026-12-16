# Security Policy

## Supported Versions

| Version | Supported          |
| ------- | ------------------ |
| 1.0.x   | :white_check_mark: |

## Reporting a Vulnerability

If you discover a security vulnerability within Passwd, please do not open a public issue. Instead, report it responsibly by contacting the maintainer or opening a private security advisory on GitHub.

All security reports will be acknowledged promptly and investigated.

## Threat Model

Passwd keeps your GPG master passphrase on the phone so you don't have to type it. Know what that means:

- **Protected**: Without your fingerprint, face, or screen lock, the saved passphrase can't be decrypted. The Keystore key can't be copied off the phone, and app backups are disabled.
- **Not protected**: Anyone who can unlock your phone can also unlock Passwd. If your phone is rooted or compromised while Passwd is unlocked, the passphrase in memory can be read.
- **Termux**: Any app you grant `com.termux.permission.RUN_COMMAND` can run commands as Termux, including against your password store. Only grant it to apps you trust.
- Passwd has no internet permission and sends nothing anywhere.
