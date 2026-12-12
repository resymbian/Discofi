> [!NOTE]
> Emojis, reactions and unread indicators have only been tested in the
> emulator/debug demo, not yet with a real Discord account on a Nokia E51.
> Back up your data and report the rough edges.

## 1.8.0

* Renamed to **SymCord** everywhere the app shows its name, including the
  installed suite name, the JAR/JAD files and the video folder.
  **Settings and saved accounts do not carry over from Discofi.** Log in again
  with your token after installing.
* Battery: the background threads no longer wake every second. Waits block
  until there is work, the server/channel refresh runs every 5 minutes in the
  background (30 seconds in front), and background passes no longer count
  unread messages per channel. Badges and counts refresh when the app is open.
* Notification checks default to every 5 minutes (was 1). You can still choose
  1 minute in Settings.
* The chat refreshes every 15 seconds instead of 10.

## 1.7.2

* The server and channel lists now refresh themselves every 30 seconds, even
  while the MIDlet is in the background. Each pass refetches every server's
  channel list, so new channels appear without Options > Refresh, and it asks
  for the unread/mention totals of every channel whose `last_message_id` moved.
* Unread numbers therefore stop sitting at zero on the server list and update
  while you are on another screen. DM badges are refreshed the same way.
* The cached channel list stays on screen while its fresh copy downloads, and
  a list only repopulates when its channel IDs actually changed, preserving the
  selection and scroll position.

## 1.7.1

* The unread counter retries a failed message fetch twice, with a pause, and
  spaces out the requests when counting a whole server. One 429 or one dropped
  connection used to leave that channel without a number until the next launch.
* Added a test that renders an item with both counters and checks the grey and
  red circles and their digits, so the drawing itself is covered.

## 1.7.0

- **Unread counts** on the server list, the DM list and every channel of a
  server, as a grey circle with white numbers at the right edge. The number is
  measured from the newest page of messages after your last-read mark, in the
  background, and cached for a minute.
- **Mentions and replies** are counted separately and drawn next to it in a red
  circle, so a row can show both counters at once. A reply to one of your
  messages counts as a mention, as does a role mention or `@everyone`. When
  every unread message is a mention - a DM, for instance - only the red circle
  is drawn rather than the same number twice.
- **Background notifications are on by default** for fresh installs, and an
  upgrade turns them on once even if an older settings record had them off.

## 1.6.0

- New **Mute except mentions** mode for chats, servers and channels. A muted
  conversation stays silent unless a message mentions you or one of your roles;
  Discord's mentions endpoint (`roles=true`) is what supplies those, so the
  poller keeps only that path open for a mentions-only mute.
- The normal **Mute** mode still suppresses everything.

## 1.5.0

- Mute a chat or server straight from the list: the main screen's
  **Mute/unmute** command works on the highlighted DM or server, and the
  channel list has **Mute/unmute chat** for the highlighted channel.
- Background notifications: the poller now runs as soon as the app starts and
  when it goes to the background, instead of waiting 15 s plus a full interval.
  Mention and DM polling are isolated, so an error in `/users/@me/mentions`
  (403/404) can no longer stop DM notifications.
- This is a **stable** release (no `-beta` suffix), so `/releases/latest` and
  the GitHub "Latest" badge finally point at the newest build instead of an
  older beta.

## 1.4.8

- Non-blocking bridge read timeout: added a 3.5s timeout watcher on `NotificationBridge.postTo()` so the worker thread cannot hang indefinitely if NotiHelper or the socket bridge connection stalls during handshake or reply.

## 1.4.7

- Fix startup permission prompts: `VideoLauncher.resumed()` no longer touches the filesystem on cold startup. Filesystem cleanup is only run when returning from active video playback or via the manual "Borrar vídeos" command, eliminating repeated file read/write permission prompts on launch.
- Non-blocking notification testing: testing the native notification bridge from Settings now runs in a worker thread so the UI thread cannot freeze.
- Synchronized notification bridge: `NotificationBridge.post` is now thread-synchronized to prevent concurrent socket requests between background polling and UI tests.

## 1.4.6

Notification bridge reliability:
- When connecting to NotiHelper, if the native bridge refuses the note (i.e. connection succeeded but bridge returned 0), do not retry `socket://localhost:4711`. On Symbian OS, resolving `localhost` causes DNS failure `-34` (`KErrCouldNotConnect`), which was masking the bridge status.

## 1.4.5

The main menu and the account menu now both have a "Borrar vídeos" command that
removes the temporary video files on demand and confirms with a short alert.

## 1.4.4

The account menu gained a "Borrar vídeos" command that removes the temporary
video files on demand and confirms with a short alert.

## Which file do I install?

Install **`symcord.jar`**. It contains the application and all resources,
including the bundled emojis.

`symcord.jad` is not the app. It is a small text descriptor with the version,
JAR size and the line `MIDlet-Jar-URL: symcord.jar`. It is only needed for OTA
installs through the phone browser, and it expects the JAR to be available at
that relative URL.

* **Cable, Bluetooth or memory card:** copy `symcord.jar` to the phone and open
  it from the file manager or the application installer.
* **Browser/OTA install:** serve both `symcord.jad` and `symcord.jar` from the
  same directory, then open the JAD. If the JAR is not next to it, the install
  will fail.
* Do not install `symcord_debug.jar` for normal use; it is the debug build.
* `symcord_lite.jar` omits the bundled emoji assets for devices with very
  little memory.

On Symbian S60v3 (including the E51) no signing certificate is required.
Install the nnproject TLS 1.2 patch and jailbreak with
RomPatcher/installserver first.

This build fixes six E51 problems:

* videos are downloaded through SymCord's patched HTTP stack to a local file
  and handed to the phone's player with `platformRequest()`. Tapping a video no
  longer leaves the media-proxy first frame on screen; a Play command appears
  when the download is ready, and a true `platformRequest()` result now stops
  the MIDlet cleanly;
* the notification bridge tries both `127.0.0.1` and `localhost`, trims fields
  by encoded UTF-8 bytes, and keeps the exact error for the Settings dialog.
  A `-34` now says to open NotiHelper's menu icon once after reboot instead of
  guessing that no agent is installed;
* the JAD and manifest now declare `MIDlet-Permissions-Opt` for `socket`,
  `http` and file read/write. Without the socket permission S60 throws a
  `SecurityException` on the first `socket://127.0.0.1:4711` open, which the
  test notification incorrectly reported as "no native agent answered";
* the notification dialog now includes the exact exception instead of hiding
  it behind that generic message;
* reactions, edit and delete use ModernConnector on Symbian for `PUT`,
  `DELETE` and `PATCH`, because the platform's `HttpConnection` rejects those
  methods before sending;
* the JAD generator unfolds wrapped manifest lines, so the permission list is
  no longer truncated at the first 72-byte fold;
* videos are requested as a small MP4 through Discord's media proxy and saved
  in a private `SymCord/Videos` folder. If the proxy cannot resize them or the
  result is still over 12 MB, the phone streams the original URL instead of
  storing it. The folder is emptied whenever SymCord returns to the foreground,
  so no watched copy is left behind.

Every build is smoke-tested headlessly for startup, emojis, reactions and
shutdown.

Verify the download with `SHA256SUMS`, and optionally with
`gh attestation verify discofi.jar --repo resymbian/Discofi`.
