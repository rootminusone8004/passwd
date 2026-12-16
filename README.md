# 🔐 Passwd

![License: MIT](https://img.shields.io/badge/License-MIT-800000.svg)
&nbsp;&nbsp;
![release: 1.2.1](https://img.shields.io/badge/release-1.2.1-blue.svg)

<img src="fastlane/metadata/android/en-US/images/icon.png" alt="Passwd" width="50">

Passwd is a **simple, offline Android app for [pass](https://www.passwordstore.org/)**, the standard Unix password manager, **running in Termux**.
Type your GPG master passphrase once; after that, your fingerprint unlocks your passwords.

## 🗝️ What is it?

Typing a long GPG passphrase into `pass` on a phone keyboard gets old fast. Passwd does it for you:

- 👆 Unlock with your fingerprint, face, or screen lock (PIN, pattern, password).
- 📋 See every entry in your password store, search it, and tap an entry to decrypt it.
- 🌐 Autofill logins in Chrome, Brave, Edge, Firefox and other browsers and apps.
- 🧠 Remembers which entry and fields each site gets, so the next fill is a single tap.
- 👀 Each line becomes a card: tap to copy the password, username, URL, PIN, or anything else.
- ⏱️ `otpauth://` lines show live one-time codes, computed on the phone.
- 🧹 Copied secrets are marked sensitive and wiped from the clipboard after 45 seconds.
- 🔒 Locks itself when you leave the app; screenshots and the recents preview are blocked.
- 🖼️ Entry icons from your installed apps, a picture, or the site itself. Long-press an entry to change its icon.
- 📶 No internet permission. Nothing leaves your phone, except a site icon you ask Termux to download.

Passwd doesn't replace `pass`. It runs `pass show` in Termux, so your store, your GPG key, and your git sync all stay exactly as they are.

## ⚙️ Requirements

- [Termux](https://f-droid.org/packages/com.termux/) with `pass` and a working password store:

  ```bash
  pkg install -y pass
  ```

- Termux set to accept commands from other apps:

  ```bash
  mkdir -p ~/.termux && echo 'allow-external-apps = true' >> ~/.termux/termux.properties && termux-reload-settings
  ```

- A screen lock (PIN, pattern, or password) on your phone.

The app walks you through the rest. See [USAGE.md](USAGE.md) for the full guide.

## 🛡️ How your passphrase is protected

- Your passphrase is checked by decrypting one entry in Termux, then encrypted with an **AES-256 key in the Android Keystore**. On most phones that key is hardware-backed. It can't be exported, and it only works right after you authenticate with your fingerprint, face, or screen lock.
- After you unlock, the passphrase stays in memory only. It's wiped when Passwd locks.
- The passphrase is passed to `gpg` on **stdin** (`--passphrase-fd 0`), never on the command line, so it doesn't show up in `ps` or your shell history.
- Results from Termux come back through a receiver that isn't exported, so other apps can't send it fake results.

## 📥 Download

Download the latest APK from the [Releases](https://github.com/rootminusone8004/Passwd/releases/).

## 🧰 Build the app from Source

Want to build Passwd yourself? See the [BUILD_INFO.md](BUILD_INFO.md) file for full instructions.

## 📖 How to Use

New to Passwd? Check out the [USAGE.md](USAGE.md) file for a quick guide.

## 🤝 Contribute

We welcome your contributions! You can:

- ✨ Add features or fix bugs via a <a href="https://docs.github.com/en/pull-requests/collaborating-with-pull-requests/proposing-changes-to-your-work-with-pull-requests/creating-a-pull-request" target="_blank">pull request</a>.
- 💡 Suggest ideas or improvements.

## 🔒 Security

If you find a security vulnerability or have a security concern, please see our [SECURITY.md](SECURITY.md) for guidance on how to report it responsibly.

## ⚖️ License

Passwd - offline fingerprint unlock for pass in Termux<br>
Copyright (c) 2026-present Md. Hashibur Rahman Kwoshik

This program is free software, released under the MIT License. You may use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of it, provided the copyright notice and permission notice are included.

This program is provided "as is", without warranty of any kind. See the [LICENSE](LICENSE) file for the full text.
