# FilesCtrl

**A file manager that opens your network shares.**

[![Latest release](https://img.shields.io/github/v/release/VoidedKN0X/FilesCtrl?label=download)](https://github.com/VoidedKN0X/FilesCtrl/releases/latest) ![Android 15+](https://img.shields.io/badge/Android-15%2B-3DDC84?logo=android&logoColor=white) [![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-blue)](LICENSE) ![Telemetry-free](https://img.shields.io/badge/telemetry-none-brightgreen) [![Sponsor](https://img.shields.io/badge/sponsor-GitHub-ea4aaa?logo=githubsponsors&logoColor=white)](https://github.com/sponsors/VoidedKN0X)

FilesCtrl is a file manager for Android, in the spirit of [Material Files](https://github.com/zhanghai/MaterialFiles), with network storage built in: **NFS, SMB, SFTP, FTP and WebDAV**. No root needed.

Part of the [Ctrl series](#the-ctrl-series) by VKNXWorks.

<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/VoidedKN0X/FilesCtrl"><img src=".github/assets/badge_obtainium.png" alt="Get it on Obtainium" height="80"></a> <a href="https://voidedkn0x.github.io/CtrlF-Droid/"><img src=".github/assets/badge_ctrlf-droid.png" alt="Get it from our F-Droid repo" height="80"></a>

## Screenshots

<p>
<img src=".github/assets/screenshots/1-files.png" width="200" alt="Files">
<img src=".github/assets/screenshots/2-documents.png" width="200" alt="Documents">
<img src=".github/assets/screenshots/3-pictures.png" width="200" alt="Pictures">
<img src=".github/assets/screenshots/4-files-light.png" width="200" alt="Files light">
</p>

## Features

- **Local storage**: internal storage, SD cards and USB drives
- **Android/data and Android/obb** (optional): open the folders Android hides from file managers through [Shizuku](https://github.com/RikkaApps/Shizuku). Off by default, and nothing else needs it
- **Network storage** from one *Add network* button: NFS (v3 and v4), SMB (2/3), SFTP, FTP/FTPS and WebDAV (Nextcloud, ownCloud and others)
- **Open network files in any app**: videos stream and can be skipped through without downloading first; *Edit with* lets an app save changes back
- **Your servers in the system file picker**, so other apps can open and save files on them
- **Copy, move, rename and delete** between your phone and any server, in the background
- **One-way folder sync** between any two folders (phone or servers), with a dry run that lists every copy, replace and delete first, and an optional mirror mode (a sync only ever deletes what the dry run you confirmed showed)
- **Storage analyser:** what takes the space in any folder, on the phone or a server: by sub-folder, largest files and file type
- **Transfers list:** pause, resume, cancel and retry copies, moves and other operations; a retried copy skips files that already arrived
- **Rename several at once:** find and replace, a name template with a counter, lower or upper case, with a preview that stops anything from being replaced
- **Archives**: open ZIP, 7z, RAR, TAR (.tar.gz, .tar.xz, .tar.zst, .tar.bz2 and more), CPIO, AR/DEB and single compressed files (.gz, .xz, .zst, .bz2 …) like folders, extract them, and compress to ZIP, 7z or TAR.* with optional AES-256 passwords. Of a RAR archive in several parts, only the files that start in its first part are unpacked
- **Cryptomator vaults**: open a [Cryptomator](https://cryptomator.org) vault (format 8, made with Cryptomator 1.6 or newer) wherever it is, on your phone or on any server, with its password. Browse it, open, view and edit files, copy in and out, create folders, rename and delete like in any folder; everything is encrypted and decrypted on the fly. See [Cryptomator vaults](#cryptomator-vaults)
- **Tabs**, restored when you open the app again (after you closed the app on a server it starts on the phone's storage instead of reconnecting), and **dual pane** on tablets, foldables and in landscape: two folders side by side, with copy and move from one to the other in one tap
- **Built-in picture viewer** for JPEG, PNG, WebP, GIF, HEIC and AVIF, also on servers and in archives: swipe through the folder, pinch to zoom, rotate, photo info (camera, date, exposure), share, delete or open in another app
- **Save to FilesCtrl** from any app's share sheet: files of any type, and text as a .txt file, saved into any folder on your phone or a server, in the background. The last folder you used is offered first
- **Built-in PDF viewer, hex viewer and audio player**, also for files on servers, in archives and in vaults, read where they are
- **Checksums**: MD5, SHA-1, SHA-256, SHA-512 and CRC32 of any file, also on servers, with *Compare with* for a pasted hash
- **Home screen shortcuts** to folders and bookmarks, and your first bookmarks on the app icon
- Multi-select, search (also in subfolders), bookmarks, properties and permissions
- **Thumbnails** for photos and videos on the phone, and for photos on servers (can be turned off), list and grid views, sorting and hidden files
- **Built-in text editor** for config files and notes, also offered to other apps
- **Read-only servers**: switch it on and FilesCtrl hides every option that would change something there, and refuses writes from other apps
- **SFTP jump hosts:** reach an SFTP server through another saved one (like ssh -J), with both host keys checked
- **Checked connections**: SFTP host keys and self-signed WebDAV/FTPS certificates are only trusted after you confirm their fingerprint; SMB signing is on by default, with optional encryption
- **WebDAV over HTTPS by default**; plain HTTP only for a server on your own network or VPN, after a one-time warning, and marked *Not encrypted (HTTP)* in Places
- **Back up and restore settings** to a file, optionally with servers and bookmarks (never passwords, keys or trusted host keys and certificates)
- Passwords and keys are stored encrypted; **app lock** with its own PIN and optional fingerprint unlock, which keeps saved passwords and keys encrypted while the app is locked
- **English, Dutch, French and German**, following your phone's language (French uses the formal "vous" like Android itself, German the informal "du"); you can also pick one for FilesCtrl alone under Android's Settings > Apps > FilesCtrl > Language
- The Ctrl Tonal look shared by every Ctrl app: dark and light modes that follow your phone's dark theme, one accent colour per app (or your wallpaper's), your phone's own fonts (no bundled fonts), and a tablet layout
- **Short vibrations** when you switch tabs, flip a switch or type your PIN; a firmer one after a wrong PIN. They are Android's own touch feedback, which has its setting in Android

## Requirements

- Android 15 or newer, on a 64-bit ARM phone (nearly every phone from the last several years)
- **All files access**, to browse your phone's own storage. Network shares work without it
- Optional: [Shizuku](https://github.com/RikkaApps/Shizuku), only for Android/data and Android/obb
- **Google-free and de-Googled:** no Google Play services, Firebase or other Google services, and the app never contacts Google. It works the same on de-Googled phones (GrapheneOS, CalyxOS, /e/OS, LineageOS without Google apps).

## Install

1. Open the [Releases page](https://github.com/VoidedKN0X/FilesCtrl/releases/latest) on your phone, scroll down to **Assets** and tap the file that ends in `.apk` (for example `FilesCtrl-v1.8.2.apk`). The "Source code" zip and tar.gz files are not the app.
2. Open it on your phone. Android may ask you to allow installing apps from your browser or file manager.
3. Updates install over the old version. Your settings and login are kept.

**Automatic updates:** on your phone, tap one of the buttons below.

- **Obtainium:** install [Obtainium](https://github.com/ImranR98/Obtainium) first. The button adds FilesCtrl and installs every new release for you.
- **F-Droid:** adds the [CtrlF-Droid repo](https://voidedkn0x.github.io/CtrlF-Droid/) to F-Droid, Droid-ify or Neo Store, with every Ctrl app and automatic updates.

<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/VoidedKN0X/FilesCtrl"><img src=".github/assets/badge_obtainium.png" alt="Get it on Obtainium" height="80"></a> <a href="https://voidedkn0x.github.io/CtrlF-Droid/"><img src=".github/assets/badge_ctrlf-droid.png" alt="Get it from our F-Droid repo" height="80"></a>

If the Obtainium button doesn't open the app, add `https://github.com/VoidedKN0X/FilesCtrl` in Obtainium by hand.

## Is it safe to install?

- **Open source.** All the code is in this repo, under the GPL-3.0 licence.
- **Built by GitHub Actions from this code, not on a personal computer.** Every release on the Releases page comes from [the build workflow](.github/workflows/build.yml). Each build also checks that the Gradle wrapper is an official Gradle release and that no Google Play services, Firebase, ML Kit, Play Core or Tink library is in the app. The only Google-made code inside is open-source helper code other libraries need (Guava for the SMB share list, a small image helper for Coil); the build fails if any other Google library appears. The signing key is kept away from the build: one job builds the APK without any secrets, and a separate job that runs no code from this repo signs it and checks the signature against the fingerprint below.
- **Always signed with the same release key.** Android refuses an update signed with a different key, and the CtrlF-Droid repo only accepts APKs signed with this key. Its SHA-256 certificate fingerprint is:

  ```
  28:D8:D6:5B:3C:D6:BE:DB:A3:EB:E7:F8:52:21:C8:CE:AB:9B:07:24:02:43:86:35:76:4D:54:CD:E9:EA:70:07
  ```

  Advanced users can compare it with [AppVerifier](https://github.com/soupslurpr/AppVerifier).
- **Check a download.** Every release lists the APK's SHA-256 in its release notes, so you can compare it with `sha256sum FilesCtrl-vX.Y.Z.apk`. Each release APK also has a signed build provenance attestation: with the [GitHub CLI](https://cli.github.com/), `gh attestation verify FilesCtrl-vX.Y.Z.apk -R VoidedKN0X/FilesCtrl` proves it was built by this repo's build workflow from the tagged commit. The signing certificate check above still applies.
- **Checked dependencies and workflows.** Every library and Gradle plugin the build downloads is checked against the SHA-256 in [`gradle/verification-metadata.xml`](gradle/verification-metadata.xml), so a changed download fails the build. The workflows are checked with [zizmor](https://docs.zizmor.sh/), each job gets only the permissions it needs, and every action is pinned to a commit. [CodeQL](https://codeql.github.com/) scans the code every week.

**Permissions** and what FilesCtrl uses them for:

| Permission | What it's for |
| --- | --- |
| Internet (`INTERNET`) | Connecting to the NFS, SMB, SFTP, FTP and WebDAV servers you add. Nothing else |
| Prevent phone from sleeping (`WAKE_LOCK`) | Keeps the phone and Wi-Fi awake while a long copy or move runs with the screen off |
| Ask to ignore battery optimisations (`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`) | Only when you tap the battery option in Settings, so big transfers aren't stopped in the background |
| All files access (`MANAGE_EXTERNAL_STORAGE`) | Browsing your phone's own storage, SD cards and USB drives. Network shares work without it |
| Notifications (`POST_NOTIFICATIONS`) | Showing the progress of copies and moves, and when they finish |
| Foreground service (`FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`) | Keeping copies, moves and extractions running when you leave the app |
| Install apps (`REQUEST_INSTALL_PACKAGES`) | Handing an APK file you tap to Android's installer. Android still asks you before anything is installed |
| Use biometrics (`USE_BIOMETRIC`) | Optional fingerprint unlock for the app lock |
| Hide other apps' floating windows (`HIDE_OVERLAY_WINDOWS`) | Hide other apps' floating windows over the PIN screen, server passwords and delete confirmations, so nothing can be drawn over them. Granted at install, no prompt |
| Shizuku (`moe.shizuku.manager.permission.API_V23`) | Only if you turn on Shizuku in Settings, and only to open Android/data and Android/obb. Shizuku asks you before FilesCtrl gets access |

Android also lists a "dynamic receiver" permission (`DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`) that AndroidX adds to every app so only FilesCtrl itself can send it internal broadcasts; it gives the app no access to anything. FilesCtrl has no location, camera, microphone, contacts or phone permissions, and doesn't ask Android about your network or Wi-Fi.

See [Privacy](#privacy) for what FilesCtrl sends and to whom.

## Getting started

1. Open the **Places** tab and tap **Add network**.
2. Choose the type (NFS, SMB, SFTP, FTP or WebDAV) and enter your server's address and login.
3. Your server now appears next to your phone's storage.

Settings and About are behind your profile picture at the top right of the Files and Places tabs: tap it to open the You page, then **Settings**.

## Tips and troubleshooting

**Android/data and Android/obb.** Android hides these folders from file managers, even with All files access. To open them, install [Shizuku](https://github.com/RikkaApps/Shizuku), start it in its app (over wireless debugging, or with root), then turn on *Settings → Shizuku → Open Android/data and Android/obb* in FilesCtrl and allow FilesCtrl when Shizuku asks. Without root, Shizuku has to be started again after every restart of your phone.

**NFS server setup.** Android apps can't use privileged ports, so your NFS export must allow them:

- **Linux:** add `insecure` to the export, e.g. `/srv/share 192.168.0.0/24(rw,insecure,no_subtree_check)`
- **Synology:** *Shared Folder → Edit → NFS Permissions →* allow connections from non-privileged ports
- **TrueNAS:** turn on *Allow non-root mount* for the share

Set the share's **uid/gid** in FilesCtrl to the owner of your files on the server (often `1000` on Linux, `1026` or higher on Synology).

## Cryptomator vaults

Open the folder of a Cryptomator vault (it holds `vault.cryptomator` and `masterkey.cryptomator`) and FilesCtrl asks for its password; the vault then opens like a normal folder. The folder can be anywhere FilesCtrl reaches: phone storage, an SD card, or an NFS, SMB, SFTP, FTP or WebDAV server, where the files stay encrypted on the way.

- **Supported:** vault format 8 with Cryptomator's standard SIV_GCM encryption (every vault created with Cryptomator 1.6 or newer, on any platform). Older vaults that still use SIV_CTRMAC, and Cryptomator Hub vaults, can't be opened yet.
- **The password is checked on the phone** (scrypt, then the vault's keys are unwrapped). The keys stay in memory only while the vault is unlocked and are wiped when you tap the lock, when FilesCtrl's app lock locks, and after FilesCtrl has been in the background for the time chosen in *Settings > Cryptomator vaults* (5 minutes by default). A copy or move still running from a vault finishes first.
- **Passwords aren't saved** unless you switch on *Remember the password on this phone* when unlocking. Then it's encrypted with a key in the phone's secure hardware, like your server passwords (and with the app lock's PIN while the lock is on), and you can forget it from the vault's menu or Settings.
- **Nothing decrypted is written outside the vault:** pictures in the viewer are decrypted in memory only, there are no thumbnails for vault files, tabs inside a vault are remembered as the folder the vault is in, and folders in a vault can't be bookmarked or pinned to the home screen. Decrypted names are checked like names from a server, so a damaged or hostile vault can't reach outside its folder.
- Other apps can **open** a vault file you open from FilesCtrl (while the vault is unlocked), but not change it; edit files in a vault with FilesCtrl's own text editor, or copy them out.
- FilesCtrl uses its own implementation of Cryptomator's published file format (AES-SIV, AES-GCM, scrypt and AES key wrap from the phone and Bouncy Castle). It is not made by or affiliated with Skymatic, Cryptomator's developer.

## App lock

Turn it on under **Settings > Privacy and security > App lock** (tap your profile picture at the top right, then **Settings**). It's off until you turn it on.

- **Its own app PIN** of at least 6 digits, separate from your phone's screen lock. Very obvious PINs such as 111111 or 123456 are refused.
- **Unlock with fingerprint** (optional) only accepts strong biometrics, such as the fingerprint sensor, checked by the phone's secure hardware. Face unlock that only uses the camera isn't accepted. The PIN is still needed after the phone restarts and at least every 72 hours, and adding a new fingerprint to the phone turns fingerprint unlock off until you turn it on again.
- **The saved passwords and keys of your network locations are encrypted with the PIN while FilesCtrl is locked.** The key only exists in memory while the app is unlocked and is wiped the moment it locks. The PIN itself is never stored: it's stretched with 600,000 rounds of PBKDF2 and mixed with a key held in the phone's secure hardware, so a copy of the app's files isn't enough to guess it on a computer.
- **Wrong PINs:** after 5 tries you wait 30 seconds, doubling up to 15 minutes. Restarting the app or the phone, or changing the clock, doesn't skip the wait.
- **Lock again:** as soon as you leave the app (the default), after 1, 5 or 15 minutes or 1 hour away, or only when the app restarts. Opening a file in another app, sharing, picking a file or folder, choosing an SFTP key and opening Android's settings from FilesCtrl don't count as leaving, unless you stay away for more than 5 minutes.
- **Change app PIN** asks for your current PIN first, and turning the app lock off asks for the PIN too.
- **Forgot your PIN?** It can't be recovered, and the lock can only go together with everything it protects. The lock screen lists what FilesCtrl erases on the phone (your network locations with their addresses and user names, the saved passwords and keys, your bookmarks and settings) and asks twice; then the app closes and starts as if it was just installed. Your own files are never touched: not on the phone, not in your vaults and not on your servers. If the phone has a screen lock, you confirm with it first.
- **With the app lock on**, the recent-apps screen always shows a blank card, your servers don't show in other apps' file pickers while FilesCtrl is locked, and copies and moves that are already running finish but nothing new can connect until you unlock. Locking closes every server connection that no running copy or move needs straight away, so its saved password leaves memory; the others close as soon as their last copy or move finishes. The file browser and the text editor lock and unlock together.

**Hide in screenshots** and **Hide in recent apps** are in the same section, work without the app lock too, and are both off by default. The first keeps FilesCtrl out of screenshots and screen recordings; the second shows a blank card in the recent-apps view instead of the app. Adding or editing a network location (where you type passwords and key passphrases), the lock screen and the PIN screens are always kept out of screenshots, whatever the switches say.

## Privacy

**Telemetry-free.** FilesCtrl has no analytics, crash reporting, usage stats or tracking of any kind. It only talks to the servers you add: your NFS, SMB, SFTP, FTP/FTPS and WebDAV servers.

- Files on your phone never leave it unless you copy, move or share them yourself.
- WebDAV uses HTTPS by default. Plain HTTP is only accepted for a server on your own network or VPN (never for an address on the internet), after you accept a warning that your password and files then travel unencrypted, and FilesCtrl never switches a server from HTTPS to HTTP or follows a redirect to HTTP.
- Credentials only go to the server they belong to: WebDAV never follows a redirect, and SFTP host keys and self-signed HTTPS/FTPS certificates are checked against the ones you confirmed.
- **Shizuku** is optional and off by default. When you turn it on, FilesCtrl's helper runs through the Shizuku app on your phone, only for Android/data and Android/obb; nothing goes online.
- Other apps can hand FilesCtrl files to save ("Save to FilesCtrl") or to open in the text editor. Both are behind the app lock, and neither accepts a link that points into FilesCtrl's own private files, or a link to FilesCtrl's own files and servers unless it came from FilesCtrl itself (for example *Open with* in FilesCtrl), so another app can't use FilesCtrl to reach files it has no access to.
- Cryptomator vault passwords and keys never leave the phone; a vault on a server is only ever read and written encrypted.
- Copied paths and checksums are marked as sensitive, so Android doesn't show them in the clipboard preview.
- What FilesCtrl remembers is stored encrypted on the phone, on top of Android's own storage encryption: your saved servers (addresses, folders, user names, confirmed host keys and certificates), your bookmarks, the open tabs and the last "Save to" folder are encrypted with AES-256-GCM, with a key protected by the phone's secure hardware; saved passwords and SSH keys are additionally encrypted one by one, and with the app lock's key while it's on. Temporary copies in the app's cache and the plain switches in Settings are not encrypted, and bookmarks you let the launcher show as shortcuts are readable by the launcher.
- FilesCtrl is left out of Android's cloud backup and its phone-to-phone transfer.
- The Support, Report a bug, Source code and Licence links on the You page (tap your profile picture), and the Shizuku download link in Settings (GitHub), open in your browser, only when you tap them.

## Security

Found a security problem? Please don't open a public issue: [report it privately](https://github.com/VoidedKN0X/FilesCtrl/security/advisories/new). [SECURITY.md](SECURITY.md) says what counts, which versions get fixes and how releases are built and protected.

## How FilesCtrl is made

FilesCtrl is a one-person project by VoidedKN0X (VKNXWorks). Much of the code is written with the help of AI (Claude, by Anthropic). I decide what the app does, review the changes and use the app myself. Every change is listed in the [changelog](CHANGELOG.md), and you can read every line of code here.

## Build from source

You need [Android Studio](https://developer.android.com/studio), or JDK 17 and the Android SDK.

1. Clone the repo:
   ```bash
   git clone https://github.com/VoidedKN0X/FilesCtrl.git
   cd FilesCtrl
   ```
2. Build the app:
   ```bash
   ./gradlew assembleDebug
   ```
   On Windows, use `gradlew.bat assembleDebug`.
3. The APK is in `app/build/outputs/apk/debug/`. Copy it to your phone and install it.

Or open the folder in Android Studio and press **Run** with your phone connected.

Gradle downloads the Android NDK and CMake it needs automatically on the first build, so the first build takes a little longer.

**Dependency verification.** Gradle checks every library and plugin it downloads against the SHA-256 checksums in `gradle/verification-metadata.xml`, and the build fails if one doesn't match or is missing. When you add or update a dependency or plugin, run the **Dependency verification metadata** workflow (Actions tab, *Run workflow*), decode the file from its log (between the BEGIN and END markers: `base64 -d | gunzip`), check the diff and commit it together with the dependency change.

## Support the project

FilesCtrl is free and open source. If it's useful to you, you can support development on [GitHub Sponsors](https://github.com/sponsors/VoidedKN0X). In the app, tap your profile picture: the You page has a **Support FilesCtrl** button at the bottom, and **Report a bug** under **About**, which opens the [issue tracker](https://github.com/VoidedKN0X/FilesCtrl/issues). Starring the repo helps too.

Found a bug or have an idea? [Open an issue](https://github.com/VoidedKN0X/FilesCtrl/issues/new/choose) and pick **Bug report** or **Feature request**; the form asks for what's needed.

## The Ctrl series

Native apps for self-hosted services and everyday tools, all with the same Material You design. Most of them exist for Android and for Linux phones (postmarketOS / Phosh). The Android apps install from their Releases page or the [CtrlF-Droid](https://github.com/VoidedKN0X/CtrlF-Droid) F-Droid repo, the Linux apps with apk from the [Ctrl apk repository](https://github.com/VoidedKN0X/ctrl-apk).

| App | What it's for | Android | Linux |
| --- | --- | --- | --- |
| AdCtrl | Control your AdGuard Home DNS server | [AdCtrl](https://github.com/VoidedKN0X/AdCtrl) | [AdCtrl-Linux](https://github.com/VoidedKN0X/AdCtrl-Linux) |
| ArrCtrl | Radarr, Sonarr, Prowlarr, Bazarr, qBittorrent, autobrr and Cleanuparr in one app | [ArrCtrl](https://github.com/VoidedKN0X/ArrCtrl) | [ArrCtrl-Linux](https://github.com/VoidedKN0X/ArrCtrl-Linux) |
| AskCtrl | Chat with Claude, OpenAI and your own AI servers, with your own keys | [AskCtrl](https://github.com/VoidedKN0X/AskCtrl) | [AskCtrl-Linux](https://github.com/VoidedKN0X/AskCtrl-Linux) |
| AuthCtrl | Offline two-factor authenticator with an encrypted vault | [AuthCtrl](https://github.com/VoidedKN0X/AuthCtrl) | [AuthCtrl-Linux](https://github.com/VoidedKN0X/AuthCtrl-Linux) |
| BeamCtrl | TV remote for phones with an IR blaster | [BeamCtrl](https://github.com/VoidedKN0X/BeamCtrl) | – |
| BinCtrl | Waste collection calendar for Belgium, with reminders | [BinCtrl](https://github.com/VoidedKN0X/BinCtrl) | [BinCtrl-Linux](https://github.com/VoidedKN0X/BinCtrl-Linux) |
| CallCtrl | Phone app: dialer, call history and in-call screen | [CallCtrl](https://github.com/VoidedKN0X/CallCtrl) | – |
| CameraCtrl | Private camera with RAW (DNG) on every lens | [CameraCtrl](https://github.com/VoidedKN0X/CameraCtrl) | [CameraCtrl-Linux](https://github.com/VoidedKN0X/CameraCtrl-Linux) |
| ChatCtrl | Matrix chat client for matrix.org and self-hosted Synapse | [ChatCtrl](https://github.com/VoidedKN0X/ChatCtrl) | [ChatCtrl-Linux](https://github.com/VoidedKN0X/ChatCtrl-Linux) |
| ClockCtrl | Alarms, timers, stopwatch and world clock | [ClockCtrl](https://github.com/VoidedKN0X/ClockCtrl) | [ClockCtrl-Linux](https://github.com/VoidedKN0X/ClockCtrl-Linux) |
| ContactCtrl | Contacts: browse, edit, import and export | [ContactCtrl](https://github.com/VoidedKN0X/ContactCtrl) | – |
| CordCtrl | Unofficial, native Discord client | [CordCtrl](https://github.com/VoidedKN0X/CordCtrl) | [CordCtrl-Linux](https://github.com/VoidedKN0X/CordCtrl-Linux) |
| CraftyCtrl | Manage Minecraft servers on Crafty Controller | [CraftyCtrl](https://github.com/VoidedKN0X/CraftyCtrl) | [CraftyCtrl-Linux](https://github.com/VoidedKN0X/CraftyCtrl-Linux) |
| DateCtrl | Calendar for the calendars on your phone and your accounts | [DateCtrl](https://github.com/VoidedKN0X/DateCtrl) | [DateCtrl-Linux](https://github.com/VoidedKN0X/DateCtrl-Linux) |
| DiagCtrl | Offline phone tests and reports | [DiagCtrl](https://github.com/VoidedKN0X/DiagCtrl) | – |
| DocCtrl | Private, offline viewer for PDFs, e-books and comics | [DocCtrl](https://github.com/VoidedKN0X/DocCtrl) | [DocCtrl-Linux](https://github.com/VoidedKN0X/DocCtrl-Linux) |
| **FilesCtrl** (this app) | File manager with NFS, SMB, SFTP, FTP and WebDAV | [FilesCtrl](https://github.com/VoidedKN0X/FilesCtrl) | [FilesCtrl-Linux](https://github.com/VoidedKN0X/FilesCtrl-Linux) |
| FluxCtrl | Native Fluxer chat client with voice and video calls | [FluxCtrl](https://github.com/VoidedKN0X/FluxCtrl) | [FluxCtrl-Linux](https://github.com/VoidedKN0X/FluxCtrl-Linux) |
| FrigateCtrl | Watch and review your Frigate NVR cameras | [FrigateCtrl](https://github.com/VoidedKN0X/FrigateCtrl) | [FrigateCtrl-Linux](https://github.com/VoidedKN0X/FrigateCtrl-Linux) |
| GalleryCtrl | Private, offline gallery with an encrypted vault | [GalleryCtrl](https://github.com/VoidedKN0X/GalleryCtrl) | [GalleryCtrl-Linux](https://github.com/VoidedKN0X/GalleryCtrl-Linux) |
| HomeCtrl | Native app for your Home Assistant | [HomeCtrl](https://github.com/VoidedKN0X/HomeCtrl) | [HomeCtrl-Linux](https://github.com/VoidedKN0X/HomeCtrl-Linux) |
| ImmichCtrl | Photos and backup for your Immich server | [ImmichCtrl](https://github.com/VoidedKN0X/ImmichCtrl) | [ImmichCtrl-Linux](https://github.com/VoidedKN0X/ImmichCtrl-Linux) |
| JellyCtrl | Movies, shows, music and Live TV from Jellyfin | [JellyCtrl](https://github.com/VoidedKN0X/JellyCtrl) | [JellyCtrl-Linux](https://github.com/VoidedKN0X/JellyCtrl-Linux) |
| LijnCtrl | Live De Lijn bus and tram departures | [LijnCtrl](https://github.com/VoidedKN0X/LijnCtrl) | [LijnCtrl-Linux](https://github.com/VoidedKN0X/LijnCtrl-Linux) |
| LinkCtrl | Connect your phone and computer (KDE Connect) | [LinkCtrl](https://github.com/VoidedKN0X/LinkCtrl) | [LinkCtrl-Linux](https://github.com/VoidedKN0X/LinkCtrl-Linux) |
| LumenCtrl | Private, offline photo and video editor | [LumenCtrl](https://github.com/VoidedKN0X/LumenCtrl) | [LumenCtrl-Linux](https://github.com/VoidedKN0X/LumenCtrl-Linux) |
| MailCtrl | Email for Gmail and Proton Mail | [MailCtrl](https://github.com/VoidedKN0X/MailCtrl) | [MailCtrl-Linux](https://github.com/VoidedKN0X/MailCtrl-Linux) |
| MapsCtrl | Private, offline maps and navigation | [MapsCtrl](https://github.com/VoidedKN0X/MapsCtrl) | [MapsCtrl-Linux](https://github.com/VoidedKN0X/MapsCtrl-Linux) |
| MemoCtrl | Notes on your Memos server | [MemoCtrl](https://github.com/VoidedKN0X/MemoCtrl) | [MemoCtrl-Linux](https://github.com/VoidedKN0X/MemoCtrl-Linux) |
| NaviCtrl | Music player for Navidrome servers | [NaviCtrl](https://github.com/VoidedKN0X/NaviCtrl) | [NaviCtrl-Linux](https://github.com/VoidedKN0X/NaviCtrl-Linux) |
| NtfyCtrl | Shared ntfy push service for the Ctrl apps, with topics and history | – | [NtfyCtrl-Linux](https://github.com/VoidedKN0X/NtfyCtrl-Linux) |
| PaperCtrl | Scan and browse documents on Paperless-ngx | [PaperCtrl](https://github.com/VoidedKN0X/PaperCtrl) | [PaperCtrl-Linux](https://github.com/VoidedKN0X/PaperCtrl-Linux) |
| PrintCtrl | Bambu Lab printers through Bambuddy, and Spoolman spools | [PrintCtrl](https://github.com/VoidedKN0X/PrintCtrl) | [PrintCtrl-Linux](https://github.com/VoidedKN0X/PrintCtrl-Linux) |
| ProxCtrl | Manage your Proxmox VE server | [ProxCtrl](https://github.com/VoidedKN0X/ProxCtrl) | [ProxCtrl-Linux](https://github.com/VoidedKN0X/ProxCtrl-Linux) |
| RecorderCtrl | Private, offline voice recorder | [RecorderCtrl](https://github.com/VoidedKN0X/RecorderCtrl) | [RecorderCtrl-Linux](https://github.com/VoidedKN0X/RecorderCtrl-Linux) |
| ReelCtrl | Video and music player for the files on your phone and network streams | [ReelCtrl](https://github.com/VoidedKN0X/ReelCtrl) | [ReelCtrl-Linux](https://github.com/VoidedKN0X/ReelCtrl-Linux) |
| RideCtrl | Offline maintenance, fuel and mod log for your vehicles | [RideCtrl](https://github.com/VoidedKN0X/RideCtrl) | [RideCtrl-Linux](https://github.com/VoidedKN0X/RideCtrl-Linux) |
| SeerrCtrl | Request movies and shows on Seerr / Jellyseerr | [SeerrCtrl](https://github.com/VoidedKN0X/SeerrCtrl) | [SeerrCtrl-Linux](https://github.com/VoidedKN0X/SeerrCtrl-Linux) |
| SendCtrl | Send files and text to nearby devices with LocalSend | [SendCtrl](https://github.com/VoidedKN0X/SendCtrl) | [SendCtrl-Linux](https://github.com/VoidedKN0X/SendCtrl-Linux) |
| ShutterCtrl | Remote control and photo transfer for Canon cameras | [ShutterCtrl](https://github.com/VoidedKN0X/ShutterCtrl) | – |
| SkyCtrl | Weather, air quality, pollen and warnings for your places | [SkyCtrl](https://github.com/VoidedKN0X/SkyCtrl) | [SkyCtrl-Linux](https://github.com/VoidedKN0X/SkyCtrl-Linux) |
| SoundCtrl | JBL headphones and speakers, without the account | [SoundCtrl](https://github.com/VoidedKN0X/SoundCtrl) | – |
| SumCtrl | Offline calculator, unit converter and work tools | [SumCtrl](https://github.com/VoidedKN0X/SumCtrl) | [SumCtrl-Linux](https://github.com/VoidedKN0X/SumCtrl-Linux) |
| SynapseCtrl | Administer your Matrix Synapse server | [SynapseCtrl](https://github.com/VoidedKN0X/SynapseCtrl) | [SynapseCtrl-Linux](https://github.com/VoidedKN0X/SynapseCtrl-Linux) |
| TalkCtrl | Cardo intercom settings, radio and updates | [TalkCtrl](https://github.com/VoidedKN0X/TalkCtrl) | – |
| TapoCtrl | Tapo plugs, bulbs and cameras on your home network | [TapoCtrl](https://github.com/VoidedKN0X/TapoCtrl) | [TapoCtrl-Linux](https://github.com/VoidedKN0X/TapoCtrl-Linux) |
| TextCtrl | Private SMS and MMS messaging | [TextCtrl](https://github.com/VoidedKN0X/TextCtrl) | – |
| TrueCtrl | Monitor and manage your TrueNAS server | [TrueCtrl](https://github.com/VoidedKN0X/TrueCtrl) | [TrueCtrl-Linux](https://github.com/VoidedKN0X/TrueCtrl-Linux) |
| TubeCtrl | YouTube without ads, with SponsorBlock, Return YouTube Dislike and DeArrow | [TubeCtrl](https://github.com/VoidedKN0X/TubeCtrl) | [TubeCtrl-Linux](https://github.com/VoidedKN0X/TubeCtrl-Linux) |
| VaultCtrl | Bitwarden and Vaultwarden password manager | [VaultCtrl](https://github.com/VoidedKN0X/VaultCtrl) | [VaultCtrl-Linux](https://github.com/VoidedKN0X/VaultCtrl-Linux) |
| WakeCtrl | Keep the screen awake, per app or while charging | [WakeCtrl](https://github.com/VoidedKN0X/WakeCtrl) | – |
| WrtCtrl | Manage your OpenWrt router | [WrtCtrl](https://github.com/VoidedKN0X/WrtCtrl) | [WrtCtrl-Linux](https://github.com/VoidedKN0X/WrtCtrl-Linux) |

## License

FilesCtrl is licensed under the [GNU General Public License v3.0](LICENSE). © VKNXWorks

The interface uses your phone's own fonts; no fonts are bundled.

Archive support uses Apache Commons Compress, zip4j and zstd-jni's Java parts under their own licences (Apache-2.0, Apache-2.0, BSD-2-Clause), XZ for Java (public domain / 0BSD), Brotli (MIT) and junrar (unRAR licence: it may only be used to extract RAR archives, not to create them).

FilesCtrl uses libnfs (LGPL-2.1), smbj, sshj and Apache Commons Net (Apache-2.0).
