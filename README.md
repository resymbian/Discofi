<p align="center">
  <img src="img/symcord_logo.png" width="72" alt="SymCord">
</p>

<h1 align="center">SymCord</h1>

<p align="center">
  <strong>Discord client for Symbian S60v3 / J2ME phones (Nokia E51).</strong><br>
  Proxyless connection with emojis, reactions, and unread indicators.
</p>

> [!NOTE]
> SymCord replaces Discofi. Saved settings and accounts from Discofi do not carry over: log in again with your token.

## Features

- Direct Discord connection (no proxy required).
- Servers, DMs, replies, image viewing, and video playback.
- Unicode & custom guild emojis, message reactions, and unread indicators.
- Background notifications via [NotiHelper](https://github.com/resymbian/NotiHelper).

## How to install

1. **Install the TLS patch (Symbian S60v3):** Install the [nnproject TLS 1.2 patch](https://nnproject.cc/tls/) so the phone can connect over HTTPS.
2. **Install SymCord:** Download `symcord.jar` from [Releases](../../releases), copy it to your phone (USB, Bluetooth, or memory card), and open it from the File Manager.
3. **Background notifications (optional):** Install [NotiHelper](https://github.com/resymbian/NotiHelper) (`NotiHelper.sisx`). Requires a hacked Symbian phone (`installserver` / Open4All — a full guide will be published on our website soon).

## Build

```sh
./build.sh
```
