# Passwd Usage Guide 🔐

## Overview
**Passwd** opens your [pass](https://www.passwordstore.org/) password store, running in **Termux**, without asking you to type the GPG master passphrase every time. You type it once; after that your fingerprint, face, or screen lock unlocks it.

---

## 1. Prepare Termux

Passwd uses the `pass` you already have in Termux. If you don't have one yet:

1. Install Termux from [F-Droid](https://f-droid.org/packages/com.termux/).
2. Install `pass`:
   ```bash
   pkg update -y && pkg install -y pass
   ```
3. Bring your GPG key and store into Termux, for example:
   ```bash
   gpg --import private-key.asc
   git clone <your-store-repo> ~/.password-store
   ```
   Make sure `pass show <some-entry>` works in Termux.
4. Let other apps send commands to Termux:
   ```bash
   mkdir -p ~/.termux && echo 'allow-external-apps = true' >> ~/.termux/termux.properties && termux-reload-settings
   ```

---

## 2. Set up Passwd

The setup screen walks you through five steps. Each command has a copy button.

1. **Termux**: Shows whether Termux is installed.
2. **Install pass**: The two commands above.
3. **Permission**: Tap **Grant** to allow *Run commands in Termux environment*. If Android doesn't ask, open **Settings → Apps → Passwd → Permissions → Additional permissions**.
4. **Password store**: `~/.password-store` by default. Tap **Test connection** to check it. You should see *Found N passwords*.
5. **Master passphrase**: Type your GPG passphrase and tap **Verify & secure**. Passwd decrypts one entry to make sure the passphrase is right, then asks for your fingerprint or screen lock to lock it to this phone.

> To check the passphrase, Passwd flushes gpg-agent's passphrase cache once (`gpgconf --reload gpg-agent`). Otherwise a passphrase cached by an earlier terminal session would make any passphrase look right. You may have to type your passphrase in the terminal once more afterwards.

---

## 3. Everyday use

- **Unlock**: Open Passwd and touch the fingerprint sensor, or use your PIN or pattern.
- **Find an entry**: Scroll, or type in the search box. Every word must match somewhere in the path, so `mail work` finds `Email/work`.
- **Open an entry**: Tap it. Passwd decrypts it in Termux and shows each line as a card.
- **Copy**: Tap anywhere on a card, or its copy icon. Passwords and other secrets are wiped from the clipboard after 45 seconds.
- **Reveal**: Tap the eye icon on a hidden field.
- **Refresh**: The refresh icon lists the store again after you add or remove entries in Termux.
- **Lock**: The lock icon locks Passwd right away. It also locks itself 30 seconds after you leave it.

### How entries are shown

Passwd follows the usual `pass` layout:

```
correct horse battery staple                 → Password (hidden)
username: alice                              → username
url: https://example.com                     → url
pin: 1234                                    → pin (hidden)
otpauth://totp/Example:alice?secret=JBSW...  → One-time code, with a countdown
Anything else                                → Notes
```

A `key: value` field is hidden when its key looks secret: *pin*, *cvv*, *password*, *secret*, *token*, *key*, *recovery*, *answer*, and similar.

### Entry icons

Each entry shows an icon. By default it's the icon of an installed app that matches the entry's name (`github.com` → GitHub, `Email/gmail` → Gmail) or an app you've autofilled with that entry. With no match, it shows the first letter in a color picked from the site's name.

To change it, **long-press the entry** in the list, or **tap the icon** at the top of an open entry. You can choose:

- **Icon from a website**: Termux downloads the site's icon with `curl` (`pkg install curl`). On an open entry, the site comes from its `url:` line, which may also be a pattern like `*google.com/*`. Passwd itself still has no internet access; nothing is downloaded unless you ask.
- **Icon of an installed app**
- **Image from your phone**
- **First letter**
- **Automatic**: back to the default.

---

## 4. Autofill in browsers and apps

Passwd can fill logins in Chrome and other Chromium browsers (Brave, Edge, Vivaldi, Samsung Internet, …), in Firefox, and in apps. It needs Android 8 or newer.

1. In Passwd, open **Settings → Autofill in browsers & apps** and choose **Passwd**. It replaces Google's or any other autofill service; Android allows only one.
2. In **Chrome** (version 135 or newer) also open **Settings → Autofill services** and choose **Autofill using another service**, then restart Chrome. Other Chromium browsers have the same setting under a similar name, in recent versions.
3. Tap a username or password box on a login page:
   - When Passwd is unlocked, the entries for that site are listed right away. Tap one.
   - Otherwise tap **Unlock Passwd** and use your fingerprint.
   - Passwd decrypts the entry in Termux and fills the username and password. If several entries match, pick one; if none matches, search for it.

### Teach Passwd once, then fill with one tap

The first time you fill a site or app, Passwd shows **what goes where**: every box on the page, each with a dropdown of the entry's fields, already set to its best guess.

```
Email or phone          [ login: alice@example.com ▾ ]
Password                [ Password  •••••• ▾ ]
Verification code       [ One-time code (current code) ▾ ]
☑ Remember for bank.com                       [ Fill ]
```

Change anything that's wrong (for example, put the `pin:` line into a PIN box), choose **Leave empty** for boxes Passwd shouldn't touch, and tap **Fill**.

With **Remember for …** ticked, Passwd saves that choice. Next time:

- The remembered entry is the first suggestion in the autofill dropdown, even while Passwd is locked.
- Tapping it asks for your fingerprint (if locked), decrypts the entry, and fills **exactly** the remembered fields. No list, no questions.
- On two-step logins (email first, password on the next page), teach each page once; both are kept under the same login.
- If the site changes its form and none of the remembered boxes is there any more, Passwd shows the **what goes where** screen again.

Only the entry name and which field goes into which box are stored, never a password or any other value. To review or forget them, open **Settings → Remembered logins**.

### Name entries after the site

Passwd matches by entry **name**, so it never has to decrypt your whole store:

| Site | Matching entries |
| :--- | :--- |
| `github.com` | `github.com`, `Web/github.com`, `Web/github.com/alice` |
| `gist.github.com` | the same: entries for a parent domain match too |
| Twitter app (`com.twitter.android`) | `Social/twitter.com` |

The username is taken from a `username:`, `login:` or `email:` line, or else from the entry name: `Web/github.com/alice` fills `alice`.

> Web addresses are only trusted from known browsers. An ordinary app can't claim to be `github.com` to get your GitHub password suggested; for apps Passwd matches by package name. The Passwd screen always shows which site or app is asking.

---

## 5. Settings

| Setting | What it does |
| :--- | :--- |
| **Password store path** | Where the store is in Termux. Use this if you set `PASSWORD_STORE_DIR`. |
| **Auto-lock** | How long Passwd may stay in the background before it locks: immediately, 30 s, 1 min, or 5 min. |
| **Autofill in browsers & apps** | Choose Passwd as the phone's autofill service. |
| **Remembered logins** | Which entry and fields each site or app gets. Tap one to forget it, or **Forget all**. |
| **Clear clipboard** | When copied fields are wiped: 15 s, 45 s, 90 s, or never. |
| **Change master passphrase** | After `gpg --passwd`, save the new passphrase here. |
| **Forget master passphrase** | Deletes the encrypted passphrase and its key. Your store in Termux is not touched. |

---

## 6. Troubleshooting

| Message | Fix |
| :--- | :--- |
| *Termux doesn't accept commands from other apps yet* | Run the `allow-external-apps` command above in Termux. |
| *Permission needed* | Grant *Run commands in Termux environment* in Passwd's app settings. |
| *Termux did not answer* | Open Termux once so its service starts, then retry. |
| *pass is not installed in Termux* | `pkg install pass` |
| *No password store at …* | Fix the path in **Settings → Password store path**. |
| *The saved master passphrase was rejected* | You changed it in GPG: tap **Update passphrase** and enter the new one. |
| *Termux's GPG keyring doesn't have the private key* | Import your key in Termux: `gpg --import`. |
| No Passwd suggestion in Chrome | Turn on *Autofill using another service* in Chrome's Autofill services settings, restart Chrome, and check Passwd is chosen in Settings. |
| *No entry is named after …* | Rename the entry to include the site, e.g. `Web/example.com`, or pick it from the list. |
| A remembered site fills the wrong box | **Settings → Remembered logins**, forget it, and fill once more to teach it again. |
| *Your screen lock or fingerprints changed* | Android destroyed the key on purpose. Enter your passphrase once more. |
