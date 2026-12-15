<p align="center">
  <a href="https://knxxy205.github.io/hermes-home-website/en/"><img src="image/v1.5/cover.png" width="100%" alt="Hermes Home for Android with Kedip, Terminal, Folder and Hermes" /></a>
</p>

<p align="center"><strong>English</strong> · <a href="README.id.md">Bahasa Indonesia</a></p>

<p align="center">
  <strong>Hi, I’m Kedip!</strong><br />
  Check on your Linux server from Android, move files over SFTP and open an SSH session when something needs fixing.
</p>

<p align="center">
  <a href="https://github.com/knxxy205/Hermes-Home/releases/download/v1.5.0-beta.1/Hermes-Home-v1.5.0-beta.1.apk"><img src="image/v1.4/download.png" width="188" alt="Download beta APK" /></a><br />
  <sub><a href="https://github.com/knxxy205/Hermes-Home/releases/tag/v1.5.0-beta.1">v1.5.0-beta.1 · Release notes and SHA-256</a>　·　Android 7.0+　·　<a href="LICENSE">GPL-3.0-only</a></sub>
</p>

<p align="center">
  <a href="https://knxxy205.github.io/hermes-home-website/en/#demo"><strong>Try the demo</strong></a>　·　<a href="#quick-start">Quick start</a>　·　<a href="#updating-an-existing-installation">How to update</a>　·　<a href="docs/user-guide.md">User guide</a>　·　<a href="CHANGELOG.md">Changelog</a>　·　<a href="https://github.com/knxxy205/Hermes-Home/issues">Report a bug</a>
</p>

<p align="center"><sub>On the official 1.4 release? Open <strong>Settings → App updates → Check for updates</strong>.</sub></p>

## What’s new in 1.5

Pick one of **nine mascots** for each server. Spot **17 file and folder types** by their illustrations. Switch providers right in the Hermes model picker. After browsing an older conversation, tap **New chat** to return to your unsent draft while the app stays open.

<p align="center">
  <img src="image/v1.5/home.png" width="30%" alt="Home showing CPU, RAM, disk usage, uptime and Docker container count" />
  &nbsp;
  <img src="image/v1.5/terminal.png" width="30%" alt="Terminal with saved commands" />
  &nbsp;
  <img src="image/v1.5/files.png" width="28.7%" alt="SFTP folder with breadcrumbs, search, files and an upload action" />
</p>

| Open | What you can do |
| :--- | :--- |
| <img src="image/v1.5/server.svg" width="32" alt="" /> [**Home**](docs/user-guide.md#home) | Check CPU, RAM, storage and uptime over SSH. See which Docker containers stopped, inspect their images, or open a saved web service. No monitoring agent required. |
| <img src="image/v1.5/shell.svg" width="32" alt="" /> [**Terminal**](docs/user-guide.md#terminal) | Keep up to five SSH and on-device sessions open. Search scrollback, copy a selection, review multiline pastes and reuse saved commands. |
| <img src="image/v1.5/folder.svg" width="32" alt="" /> [**Files**](docs/user-guide.md#files-over-sftp) | Search remote folders, preview files, queue SFTP uploads and retry unfinished transfers. Send a text preview to a chat draft without sharing it yet. |
| <img src="image/v1.5/hermes.svg" width="32" alt="" /> [**Hermes**](docs/user-guide.md#hermes-chat) | Attach a photo or Markdown file, quote an older message and copy code. Switch between **Server & Web** and **General** without losing your draft. |
| <img src="image/v1.5/gift.svg" width="32" alt="" /> [**Settings**](docs/user-guide.md#appearance-profiles-and-app-lock) | Switch profiles, back up connections, choose English or Indonesian, follow the system theme and turn on update notifications. |

<details>
<summary><strong>More screens · New connection, chat and settings</strong></summary>

<p align="center">
  <img src="image/v1.4/connect.png" width="30%" alt="New connection dialog with separate SSH and local shell options" />
  &nbsp;
  <img src="image/v1.5/chat.png" width="28.7%" alt="Hermes Chat welcome screen with suggested questions" />
  &nbsp;
  <img src="image/v1.5/settings.png" width="30%" alt="Server profiles, appearance, language, privacy and updates in Settings" />
</p>

</details>

<sub>These screens use sample data. The connection dialog is from 1.4. Tap a screen to enlarge it.</sub>

## Quick start

Install the signed APK from [GitHub Releases](https://github.com/knxxy205/Hermes-Home/releases/latest) and unlock the app. Pick the part you want to use first:

- **Try it offline.** Choose **Device terminal** (*Terminal HP*) in **Terminal**. If a session is already open, tap **+** first. Run `pwd` to see your local working directory. This is Android’s `/system/bin/sh`, without root or a bundled package manager. It runs with the app’s permissions, so only enter commands you trust.
- **Connect a server.** Go to **Settings → Server profiles → SSH connection**. Save your host, port, username and password. Connect from Terminal and verify the host-key fingerprint against a trusted source. Home uses the active SSH session. Files requires SFTP.
- **Ask Hermes.** Open **Settings → Server profiles → Provider & model**. Choose your endpoint and model. Chat works independently of SSH. In **⋮**, choose **Server & Web** for infrastructure and web development or **General** for other topics. The mode steers the model; it is not a hard filter.

Your phone needs a route to the server, such as LAN or a separately configured VPN like Tailscale. Hermes Home does not provide a server, VPN or AI subscription.

### From a file to a question

Open a text file in **Files → Ask Hermes**. Check the draft and destination, remove anything private, then tap **Send**. For example, attach a redacted `compose.yaml` and ask *“Which services need this volume, and what would happen if it went offline?”* Suggested server commands require confirmation. Phone commands open in an editor first.

| Chat input | What gets sent |
| :--- | :--- |
| Photo | One photo up to 25 MB, re-encoded as JPEG up to 1,600 px on its longest side. Requires an image-capable model. |
| Text or Markdown | Up to 512 KB of UTF-8 text, including the filename. Text stays in encrypted chat history. |
| Reply | A quote of up to 4,000 characters, even from outside the ten most recent messages. |

**Providers:** OpenAI, Gemini, Claude, OpenRouter, 9router and custom OpenAI-compatible endpoints. [Model selection and chat commands →](docs/user-guide.md#providers-and-models)

## Updating an existing installation

**Coming from 1.3.x?** Install the latest signed APK once over your existing GitHub beta. Keep the old app installed and keep its data. **Preview** is a separate app and does not share profiles or chats with the release.

1. Open **Settings → App updates → Check for updates**.
2. For notifications, enable **Automatic checks** and allow notifications. Android schedules a version check roughly every 12 hours while online. It does not download APKs in the background.
3. Save any terminal work. Tap **Download update**, allow installation from this app if prompted, then tap **Install** and confirm with Android.

Hermes Home verifies the file size, SHA-256, package, version, Android compatibility and signing identity. If the signature differs, **do not uninstall to bypass the warning**. [Update compatibility →](docs/update-compatibility.md)

## Security and privacy

SSH credentials, API keys and saved chats use local AES-GCM encryption backed by Android Keystore. Profile exports contain credentials. Protect both the backup file and its password.

Messages and attachments go to your configured AI endpoint. A router may forward them to another provider. Check the destination before sending. Do not post credentials, private addresses or unredacted logs in public issues.

[Privacy policy](PRIVACY.md) · [Report a vulnerability privately](SECURITY.md) · [Third-party notices](THIRD_PARTY_NOTICES.md)

## Build and test

Native Android app written in **Kotlin** with **Jetpack Compose** and a native PTY for the phone shell. Use JDK 17, a Java 21 test toolchain, Gradle 9.3.1, Android SDK 36.1, NDK 28.2.13676358 and CMake 3.22.1.

```sh
gradle :app:assembleDebug
gradle :app:testDebugUnitTest :app:lintRelease :app:assembleDebugAndroidTest
python3 -m unittest discover -s scripts -p 'test_*.py'
```

The debug build installs as **Hermes Home Preview**. [Build outputs](docs/user-guide.md#build-and-test) · [Signing and release checks](docs/release-build.md)

## Beta limitations

- SSH login uses a username and password. Public-key login is not available in the connection form.
- File downloads need the app process to remain alive. Folder downloads and nonempty-folder deletion are not supported.
- Android power restrictions and network changes can interrupt sessions. A physical-device upgrade retaining existing profiles and chats still needs verification.

[Release workflow](https://github.com/knxxy205/Hermes-Home/actions/workflows/release-beta.yml) · [Full testing notes](docs/user-guide.md#beta-limitations)

---

Hermes Home is licensed under [GPL-3.0-only](LICENSE). The terminal emulator and renderer derive from [Termux](https://github.com/termux/termux-app) v0.118.0. Upstream notices and exceptions remain in effect. [License details](docs/license-review.md) · [Back to top](#top)

<p align="center"><img src="image/v1.5/guard.svg" width="116" alt="" /><br /><sub>All quiet on the server? Time for a break.　·　<a href="https://knxxy205.github.io/hermes-home-website/en/">Website</a></sub></p>
