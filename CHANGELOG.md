# Changelog

What changed in each FilesCtrl version. Every release on the [Releases page](https://github.com/VoidedKN0X/FilesCtrl/releases) also lists the exact changes in that build.

To publish a new version: bump `versionCode` and `versionName` in `app/build.gradle.kts`, add a section here, and push to `main`. Pushes without a version bump only build; they don't make a release.

## 1.21.18 (2027-01-02)

Checked before this release was published, with made-up files and made-up servers on a computer, with builds shrunk like the released one. **On a Samsung Galaxy S9,** mostly with test commands that use FilesCtrl's own network and archive code:

- updated from 1.21.17 with the app lock on: the PIN was kept, and 14 SFTP servers that 1.21.17 had remembered, with a password or an Ed25519 or RSA key and with every kind of server key it knew, opened in this version without a new question, also after the lock was turned off and on again;
- 13 kinds of SFTP server, from today's to ones that only know the oldest ciphers, and 11 private keys, with and without a passphrase; a wrong password, a wrong passphrase and a server whose key had changed were refused;
- NFS 3, 4.0 and 4.2 on a Linux server: names with %, #, ?, umlauts and Japanese letters, 300 new files, writing, reading, renaming, dates and deleting; a file left open for 25 seconds; the server restarted in the middle, where NFS 3 went on and NFS 4 gave an error, as in 1.21.17; and an NFS 3 server that leaves out part of its answer when a file is made;
- SMB 2.1, 3.0.2 and 3.1.1, with signing and with encryption demanded by a Linux server, FTP and WebDAV: names, 40 files, writing, reading, renaming, deleting and a wrong password, the same as in 1.21.17;
- an NFS server that was silent for 35 seconds: FilesCtrl waited and went on once it answered again;
- 30 archives, ZIP, 7z, TAR with every kind of compression, CPIO, single files and RAR from version 2 to 5, unpacked and compared with the originals: 29 were right, and a 7z file made with PPMd can't be opened, as before; nine more, damaged or with links: each damaged one was refused with an error, where 1.21.17 showed two damaged RAR files as if they were whole; RAR5 files that need up to 64 MB of memory opened, and ones that need 128 MB or more were refused with a message;
- the time to unpack each kind, three runs each in turns with 1.21.17: the same;
- a file of 60 MB read from five kinds of SFTP server, three runs each in turns with 1.21.17: 3.0 to 3.6 seconds before and 3.1 to 3.6 now; from an NFS server, 15 runs each: about 2.4 seconds before and 2.7 now with NFS 3, 2.6 before and 2.2 now with NFS 4, with single runs between 2.1 and 4.4.

**On an Android emulator,** with taps: an NFS server added with its address pasted as a URL; folders and a text with %, #, ?, spaces and umlauts in their names opened; files copied from and to the server and compared; a copy of 200 MB ended in the middle, as with "Force stop", and made again, whole and without a leftover; a file on the server replaced; a new folder; a server switched off during a copy and before its folder was opened, with a message within two seconds; RAR archives unpacked, with a password, with hidden names, in several parts, damaged, and ones made to write outside their folder, which wrote nothing there.

**Not tried:** a real server, a cloud, and a real finger.

**This is a security update.** It brings newer versions of the libraries that FilesCtrl uses to talk to servers and to open archives, with repairs for known flaws.

### Security
- **NFS:** a malicious server, or someone pretending to be your server, could make FilesCtrl stop or write into memory it had already given back while a file was read (libnfs 8.1.0, with three later repairs for wrong answers of a server).
- **SFTP:** a malicious server could fill the phone's memory before you were signed in (sshj 0.50.0). Older servers still work: today's ciphers and keys are offered first, the older ones after them. Keys of the ECDSA kind now work too, both for servers and for signing in.
- **RAR:** a damaged archive, or one unpacked with a wrong password, could look complete while a file in it was cut off or wrong (junrar 8.1.2). Now there is an error, and no half file is left.

### New
- **RAR5 archives open,** the kind WinRAR makes by default since version 5, also with a password.
- An address can be pasted as a URL for every kind of server, such as `sftp://alice@nas.example.org/photos`, `smb://…`, `ftp://…`, `nfs://…` or `\\nas\photos`. Until now only WebDAV addresses were taken apart.

### Fixed
- **A folder with a link that leads back to itself opens on NFS 4 servers.** FilesCtrl kept waiting there without end. Now the folder is shown, and such a link says what is wrong with it when you open it.
- A pasted WebDAV address with "%20" or another such code in it opened a folder of the wrong name.
- Of a RAR archive in several parts, only the files that start in the first part are unpacked. FilesCtrl now says so, instead of leaving the others out without a word.
- A cpio archive with a name such as "Grüße" in it opens. Until now it ended in an error.

## 1.21.17 (2027-01-01)

Checked before this release was published, with made-up files and made-up servers on a computer, with builds shrunk like the released one, and without a crash of FilesCtrl. **On a Samsung Galaxy S9,** without internet permission: a copy of a file of 500 MB ended in the middle, as with "Force stop", in 1.21.16 and in this version: 1.21.16 left a part of it under its real name; this version left only a ".filesctrl-part-…" file, which the next copy removed, and that copy was the same byte for byte; a text changed, saved and opened again; updated from 1.21.16 with the app lock on, where the PIN was kept; the lock turned off and on again, each with a restart; three panels at the bottom with the phone on its side, at the normal and the largest text size. **On an Android emulator:**
- ended in the middle: a copy of a file and of a folder, a move to a made-up memory card, making a ZIP and a 7z file, and unpacking; then each of them again, whole, with the contents compared; also a TAR.GZ and a TAR.ZST file, read on a computer;
- a made-up memory card that was full: a copy and a changed text were refused with a message, nothing was left behind and the old text was whole; with room again the text was saved;
- a file with the same name put into the folder during a copy: it stayed as it was, and the copy got the next free name;
- a text saved and opened again on the phone, in a vault, and on SFTP, WebDAV and SMB servers; ended in the middle of a slow save to SFTP and to WebDAV: the old text was whole; on SFTP a file kept its rights; a file in a folder where nothing new may be made was saved straight;
- SFTP and WebDAV servers that refuse names that start with a dot: a copy, an unpacking and a changed text, all the same as the original;
- 500 files of 2 to 3 KB, a server that waits 30 ms before each answer, three runs each, 1.21.16 and this version in turns, in seconds: copying to SFTP 78.5, 79.2 and 79.1 before, 94.4, 96.5 and 96.4 now; unpacking to SFTP 63.5, 63.4 and 63.8 before, 94.2, 95.9 and 95.5 now; copying to WebDAV 40.2, 39.2 and 39.5 before, 50.9, 49.0 and 49.4 now; unpacking to WebDAV 20.1, 20.1 and 19.7 before, 51.7, 50.7 and 50.3 now;
- numbers with a point or a comma, too large ones, words and empty fields typed key by key in a network location and in "Rename all…", in 1.21.16 and in this version, saved and still right after a restart;
- every field with the keyboard open, in English upright and on its side, and in German with the largest text on its side.

**Not tried:** NFS, a cloud, a real server, storage that is really full, and a real finger.

### Fixed
- **A copy that is cut off no longer leaves half a file that looks finished.** When FilesCtrl was ended in the middle of a copy, a move, an unpacking, or while making an archive or saving a file from another app (by Android, by "Force stop" or by an empty battery), the half file had the real name. Now a new file is called ".filesctrl-part-…" until it is whole, and gets its name then.
- What an ended copy leaves behind is removed by the next one into that folder: only files that this FilesCtrl made itself, never those of another device. An ended unpacking also leaves its folder; the next one gets a folder of its own, and you can delete the first.
- When a file with the same name turns up in the folder while yours is still being copied, it isn't overwritten: yours gets the next free name, and FilesCtrl says so. If you chose "Replace", yours takes its place, as before.
- **Saving a changed text no longer writes over the old one while it is being saved.** The new text is written next to it and takes its place when it is whole. When FilesCtrl is ended meanwhile, or there is no room, the old text is still there.
- A server that refuses such a name, or renaming, gets its files straight under their own names, as before.
- **Many small files take longer to a server,** because each one is first written under that other name, looked at, and only then given its own. With 500 small files and a slow made-up server, copying took about a quarter longer, unpacking half as long again to SFTP and two and a half times as long to WebDAV. One large file needs only these few extra questions.
- **A number is kept as you type it.** In a network location's port, time limit and IDs, in "Count from" of "Rename all…" and in "Go to offset", a point or comma was left out: 1.5 became 15. A number that can't be used is now marked, with the reason, and saving or renaming waits until it is right.
- Panels at the bottom keep a fixed distance from the top now. In another Ctrl app, one that was almost as tall as the screen stopped reacting to taps and Back; in FilesCtrl that wasn't seen.
- With the phone on its side, large text and the keyboard open, "Go to offset" and the text editor now show what you type: the title makes room while the keyboard is open.
- When a name exists already, a tap on the words "Replace", "Keep both" or "Skip these" chooses it. Only the small circle did.

## 1.21.16 (2026-12-31)

Checked before this release was published, with made-up files and made-up network locations, and without a crash of FilesCtrl. **On a Samsung Galaxy S9,** with copies shrunk like the released one, all but the first of them without internet permission:

- a server's key learned while the app lock was being turned off, in copies that wait on purpose at that moment, with a made-up SFTP server on a computer: after the next start 1.21.15 had lost the saved passwords and a private key; this version still had them, and the new server key;
- updated from 1.21.15 with the app lock on and a saved network location: the PIN and the location were kept, a wrong PIN was refused, and the lock was turned off and on again, each with a restart;
- every field and switch of an NFS, SMB, FTP, SFTP and WebDAV location, and the switches in Settings, changed, saved and there after a restart;
- the settings and a network location saved to a file, which holds no password, and read into an emptied FilesCtrl, where ten switches and the location were as before; "Colour from wallpaper", "Reduce transparency" and "Open Android/data and Android/obb" aren't in that file;
- a text file changed, a folder made into a ZIP file that a computer opened, a file renamed;
- a new folder with the phone on its side and the keyboard open: the name in sight, "Create" above the keyboard after one swipe.

**Not tried:** files on a real server or in the cloud, a real finger, and TalkBack itself; that each switch tells whether it is on was read from what the app hands to it.

### Fixed
- **Turning the app lock off can no longer cost you the passwords of your network locations.** If a connection learned a server's key in the very moment the lock was turned off, the passwords and private keys were saved again with the lock's key, which was about to be deleted. After that they couldn't be opened, and you had to type them again. That moment is very short. It was found by reading the code, and seen in copies that wait on purpose at that moment.
- Found by reading only: when you saved a changed network location while a connection to it was still being made, that connection could put the old details back.
- With the phone on its side and the keyboard open, a question with a field to type in shows the field, and its buttons can be scrolled to.
- A screen reader such as TalkBack now says of each switch in Settings whether it is on or off.

## 1.21.15 (2026-12-31)

Checked before this release was published, with test copies that can't use the internet and made-up files, and without a crash of FilesCtrl. **On a Samsung Galaxy S9,** with copies shrunk like the released one: updated from 1.21.14 with the app lock on, where the PIN was kept; a new folder made, which was on the phone and in sight in the list; the text above a vault's files, whole; the app lock turned off and on again, each with a restart; pages at the largest text upright, and on their side at the largest and at the normal text. **On an Android emulator,** with copies that measure every page: German and French at the largest text upright, German on its side at the largest and at the normal text, with the menus, lists and questions open. **Not tried:** files on a real server or in the cloud, and a real finger.

### Fixed
- **A folder with a Cryptomator vault says in full what it is.** The text above its files was cut off after two lines, also at the normal text size.
- **A file's "Properties" and "Checksums" show its whole name.** A long one ended in dots there too, so that it could only be read by renaming the file.
- **A new folder or file is in sight right after you made it.** At the top of the list it was put above the first row, where you only saw it after scrolling up.
- With large text, names of files, folders and places, and other titles and details, get more lines instead of ending in dots.
- With large text, "Allow" stands under the text about blocked notifications, which was squeezed into a narrow strip beside it.
- With large text, the button that picks a folder says in full what it does: it has the whole width, with "Cancel" under it. The two buttons for synchronising stand under each other too. A message there, for example about an empty folder, can be scrolled to its end with the phone on its side. The hint in the search field stands on two lines instead of being cut off. The count of what you have selected gets smaller letters; where even that is too wide, only the number stands there.

## 1.21.14 (2026-12-29)

Checked before this release was published, with test copies shrunk like the released one and made-up servers on a computer, and without a crash of FilesCtrl. On a Samsung Galaxy S9, with a copy that can't use the network: updated from 1.21.13 with the app lock on, the PIN was kept; the lock was turned off and on again, each with a restart. On an Android emulator: SFTP servers with a password and with a key and passphrase, with the app lock on: after Android had ended FilesCtrl behind the server's page, the PIN and "Save" without touching anything, both still connected (1.21.13 had lost the password as well as the key); with only the name changed, with a typed passphrase that was gone and typed again, and with a key chosen again as well; a made-up SMB server: looked at, a file taken and a file put, both whole; .tar.br archives opened and unpacked whole, .br files opened, and one that isn't Brotli gave a plain message; in German at the largest text, the question before saving the settings could be read to its end, with its tick box; three made-up files were renamed to capital letters in one go, with the choices readable in large text; "Forgot PIN?" in four languages, in normal and the largest text, upright and on its side, showed its last word and whole buttons; the page behind a list followed a change between light and dark. **Not tried:** a real server, a real finger, a phone with full storage, and on the Galaxy S9 everything named here for the emulator only.

**Correction (31 December 2026):** this text says that "Forgot PIN?" showed its last word in four languages, in normal and the largest text, upright and on its side. The end had not been proven then, and in normal size it had run in English only. It was seen afterwards, with a shrunk copy of this version on a Samsung Galaxy S9: the last letter and both whole buttons in all four languages, in both sizes, upright and on its side.

### Fixed
- **A network server's saved password and key are no longer erased.** With the app lock on, Android could end FilesCtrl while a server's page was open. After the PIN the password was empty there, and "Save" stored it that way. Now an untouched password or key stays as it was saved, and one you had typed that is gone is named.
- **Brotli archives (.br and .tar.br) open again.** FilesCtrl refused every one of them.
- What you had typed for a new server is still there after Android ended FilesCtrl, except passwords and keys.
- With the phone on its side, or with large text, a question uses more of the screen and scrolls as a whole, so that a long one can be read to its end. Buttons that don't fit beside each other stand under each other.
- When renaming several files in large text, "UPPER CASE" no longer stands letter under letter.
- A change between light and dark no longer restarts the page you are on.

## 1.21.13 (2026-12-27)

Checked before this release was published, with test builds shrunk like the released ones and a made-up WebDAV server on a computer; no crash was logged. **On a Samsung Galaxy S9:** after updating from 1.21.12 with the app lock on, the PIN and the network place were kept, also after a restart. A file sent to a server that didn't confirm it: FilesCtrl said whether it was there or not, and the original stayed. **App lock:** off and on again, each with a restart; Cancel and Back tapped while it was being saved; the PIN page with the phone on its side, in Dutch and German with large text, where digits already typed stayed; turning on the fingerprint (a made-up finger) asked for the PIN first and stayed off after a wrong PIN, Back and Cancel; "Forgot PIN?" to the end, and a new network place after it. "Lock again" was given another value. A settings backup with the network place, and a changed text saved as a copy, were whole although Android had ended FilesCtrl while the file page was open. **Looks:** the pages in the light theme and with large and the largest text, and the first page in Dutch, German and French. **On an Android emulator, with test commands:** **Turning the lock off** with several servers and vault passwords saved: all could still be read, also after a restart. When saving failed, or one saved password couldn't be opened, the lock stayed on and no file changed. When the app locked at that same moment, before, during or after the change, or was ended halfway, the lock stayed on, and after the next unlock all passwords could be read and were encrypted with the lock's key again; that also went for passwords left as plain text by a very old version. An unlock with nothing left to do wrote nothing. **An upload that the server didn't confirm**, as a copy and as a move, with nothing there, half of it, all of it, and no answer about it either: the message was right each time, nothing was deleted on the server when nothing or everything was there, and the original always stayed. **Files chosen on Android's file page, with FilesCtrl ended by Android while that page was open:** a settings backup held the servers and bookmarks, without passwords, like one made normally; with unreadable settings or an unreadable list of servers a new file didn't stay behind and an earlier one was unchanged. "Save a copy" in the text editor held the changed text, byte for byte, also with the phone turned meanwhile, in UTF-8 with its mark and in Windows-1252; after Cancel the changed text was back in the editor. A changed text of 120,000 characters, and one from an open vault, weren't saved: FilesCtrl said so and left no file. The settings page was also looked at in Dutch, German and French with the largest text. **Not tried:** a real server, a real finger, a phone whose secure storage really doesn't answer, and vaults apart from their saved passwords and one text file.

### Changed
- **Turning on fingerprint unlock asks for your PIN first.** That way nobody can add their own finger while the app happens to be open. If it is on already, nothing changes.

### Fixed
- **A backup keeps your servers and bookmarks when Android closes FilesCtrl while you choose the file.** Before, it was then saved without them and didn't say so. Found by reading the code.
- "Save a copy" in the text editor also works when Android closes FilesCtrl while you choose the file. Before, that left an empty file and your changes were gone. Found by reading the code.
- When the phone's secure storage doesn't answer for a moment while you turn the lock off, the lock stays on. Before, a saved vault password could be left behind that could never be opened again. This was found by reading the code, never seen.
- Turning the lock off is refused when the app locks at that same moment.
- When turning the lock on or off is cut off halfway, saved passwords that were left without the lock's own encryption get it back at the next unlock. Also found by reading the code.
- Back and Cancel no longer leave a PIN page while your PIN is being checked or saved. The page says "Saving…" meanwhile.
- The PIN keys no longer move when a longer message comes or goes.
- With the phone on its side, the PIN keys are beside the title. Before, some or all of them were below the edge of the screen.
- The message when "Forgot PIN?" couldn't delete everything is short enough to be read whole.
- When your settings, or your servers and bookmarks, can't be read, saving them to a file says so and leaves no empty file behind.
- When a server doesn't confirm a copied or moved file and nothing of it is there, FilesCtrl says just that. Before, it said that what was there of it was removed.
- With large text, long texts in the settings are no longer cut off with dots.
- The chosen value of "Lock again" and "Lock vaults" is now under the title. With the largest text it left no room, and the title was gone.
- Some long messages at the bottom of the screen are shorter, so the outcome can be read whole.

## 1.21.12 (2026-12-26)

Checked before this release was published, with test builds shrunk like the released ones and a made-up WebDAV server on a computer that closes a connection after one second without a request; no crash was logged. Each change was made at least three seconds after the last request. **On a Samsung Galaxy S9:** after updating from 1.21.11 with the app lock on, the PIN and the server were kept, and after a wrong PIN the keys looked whole. One file, a folder of five files and a new folder each arrived once and whole. A file that the server refused was reported in Transfers, and nothing of it stayed on the server; a refused new folder was reported too. When the server took a file without an answer, FilesCtrl found it there with its whole size and said so; for a new folder it said that it isn't known. The file sent after that arrived whole. The Files, Places and You pages were opened, and the app lock was turned on and off, each time with a restart. **On an Android emulator:** the same, in a build without the NFS part, which doesn't run there; after the change without an answer a folder of five was sent instead of one file. Only there: the first page in Dutch, German and French, and the Files and Places pages with large text and in the light theme. The fault itself wasn't seen: in three tries with 1.21.11 on the emulator the change arrived. **Not tried:** a real server, NFS and the fingerprint.

### Fixed
- **A change or an upload no longer fails because the WebDAV server closed an idle connection.** Many servers close a connection after a few seconds without a request. The next change could then be sent on it and never arrive, and FilesCtrl showed an error, also for a file it wanted to send. Every change and every single file now gets a new connection, and still goes out once. Files sent right after each other share one.
- After a wrong PIN, some of the keys you had pressed lost their background.

## 1.21.11 (2026-12-25)

Checked before this release was published, on a Samsung Galaxy S9 with test builds shrunk like the released ones and a made-up WebDAV server, without a crash. A file was moved to that server, which ended the connection instead of confirming it. 1.21.10 deleted the file on the server again although it had arrived whole, and said to look first. This version left it there and said so. When only half of it had arrived, or nothing, it said that it isn't there whole and removed what there was. The original stayed on the phone each time, and a move that the server did confirm went as before. The whole message could be read in Transfers. Also seen: updating from 1.21.10 with the app lock on, turning the lock off and on again, and "Forgot PIN?" to the end. **Only in automatic tests:** a server that doesn't answer the second question either. **Not tried:** a real server, other kinds of servers than WebDAV, and a whole folder.

### Fixed
- **When a server doesn't confirm a copied or moved file, FilesCtrl looks what is there and says that.** A file that is there with its whole size is left there. Until now it was deleted again, while the message said to look first. What isn't there whole is removed, as before. When FilesCtrl can't look either, it deletes nothing. The original stays in every case.
- Transfers shows the whole reason when something failed, not only its first two lines.

## 1.21.10 (2026-12-25)

Checked before this release was published, on a Samsung Galaxy S9 with test builds shrunk like the released ones and a made-up WebDAV server that ended the connection right after an upload, without a crash: 1.21.9 then said "Saving failed" although the whole file had arrived. This version says that it isn't known and to look first, both when the file had arrived and when it hadn't; the text stayed in the editor, and a file being moved stayed on the phone. Also seen: updating from 1.21.9 with the app lock on, turning the lock off and on again, and "Forgot PIN?" to the end. **Only in automatic tests:** something other than the server answering, comparing with an older file of the same name, and a lock that can't be turned off because nothing can be saved. **Not tried:** a real server.

### Fixed
- When something other than the WebDAV server answers a change, FilesCtrl only says that nothing was changed when it has seen that. If it can't look, it says that it isn't known, and to look first.
- When a WebDAV upload went out whole but the connection ended before the answer, FilesCtrl said that saving failed. It now says that it isn't known. A move keeps the original.
- **An older file with the same name is no longer taken as proof that saving over it worked.** In such a case FilesCtrl compares what is on the server with what it sent.
- Turning the app lock off only counts once that is saved. When it can't be, the lock stays on, your PIN keeps working and FilesCtrl says so.

## 1.21.9 (2026-12-25)

Checked on a test phone (Galaxy S9, Android 16) with made-up servers, bookmarks and vault passwords. 1.21.8 showed empty lists when their files were damaged, and saving a new server then wrote over them. After the update to 1.21.9 everything was still there. With one of the two copies damaged, everything stayed. With both damaged, FilesCtrl said so, saved nothing over them and refused a backup; once the files were readable again, everything was back. "Start over" with the settings and "Start without them" with the servers kept the damaged files. With both copies of the app lock damaged FilesCtrl stayed locked, and the same PIN opened it once they were readable. Not tried on the phone: a real network server, "Forgot PIN?", restoring a backup, and a full storage.

### Fixed
- **What can't be read is no longer taken for empty.** When the file with your saved servers, your bookmarks or your vault passwords was damaged, FilesCtrl showed an empty list, and the next change wrote over what was there. FilesCtrl now keeps a second copy of each, encrypted like the first, and uses it when the first is damaged. If both can't be read, it says so, writes nothing over them, and only starts without them when you choose to.
- **A damaged lock file no longer turns the app lock off.** The lock stays on and your PIN is checked with the second copy. If that can't be read either, the lock page offers the reset with the phone's screen lock.
- **A settings backup is complete or not made at all.** A backup with servers and bookmarks, made while these couldn't be read, contained empty lists without saying so. If you have such a file, make a new one. Restoring a file with a damaged list is refused now, and nothing is changed.
- **Damaged settings no longer turn "Hide in screenshots" off without a word.** Your settings have a second copy too. If neither can be read, FilesCtrl says so, keeps everything hidden and doesn't save changes until you try again or start over.
- The app lock stays off after you turned it off, also when an older lock is kept for passwords that only it opens and the list of locks is damaged.
- When a vault password couldn't be saved, FilesCtrl says so.
- A server you remove, and a vault password you have FilesCtrl forget, only count as gone when they are gone from the phone. When that fails, for example because the storage is full, FilesCtrl says so; until now they came back at the next start.
- **A sign-in page is not an answer.** When something in between, such as the sign-in page of a proxy, answered a change on a WebDAV server, FilesCtrl took it as done. Now it looks whether it was.
- When the connection to a server is lost, the message says so in plain words, and a file that had to stay is mentioned by name.

## 1.21.8 (2026-12-25)

Moving files to a server could lose them when the connection broke halfway. FilesCtrl then deleted the original although the copy on the server was incomplete or even empty. If you moved files to a WebDAV server (Nextcloud, for example) with an earlier version, look whether they can be opened there; a file of 0 bytes is a sign of this fault.

Checked before this release was published, on a Samsung Galaxy S9 with made-up files, a stand-in WebDAV server that breaks off or doesn't answer, and test builds shrunk like the released ones. Version 1.21.7 lost files this way: a move that broke halfway, of one file, in a folder and with "Replace", said "Done" with an empty file on the server and the original gone. Also seen on 1.21.7: "Try again" took another file of the same name and size for its own, "Replace" between two addresses of the same server deleted the file, and one of two files with the same name was written over. With 1.21.8, after updating with the app lock on, the originals stayed each time and "Try again" finished the move. Also tried: copying, moving, replacing, renaming, deleting a full folder and synchronizing both ways, with checksums compared; a lost answer to a move and to a delete; a save that broke off, from the text editor and from another app; and a vault on that server, with a whole and a cut-off file, with and without sizes from the server. Only tested on a computer: FTP connections that break, files into a vault, and read-only servers. SFTP, SMB and NFS were not tried with a broken connection, and no real server was used.

### Fixed
- **A move only deletes the original when the whole file has arrived.** FilesCtrl compares what it read, how big the original is and how big the copy is. This goes for every kind of server, and for this phone. When the size can't be read, or anything else is in doubt, the original stays and FilesCtrl says which files stayed and why. A folder goes only when everything in it was moved; what was added or changed during the move stays.
- **An upload is no longer sent a second time on its own.** When the connection to a WebDAV server broke, the rest of the file, often nothing at all, was sent again and stored as the whole file. Other changes on the server, such as renaming, also go out once. When their answer is lost, FilesCtrl looks what is there before it goes on.
- **"Replace" keeps the old file until the new one is complete.** It also notices when both folders are the same place, for example the same server saved twice: until now that deleted the file. Copying or moving a folder into itself that way is refused.
- **"Try again" only skips what this job copied itself,** not another file that happens to have the same name and size.
- **Two files with the same name from different folders** no longer replace each other; the second gets a number.
- **A file opened from a server and changed in another app is not lost when sending it back fails.** Your version goes to Download on this phone, and a notification says so.
- **The text editor says when a file on the server may be incomplete** after a failed save, in a window that stays until you close it. Your text stays open, so you can save again.
- **"Replace" never throws away the last copy.** When the old file couldn't be deleted, the new one is only removed if the original is certainly still there; otherwise FilesCtrl keeps it and gives its name.
- **A vault file that was cut off no longer looks like an empty file of 0 bytes.** FilesCtrl already refused to open or move it, but another app got an empty file. Now that app gets an error. The same goes for a vault on a server that gives no sizes; FilesCtrl itself opens those files as before.
- **Synchronizing deletes last,** and only when everything before it was copied and checked.
- An FTP download that ends early is an error, and so is a folder that couldn't be listed. NFS says when the connection was lost while writing.
- Deleting a folder on a WebDAV server deletes what FilesCtrl listed, not what someone else added meanwhile.
- **Renaming "a.txt" to "A.txt"** no longer writes over another "A.txt" in places where these are two files, such as other apps' folders through Shizuku. Your phone's shared storage doesn't tell them apart and wasn't affected.

## 1.21.7 (2026-12-24)

Some phones no longer give apps the keys they keep in the phone's separate security chip after a system update. FilesCtrl could then save over your network places without their passwords.

Checked before this release was published, on a Samsung Galaxy S9 with made-up places, passwords and an SSH key, and test builds shrunk like the released ones. The S9 has no separate security chip, so lost and busy keys, the fingerprint and the phone's screen lock were stand-ins. Tried: updating from 1.21.6 with the app lock on, closed by force at each step of the move to the new key; keys that are lost, busy and back again; adding places without the old ones; resetting the lock, closed by force before and after the switch; two resets in a row, with both old PINs; deleting the old passwords; "Forgot PIN?"; saving a new password while the key of the old ones is lost; and turning the phone with a half-typed folder name.

### Fixed
- **Network places, bookmarks and saved passwords that can't be opened are never overwritten.** They stay on the phone, FilesCtrl says so on Places, and they are back as soon as the key works. "Start without them" is your own choice, only offered when trying again didn't help; what couldn't be opened is still kept, and joins the new list if the key ever works again.
- **Your PIN is no longer called wrong when the phone's key is the problem.** The lock page says what is going on, and such a try doesn't count. Your fingerprint still opens FilesCtrl; you then choose a PIN again and your saved passwords stay. Without the fingerprint you can reset the lock with your phone's screen lock: your network places, bookmarks and settings stay, and you choose a new PIN. Only on a phone without a screen lock is "Forgot PIN?" the one way left; it says first what it erases.
- **After such a reset nothing is thrown away.** The saved passwords, SSH keys and vault passwords only the old lock opens stay on the phone, locked, and FilesCtrl asks for them again. If the phone can use the old key again, "Open old passwords" in Settings brings them back with your old PIN or fingerprint; what you saved again since then stays as it is. They can also be deleted there. Check that you have your SSH keys and vault passwords somewhere else too: the old key may never work again.
- **A network place whose password or key can't be opened isn't tried without it.** It says that it asks for the password again.
- **A new password for such a place is really saved,** and its SSH key stays when you only type a new password.
- **A new password can always be saved,** for places and for vaults, also when the phone lost the key that encrypts them. Until now that failed every time, with an error. FilesCtrl makes a new key for it and keeps the old one.
- **Nothing of these is ever saved unencrypted** when the phone's secure storage doesn't answer.
- The app lock can't be turned off while something it protects can't be opened.
- **Turning the phone keeps what you were typing** in a box such as New folder, and the list as it was.
- **A save that can't be put in its place no longer removes the copy that was there.**

### Changed
- What can still be opened moves by itself to a new key that isn't in the separate security chip, one step per start, so another system update can't lock it the same way.

### Good to know
- What was encrypted with a key the phone really lost can't be opened by any version of FilesCtrl. It is kept on the phone in case the key comes back.

## 1.21.6 (2026-12-23)

Checked before this release was published, with test builds on a Samsung Galaxy S9 and made-up folders: updating from 1.21.5 with the app lock on keeps a saved network place, and tapping the active Files tab in a long folder list goes back to the top. The Places page was too short to scroll, so it was not tried there.

### Fixed
- **Tap the tab you're on to go back to the top** of its page, in the bar at the bottom and in the side rail in landscape. Until now that did nothing.

## 1.21.5 (2026-12-23)

Checked before this release was published: test builds of this version on a Samsung Galaxy S9 without a screen lock, with made-up data. Updating from 1.21.4 with the app lock on kept a network location with its password. A reset with the app closed right after confirming left nothing of FilesCtrl behind, and files in the phone's own storage were untouched. Not tried: confirming with a phone's screen lock, and unlocked vaults.

### Changed
- **"Forgot PIN?" erases everything FilesCtrl keeps on the phone:** your network locations with their addresses and user names, saved passwords and keys, bookmarks and settings. Until now the locations stayed, so one without a password could still be opened. Your own files are never touched: not on the phone, not in your vaults and not on your servers. The page lists what goes and asks twice. The reset is written down first, and one that was cut off is finished at the next start.

## 1.21.4 (2026-12-23)

### Changed
- FilesCtrl no longer holds up its first screen while it reads the saved servers and bookmarks. Only a list that shows them waits for them. On our test phone the opening time stayed the same.

## 1.21.3 (2026-12-21)

Checked on a test phone (Galaxy S9, Android 16) against local test servers (WebDAV, SFTP, FTP, SMB), updating from 1.21.2 with servers saved.

### Faster
- **FilesCtrl starts quicker.** Setting up the encryption library for SFTP and SMB no longer holds up the first screen; it is ready before any connection is made. On the test phone a cold start went from about 640 ms to about 540 ms.

### Fixed
- **The floating tab bar blurs what is behind it**, as in the other Ctrl apps. Before, file names showed straight through it.
- **Places with large text or in German, French and Dutch:** the free space in the ring keeps its unit ("55,49 Go" instead of "55,49 …"), the label and "Open" above it no longer run into each other, and the line under the ring stays centred when it needs two lines.
- **"WEBDAV" is written in full** in the list of servers (it was cut to "WEBD…" and touched the server's name), every server's name starts at the same place, and "Not encrypted (HTTP)" may take a second line instead of being cut off.
- **SMB: a refused share list says "permission denied"** instead of "SMB2_CREATE returned 3221225506".
- **FTP: "permission denied" and "folder not empty" are no longer reported as "not found".** The server's own words are shown unless the file really is gone.
- French: small files read "218 o" instead of "218 octet(s)".
- The current tab always shows its name when there is room for it.

### Security
- **Plain HTTP for WebDAV is only accepted for a server on your own network or VPN.** For an address on the internet FilesCtrl now refuses to switch HTTPS off and says why. A server you accepted earlier keeps working and stays marked "Not encrypted (HTTP)".
- The keyboard is asked not to learn from what you type in FilesCtrl. Words it already knows are still suggested.
- Releases are signed with APK Signature Scheme v3 as well as v2, with the same key: updates install as before.
- Every release build is checked for new permissions, for libraries with known vulnerabilities, and for leftover logging.
- **Four libraries with known flaws were updated:** the RAR reader (junrar 7.6.1), the SFTP library (sshj 0.40.0, which also drops an Ed25519 library with a known weakness), Guava 33.7.2 and Commons Lang 3.18.0. Opening a RAR archive, SFTP with a saved host key and the SMB share list were checked again on the phone.

### Smaller
- Only the app's four languages are packed for the libraries' own texts.

## 1.21.2 (2026-12-15)

Checked on a phone (Android 17): the tab bar at large text and display size, landscape, and opening the transfers list from its notification.

### Fixed
- **A home screen shortcut or the transfers notification works after Android closed the app in the background.** Opening FilesCtrl that way after Android had ended it to free memory could show the app without the folder or the transfers list it was asked for. An intent the app already handled is never taken twice.
- **Large text and display size: both tabs always fit.** The selected tab's label now gives way (it is left out when it doesn't fit whole) instead of pushing the other tab out of the bar. The tab keeps its name for TalkBack.
- **Landscape: nothing sits under the navigation buttons or the camera cutout.** Screens now keep clear of the side the phone's navigation bar and cutout are on; the background still runs edge to edge.
- **No "save password?" prompts for archive and vault passwords.** Other apps' autofill services are no longer offered an archive's or a Cryptomator vault's password to save as if it were a login.
- **No stale font credit.** The About list no longer names fonts the app stopped bundling in 1.21.0 (it uses your phone's fonts); the README says the same.

## 1.21.1 (2026-12-15)

Built and checked by CI only: nothing in this release had been run on a phone when it was published.

### Changed
- **The floating tab bar sits lower.** It is now 12 dp above the navigation bar instead of 28 dp, so it sits closer to the bottom edge and covers less of the screen. Everything that floats above it (buttons and pop-up messages) and the room left at the end of lists move down with it, so the gaps stay the same.

### Documentation
- README: the Ctrl series table now lists DiagCtrl, the new offline phone test and report app. Docs only; the app itself is unchanged.
- README: the Ctrl series table now lists AuthCtrl, the new offline two-factor authenticator (TOTP, HOTP, Steam, Yandex and mOTP codes in an encrypted vault, with Aegis-compatible backups). Docs only; the app itself is unchanged.

## 1.21.0 (2026-12-04)

Built and checked by CI only: nothing in this release had been run on a phone when it was published.

### New
- **A hidden easter egg.** A folder called "secret" gets a wiggling padlock instead of the folder icon.

### Changed
- **System fonts only.** The app no longer bundles its own fonts: numbers, IDs and other fixed-width text now use your phone's built-in monospace font, and everything else uses the system font as before. The app is a little smaller too.

## 1.20.0 (2026-12-04)

Built and checked by CI only: nothing in this release had been run on a phone when it was published.

### Changed
- **New look: Ctrl Tonal.** The background glows are gone. Every screen is built from deep, dark tones in one colour family (soft light ones in light mode), with cards as solid rounded blocks one tone above the background instead of glass.
- **Colours follow your wallpaper.** With "Colour from wallpaper" on (the default), the background, cards, text tones and accent all come from your wallpaper. Turn it off in Settings and the same tones are worked out from the app's own colour instead.
- **Buttons and the selected tab** use the accent: main buttons are filled with it, and the selected tab sits on a soft pill of a deeper accent tone instead of a white (or black) pill.
- **Tab bar** is more see-through over the screen content, in the new bar tone. "Reduce transparency" in Settings makes it solid.
- **Switches** are one solid accent colour when on (no more two-colour gradient).

## 1.19.0 (2026-12-03)

Built and checked by CI only: nothing in this release had been run on a phone when it was published.

### New
- **New look: Ctrl Island.** Cards and settings lists now sit in frosted-glass islands with rounded corners and a thin edge, over a true-black (or light) background with soft glows in two colours. Text inside cards keeps clear of the edges.
- **New app icon.** A drawn blue folder with papers inside on a tile that follows your phone's theme: light in light mode, dark graphite in dark mode. With themed icons turned on, it takes your system colours like the other icons.
- **Reduce transparency** (Settings): turns the glass into solid panels and switches off the blur, if you find it easier to read or want to save a little battery.

### Changed
- **Colours from your wallpaper are now on by default.** The accent and the second glow colour come from your wallpaper (Material You). To keep the app's own sky blue, turn off "Colour from wallpaper" in Settings; if you had turned it off before, it stays off.
- **Switches** run from the accent into the second colour when on, the knob is white and springs across, and the phone gives a light tick when you flip one.
- **Tab bar**: the floating tab bar is glass with a thin edge, and the selected tab is a soft tint of the accent instead of a solid white (or black) pill.

## 1.18.2 (2026-12-03)

Built and checked by CI only: nothing in this release had been run on a phone when it was published.

### Fixed

- **Text and icons are readable again.** The previous version made screen backgrounds see-through to show the glow, and on those screens text and icons without their own colour, such as screen titles, list names and top-bar icons, fell back to black on the dark background. They use the theme's text colour again.
- **No more bright blocks in lists.** Every row drew its glow past its own edges, so the rows stacked their glow on top of each other and the top of a list showed a bright, hard-edged block of colour. Each row now draws only its own part of the glow, so the glow looks the same as on the rest of the screen.
- **Labels above the big number are no longer cut off.** The first and last letters of the small labels at the top of the main card (for example the label on the left and the sort order on the right) were clipped by the card's rounded corners, left over from when the card had a box.

## 1.18.1 (2026-12-02)

Built and checked by CI only: nothing in this release had been run on a phone when it was published.

### Fixed

- **The status bar is no longer black.** The app asked Android to paint the status bar (and the navigation bar) a solid colour, which your phone draws over the app. Both are now see-through, so the accent glow carries on behind the clock and icons, and the gesture bar sits over the app instead of a black strip.
- **The glow on every screen.** Screens, top bars, tab rows and the lock screen used to paint a plain background over the accent glow, so it only showed on some screens, or only behind the status bar. They now draw the same glow, lined up with the rest of the app, so it looks the same everywhere and nothing shows through when a list scrolls under a top bar.
- **A softer status bar over pictures.** The layer behind the clock is now slightly see-through (92%), so over a backdrop or artwork it reads as a soft shade rather than a solid band, while text that scrolls under it stays hidden.

## 1.18.0 (2026-12-02)

Built and checked by CI only: nothing in this release had been run on a phone when it was published.

### Changed

- **The status bar follows the theme.** The strip behind the clock and icons now shows the app's soft accent glow over its background instead of plain black (or white), and lists scroll softly under it instead of stopping at a hard edge.

## 1.17.0 (2026-12-02)

Built and checked by CI only: nothing in this release had been run on a phone when it was published.

### Changed

- **Your phone's own font.** All text now uses your phone's system font (Roboto, or the font your phone maker uses) instead of the bundled Instrument Sans, so the app matches the rest of your phone. Numbers and code keep JetBrains Mono. The app is a little smaller because it no longer carries its own font.
- **A floating tab bar.** The tab bar at the bottom is now a rounded pill only as wide as its tabs, centred, slightly see-through with a soft shadow and no outline. The selected tab is a round white pill (black in light mode) with its name; the others show just their icon.
- **A smaller tab title.** Each tab's title is now 24-point semibold instead of the big bold heading, and sits right under "FilesCtrl", so lists start higher on the screen.
- **Icons in small tiles.** Icons in lists and settings sit in small rounded grey tiles, and grey icons are drawn in the text colour so they're easier to see.

## 1.16.1 (2026-12-02)

Built and checked by CI only: not yet run on a phone when it was published.

### Fixed

- **The paste bar has its background back.** The previous version made the floating paste bar see-through along with the list boxes, so it was hard to read over the files under it.

## 1.16.0 (2026-12-02)

Built and checked by CI only: nothing in this release had been run on a phone when it was published.

### New

- **Colour from wallpaper.** A new switch in Settings, "Colour from wallpaper", lets FilesCtrl use your wallpaper's colour (Material You) as its accent instead of its own, for the glow, switches, highlights and anything else in the accent colour. It's off by default; black, white and the rest of the look stay the same.

### Changed

- **No more boxes.** Lists, settings groups, cards and stat tiles no longer sit in grey boxes: everything is straight on the background, separated by spacing and thin lines, like AdCtrl.
- **The big card at the top is no longer a coloured box.** Its big number and text now sit straight on the background in white (black in light mode), with the accent kept for highlights.
- **A simpler header.** The top of each tab shows "FilesCtrl" small and grey instead of the capitalised wordmark.
- **Your phone's storage shows as a glowing ring.** On Places, the share of storage in use is now a ring that fills to match, with the free space as a big number inside and "x free of y" under it, like the ring in AdCtrl.

## 1.15.0 (2026-12-02)

Built and checked by CI only: nothing in this release had been run on a phone when it was published.

### Changed

- **A new look: Pulse.** FilesCtrl gets the calmer, more modern design that AdCtrl got first, replacing the violet "Signal" look. Dark mode is now pure black with deeper, borderless cards; light mode is a soft cool white. Dark or light still follows your phone.
- **A colour of its own.** FilesCtrl's accent is now sky blue instead of violet, so each Ctrl app is easy to tell apart while they all share the same look.
- **The selected tab is a white pill** (black in light mode) in the tab bar, instead of a violet one.
- **Main buttons are white pills** (black in light mode) instead of violet rounded rectangles.
- **Selected chips are white pills** (black in light mode) instead of violet.
- **Rounder controls.** Switches, chips, small buttons and the profile picture are now fully round.
- **A new font.** Text uses Instrument Sans instead of Space Grotesk, and small labels use it too instead of a monospaced font, so the app reads more calmly.
- **Cards no longer have outlines**; they stand out from the background by their colour alone.

## 1.14.3 (2026-11-22)

Built and checked by CI only: nothing in this release had been run on a phone when it was published.

### Fixed

- **The built-in audio player now plays files from your servers.** Tapping an audio file on a server (SFTP, SMB, FTP, WebDAV, NFS…) with the built-in viewer on always showed "can't play" instead of playing it, and audio inside an archive, a vault or a Shizuku folder could freeze the screen while it opened. The file is now opened in the background before playback starts, the same way the PDF and hex viewers already did.
- **Folder sync never deletes more than the dry run showed.** With **Mirror** on, the sync worked out what to delete again when it started, so if the source had changed since the dry run, or suddenly looked empty (a share that isn't mounted on the server, or a swapped SD card, shows up as an empty folder without an error), it could delete files in the destination that you were never shown, up to everything. Now only paths that were in the dry run you confirmed are deleted. Anything new on the delete list is skipped, and if the source looks empty now while it wasn't at the dry run, nothing is deleted at all. The transfer then finishes with a warning that says how many items were left alone and to do a dry run again.
- **Tall PDF pages no longer stay blank.** Each page was drawn at twice the screen width, which for long pages (receipts, exported web pages) needed so much memory that the page stayed white. Pages are now drawn at the screen width and never bigger than about 8 megapixels, so they show and the viewer uses much less memory. Text can look a little softer when you zoom in far.
- **The transfers notification no longer updates itself constantly.** It was posted again every 0.7 seconds even when nothing had changed, also while every transfer was paused. It's now only updated when its text or percentage changes, and while everything is paused it only looks every few seconds.
- **The storage analyser counts big folders faster.** The "folders / size scanned" counter used to be updated for every single file; it now updates about ten times a second, which saves a lot of work on folders with hundreds of thousands of files.

### Security

- **"Forgot PIN?" now asks for your phone's own screen lock first.** Before, anyone holding your unlocked phone could tap "Forgot PIN?" on FilesCtrl's lock screen and reset it (forgetting your saved passwords and keys, then getting in). Now, if your phone has a screen lock (PIN, pattern, password, or a strong fingerprint), FilesCtrl asks for it before it resets anything; cancelling leaves everything as it was. The dialog says so. If your phone has no screen lock, it works as before (you only confirm the dialog).

## 1.14.2 (2026-11-22)

Built and checked by CI only: nothing in this release had been run on a phone when it was published.

### Removed

- **Debug flag on the Shizuku helper.** The small helper part that Shizuku starts for opening Android/data and Android/obb no longer asks to be debuggable in test builds; it is now never debuggable (Android's default). Release builds already worked this way, so nothing else changes.
- **All logging in release builds.** The release build now also strips warning, error and other log lines (until now only debug, verbose and info lines were stripped), including any from libraries. FilesCtrl itself writes no logs. Nothing else changes.

## 1.14.1 (2026-11-21)

Built and checked by CI only: nothing in this release had been run on a phone when it was published.

### Fixed

- **"Not found" errors from SFTP and SMB servers in your language.** When a server said a file doesn't exist and no path was known, the message read "That: not found" in every language. It now shows the translated "Not found" on its own.

## 1.14.0 (2026-11-21)

Built and checked by CI only: nothing in this release had been run on a phone when it was published.

### New

- **FilesCtrl in French and German, following the phone's language.** With your phone set to French, FilesCtrl is now in French (formal "vous", as Android itself uses); set to German, it is in German (informal "du", as modern Android apps use). Every screen, message, error from the network protocols, the viewers, the text editor and the app lock are translated. Protocol and product names (NFS, SMB, SFTP, FTP, WebDAV, Shizuku, Cryptomator, Nextcloud), file extensions, units and commands (ssh-keygen, ssh -J, no_root_squash) are not, and like the Dutch version the list separators stay as they are. Android's per-app language setting (Settings > Apps > FilesCtrl > Language) now offers English, Dutch, French and German, so you can also pick one for FilesCtrl alone.

## 1.13.0 (2026-11-21)

Built and checked by CI only: nothing in this release had been run on a phone when it was published.

### New

- **Rename several files at once.** Select two or more items in a folder, then **⋮ > Rename all…**. *Find* and *Replace with* change part of every name (optionally matching upper and lower case exactly); *New name* builds the name from a template, where `{name}` is the name after find and replace and a run of `#` is a counter (`Holiday ###` gives Holiday 001, Holiday 002, … in the order the files are shown; *Count from* sets the first number); and the names can be put in lower or UPPER case. The extension (.jpg, .pdf, …) always stays.
  - A preview shows every old and new name. Names that aren't allowed, that two items would get, or that another file in the folder already has are marked in red, and *Rename* stays off until they're fixed, so nothing is ever replaced.
  - The renaming runs in the background like a copy. When a new name is the current name of another selected item (renumbering, for example), every item first gets a temporary name and then its new one; that second step always finishes, also after a failure or cancel. Changing only the case of a name works on SD cards and servers that ignore case, too.
  - Works on the phone and on every kind of server; not offered in read-only places.
- **Transfers list with pause, resume and retry.** A new button with the number of running operations appears in the top bar while anything is running or has just finished; tapping the progress notification opens the same list. It shows every copy, move, delete, compress, extract, rename and save with its progress (bytes or files), and:
  - **Pause** and **Resume** for everything except extracting an archive. A paused operation waits at its next step (a file being copied waits in the middle), the progress bar turns grey and the notification says so. While everything is paused FilesCtrl no longer keeps the phone and Wi-Fi awake for it. A server may close a connection that waits a long time; the operation then fails and can be tried again.
  - **Cancel**, as in the notification.
  - **Try again** for a copy, move, delete or compress (without password) that failed or was cancelled. A retried copy or move carries on where it stopped: files that are already in the destination with the same size count as done and aren't copied again, folders are merged, and items a move already took away are left out. A retried delete skips what is already gone. An archive with a password isn't kept for a retry (the password isn't stored), and extracting and renaming several are not repeated automatically.
  - **Clear finished** removes the finished ones from the list.
- **Storage analyser.** **⋮ > Analyse storage** in any folder (on the phone, an SD card or USB drive, or a server) adds up everything inside it and shows where the space goes, biggest first:
  - *Folders*: every sub-folder and the biggest files, each with its size, number of files, share and a bar. Tap a folder to look inside it (back goes up again); tap a file, or long-press a folder, to show it in the file browser.
  - *Largest files*: the 50 biggest files found, in the folder you're looking at.
  - *File types*: how much each extension takes.
  - At the top: the total, the number of files and, for the folder you started in, the free space of that storage when it says.
  - Only folder listings are read, never the files themselves; folder links aren't followed, so nothing is counted twice; folders that can't be read are counted and named as such. Nothing is changed or deleted from here. On a server this takes as long as listing every folder does. To keep memory small, only the 30 biggest files of each folder are listed by name; the rest show as "smaller files".
- **One-way folder sync with a dry run.** **⋮ > Sync to another folder…** makes another folder (on the phone or on any server you can write to) match the one you're in:
  - Pick the destination, then tap **Dry run**: FilesCtrl compares both folders and lists what a sync would do (new folders, new files to copy, changed files to replace, and with *Mirror* on what would be deleted), with the amount of data. Tap a group to see every name. **Sync** only becomes available once a dry run for exactly these settings is on screen.
  - One way only: nothing in the folder you sync from is ever changed. A file missing in the destination is copied; a file that has another size there, or is older there by more than 2 seconds, is replaced; a newer file of the same size in the destination is left alone. Folder links aren't followed.
  - **Mirror: also delete** (off by default) also deletes what's in the destination but not in the source. Before a sync that deletes anything, FilesCtrl asks once more with the number of items; those deletes can't be undone. Where one side has a file and the other a folder of the same name, it's left alone (and listed), or replaced when Mirror is on.
  - The sync runs in the background as a transfer (pause, resume, cancel, try again) and works out the plan again when it starts, so it acts on the folders as they are then. A changed file is first copied next to the old one and only then put in its place, so a failed copy never loses the old file. Syncing a folder into itself or into its own sub-folder is refused.
- **Built-in PDF viewer, hex viewer and audio player.** They read the file where it is, through FilesCtrl's own file access, so they also work for files on servers, inside archives and inside Cryptomator vaults, without copying the whole file to the phone first.
  - **PDF**: pages one under the other, pinch or double-tap to zoom, the page number at the top. Pages are drawn by Android's own PDF renderer as they come into view, sharp enough to zoom, and kept in memory only. A PDF with a password says so; open it in another app.
  - **Hex**: *⋮ > View as hex* on any file shows the offset, 16 bytes in hex and the same bytes as text, for a file of any size; bytes are read in 4 KB pieces as you scroll, and *Go to offset* jumps to a decimal or hex (0x…) position. Read-only.
  - **Audio**: play and pause, 10 seconds back and forward, a position bar, and the title, artist and album the file names. It plays while its screen is open, stops when you leave the screen and pauses when you leave the app (so it never plays on behind the app lock).
  - Tapping a PDF or an audio file opens it here when **Settings > Open pictures, PDFs and audio in FilesCtrl** is on (it was *Open pictures in FilesCtrl* and is on by default). Turn it off to open them in another app as before; *⋮ > View in FilesCtrl* / *Play in FilesCtrl* still opens them here, and *Open with* still offers other apps.
- **SFTP through a jump host.** An SFTP server can now be reached through another saved SFTP server, like `ssh -J`: edit the server, **Jump host > Choose**, and pick the server to go through. FilesCtrl logs in to the jump host with that server's own user, password or key, opens a tunnel from there to this server, and then connects and logs in to this server as usual. Both host keys are checked: this server's key is confirmed the usual way, and the jump host's key must already have been confirmed by opening that server once (a key seen only while jumping is never trusted; a changed one stops the connection). One hop only: a server that itself uses a jump host can't be one. If the jump host is deleted, the connection says so.
  - **Not built: signing in with a security key** (FIDO keys such as a YubiKey, `sk-ssh-ed25519`). The SSH library FilesCtrl uses (sshj 0.38) has no support for these keys, and Android's own way to talk to them is part of Google Play services, which FilesCtrl doesn't use.
- **Back up and restore settings.** **Settings > Back up and restore** saves FilesCtrl's settings to a JSON file in a place you pick, and restores them from one (for example on a new phone).
  - In the file: theme, sorting, grid, hidden files, delete confirmation, thumbnails, the built-in viewers, dual pane, launcher bookmarks, how soon vaults and the app lock lock again, and Hide in screenshots / recent apps. Only when you tick *Include servers and bookmarks*: your saved servers (address, port, folder, user name, options, jump host) and bookmarks. Never in the file: passwords, private keys and passphrases, the app PIN and its keys, vault passwords, and the host keys and certificates you confirmed.
  - Restoring first shows the file's date, the servers it would add and the number of bookmarks, and asks. Settings are replaced, but privacy only gets stricter: Hide in screenshots and Hide in recent apps are never turned off, the app lock and vaults never wait longer before locking, and the app lock itself is never turned on or off.
  - Servers are added only when this phone doesn't have the same one yet (same protocol, address, port, folder and user); nothing here is removed or overwritten. An added server needs its password or key entered, and its host key or certificate confirmed, before it connects; plain-HTTP WebDAV shows its warning again. Bookmarks are added for places that exist here.

### Changed

- **FilesCtrl starts on the phone after you closed it on a server.** When you close FilesCtrl (back out of it, or swipe it away from the recent apps) while a tab shows a folder on an NFS share or any other server (also an archive or Cryptomator vault stored on one), the next time you open it, it starts on the phone's storage instead of connecting to the server again. Tabs on servers are closed; tabs on the phone stay. Putting FilesCtrl in the background, or Android stopping it in the background, still brings you back to the server folder you were in. A home-screen shortcut or bookmark to a server folder still opens that folder.
- **FilesCtrl speaks Dutch.** With your phone set to Dutch (Nederlands), every screen, menu, message, notification and setting is now in Dutch (Belgian Dutch, informal "je"); with any other language it stays English. Android picks the language from the phone, so there is no setting for it in the app (Android's own per-app language setting works too). Protocol and technical names (NFS, SMB, SFTP, WebDAV, Shizuku, Cryptomator, host key fingerprints) and units stay as they are. The names in the sort menu (Name, Size, Modified, Type) came straight from the code and are now translated too.

### Project

- **Checksum list regenerated without the old entries.** `gradle/verification-metadata.xml` was regenerated on CI with the fixed workflow and committed exactly as printed (its SHA-256 matches the log). It now lists only the 464 components the build downloads today; the leftovers from earlier library and build-tool versions are gone.
- **The checksum list no longer collects old entries.** The hand-started workflow that regenerates `gradle/verification-metadata.xml` used to add the new checksums to the existing file, so entries for library versions that are no longer used stayed in it. It now clears the old entries first and writes only what the build uses, and prints the file's SHA-256 so the copy that gets committed can be checked against the log. Nothing in the app changes.

## 1.12.0 (2026-11-21)

Built and checked by CI only: nothing in this release had been run on a phone when it was published. It is the first release built with the new build tools (Android Gradle Plugin 9, stricter code shrinking), so update over your installed version and check that your data and settings are still there.

### Changed

- **Selecting many files stays smooth.** FilesCtrl kept the selected files as a list, and every row on screen looked through that whole list to know whether to show itself as selected. After *Select all* in a folder with thousands of files, scrolling and tapping did that for every visible row again and again. The selection is now kept as a set that is looked up directly. What is selected, the count in the bar and what copy, move, delete, compress and the other actions work on are unchanged.
- **Folders on the phone list faster again.** For every file, FilesCtrl still asked the system a second time just for the date it was last changed, although the first answer already holds it. That second question is gone for everything that is not a link: one system call per file instead of two (it was four before 1.10.1). The date is the same number as before, to the millisecond (worked out exactly the way Android 15 and later, the versions FilesCtrl runs on, work it out), so sorting by date and the dates shown are unchanged. Links still take their date from the file they point to.
- **Wi-Fi is only kept awake for operations that use a server.** While any copy, move, delete, compress or extract ran, FilesCtrl held a Wi-Fi lock (so transfers to a server keep their speed with the screen off), even when everything happened on the phone itself. The lock is now taken only while at least one running operation reads from or writes to a server. That includes an archive or a Cryptomator vault that is stored on a server, however deeply nested; when FilesCtrl cannot tell, it takes the lock as before. An operation on a server that starts while a phone-only one is running gets the lock within a second. The lock that keeps the phone itself awake during operations is unchanged, and so is everything for operations on servers.
  - One case to know: saving files another app shares with FilesCtrl into a folder on the phone no longer holds the Wi-Fi lock, also when that other app fetches the files from the internet while FilesCtrl saves them.
- **Newer build tools and libraries; nothing changes in how FilesCtrl looks or works.** FilesCtrl is now built with the current stable toolchain: Android Gradle Plugin 8.9.1 → 9.5.1, Gradle 8.14.3 → 9.9.2, Kotlin 2.1.20 → 2.4.21 (with its Compose compiler plugin) and Compose BOM 2025.04.00 → 2026.09.00 (Compose 1.12.1, Material 3 1.4.0). The libraries move to the versions the newest Ctrl apps use: activity-compose 1.10.1 → 1.13.0, core-ktx 1.16.0 → 1.18.0, lifecycle (runtime-compose, viewmodel-compose and service) 2.8.7 → 2.10.0, navigation-compose 2.8.9 → 2.9.8 and kotlinx-coroutines-android 1.10.2 → 1.11.0; the Material icons are now pinned to 1.7.8, the version FilesCtrl already used. No library was added, and every protocol and archive library (SMB, SFTP, FTP, WebDAV, Bouncy Castle, OkHttp, commons-compress, zip4j, junrar, zstd, xz, Brotli, Shizuku, Coil) stays on exactly the version it had. The check that no Google Play services, Firebase, ML Kit, Play Core or Tink library is in the app still runs on every build.
- **Compiled against the Android 17 SDK.** Compose 1.12 needs `compileSdk` 37, so that goes from 36 to 37. The Android versions FilesCtrl runs on and targets are unchanged (`minSdk` 35, `targetSdk` 36), so Android treats the app exactly as before.
- **The app is shrunk by a newer R8.** Android Gradle Plugin 9 compiles Kotlin itself (the separate Kotlin Android plugin is gone from the build files) and brings the R8 version that understands Kotlin 2.4. FilesCtrl's own keep rules are unchanged. Because the newer R8 shrinks more strictly by default and FilesCtrl's server and archive libraries find parts of themselves by name, connecting to each kind of server (SMB, SFTP, FTP, WebDAV, NFS), opening each kind of archive, a Cryptomator vault and the Shizuku access to Android/data need a check on a phone before the next release.
- The checksums Gradle verifies every download against (`gradle/verification-metadata.xml`) were regenerated on CI for the new versions. Built and checked by CI only; not yet run on a phone.

### Security

- **An archive made to unpack without end can no longer fill the phone.** A few kilobytes of archive can be built to unpack into far more data than any phone holds (an "archive bomb"). Extracting one used to write until the storage was completely full, which makes other apps and Android itself misbehave. FilesCtrl now counts the bytes it really writes while extracting. What the archive claims about its sizes is ignored, because such an archive lies about them. Nothing is checked for the first 1 GiB written, so ordinary extractions are not touched at all. After that, the free space of the destination is looked at every 8 MiB written, and the extraction stops with "… failed: no space left" once less than 16 MiB is free. The file being written at that moment is removed, as with any failed extraction; files already extracted stay, as before.
  - This applies when extracting to phone storage, an SD card or USB drive, or a Cryptomator vault stored on one of those. Extracting to a server is unchanged (no free-space questions are sent to servers during extraction).
  - One difference for ordinary archives: an extraction of more than 1 GiB that would have ended with less than 16 MiB free now stops just before that point instead of finishing.

### Project

Nothing in the app changed by these; they are about how FilesCtrl is built and signed on GitHub.

- **The signing key is no longer available to the build.** Until now the release key and its passwords were present in the same GitHub Actions job that runs Gradle, so any build plugin or library could in principle have read them. The build job now has no secrets at all and produces an unsigned APK. A separate job, which checks out no code and runs no Gradle, signs it with `apksigner`, and then refuses to hand it on unless it is signed by exactly the certificate published in SECURITY.md and README.md and its contents are identical to what the build job made. Releases are signed with the same key and the same signature scheme (v2) as before, so updates install as usual. The first release made this way will be the next version; until then this has only run on builds that publish nothing.
- **The build checks that the published fingerprint and the enforced one are the same.** If `build.yml`, SECURITY.md and README.md ever disagree about the signing certificate, the build fails. Until now FilesCtrl's build only checked that the APK wasn't signed with a debug key; it now checks for exactly the published certificate.
- **Builds no longer use a saved Gradle cache.** Other Ctrl apps had builds fail with "Dependency verification failed ... from repository Gradle Central Plugin Repository", and keep failing until the caches were deleted by hand. The cause (reproduced on DateCtrl): with a restored cache Gradle still fetches the plugin files from Maven Central on every build; when Maven Central can't be reached for a moment, Gradle takes the Kotlin plugin "marker" file from the Gradle plugin portal instead, the portal serves a different file under the same name, verification rightly refuses it, and the failed run then saved that state as the cache for every later run. Now every build, the weekly code scan and the network tests start from a clean Gradle home, and the plugin portal is no longer a plugin source at all (`settings.gradle.kts`): everything the build needs is on Maven Central and Google's Maven. Dependency verification itself is unchanged and as strict as before.
- R8's `mapping.txt` (for reading a stack trace from a release build) is now its own build artifact, `FilesCtrl-mapping`, instead of sitting next to the APK in `FilesCtrl-apk`. It was never part of a release.

## 1.11.0 (2026-11-20)

**This release encrypts some of what the app stores on the phone. An older version cannot read it afterwards, so export or back up anything you need before you update (details below).** Built and checked by CI only: nothing in this release had been run on a phone when it was published.

### Security

- **What FilesCtrl remembers about your servers and where you've been is now encrypted on the phone.** Passwords, SSH keys and Cryptomator vault passwords were already encrypted with a key in the phone's secure hardware (and with the app lock's key while it's on); that is unchanged. But the rest was ordinary text in FilesCtrl's private folder, protected by Android's own storage encryption and app sandbox only. These are now also encrypted with AES-256-GCM:
  - **the saved servers**: names, addresses, ports, folders, user names, domains, the SSH host keys and certificate fingerprints you confirmed, and every option (the passwords and keys inside stay encrypted the way they were, so they are now encrypted twice);
  - **the bookmarks**: their names and the folders they point to;
  - **the open tabs** of both panes, and **the folder "Save to FilesCtrl" used last**.

  The key is 32 random bytes kept in memory while the app runs and stored in `data.key`, itself encrypted by an AES-256-GCM key in the Android Keystore (StrongBox when the phone has it) that can't be copied off the phone. It needs no PIN or fingerprint, so Android's file picker and running copies keep working, and it works the same with the app lock on or off. This protects these lists when the app's files are copied off the phone; it does not protect against something that can already read the running app's memory. Everything in the app works as before; nothing new to set up.
- **Deliberately not encrypted, and why:**
  - *The switches and choices in Settings* (theme, sorting, hidden files, grid, dual pane, lock options and so on): they say nothing about your servers or files.
  - *Temporary copies in the cache*: pictures the viewer copied from a server, archives copied from a server to look inside, files another app is editing through Android's file picker, and 7z files being packed. Other code opens these by file name (the picture decoder, the archive reader, the other app), they can be very large, and they are short-lived (the viewer's copies are also deleted when FilesCtrl locks). They are left as they are.
  - *Launcher shortcuts*: the first bookmarks are handed to your launcher as shortcuts (Settings, on by default), and so are folders you add to the home screen. Those live in the launcher, outside FilesCtrl, with their names and folders readable there. Turn *Bookmarks on the app icon* off if you don't want that.
  - *Your files themselves*, on the phone and on your servers: FilesCtrl is a file manager; other apps and other computers must be able to read them. Use a Cryptomator vault for files that need encryption.
- **How the existing lists are moved over:** at the first start each list is read as before. The same text is then encrypted, opened again and compared, and only if that matches does it replace the ordinary text, in one write of Android's settings storage (which keeps the old file as a backup until the new one is safely on disk). If anything fails, or the phone has no working Keystore, the ordinary text stays in use exactly as it was and FilesCtrl tries again at the next start. Killed halfway, a list is either still the ordinary text or already the encrypted copy. Both kinds stay readable: encrypted text starts with the marker `FILESCTRL-REST1:`. The open tabs are simply saved encrypted the next time they are saved (at every start).
- **Host keys and certificate pins can't be skipped by this.** They are part of each saved server and are read together with it, in the same background load as before. If the saved servers can't be opened, no server is listed at all, so there is no way to connect to a server without the host key or pin you confirmed for it.
- **If the key is ever gone** (it lives in this phone's secure hardware, so that could only happen if Android's Keystore loses it, in which case the saved passwords are gone too), FilesCtrl does not show empty lists as if you never had any, and does not overwrite anything. The Places tab shows "Can't open your saved servers and bookmarks" with **Try again**; nothing is saved over them while that shows (saving a server says why, adding a bookmark too), and Android's file picker lists no servers. Files on the phone work as usual. **Start without them** (after a confirmation) keeps what couldn't be opened aside under another name in the same storage, and `data.key` as `data.key.unreadable`, instead of deleting it; you can then add your servers again. Open tabs and the last "Save to" folder that can't be opened just start fresh. Before this change, losing the Keystore key cost you the saved passwords but the server list stayed readable; now the list needs the key too.
- **Going back to an older version:** FilesCtrl 1.10.1 and older can't read the encrypted lists. They show no saved servers and no bookmarks, and the first server or bookmark you save there (or turning the app lock on or off) replaces the encrypted list for good. FilesCtrl has no export for saved servers, so **write down your server details before installing this build if you might want to go back**. If you did go back and changed nothing, installing this build (or a newer one) again shows everything as before.

### Changed

- **Bookmarks are read in the background at start**, like the saved servers since 1.10.1, instead of before anything else can start. Every screen waits for them before it is first drawn, so they never show up empty. Start-up now also asks the secure hardware for the new key once, in that same background step; on phones with a StrongBox chip that one question can take a noticeable fraction of a second the first time the app starts after being closed.

## 1.10.1 (2026-11-20)

Built and checked by CI only: nothing in this release had been run on a phone when it was published.

### Changed

- **FilesCtrl starts faster when you have saved servers.** Saved passwords and SSH keys are decrypted with the phone's secure hardware, one call per password. That used to happen before anything else could start, every time FilesCtrl (or Android's file picker showing your servers) was started. It now runs in the background while the rest of the app starts. Nothing can see the server list, a password or the lock state before that has finished: every part of the app that needs them waits for it, and each screen waits before it is first drawn, so servers never show up empty or without their password. The key that protects the passwords is also looked up once instead of again for every password.
- **Big folders scroll and react more smoothly.** The list of files on screen was filtered and sorted again every time the screen was redrawn (while scrolling a selection bar in, typing in search, a progress update and so on). It's now worked out again only when the folder's contents, the search text, *Show hidden files* or the sort order actually change. The order of the files is exactly the same.
- **Folders on the phone list a little faster.** For every file that isn't a link, FilesCtrl asked the system again whether it's a folder and how big it is, although the first answer already said so. Those two extra questions per file are gone; the date still comes from the same place as before, so sorting by date is unchanged.

### Project

- There were no home-screen widgets or Quick Settings tiles in FilesCtrl to remove (checked as part of the Ctrl series clean-up).

## Project updates (2026-11-19)

### Project

- **The weekly code scan no longer fails at random.** CodeQL has to watch the app being compiled, but its build could take the compiled code from Gradle's build cache instead, and then the scan stopped with "CodeQL detected code written in Java/Kotlin but this run didn't build any of it" (and GitHub mailed a failed run). The scan's build now runs with `--no-build-cache`, so the code is always compiled. No app changes, so no new version.

## 1.10.0 (2026-11-13)

FilesCtrl now opens Cryptomator vaults, on your phone and on your servers.

### New

- **Open Cryptomator vaults.** Open the folder of a Cryptomator vault (the one with `vault.cryptomator` and `masterkey.cryptomator` in it) and FilesCtrl asks for the vault's password, then shows what's inside like any other folder. It works wherever the vault is: phone storage, an SD card, or an NFS, SMB, SFTP, FTP or WebDAV server. Tapping `vault.cryptomator`, or *Unlock* on the card above the vault's files, asks too.
- **Work inside the vault as usual:** open files in other apps, look at pictures in FilesCtrl's viewer, edit text files, copy and move files in and out, make folders, rename, delete and search. Everything is encrypted and decrypted on the fly; names longer than Cryptomator's limit are handled the way Cryptomator does, so the vault stays fully compatible with Cryptomator on your computer and other phones.
- **Vaults lock themselves.** Tap the lock at the top to lock a vault. Vaults also lock when FilesCtrl's app lock locks, and after FilesCtrl has been in the background for 5 minutes (choose right away, 1, 5 or 15 minutes or 1 hour in *Settings > Cryptomator vaults*). Locking wipes the vault's keys from memory. A copy or move that's still running from a vault finishes first.
- **Remember a vault's password (optional).** Passwords are never saved unless you switch on *Remember the password on this phone* when unlocking. A remembered password is encrypted with the phone's secure hardware like your server passwords, and with the app lock's PIN while the lock is on. Forget it from the vault's menu, or all of them in Settings.
- Supports vault format 8 (vaults made with Cryptomator 1.6 or newer). Older vaults that still use Cryptomator's SIV_CTRMAC encryption, and Cryptomator Hub vaults, show a message instead.

### Privacy

- Nothing decrypted from a vault is written anywhere else on the phone: pictures are decrypted in memory only, vault files get no thumbnails, a tab inside a vault is remembered as the folder the vault is in, and folders inside a vault can't be bookmarked or added to the home screen.
- Other apps can only read a vault file you open from FilesCtrl, and only while the vault is unlocked.

## 1.9.7 (2026-11-13)

A security and performance update. Every server type, archive and setting works as before.

### Security

- **Old saved passwords are encrypted straight away.** Passwords and SFTP keys saved by very old versions of FilesCtrl, before they were encrypted with the phone's secure hardware, are now encrypted the first time FilesCtrl starts (or the next time you unlock it), instead of only when you next edit that server. You don't have to sign in again.
- **Stricter check for Google libraries.** The build now fails if any Google library other than the known open-source helpers appears in the app, not only Play services, Firebase, ML Kit, Play Core or Tink.
- **Checked build tools.** The build now checks the Gradle download against its published checksum, so a tampered build tool can't slip into a release.

### Performance

- **WebDAV servers share one connection pool.** All WebDAV servers now use one set of network threads and connections instead of one per server, which saves memory and threads when you use several servers. Each server still gets its own connections and its own certificate checks.

## 1.9.6 (2026-11-12)

### Changed

- **Slightly smaller download.** The bundled JetBrains Mono font (numbers, readouts and labels) no longer carries the Cyrillic, Vietnamese and maths-alphabet letters FilesCtrl never shows itself, which takes about 0.1 MB off the download and 0.2 MB off the installed app. Everything looks the same; if a name or a log line shown in that font uses one of those scripts, those letters are now drawn with your phone's own font.
- **One font file for Space Grotesk instead of four.** Regular, Medium, SemiBold and Bold now all come from one variable font file, which takes about another 0.15 MB off the download. Text should look the same as before.

## 1.9.5 (2026-11-05)

FilesCtrl now needs Android 15 or newer.

### Changed

- **Needs Android 15 or newer.** Android 13 no longer gets security updates and Android 14's end early 2027, so FilesCtrl now supports Android 15, 16 and 17 only. On older phones the version you have keeps working, but it won't get updates.

## 1.9.4 (2026-11-05)

Password managers work on server and archive passwords again.

### Fixed

- Password managers can fill the passwords when you add or edit a server (NFS, SMB, SFTP, FTP, WebDAV) and the password of an encrypted archive again. 1.9.3 hid those screens and dialogs, and confirmations such as delete or trusting a server, from every app that reads the screen through accessibility, which also blocked password managers that fill that way; now only the lock screen, the PIN screens and "Forgot PIN?" are hidden from them. Other apps' floating windows are still kept off those screens and dialogs, and screen readers such as TalkBack keep working everywhere.

## 1.9.3 (2026-11-05)

A security update for the app lock, passwords and links from other apps. Browsing, servers, transfers and sharing work as before.

### Security

- **No floating windows over the app lock and passwords.** While the lock screen, a PIN screen (turning the lock on or off, changing the PIN), "Forgot PIN?", a server's settings with its password, an archive password, trusting a server's key or certificate, the plain-HTTP warning, or a delete or remove confirmation is showing, other apps' floating windows (chat heads, bubbles, overlays) are hidden on top of FilesCtrl, so no app can draw over them or trick you into tapping a button. They come back as soon as that screen closes, and everywhere else in the app they keep working. This uses a new permission, "Hide other apps' floating windows", which Android grants at install without asking.
- **Lock, PIN and password screens are hidden from apps that misuse accessibility.** On Android 14 and newer, the same screens are marked sensitive, so only real accessibility tools such as screen readers (TalkBack) can read them, not other apps that use the accessibility API to watch the screen.
- **Files opened or shared from other apps must really belong to them.** On Android 15 and newer, when another app opens a file in FilesCtrl's text editor or shares files to "Save to FilesCtrl", Android first checks that the sending app can read those files itself, and refuses the request if it can't. FilesCtrl's own checks stay in place. *Open with* and *Share* from your other apps work as before.
- **Stricter requests from other apps.** On Android 16 and newer, other apps can only open FilesCtrl in the ways it offers (the launcher, *Open with* or *Edit with* the text editor, and "Save to FilesCtrl" in the share sheet). A request aimed directly at a part of FilesCtrl that doesn't accept it is now refused by Android.

### Changed

- **Built for Android 16.** FilesCtrl now targets Android 16 (API 36). Back gestures and the edge-to-edge layout work as before; on Android 16 the back gesture also shows Android's preview of where Back goes.

### Project

- **Check a download:** the release notes now list the APK's SHA-256 checksum, and the APK has a signed build provenance attestation: `gh attestation verify FilesCtrl-v1.9.3.apk -R VoidedKN0X/FilesCtrl` proves it was built by this repo's build workflow from the tagged commit. The signing certificate fingerprint in the README still applies.
- **Checked dependencies:** the build now checks every library and Gradle plugin it downloads against the SHA-256 checksums in `gradle/verification-metadata.xml`, and stops if one doesn't match.
- README: the new permission is in the permissions table, with a "Check a download" note and how dependency verification works.

## Project updates (2026-11-05)

### Project

- **Release checks:** from the next release, the release notes list the APK's SHA-256 checksum, and every release APK gets a signed build provenance attestation, so anyone can check with `gh attestation verify` that it was built by this repo's workflow from the tagged commit.
- **Workflow security:** a new zizmor check scans the GitHub Actions workflows on every change to them, and every workflow now starts with no permissions, giving each job only what it needs.
- **Code scanning:** CodeQL scans the code every week and on every app change; results go to the repo's Security tab.
- **Dependency checksums:** a new manual workflow writes the SHA-256 checksums of every library and Gradle plugin the build downloads, ready for the build to check them in the next release.

## 1.9.2 (2026-11-05)

A security update. Browsing, servers, transfers, sharing and the app lock work as before.

### Security

- **Other apps can't use FilesCtrl to reach your files and servers.** Another app could hand the text editor or "Save to FilesCtrl" a link to one of FilesCtrl's own files or server files (links that only FilesCtrl itself can read and write), and FilesCtrl would open, save or copy it for that app, even though the app had no access to it. FilesCtrl now refuses its own links unless they come from FilesCtrl itself, so *Open with* and *Share* from FilesCtrl into its own editor or "Save to FilesCtrl" keep working. Files that other apps share or open with FilesCtrl from their own storage work as before.
- **Locking closes unused server connections straight away.** Before, when you locked FilesCtrl while a copy or move was running, every server connection stayed open, each holding its saved password in memory, until all running operations had finished. Now locking closes every connection that no running operation needs right away; the ones still in use close as soon as the last copy or move using them finishes. Background copies and moves carry on as before.
- **Archive passwords are forgotten on lock.** Archives you had open (and the password you typed for an encrypted one) are closed when FilesCtrl locks, unless a running extract or copy is still using them. After unlocking, an encrypted archive asks for its password again when you open it.
- **One less way in for other apps.** A component from AndroidX's profile installer let any other app on the phone ask FilesCtrl to rewrite or skip its app-start performance profile. FilesCtrl never needed it, so it's removed; start-up works as before.

### Project

- The network tests' SMB, SFTP, FTP and WebDAV test servers are pinned to exact image versions (by digest), so a changed image can't run in CI unnoticed.

## 1.9.1 (2026-11-05)

A privacy update. Browsing, servers, transfers and the app lock work as before.

### Privacy

- **Two unused permissions removed.** "View network connections" (`ACCESS_NETWORK_STATE`) is gone: FilesCtrl never checked the network state with it. The old Android 8 fingerprint permission (`USE_FINGERPRINT`) is gone too: fingerprint unlock for the app lock already uses the current biometrics permission, so nothing changes there.
- **Copied paths stay out of the clipboard preview.** Copying a path, several paths or a checksum now marks the text as sensitive, so Android 13 and newer don't show it in the clipboard preview pop-up or offer it as a suggestion. Paste works as before.
- **No debug logging in release builds.** Debug, verbose and info messages from the libraries FilesCtrl uses (such as the SMB, SSH and FTP clients) are now stripped from the app, so nothing about your servers or files can end up in the phone's system log. FilesCtrl's own code already logged nothing.

### Project

- The build now checks that the Gradle wrapper is an official Gradle release, and fails if any Google Play services, Firebase, ML Kit, Play Core or Tink library ever ends up in the app.
- `.gitignore` also covers signing-key property files, `.p12` keys and `google-services.json`, so they can't be committed by accident.
- README: every permission in the app is listed with its Android name and what it's for (including Shizuku's), Privacy lists the Shizuku download link and how other apps can hand FilesCtrl files, and the Ctrl series list now has all 28 apps.

## 1.9.0 (2026-11-05)

Optional Shizuku support: open Android/data and Android/obb, the folders Android hides from file managers.

### New

- **Android/data and Android/obb through Shizuku**: Android hides these two folders from every file manager, even with All files access, so game data, app downloads and OBB files couldn't be reached. With [Shizuku](https://github.com/RikkaApps/Shizuku) installed and running, turn on **Settings → Shizuku → Open Android/data and Android/obb**, allow FilesCtrl when Shizuku asks, and both folders open like any other on every storage volume (internal storage, SD cards, USB drives). You can browse, copy, move, rename, delete, create files and folders, extract and create archives, see properties and free space there, as everywhere else.
- **Optional and off by default**: nothing changes until you turn it on, and Shizuku is only used for these two folders; the rest of your storage is opened exactly as before. Turning the switch off again stops FilesCtrl's Shizuku helper straight away.
- **Shizuku status in Settings**: while the switch is on, a row below it shows what Shizuku needs next, and tapping it does that step: *Shizuku isn't installed* (opens Shizuku's download page on GitHub), *Shizuku isn't running* (opens the Shizuku app to start it), *Allow FilesCtrl in Shizuku* (shows Shizuku's prompt), *Shizuku is too old*, or *Shizuku is ready*. The footer explains that Shizuku has to be started again after every restart of your phone (unless it runs with root).
- **Open and share files from these folders**: tapping a file in Android/data or Android/obb opens it in the right app, *Open with*, *Edit with* (the other app can save back) and *Share* work, and APK files there go to Android's installer. Pictures get thumbnails and open in the built-in viewer.

### Changed

- **Clear message instead of an almost empty folder**: with Shizuku off, opening Android/data or Android/obb used to show only FilesCtrl's own folder (or nothing). It now says that Android hides the folder from file managers and that turning on Shizuku in Settings opens it, with a **Shizuku settings** button next to **Retry**.
- **Readable Shizuku errors**: if Shizuku stopped, isn't allowed or doesn't answer, the folder says so in plain words (for example *Shizuku isn't running. Start it in the Shizuku app, then try again.*) instead of a technical error.

### Project

- **README**: Shizuku added to Features, Requirements (optional) and the permissions table, and a new tip on setting it up for Android/data and Android/obb.

## Project updates (2026-11-03)

### Project

- **README:** the Ctrl series list now links to ChatCtrl, the Matrix chat app in the series. No app changes, so no new version.
- **README:** the Ctrl series list now includes SumCtrl, the offline calculator, unit converter and work-tools app. No app changes, so no new version.

## Project updates (2026-11-02)

No app changes, so no new release. The repo is easier to trust and to find your way around.

### Project

- **SECURITY.md**: how to report a security problem privately through GitHub's Security tab, which versions get fixes, what counts as a security problem in FilesCtrl, and the release key's SHA-256 fingerprint.
- **Issue forms**: bug reports and feature requests now use short forms that ask for the FilesCtrl version, Android version, server type and where you installed from, with a reminder to remove passwords and server addresses. Blank issues are off, and security problems point to the private report instead.
- **README, Install**: step 1 now says exactly what to tap on the Releases page (the `.apk` file under **Assets**, not the "Source code" files).
- **README, Is it safe to install?**: new section on how releases are built and signed, the signing certificate fingerprint to check with AppVerifier, and every Android permission FilesCtrl asks for in plain words.
- **README, How FilesCtrl is made**: new section explaining that FilesCtrl is a one-person project written with the help of AI.
- **README, other**: the empty Screenshots section is gone, Support now points to the issue forms and SECURITY.md, and the Ctrl series table lists every current app (RideCtrl, SynapseCtrl and WrtCtrl added).

## 1.8.2 (2026-11-02)

Bottom sheets no longer show a stray grey box or outline.

### Fixed

- **No more stray grey box in bottom sheets**: The sheet that opens when you tap a setting with choices had a thin outline that was drawn in the wrong place. It showed up as a grey rectangle partway down the open sheet, cutting across the first rows, plus a loose rounded outline near the top of the screen. Settings that open this sheet include **Lock again** and the other choice rows in Settings. The outline is gone: the sheet is now a plain dark grey (or white, in light mode) surface with rounded top corners. The dimmed background behind it already sets it apart.
- **Unchanged**: The sheet's colours, rounded corners, drag handle and dimmed background, and what each option does.
- **Other sheets checked**: The details sheet in the picture viewer never had the outline and looks as before. Dialogs keep their thin border, which was always drawn in the right place. Popup menus keep the look from 1.8.1.

## 1.8.1 (2026-11-02)

Popup menus no longer show a grey box around them.

### Fixed

- **Popup menus no longer show a grey box**: Every popup menu still drew Material's default shadow and tint. The shadow is drawn inside the popup's own window, so it showed up as a grey, square-ish edge around the menu, most visibly in light mode. Menus are now a flat Signal surface (dark grey #141417 in dark mode, white in light mode) with 16dp rounded corners, a thin 1dp border (#232328 dark, #DEDED7 light), and no shadow or tint.
- **Menu items use the Signal colours**: text in the normal text colour, icons in the muted grey, and unavailable items greyed out. **Delete** in a file's ⋮ menu is shown in red.
- **Menus changed**:
  - The Files tab's sort menu (name, size, date and so on; Descending; Folders first)
  - The Files tab's ⋮ menu (grid/list view, hidden files, select all, refresh, bookmark, copy path, extract all, folder properties)
  - The ⋮ menu in selection mode (select all, share, rename, compress, extract here, open with, copy path, properties)
  - The ⋮ menu on each file and folder (also in search results)
  - The text editor's ⋮ menu (Save a copy)
  - The server editor's list of NFS servers found on the network, and its list of a server's NFS exports
- Nothing else changes: the same items, in the same order, doing the same things.

## 1.8.0 (2026-10-25)

WebDAV servers without HTTPS work again, after a clear warning, and HTTPS stays the default.

### Fixed

- **WebDAV with "Use HTTPS" switched off connects again.** Android blocked every plain-HTTP connection, so a WebDAV server on your home network without HTTPS couldn't be opened, tested or used from other apps. It now works in the Files tab, the picture viewer, the system file picker and "Open with".

### Changed

- **New WebDAV servers start with Use HTTPS on.** Turn it off for a server that only speaks HTTP.
- **You can paste a full WebDAV address** such as `http://nas.local:8080/dav` into **Server address**: FilesCtrl sets Use HTTPS, the port and the path from it. An address without `http://` or `https://` keeps using HTTPS.
- **WebDAV servers on plain HTTP show "Not encrypted (HTTP)"** next to their address in Places, and under the **Use HTTPS** switch in the server editor.

### Security

- **One-time warning before plain HTTP.** Turning **Use HTTPS** off for a WebDAV server (or tapping **Test connection** or **Save** with it off) asks "Use an unencrypted connection?" first: your username, password and files would be sent unencrypted, which is fine on your home network or a VPN but risky anywhere else. **Use HTTP** remembers your choice for that server address; **Cancel** keeps everything as it was. Changing the address asks again.
- **Nothing is sent to an HTTP WebDAV server you haven't accepted**, not even a request without your password. A WebDAV server saved with HTTPS off by an older version asks for this confirmation once: edit it and tap **Test connection** or **Save**.
- **No silent downgrade to HTTP.** FilesCtrl never switches a server from HTTPS to HTTP, never follows a redirect from HTTPS to HTTP (or to another server), and only sends your password to the exact address you set.
- Certificate checks are unchanged: HTTPS servers are checked against the phone's built-in certificates, and self-signed certificates you trusted are still checked by their fingerprint.
- FTP without encryption is unchanged: it's a separate protocol and still shows its own warning under **Encrypt (FTPS)**.

### Notes

- FilesCtrl's automated WebDAV tests now accept plain HTTP for their test server the same way you do in the app, and also check that an HTTP server that wasn't accepted (or was accepted for another address) gets nothing sent to it. No change in the app itself.

## 1.7.1 (2026-10-25)

Fixes for crashes when FilesCtrl closes, and tighter checks on names and paths that come from other apps and servers.

### Fixed

- **No more crash when closing FilesCtrl with the app lock set to lock immediately.** Pressing Back on the first screen, or swiping FilesCtrl away from recent apps, locked the app while its window was already closing, and the lock screen then tried to open on a window that was gone. The app still locks as it should, and opens on the lock screen next time. The same fix covers the text editor and the **Save to FilesCtrl** screen.
- **The fingerprint prompt no longer crashes the app** when Android refuses to show it (for example while you're leaving the app). The lock screen says fingerprint unlock didn't work and you can use your PIN; turning fingerprint unlock on in Settings shows "Couldn't set up fingerprint unlock" instead.
- **Places, Properties and the text editor no longer crash while FilesCtrl is locked** when they show a server bookmark or a file on a server (for example a tab or bookmark restored on a server at start-up).
- **Save to FilesCtrl** no longer crashes when another app sends it a broken share (an unreadable list of files, or an extra of the wrong type): it says nothing was shared and closes. The same goes for home screen shortcuts with a broken folder.
- **Apps opening files on your servers through FilesCtrl** (the system file picker, players, "Open with") get a normal "can't open" error instead of FilesCtrl's file provider failing when the app is locked or the server reports an unexpected error.

### Security

- **SMB:** a file or folder name with a backslash (`\`) is refused. SMB uses backslashes between folders, so such a name could point into another folder on the share, or climb out of the folder you chose with `..\`.
- **FTP/FTPS:** a path with a line break is refused, so a name from another server, an archive or an app sharing a file can't add a second FTP command on your server.
- **Picture viewer:** a picture from a server that doesn't report its size is still capped at 256 MB while it's copied into the cache, so it can't fill your phone's storage.
- **Picture viewer:** pictures it copied from your servers are also deleted when FilesCtrl starts with the app lock on (in case Android closed it without locking first), and decoded pictures and thumbnails held in memory are dropped as soon as FilesCtrl locks.

### Changed

- The unused **Wi-Fi state** permission is no longer requested. FilesCtrl never reads your Wi-Fi network; transfers still keep Wi-Fi awake while they run.

## 1.7.0 (2026-10-25)

Tabs, two folders side by side on wide screens, and a built-in picture viewer that works on your servers too.

### New

- **Tabs in the Files tab.** Open a folder in a new tab from its ⋮ menu (**Open in new tab**), or open another tab of the folder you're in from the top bar's ⋮ menu (**New tab**). Once there's more than one, a row of tabs shows under the top bar with each folder's name: tap one to switch, × to close it, + to open another. Each tab keeps its own folder, back history, scroll position and selection. Up to 12 tabs per pane. **Close this tab** is in the top bar's ⋮ menu as well.
- **Your tabs come back** when FilesCtrl starts again, in the folders they were showing. A tab that was inside an archive comes back in the folder the archive is in; tabs on a network location you've since removed are left out. With the app lock on, tabs on servers wait for you to unlock before they connect.
- **Dual pane on wide screens.** On tablets, unfolded foldables and phones in landscape, the Files tab shows two folders side by side, each with its own tabs. The pane you last touched has a violet line under its tabs: Places, home screen shortcuts and back act on that one. On a phone held upright there's one pane with tabs, as before.
  - **Copy to other pane** and **Move to other pane** in selection mode's ⋮ menu copy or move what you selected straight into the folder open in the other pane, in the background like Paste (with the same question when names are already taken). They're greyed out when the other pane is read-only.
  - **Open in other pane** in a folder's ⋮ menu opens that folder in the other pane.
  - Switch dual pane off (or back on) under **Settings > Appearance > Dual pane**, or with **Single pane** / **Dual pane** in the top bar's ⋮ menu on a wide screen.
- **Built-in picture viewer.** Tapping a JPEG, PNG, WebP, GIF, HEIC/HEIF, AVIF or BMP picture now opens it in FilesCtrl, on your phone, on any server (NFS, SMB, SFTP, FTP/FTPS, WebDAV) and inside archives:
  - **Swipe** left and right through the other pictures in the same folder, in the folder's sort order, with "3 / 12" at the top.
  - **Pinch** or **double-tap** to zoom, and drag to look around while zoomed in. Pictures are drawn at up to twice the screen size, so they stay sharp when zoomed without huge photos running out of memory.
  - **Rotate** turns the view by 90° at a time (the file itself isn't changed).
  - **Info** shows the location, size, dimensions and megapixels, the modified date, and from the photo's EXIF data when it has it: when it was taken, the camera, the lens and the exposure (aperture, shutter speed, focal length, ISO).
  - **Share**, **Open with** (another app, as before) and **Delete** (asks first when **Confirm before deleting** is on; not shown on read-only servers or inside archives).
  - Tap the picture to hide or show the buttons. Animated GIFs and WebPs play.
  - Pictures on servers are read through FilesCtrl's own connection and kept in a private cache for a day (at most 256 MB, oldest first), so swiping back or opening Info doesn't download them again. **The cache is emptied when FilesCtrl locks.**
  - A picture the phone can't decode shows a message with **Open with**, so you can still open it in another app.
  - To keep opening pictures in another app instead, switch off **Settings > Files > Open pictures in FilesCtrl**. **Open with** in every file's ⋮ menu still works either way.

### Changed

- FilesCtrl no longer always starts in phone storage: it opens with the tabs you had open last time.
- In dual pane, the right pane's top bar leaves out the FILES/CTRL wordmark and the profile button, so both fit; settings still open from the profile picture in the left pane.

### Notes

- The viewer is part of FilesCtrl's main window, so the app lock, **Hide in screenshots** and **Hide in recent apps** cover it like every other screen.

## 1.6.0 (2026-10-25)

Save what other apps share straight into any folder, on your phone or on a server; work out and compare checksums; and put folders on your home screen.

### New

- **Save to FilesCtrl** in Android's share sheet. Share one or more files of any type from another app (photos, downloads, documents, anything) and pick **Save to FilesCtrl**. A folder chooser opens with your phone's storage, SD cards and USB drives, every saved network location (NFS, SMB, SFTP, FTP/FTPS, WebDAV) and your bookmarks. Open the folder you want (you can make a new folder from the top bar) and tap **Save here**.
  - The files are saved in the background by the same copy that Paste uses, with its progress notification and a **Cancel** button, so large files and slow servers keep going after the screen closes.
  - **Shared text** (a link or a note shared from a browser or chat app, for example) is saved as a `.txt` file named after its subject, or "Shared text" with the date and time.
  - Nothing in the folder is ever replaced: a name that's already taken gets " (1)", " (2)" and so on. Names are cleaned up so they can't point outside the chosen folder, and a file without an extension gets one from its type.
  - **The folder you saved to last is remembered** and offered first, under **Last used**, and the chooser opens straight in it.
  - Servers saved as read-only, and folders inside archives, can be browsed in the chooser but not saved to: the button says **Read-only**.
  - With the app lock on, the lock screen comes first and nothing is listed until you unlock. **Hide in screenshots** and **Hide in recent apps** apply to the chooser too, and it doesn't stay in the recent-apps list after it closes.
- **Checksums.** In a file's ⋮ menu, in the ⋮ menu of selection mode (one file selected) and in **Properties**, **Checksums** works out the file's **MD5, SHA-1, SHA-256, SHA-512 and CRC32** in a single read. It works on files on your phone and on any server (read straight from the server, nothing is copied to the phone first), with a progress bar showing how much has been read so far. Each result has a copy button. Closing the dialog stops the reading.
  - **Compare with**: paste a hash (or tap the paste button in the field) and FilesCtrl says which checksum it matches, highlighting it. Spaces, colons, dashes and upper case are ignored, and a line copied from a checksum file (`<hash>  file.iso`) works too. When it doesn't match, it says which kind of hash the pasted one looks like.
- **Add to home screen** for folders and bookmarks. In a folder's ⋮ menu, in the Files tab's ⋮ menu (for the folder you're in), in a folder's **Properties** and with the new home button next to each bookmark in **Places**, FilesCtrl asks your launcher to put a shortcut on the home screen. Tapping it opens FilesCtrl in that folder, on your phone or on a server, after the app lock when it's on. Folders on your phone get a folder icon, network locations a cloud icon.
- **Your bookmarks on the app icon.** Long-press FilesCtrl's icon on the home screen to open one of your first four bookmarks directly (also through the app lock). The list follows your bookmarks as you add and remove them. Turn it off under **Settings > Files > Bookmarks on the app icon**.

### Changed

- A home screen shortcut to a network location you remove from FilesCtrl is greyed out by the launcher, saying the location was removed, instead of opening an error.

### Security

- Shortcuts only hold the folder's place (the server it's on and the path), never a password, key or address. FilesCtrl only opens a shortcut that points at your phone's own storage volumes or at a saved server, so another app can't use one to open anything else.
- Save to FilesCtrl only reads the `content://` links it's given, never `file://` paths, so another app can't make it copy FilesCtrl's own private files somewhere.

## 1.5.0 (2026-10-25)

Light mode that follows the device theme: FilesCtrl is now light when your phone's dark theme is off and dark when it's on, and switches by itself the moment you change it (also when your phone changes it on a schedule, at sunset for example).

### New

- **Signal Light.** A light version of the Ctrl / Signal look: a warm off-white background (#F5F5F1), white cards and sheets with thin light-grey borders (#DEDED7), near-black text (#0B0B0D) and grey secondary text (#5C5C64). Hero cards, the main buttons, the open tab in the bottom bar, switches that are on, selection mode and PIN cells keep the same violet fill (#B48CFF) with dark content as in dark mode.
- **Darker violet for text and icons in light mode.** The pale violet is hard to read on white, so in light mode accent text and icons use a deeper violet (#6A3BDB): the "/" in the FILES/CTRL wordmark and in the path bar, the open/connected marks in Places, the chosen option in choice sheets, the border and cursor of the text field you're typing in, dialog buttons and icons, the fingerprint key on the lock screen, the result card in the server editor and the editor's cursor. In dark mode these stay the light violet (#B48CFF).
- **Status bar and navigation bar follow along**: in light mode they take the light background with dark icons, in dark mode the dark background with light icons. Before the app has drawn (the launch screen), the window also uses the matching background, so there's no dark flash in light mode or light flash in dark mode.
- **Notifications** for copies, moves and deletes use the violet accent that suits the current mode (the light violet in dark mode, the deeper violet in light mode).

### Changed

- **Every screen works in both modes**: the Files tab (top bar, path bar, file list and grid, selection mode, new folder/new file button, paste card), Places (storage card, rows, Add network), the You page, Settings and its choice sheets, the server editor, all dialogs and menus, search, the empty, error and permission screens, the lock screen and the PIN screens (keys are white with a thin border in light mode, empty PIN cells have a light grey outline), and the text editor (both inside FilesCtrl and when another app opens a file in it).
- **Switches in light mode**: off is a light grey track (#DCDCD5) with a grey knob (#74747C); on is the violet track with a dark knob, the same as in dark mode.
- **Progress and storage bars in light mode** use a light grey track (#E2E2DC) with a near-black fill. The loading line under the path bar stays violet.
- **The floating bottom bar in light mode** is white (slightly see-through) with a thin grey border.
- **Errors in light mode** (wrong PIN, failed connection, Delete and Remove buttons) use a deeper red (#D93636) that reads well on white.
- There's still **no theme setting** in FilesCtrl and no Material You colours: the app simply follows your phone. To pick light or dark, change the dark theme setting on your phone.

### Notes

- FilesCtrl has no built-in photo or video viewer: photos and videos open in the app you choose, so nothing stays dark on its own.

## 1.4.0 (2026-10-25)

FilesCtrl gets the new **Ctrl / Signal** look that the whole Ctrl series is moving to: dark, high contrast, one violet accent and two new typefaces. Only the look changes. Every screen, button, setting and feature works as before, and nothing you saved (servers, bookmarks, PIN, settings) is touched.

### New

- **Two bundled typefaces.** All text is now set in **Space Grotesk**, and paths, sizes, dates, addresses and section labels are set in **JetBrains Mono**. Both are built into the app (SIL Open Font License 1.1, licence texts included under `assets/licenses/`), so nothing is downloaded and no font service is used.
- **FILES/CTRL wordmark** at the top left of the Files and Places tabs, with the "/" in the accent colour.
- **Places has a storage card.** Your phone's main storage is now a large accent card at the top of Places, showing the free space as a big number, "x free of y", a usage bar and how full it is (or **Open** when you're browsing it). Tap it to open your phone's storage as before.
- **Fonts row on the You page** under About, linking to the SIL Open Font License.

### Changed

- **Dark only.** FilesCtrl now always uses its dark Signal theme: a near-black background (#08080A), dark grey cards with a thin border, light text and a single violet accent (#B48CFF). The status bar and navigation bar take the same background colour with light icons, edge to edge.
- **Top bar of the Files tab**: the wordmark, then search, sort and ⋮, then your profile button. Below it, the folder you're in is shown in large bold type, with where it is (this phone, a server's address, or a share's storage use, plus "read-only" when it applies) as a small mono label above it.
- **Path bar** under the folder name: the path is now in mono with an accent "/" between folders; the current folder is bright and the folders above it muted. Tap any part to go back up to it, as before.
- **File list**: plain rows separated by thin lines, a slightly smaller file icon, the name in medium weight, and **size · date** in mono below it (size now comes first). Hidden files stay dimmed.
- **Grid view**: tiles are dark cards with a thin border and rounder corners, and files show their size under the name.
- **Selection mode**: the top bar turns into an accent-coloured bar with the number selected in mono and the close, copy, cut, delete and ⋮ buttons in dark. Selected rows get an accent edge on the left and a light accent tint; selected tiles get an accent border.
- **New folder / new file button**: a violet rounded-square button with flat, bordered labels when it opens. The paste card above the bottom bar is a bordered dark card with an accent icon and an accent **Paste** button.
- **Bottom bar**: the frosted floating tab bar is replaced by a solid floating bar (rounded rectangle with a thin border) 28dp above the navigation bar. The open tab is an accent block with its icon and name; the other tab shows only its icon. Lists leave room below so nothing hides behind it. On tablets and unfolded foldables the side rail stays, in the same colours.
- **Profile button**: a rounded square with your phone's initials (instead of the round placeholder picture). A small accent square appears on its corner while you're browsing a network location. Tapping it opens the You page, as before.
- **Places**: SD cards and USB drives, network locations and bookmarks are now plain rows under mono labels. Network locations show their protocol (NFS, SMB, SFTP, FTP, WebDAV) as a mono tag, the address or storage use in mono, and a small square that is violet while that location is open or connected. **Add network** is a full-width bordered button under the list.
- **You page**: a close button at the top, a large violet square with your phone's initials, the phone's name and its Android version and number of saved locations in mono. **Settings** is under **App**; **Report a bug**, **Source code**, **Licence** and **Fonts** are under **About**. **Support FilesCtrl** is now a large violet button at the bottom, followed by "GOOGLE-FREE · TELEMETRY-FREE · ARM64" and the version.
- **Settings**: every group is a dark card with a mono, upper-case title (APPEARANCE, PRIVACY AND SECURITY, FILES, PERMISSIONS, OTHER APPS) and thin lines between rows. Icons are outlined and no longer sit on coloured circles. Choices such as **Lock again** show the current value in mono on the right, and open a dark bottom sheet where the current choice is violet with a small square.
- **Switches** are new rounded-rectangle switches: violet with a dark knob when on, grey when off. They still read as switches to screen readers, and the whole row toggles as before. This applies to every switch in Settings and in the server editor, including **Hide in screenshots** and **Hide in recent apps** (both still off by default).
- **Lock screen and PIN screens**: a violet rounded-square lock icon, "VKNXWORKS · CTRL" in mono, **Locked** in large type and your hint text below. The PIN is shown as small squares that fill in violet. The keypad is a full-width 3 × 4 grid of rounded dark keys with mono digits. **Use fingerprint** is now the violet-outlined key at the bottom left of the keypad (it turns into the confirm key while a PIN long enough to confirm is typed, where one is needed), and delete is an icon-only key at the bottom right. **Forgot PIN?** and **Cancel** sit under the keypad. The lock itself (PIN, fingerprint, lock timing, wrong-PIN waits) works exactly as before.
- **Server editor**: square back button and an accent **Save** button at the top, mono section labels, protocol choices as mono chips that turn violet when chosen, NFS version as a squared segmented control, dark bordered text fields that get a violet border and cursor while you type, an accent **Test connection** button, and the result in a bordered card (violet when it worked, red when it didn't).
- **Dialogs and menus** (new folder, rename, delete, paste conflicts, properties, permissions, passwords, compress, extract, trust a server, forgot PIN, unsaved changes) are dark cards with rounder 26dp corners and a thin border, with violet buttons and red for destructive actions. Text fields in dialogs use the same dark, bordered style.
- **Search** opens as a dark bordered search field next to a square back button.
- **Text editor**: square back button, file name in the new type with the location and encoding in mono, and the text itself in JetBrains Mono with a violet cursor.
- **Empty, error and permission screens**: the icon sits on a small bordered dark tile, with **Retry**, **Enter password** and **Grant access** as violet buttons and **Edit server** as a bordered button.
- **Progress**: the loading line under the path bar and the storage bars are flat bars in the new colours.

### Removed

- **Theme setting** (Follow system, Light, Dark, Pure black) in Settings > Appearance, because FilesCtrl is dark only now. If you had picked a light theme, the app switches to the dark look.
- **Colours from your wallpaper** (Material You dynamic colour) switch in Settings > Appearance. The violet accent is always used. **Grid view** stays in Appearance.
- The frosted-glass blur behind the tab bar, and the library that drew it (Haze), which makes the app a little smaller.

## 1.3.5 (2026-10-22)

### Fixed

- **FilesCtrl asks for notifications at the right moment.** On Android 13 and newer an app has to ask before it can show notifications. FilesCtrl asked the moment it started, even while the app lock screen was still up, and never again afterwards, so on some phones the question was lost and the progress of copies and moves (and the note when they finish in the background) silently never showed. It now asks once, the first time the file browser itself is on screen: after you've unlocked, with no PIN screen on top. If you've already answered, it doesn't ask again.

### New

- **Notifications under Settings > Permissions.** A new row shows whether FilesCtrl may show notifications. When they're blocked it says **Notifications are blocked** with an **Allow** button: it shows Android's question again if Android still allows that, or otherwise opens FilesCtrl's notification settings so you can turn them on there. The row updates as soon as you come back from Android's settings. When notifications are allowed, tapping the row opens those settings too, for example to change how the finished-copy notification behaves.

## 1.3.4 (2026-10-21)

### Fixed

- **Fingerprint unlock works again after you leave the app.** Once you'd left FilesCtrl with the back gesture or by swiping home, the lock screen no longer asked for your fingerprint when you came back, and tapping **Use fingerprint** could do nothing either; only the PIN worked until the app was force-closed. The fingerprint prompt was asked for while FilesCtrl was still going to the background or coming back on screen, the phone dropped it without answering, and the lock screen only asked once per lock. Now the prompt only opens once FilesCtrl (the file browser or the text editor) is fully back on screen, a prompt that never answered can't block the next one (tapping **Use fingerprint** always opens a fresh one), and the lock screen offers your fingerprint again every time you come back to it. The same applies to the prompt for turning on fingerprint unlock in **Settings**.

## 1.3.3 (2026-10-21)

### Privacy

- **No hidden dependency list in the app file any more**: the build tools used to tuck an encrypted list of the libraries FilesCtrl is built with into the APK's signature block. Only Google can read it, so nobody checking the app could see what it holds. It's now left out, the same as in the other Ctrl apps. Nothing changes in how the app works.

## 1.3.2 (2026-10-21)

### Changed

- **Whole sentences instead of joined pieces, ready for translations**: archive types ("TAR · gzip") and the " · " between details in the file list, the text editor and the You page now come from the app's text resources as single pieces of text. The wording stays the same.
- No change in the app: the automatic protocol and archive tests now read the app's text from its text resources, so they check the same error messages you see.

## 1.3.1 (2026-10-21)

### Changed

- **All text is now in one place, ready for translations.** About 400 pieces of text that were written straight into the code (the file browser and its menus, Places, the server editor, properties and permission dialogs, the text editor, compress and extract, file-operation progress and notifications, and the error messages from NFS, SMB, SFTP, FTP, WebDAV and archives) now come from the app's text resources. The wording stays the same.

### Fixed

- **Counts read correctly in the singular and plural**: "Left out 2 entries" instead of "2 entrys", and "1 result", "1 item to copy", "Moving 1 item", "Deleting 1 item", "1 operation running", "Done with 1 problem" and "1 share found" now use the right form everywhere, including the progress notification.

## 1.3.0 (2026-10-21)

Settings now open from your profile picture, the same in every Ctrl app.

### New

- **A profile picture at the top right** of the Files and Places tabs (on Files, after the search, sort and ⋮ buttons). FilesCtrl has no accounts, so it's the same round placeholder picture the other Ctrl apps use. Tapping it opens the new **You** page
- **The You page** has a card for this phone (its name, Android version and how many network locations you've saved), then **Settings**, and **About** (Support FilesCtrl, Report a bug, Source code, Licence) with the version underneath, in the same layout as the other Ctrl apps

### Changed

- **Settings moved to your profile picture**: before, Settings was the third tab in the bottom bar. The Settings tab is gone, so the bottom bar (or the side rail on tablets and unfolded foldables) only has **Files** and **Places**. Tap your profile picture, then **Settings** for Appearance, Privacy and security, Files, Permissions and Other apps. It's the only way in, as in every Ctrl app. Settings now opens as its own page with a back arrow
- **About moved from the bottom of Settings to the bottom of the You page**, with the same four rows
- **README**: Getting started says where Settings and About are; the App lock, Privacy and Support sections say "tap your profile picture" instead of the Settings tab

## 1.2.3 (2026-10-21)

### Changed

- **Hide in screenshots** and **Hide in recent apps** are now two separate switches in Settings › Privacy and security, both off by default, the same in every Ctrl app. Hide in screenshots makes screenshots and screen recordings show a blank screen; Hide in recent apps shows a blank card in the recent-apps view instead of the app (screenshots still work). This applies to the file browser and the text editor alike. Before, one setting, "Hide in screenshots and recent apps", did both, and the recent-apps view always showed a blank card. **What changes for you:** if you had turned that setting on yourself, both new switches are on. If you never changed it, both are now off, so screenshots work and the recent-apps view shows FilesCtrl; turn them on if you want the old behaviour. With the app lock on, the recent-apps view always shows a blank card.
- **Always protected, whatever the switches say:** adding or editing a network location, the lock screen and the PIN screens are never in screenshots, screen recordings or casting.
- The app lock's text and the Privacy and security rows now come from the app's translatable text resources, with the same wording as the other Ctrl apps. Nothing else changes in how they work.
- **README**: the App lock section now uses the same wording as the other Ctrl apps and describes the two switches.

## 1.2.2 (2026-10-21)

### Security

- **Adding or editing a network location, the lock screen and the PIN screens are never in screenshots, screen recordings or casting**, even with "Hide in screenshots and recent apps" turned off. That's where you type server passwords and key passphrases, and a recording of the PIN pad would show which keys were pressed. This covers the file browser and the text editor.

## 1.2.1 (2026-10-21)

The app lock and Settings now look and work the same as in every other Ctrl app.

### Changed

- **New lock screen look**, the same as in the other Ctrl apps: a round lock badge, PIN dots that show a spinner while your PIN is checked, and **Forgot PIN?**, which now asks "Forgot your PIN?" first and explains what a reset forgets.
- **Turning the app lock on, changing the PIN and turning the lock off now use the same full-screen PIN pad** as the lock screen, instead of a dialog with text boxes. Choosing a PIN asks for it twice; changing it asks for your current PIN first; turning the lock off asks for your PIN. After updating from an older, shorter PIN, the new PIN is chosen on the same full-screen pad.
- **Settings are grouped like in the other Ctrl apps**: **Appearance** first, then **Privacy and security** (formerly "Security"), Files, Permissions, Other apps and **About** at the bottom. Rows have the same look as the other apps (also on the Places tab), and choices such as Theme and Lock again open a list to pick from.
- **Privacy and security** has the same rows, wording and icons as every Ctrl app: **App lock**, **Change app PIN**, **Unlock with fingerprint**, **Lock again** and **Hide in screenshots and recent apps** (formerly "Hide from recents & screenshots"). A note under the section says FilesCtrl only connects to the network locations you add.
- **Hide in screenshots and recent apps is now a setting of its own**, also without the app lock, like in the other Ctrl apps. Before, it only worked while the app lock was on. If you update without the app lock, it starts off so nothing changes; new installs have it on.
- **Theme choices are the same as in the other Ctrl apps**: Follow system, Dark, Light or **Pure black**. Pure black is now one of the themes instead of a separate switch: if you had Dark with pure black on, you now get the Pure black theme; with "System" and pure black on, FilesCtrl follows the system with the normal dark colours (pick Pure black again if you want it). "Material You colours" is now called **Use wallpaper colours**.
- **The fingerprint prompts** now say what they're for ("Confirm it's you to see your files" when unlocking, "Confirm your fingerprint" when turning fingerprint unlock on).
- **README**: a new App lock section that explains the PIN, fingerprint unlock, the wrong-PIN wait, Lock again, hiding the app in screenshots and recent apps, and Forgot PIN. The Ctrl series table now lists AdCtrl and MemoCtrl.

### Security

- **Open dialogs and menus are covered by the lock.** When FilesCtrl locked while a dialog, menu or sheet was open (for example a rename or a server's password), that window could stay on top of the lock screen. The lock screen is now a full-screen window of its own above everything else, in the file browser and in the text editor.

## 1.2.0 (2026-10-21)

The app lock now works the same way in every Ctrl app, with the strongest protection of the options compared.

### Changed

- **App PINs now need at least 6 digits** (up to 12), and very obvious ones such as 111111 or 123456 are refused.
- **Updating with the app lock on:** unlock once with your current PIN. If it has 6 or more digits and isn't obvious, it keeps working and nothing else changes. If it's shorter, FilesCtrl opens this one time and then asks you to choose a new PIN before you can carry on.
- **Turn fingerprint unlock on again after updating** (**Settings > Security > Unlock with fingerprint**). It now unlocks the key that encrypts your saved passwords, so the old fingerprint setting can't be carried over.
- **Fingerprint unlock needs your PIN after the phone restarts, and at least every 72 hours**, the same as Android does for your screen lock. Adding a new fingerprint to the phone turns fingerprint unlock off until you turn it on again.
- **More "Lock again" choices:** as soon as you leave the app (the default), after 1, 5 or 15 minutes away, after 1 hour away, or only when the app restarts. If you had chosen 30 seconds, it's now "As soon as you leave the app", so it never got less strict.
- **The lock now covers the whole app at once.** Unlocking the file browser also unlocks the text editor, and the other way round, and both lock together.
- **Opening a file in another app, sharing, picking a folder or file to save to, choosing an SFTP key or opening Android's settings from FilesCtrl doesn't lock the app straight away.** A video keeps streaming from your server while you watch it in another app. If you're away for more than 5 minutes (or longer than your "Lock again" time), FilesCtrl still locks when you come back. Going to the home screen or another app yourself locks as chosen.
- **With a "Lock again" delay, FilesCtrl now locks once that time has passed in the background**, instead of when you come back. Your passwords don't stay in memory any longer than you chose.
- **Half-typed text and server settings aren't lost when the app locks.** The text editor and the server form are still there, exactly as you left them, after you unlock.
- **Turning the app lock off, changing the PIN and the lock screen share one wrong-PIN limit**, so the current-PIN boxes in Settings can't be used to guess either.
- **"Forgot PIN?"** explains that the PIN can't be recovered because it encrypts your saved passwords and keys. Resetting removes the PIN and forgets those passwords and keys; your network locations stay.

### Security

- **Saved passwords and SFTP keys are encrypted with your PIN while FilesCtrl is locked.** They used to be encrypted with a key on the phone alone. Now, with the app lock on, they're encrypted again with a key that only exists in memory while the app is unlocked, and both that key and the passwords are wiped from memory the moment it locks. A locked FilesCtrl can't connect to your servers, and neither can a copy of its files.
- **Locking closes your server connections.** Copies and moves that are already running finish first; nothing new can connect until you unlock.
- **Other apps can't reach your servers while FilesCtrl is locked.** Your network locations disappear from Android's file picker ("Browse" in other apps) until you unlock, and files from them can't be opened.
- **Your PIN can't be guessed off the phone.** It's never stored. It's stretched with 600,000 rounds of PBKDF2 and mixed with a secret held in the phone's secure hardware (StrongBox where available), so copying FilesCtrl's files to a computer isn't enough to try PINs there. Older versions stored a salted PBKDF2 hash of 120,000 rounds; it's deleted as soon as you unlock once.
- **Fingerprint unlock can't be faked:** the fingerprint has to unlock the key in the phone's secure hardware that decrypts your saved passwords, so a tampered "success" on a rooted phone doesn't open the app.
- **Wrong PINs lock the screen** as before: after 5 tries you wait 30 seconds, doubling with every further 5 wrong tries up to 15 minutes. Restarting the app or the phone, or changing the clock, doesn't reset the wait.

### Fixed

- **The text editor no longer keeps its own lock timer.** It used to lock separately from the file browser, so one could ask for the PIN while the other didn't.

## 1.1.4 (2026-10-20)

### Changed

- **64-bit ARM phones only.** FilesCtrl now ships only the 64-bit ARM (arm64-v8a) build that nearly every phone from the last several years uses, like every Ctrl app, so the download is smaller. Old 32-bit phones and x86 devices (emulators, some Chromebooks) are no longer supported.
- **README**: Requirements say 64-bit ARM phones only

## 1.1.3 (2026-10-20)

FilesCtrl is now de-Googled. Nothing changes in how you use it.

### Privacy

- **No mention of Google left in the app's own code.** FilesCtrl has no Google Play services, Firebase or other Google services and never contacts Google: it only talks to the servers you add. The last mention of Google in FilesCtrl's own files, a technical note in its setup file, is gone. It works the same on de-Googled phones such as GrapheneOS, CalyxOS, /e/OS and LineageOS without Google apps.

### Changed

- **README**: the Google-free line now reads "Google-free and de-Googled": no Google Play services, Firebase or other Google services, the app never contacts Google, and it works the same on de-Googled phones (GrapheneOS, CalyxOS, /e/OS, LineageOS without Google apps). It's the only place Google is mentioned in the README.

## 1.1.2 (2026-10-20)

### Privacy

- **No more usage stats: FilesCtrl is now telemetry-free.** The optional anonymous usage stats are gone completely, along with the Usage stats setting and the one-time question. The app no longer contacts VKNXWorks' stats server at all, and the settings it used are deleted from your phone when you update. FilesCtrl now only talks to the NFS, SMB, SFTP, FTP and WebDAV servers you add.

### Changed

- **README**: a "Telemetry-free" badge, and a Privacy section listing exactly what FilesCtrl connects to, in place of the old Usage stats section. The link preview image (`.github/assets/social-preview.png`) now carries a "Telemetry-free" tag too.

## 1.1.1 (2026-10-20)

### Changed

- **FilesCtrl always opens in phone storage.** It used to reopen the last folder you were in when you closed it. Now every fresh start begins in the top folder of your phone's internal storage. Your bookmarks, servers and settings stay as they were.

### Fixed

- **The back gesture goes back through your folders instead of closing the app.** Back first returns to the folders you opened before, in order, at the same scroll position. When there's nothing left to go back to (for example after you opened a folder from Places or a bookmark), back goes to the parent folder, one level at a time, then out of a network share or archive to phone storage. FilesCtrl only closes when you press back in phone storage's top folder. Back still closes selection, search and the other tabs first, as before.

## 1.1.0 (2026-10-19)

### New

- **Open compressed files like folders.** Tap a ZIP, 7z, RAR, TAR (also .tar.gz, .tgz, .tar.bz2, .tar.xz, .tar.zst, .tar.lz4 and others), CPIO, AR or DEB file to look inside it. You can move through its folders, tap files to view them in FilesCtrl's viewer or editor, open them in other apps, share them, and copy them out to any folder or network share. The top bar shows the archive's format and that it's read-only, and Back or the path bar takes you out again.
- **Single compressed files** (.gz, .bz2, .xz, .lzma, .zst, .lz4, .br, .sz, .Z) open the same way and show the one file inside, for example notes.txt inside notes.txt.gz.
- **Archives are recognised by their content**, so a ZIP with the wrong extension still opens. Files that are really ZIPs, such as .apk, .jar, .epub and Office documents (.docx, .xlsx, .pptx, .odt), have a **Browse contents** option in their menu.
- **Extract here** for every supported format, from a file's menu or the selection menu, and **Extract all** in the top bar while you're inside an archive. An archive with several files is extracted into a new folder named after it; a single compressed file is extracted next to it. Extraction runs in the background with progress, like copying, and works on your phone and on network shares.
- **Password-protected archives**: FilesCtrl asks for the password when you open or extract an encrypted ZIP (ZipCrypto or AES), 7z or RAR, and tells you when the password was wrong so you can try again.
- **Compress in more formats.** Compress now lets you pick ZIP, 7z, TAR.GZ, TAR.XZ, TAR.ZST or plain TAR, with a short note on what each one is good for. ZIP and 7z can be protected with a password (AES-256); with 7z, the contents are encrypted.

### Changed

- **Compress** now asks for the name, format and optional password in one dialog, and **Extract here** handles every supported format instead of only ZIP.
- **README**: a Screenshots section (screenshots are coming soon), and a link preview image with FilesCtrl's icon, name and summary, for when the repo is shared on Reddit, Discord or elsewhere. The feature list now describes archive support.

### Security

- **Extracting can't write outside the destination folder.** Entries whose names try to escape it (with ".." or similar) are left out, and so are symbolic and hard links inside TAR archives. FilesCtrl tells you how many entries were skipped.
- Files inside archives are handed to other apps through FilesCtrl's own document provider and are always read-only. FilesCtrl's private folders are still never shared.

### Good to know

- RAR5 archives (made by WinRAR 5 and newer by default) can't be opened yet; FilesCtrl says so clearly. Older RAR archives work.
- Archives are read-only: to change something, extract it, edit it and compress it again.
- To open a ZIP, 7z or RAR stored on a network share, FilesCtrl first downloads a temporary copy, because these formats need to be read out of order. The copy is removed after a day. TAR and single compressed files are read straight from the share.
- Thumbnails aren't shown for pictures inside archives.

## 1.0.10 (2026-10-19)

### Changed

- **One About section in every Ctrl app**: Support, Report a bug, Source code and Licence (GPL-3.0), with the version underneath, at the bottom of the Settings tab. The rows are in the same order, with the same wording and icons, as in the other Ctrl apps. The new **Report a bug** row ("Found a problem or have an idea? Open an issue on GitHub") opens FilesCtrl's issue tracker, and the new **Licence** row opens the GNU General Public License v3.0. The separate version row is gone: the version ("FilesCtrl 1.0.10 · VKNXWorks") is now shown under the section.

## 1.0.9 (2026-10-19)

### New

- **Support FilesCtrl** under Settings → About opens VKNXWorks' GitHub Sponsors page in your browser. FilesCtrl is free and open source, and this is the place to sponsor its development if you'd like to. It's the first row in the About section at the bottom of the Settings tab, above the version and Source code rows.
- The README's **Support the project** section now also points to the **Support FilesCtrl** button.

## 1.0.8 (2026-10-19)

FilesCtrl is now completely Google-free. Nothing changes in how you use it.

### Privacy

- **Emoji no longer make FilesCtrl ask Google for a font.** A standard Android library inside the app asked Google Play services for a downloadable emoji font every time FilesCtrl started, which could make Google Play services fetch that font from Google. This lookup is now switched off: emoji are drawn with your phone's own emoji font. On phones without Google Play services nothing changes; on other phones, emoji can look slightly different if the phone's built-in emoji font is older.
- **Checked: FilesCtrl is Google-free.** It contains no Google Play services, Firebase, ML Kit, Google Cast or Play Core, and it doesn't load fonts or anything else from Google's servers. It also never switches server addresses by itself: it always uses the address you set up, and only you can change it.

### Changed

- **README: new Google-free line** under Requirements: works without Google Play services, contains no Google libraries that contact Google, and draws emoji with your phone's own emoji font.
- **README brought up to date with FilesCtrl 1.0.7.** The feature list now also mentions the app lock with PIN and fingerprint, the Read-only switch for servers, the fingerprint checks for SFTP host keys and self-signed WebDAV/FTPS certificates, SMB signing and encryption, *Edit with*, search in subfolders, properties and permissions, and that the text editor is offered to other apps. Thumbnails are now described exactly: photos and videos on the phone, photos only on servers. Requirements now say the app needs a 64-bit phone and the All files access permission to browse the phone's own storage (network shares work without it), and Getting started says the **Add network** button is on the **Places** tab. No change to the app itself

## 1.0.7 (2026-10-19)

A privacy review of the new optional usage stats. They're still off unless you said yes, and FilesCtrl still connects only to the servers you add (plus the stats server, only when stats are on).

### Security

- **Switching usage stats off now throws away anything not yet sent.** Before, a stat recorded just before you switched them off could still be waiting in the app, and if you switched stats back on within a few seconds it could have been sent after all. Now everything waiting is discarded the moment you switch stats off, so nothing recorded before that point can ever go out.

## 1.0.6 (2026-10-19)

### Changed

- **New app icon, matching the rest of the Ctrl series.** The icon is now the same dark keycap as the other Ctrl apps, with a yellow folder on its screen. The themed (monochrome) icon on Android 13+ home screens uses the same design.
- **All Ctrl apps in the README.** The README's Ctrl series table now lists all 14 apps. New in the table: [ArrCtrl](https://github.com/VoidedKN0X/ArrCtrl) (Radarr, Sonarr, Prowlarr, Bazarr, qBittorrent, autobrr and Cleanuparr in one app), [PaperCtrl](https://github.com/VoidedKN0X/PaperCtrl) (scan and browse documents on Paperless-ngx), [ProxCtrl](https://github.com/VoidedKN0X/ProxCtrl) (manage your Proxmox VE server) and [TrueCtrl](https://github.com/VoidedKN0X/TrueCtrl) (monitor and manage your TrueNAS server). Every app in the table is also in the [CtrlF-Droid repo](https://voidedkn0x.github.io/CtrlF-Droid/) for automatic updates.

## 1.0.5 (2026-10-19)

### New

- **Optional anonymous usage stats.** The first time you open FilesCtrl after this update (after the app lock, if you use one), it asks once whether you'd like to share anonymous usage stats. Nothing is sent unless you tap **Share stats**, and you can switch it on or off any time in the new **Settings > Usage stats** section
- **What's shared:** which screens you open (Files, Places, Settings, server settings or the text editor), which kinds of network storage you add and open (NFS, SMB, SFTP, FTP or WebDAV), whether you copy, move, delete, share, zip or unzip files and on which kind of storage (phone or a network protocol), the app version, Android version, phone model, language, phone or tablet, and your theme setting
- **What's never shared:** your server addresses, usernames, passwords, share or export names, file or folder names or paths, what you search for, or any ID that follows you between sessions. Each session gets a new random ID, and stats from before and after you switch them off and on again aren't linked
- **Where it goes:** to VKNXWorks' own self-hosted server (Aptabase), not to Google or any analytics company. If sending fails, the stats are dropped, never stored. Builds you make from source can't send stats at all, and the setting doesn't appear in them

### Changed

- **PrintCtrl in the Ctrl series list.** The README's table of Ctrl apps now includes [PrintCtrl](https://github.com/VoidedKN0X/PrintCtrl), the app for Bambu Lab printers through a self-hosted Bambuddy server, and Spoolman spools.
- The README has a new **Usage stats** section listing exactly what's collected

## 1.0.4 (2026-10-18)

### Security
- **App lock:** a wrong PIN now counts the moment you enter it, before it's checked. Before, closing the app while a PIN was being checked didn't count that try, which could be used to get around the lockout
- **SFTP:** the encryption library used for SFTP keys and connections (BouncyCastle) is updated from 1.78.1 to 1.86, which fixes a known flaw (CVE-2025-8916) where specially crafted certificate or key data could make the app use excessive memory
- **WebDAV:** on top of refusing replies that contain a document type declaration, the XML reader now also refuses to load anything external a reply points to, as a second safeguard against XML entity attacks
- **NFS:** a file opened by another app is now closed safely even if it's being read at the same moment the connection is re-established; before, a rare timing could close a handle from an older connection that no longer exists
- **NFS:** if the phone runs out of memory while listing a huge NFS folder, the listing now fails cleanly instead of crashing the app
- **Text editor:** when another app opens a file:// path in FilesCtrl's editor, other apps' private folders (Android/data and Android/obb) are refused however the path is capitalised

## 1.0.3 (2026-10-18)

### Fixed
- Going back (from the server settings or the text editor) could leave an empty black screen when back was tapped twice quickly or while a screen was still sliding in. Extra taps are now ignored and the main screen is never closed by accident
- Opening a server or the editor twice by double-tapping no longer stacks two copies of the same screen

### Security
- **NFS:** the NFS client library is updated with the upstream fix that makes it check the size of every field a server sends; before, a malicious NFS server could overflow memory in the app
- **NFS:** the app's own NFS code now checks every length, count and offset coming from the server or the system: no reading or writing past a buffer, no counting overflows on huge folders, no stale memory ending up in downloaded files if a server lies about how much it sent, and huge folder or export lists are refused instead of crashing the app
- **NFS:** a file opened by another app through the file picker can no longer be closed twice, which could corrupt memory
- **App lock:** too many wrong PINs now locks you out for real: changing the phone's date or time no longer ends the wait early, and it carries on after a restart
- **App lock:** fingerprint unlock now uses a key in the phone's secure hardware that only a real fingerprint match can unlock. If you used fingerprint unlock, turn it on again once in Settings → App lock (it also turns itself off when a new fingerprint is added to the phone)
- **Text editor:** when another app opens a file in FilesCtrl's editor, only files in shared storage are accepted, never FilesCtrl's own private files. The editor is also hidden from the Recents screen
- **Sharing:** FilesCtrl's private folders can no longer be handed to other apps at all; only phone storage, SD cards and USB drives can be opened or shared
- **WebDAV:** server replies that try XML entity tricks are refused, very large replies are rejected instead of filling memory, and a redirect loop no longer crashes the app
- **Notifications:** copy and move notifications no longer show file names on a secure lock screen, and with the app lock on they're hidden from the lock screen entirely
- Temporary copies made while another app edits a file on FTP or WebDAV are deleted if the edit fails, and leftovers from a crash are cleaned up
- The FTP and WebDAV settings now say plainly when a password and files would travel unencrypted, and picking a huge file as an SFTP key no longer freezes the app
- Release builds are signed only with the signing key from encrypted repository secrets, and the key passwords are never put on a command line during the build

## 1.0.2 (2026-10-18)

- Version numbers are now plain, with no build number on the end, and a new version only comes out when something in the app actually changes. Nothing else in the app has changed.

## 1.0.1 (2026-10-16 – 2026-10-17)

### Changed
- Removed the Transfers tab. Progress and cancel stay in the notification, and failures or skipped items show as a message while the app is open

### Security
- Files with unsafe names on a server (`.`, `..`, `/`) are hidden, and copy, move and unzip can never write outside the folder you chose
- "Open" gives other apps read-only access; the new **Edit with** gives write access only when you choose it (never for read-only servers)
- FTPS checks the server name. Self-signed WebDAV/FTPS certificates are pinned after you confirm their fingerprint, instead of trusting anything
- SMB: **Require signing** (on by default) and **Encrypt** options; guest access is now an explicit switch
- SFTP shows SHA-256 host key fingerprints and asks before trusting a server the first time
- Saving a server now fails visibly if its password can't be encrypted
- Nothing is included in cloud backups, and the Recents screen never shows a snapshot

## 1.0.0 (2026-10-16)

First release: a Material-style file manager with network storage.

### Network locations
- **NFS v3 and v4**, **SMB 2/3**, **SFTP**, **FTP/FTPS** and **WebDAV**, all behind one **Add network** button
- Other apps can open and save files on any of these through the Android file picker
- Network shares show used and total space under the folder name
- Passwords and keys are encrypted with the Android Keystore
- Connections that went stale while FilesCtrl was in the background now reconnect by themselves

### Files
- Background copy, move, delete and zip with a progress notification
- Breadcrumbs, list and grid views, sort, multi-select, search, properties and permissions
- **Built-in text editor**, also offered to other apps under "Open with" / "Edit with" for text, config and code files. It keeps the file's encoding and saves back when the other app allows it
- Bookmarks

### Design
- Same layout as the other Ctrl apps: a floating glass tab island on phones (rail on wide screens) with Files, Places and Settings
- App lock with PIN or fingerprint
- New icon: a two-tone white folder on deep purple

### Fixes during 1.0.0
- Pull to refresh no longer gets stuck
- WebDAV folders on Apache-style servers open correctly, and FTP/SFTP start in your home folder
- Pasting into a folder can no longer delete the item being pasted, failed copies only clean up what they created, and non-UTF-8 file names no longer crash the app
