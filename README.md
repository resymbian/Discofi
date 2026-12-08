# Discofi (Resymbian fork) — BETA

A Discord client for Symbian S60v3 / J2ME phones (Nokia E51 and similar), with emojis, reactions, and unread indicators.

> [!WARNING]
> **Beta software:** Expect rough edges and report bugs in the issue tracker.

## How to install

1. **Install the TLS patch (Symbian S60v3):** Install the [nnproject TLS 1.2 patch](https://nnproject.cc/tls/) so the phone can connect to Discord over HTTPS.
2. **Install Discofi:** Download `discofi.jar` from [Releases](../../releases), copy it to your phone (USB, Bluetooth, or memory card), and open it from the File Manager.
3. **Background notifications (optional):** Install [NotiHelper](https://github.com/resymbian/NotiHelper) (`NotiHelper.sisx`) and launch it. This requires a hacked Symbian phone (RomPatcher / installserver — we'll document how to hack Symbian on our website soon).

---

## Technical details & features

This is the **Resymbian fork** of [gtrxAC/Discofi](https://github.com/gtrxAC/Discofi).
It keeps the upstream proxyless design and adds the features that were listed
as planned, prioritising emojis, reactions and unread indicators for devices
such as the **Nokia E51**.

* Builds are produced only by GitHub Actions, with pinned toolchains,
  SHA-256 checks, reproducible JARs and SLSA provenance. See [BUILD.md](BUILD.md).
* On Symbian S60v3 (including the E51) a certificate is **not** required:
  install the [nnproject TLS 1.2 patch](https://nnproject.cc/tls/), jailbreak
  with RomPatcher/installserver, and install the generic JAR.
* Unread indicators are local read-state comparisons against each channel's
  `last_message_id`. A background thread refetches the channel list of every
  server every 30 seconds (also while the app is in the background), so new
  channels and unread/mention totals stay current without opening the Refresh
  command. Reads made on another device may still need this client to
  acknowledge the channel.
* Optional background notifications use REST polling (no gateway) and, on the
  E51, a small native SISX companion called
  [NotiHelper](https://github.com/resymbian/NotiHelper) that shows a system note
  and leaves the same text in Messaging's Inbox.

## Installing: JAD or JAR?

Install **`discofi.jar`**. It contains the application and all resources,
including the bundled emojis.

`discofi.jad` is not the app. It is a small text descriptor with the version,
JAR size and the line `MIDlet-Jar-URL: discofi.jar`. It is only needed for OTA
installs through the phone browser, and it expects the JAR to be available at
that relative URL.

* **Cable, Bluetooth or memory card:** copy `discofi.jar` to the phone and open
  it from the file manager or the application installer.
* **Browser/OTA install:** serve both `discofi.jad` and `discofi.jar` from the
  same directory, then open the JAD. If the JAR is not next to it, the install
  will fail.
* Do not install `discofi_debug.jar` for normal use; it is the debug build.

On Symbian S60v3 (including the E51) no signing certificate is required. Install
the nnproject TLS 1.2 patch and jailbreak with RomPatcher/installserver first.

---

Discofi is a new Discord client for select Java devices (Nokia/Sony Ericsson), currently in development. Its goal is to be an evolution of [Discord J2ME](https://github.com/gtrxAC/discord-j2me) and [Droidcord](https://github.com/leap0x7b/Droidcord) with a focus on proxyless connectivity, user-friendly UI, and maintainability.

> [!IMPORTANT]
> **Discofi is not yet a fully featured replacement for Discord J2ME.**
>
> This fork adds emojis, reactions and unread indicators, but it is still in beta and lacks other Discord J2ME features.

### <div style="text-align: center;">[Downloads and Installation Guide](INSTALL.md)</div>
### <div style="text-align: center;">[Support Server](https://discord.gg/2GKuJjQagp) <small>(go to #discord-j2me-wap)</small></div>

![](/img/screenshots.png)

This repo is for the J2ME version. There is a separate repo for the [Android version](https://github.com/gtrxAC/Discofi-Android), but the plan is to eventually merge these into one project and potentially add support for other Java-based platforms like desktop.

## Status
### Working
* Password/token login
* Multiple accounts
* Main menu with servers, DMs, inbox
* Channel list with categories
* Chat screen with pagination, avatars, replies, timestamps
* Sending messages and replies
* Viewing images and opening videos in the phone's player
* Message editing and deleting
* Jumping to replies
* Settings for theme, message count, etc.
* Bluetooth tethering (BlueWAP)
* **Emojis** — bundled Unicode emoji + custom guild emoji
* **Reactions** — view, add and remove
* **Unread indicators** — channel/DM dots and the red `NEW` divider

### Planned for later
* Threads
* Forums
* Embeds
* Text formatting with [nnmarkdown](https://github.com/shinovon/nnmarkdown)
* Custom themes
* Languages

### Not planned
* Gateway (not practical without a proxy, which is unsafe)
* Real-time gateway push (the implemented notifications poll REST and can be delayed by up to the chosen interval)
* Sending attachments (unsafe for third-party clients)
* Friend requests (unsafe)
* Joining servers (unsafe)

## Why another Discord J2ME?
In 2024, I started Discord J2ME as my first big Java project. Throughout those two years, several new features have been added to it, and many new things have been discovered along the way, such as Discord's anti-spam measures, and ways to get HTTPS (TLS) connectivity on J2ME devices.

Discord J2ME's codebase has gotten too difficult to manage, and bugs in the client have become increasingly difficult to fix. Discord J2ME was built on false assumptions, like proxies being safe to use, and the system UI being consistent across devices.

Due to this, and the lack of a good Discord client for legacy Android, I decided to start fresh with Discofi. The goal was to build a new client to fix many of Discord J2ME's shortcomings from the very beginning.

**Discofi's main focuses are:**

* **Proxyless connectivity**
  * reduces the risk of account restrictions
* **User-friendly setup and UI**
  * no cluttered menus
  * more descriptive error messages
  * overall less confusion, leading to less support requests
* **Maintainability**
  * clean code
  * less build variants to maintain (midp2, midp2_alt, samsung, etc.)

## Officially supported devices
Any device meeting the [system requirements](#system-requirements) should be able to run the app, but technical support will mainly be provided for these officially supported devices, and the app will be developed mainly with them in mind.
* Symbian devices with the [nnproject TLS patch](https://nnproject.cc/tls/) installed
* Sony Ericsson devices running Java Platform 6 or later
  * This includes most devices from 2006 onwards; check your device [here](https://en.wikipedia.org/wiki/Sony_Ericsson_Java_Platform)
  * Data cable is required
* Nokia devices running Series 40 3rd Edition FP1 or later
  * TLS on these phones is quite CPU-intensive, so it's recommended to find one with a faster CPU or use a Symbian/Sony Ericsson device instead
  * Low-end devices with Series 40 Lite (DCT4 platform) are not supported

## System requirements
| Specification | Minimum | Recommended |
|-|-|-|
| **Java ME support** | MIDP 2.0, CLDC 1.0 | MIDP 2.0, CLDC 1.0
| **Extra APIs** | none\* | JSR-75 FileConnection<br>JSR-82 Bluetooth API
| **JAR size limit** | 200 kB | 1 MB
| **Heap size (RAM)** | 1 MB\*\* | 2 MB
| **Display** | any color/grayscale screen | 128 × 160 or higher
| **Others** | none | TLS 1.2 support

\* If the recommended APIs are not supported, you may have to use the Lite version.<br/>
\*\* Larger servers may fail to load with only 1 MB of heap memory.

## For developers
The build system is based on my [j2me-template](https://github.com/gtrxAC/j2me-template/).

This fork adds a reproducible, auditable CI pipeline and debug-only emulator
demo. See [BUILD.md](BUILD.md) for the exact tool versions, hashes and
verification commands.
