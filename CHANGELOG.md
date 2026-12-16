# Changelog

All notable changes to the **Passwd** project will be documented in this file.

## [1.2.1] - 2026-12-16
### Fixed
- **Icon from a website**: A `url:` line written as a pattern, like `*google.com/*`, `*.google.com` or `https://*.google.com/*`, now gives the site (`google.com`). Anything after the domain (a path, `?query` or `#fragment`) is ignored too.

## [1.2.0] - 2026-12-16
### Added
- **Entry icons**:
  - Every entry shows the icon of a matching installed app: by package name, by the site it's named after (`Web/github.com/alice` → GitHub), by its name (`Email/gmail` → Gmail), or by the app you autofilled with it. With no match it shows a colored letter.
  - Long-press an entry, or tap the icon on an open entry, to pick an installed app's icon, an image from your phone, the first letter, or automatic.
  - **Icon from a website**: Termux downloads the site's icon with `curl`, only when you ask. On an open entry the site comes from its `url:` line. Passwd itself still has no internet permission.

## [1.1.0] - 2026-12-16
### Added
- **Remembered logins for autofill**:
  - The first time you fill a site or app, Passwd shows every box on the page with a dropdown of the entry's fields (password, username, PIN, one-time code, …), pre-filled with its guess. Change any of them, or leave a box empty, and tap **Fill**.
  - With **Remember for <site>** ticked (the default), the next tap on that site fills exactly those fields: no list, no questions, just your fingerprint when Passwd is locked.
  - Remembered logins are offered first in the autofill dropdown, even while Passwd is locked, and also show up on boxes that don't look like a login, like a PIN or customer-number box you mapped.
  - Two-step logins (email on one page, password on the next) add up into one remembered login.
  - If the page has changed and none of the remembered boxes is there any more, Passwd asks again.
  - Only the entry name and which field goes into which box are stored, never a password. Review or forget them in **Settings → Remembered logins**.
- **One-time code boxes**: Autofill now recognises 2FA / OTP boxes and can fill the current code from an `otpauth://` line.

## [1.0.0] - 2026-12-11
### Added
- **Unlock `pass` with your fingerprint**:
  - Type your GPG master passphrase once. Passwd checks it by decrypting an entry in Termux, then encrypts it with an Android Keystore key that only your fingerprint, face, or screen lock (PIN, pattern, password) can use.
  - The passphrase is sent to `gpg` on stdin, never on the command line.
- **Password list**: Every entry in the store, with its folder, and search that matches every word you type.
- **Entry cards**: The first line is shown as the password, `key: value` lines become their own fields, and everything else is kept as notes. Tap any card to copy it. Passwords, PINs, and other secrets stay hidden until you tap the eye icon.
- **One-time codes**: `otpauth://totp/…` lines show the current code with a countdown, computed on the phone (SHA1, SHA256, SHA512, 6–10 digits).
- **Clipboard safety**: Copied secrets are marked sensitive and wiped from the clipboard after 45 seconds (15 s, 90 s, or never in Settings).
- **Auto-lock**: Passwd locks 30 seconds after you leave it (immediately, 1 min, or 5 min in Settings). Screenshots and the recents preview are blocked.
- **Autofill in browsers and apps** (Android 8+):
  - Choose Passwd as the autofill service (**Settings → Autofill in browsers & apps**), and in Chrome also turn on **Settings → Autofill services → Autofill using another service** (Chrome 135+). Brave, Edge, Vivaldi, Samsung Internet, Firefox and other browsers work the same way.
  - Entries are matched to the site by their names (`github.com`, `Web/github.com/alice`), and to apps by package name, so nothing is decrypted just to show suggestions.
  - While Passwd is unlocked, matching entries appear right in the autofill dropdown. Otherwise an **Unlock Passwd** suggestion asks for your fingerprint first; with exactly one match it fills straight away, else you pick (or search) an entry.
  - The username comes from a `username:`/`login:`/`email:` line, or from the entry name (`Web/github.com/alice` → `alice`).
  - Web domains are only trusted from known browsers, so an app can't pretend to be a website to get its password offered.
- **Guided setup**: Checks for Termux, shows the commands to install `pass` and allow external apps, asks for the Termux permission, and tests the password store path.
- **No network**: The app has no internet permission.
