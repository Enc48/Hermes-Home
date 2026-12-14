# Hermes Home privacy policy

Applies to 1.4.0. Updated 14 December 2026.

Hermes Home is an Android client for servers you configure. It is maintained by [knxxy205](https://github.com/knxxy205). You do not need a Hermes Home account, and the project does not operate a hosted SSH or AI service.

## Information used by the app

| Information | Purpose and destination |
| --- | --- |
| SSH host, port, username, and password | Connect directly to your chosen SSH/SFTP server. |
| AI provider, endpoint, model, and API key | Send model-catalog, connection-check, and chat requests to the custom server or provider you configure. Provider choices include Gemini, OpenAI, Claude, and OpenRouter. |
| Chat messages, selected file contents, and command results you send to Hermes | Provide conversation context to that endpoint. Recent conversation messages and SSH host/username context may accompany requests. |
| Remote filenames, paths, permissions, sizes, and modification times | Browse, search, preview, transfer, and manage your server files. |
| Files selected for SFTP transfer | Upload those files to the selected server folder. Downloads are written to the destination provider you choose. |
| Photo or text file selected in Chat | Preview the attachment locally and include it in the request to your AI endpoint when you send the message. |
| Saved connection profiles, chat sessions, terminal snippets, and transfer metadata | Restore settings, conversations, and queued work on your device. |
| App theme, language, terminal/chat preferences, and reasoning effort | Apply and remember your choices locally. Chat answer instructions and supported effort settings accompany model requests. |
| Network availability and Wi-Fi/VPN status | Schedule transfers and check whether the configured server can be reached. |

The app does not include advertising, analytics, a crash-reporting backend, or the Firebase/Gemini SDKs in this release. It does not upload usage statistics to the maintainer. Your Android system, network/DNS provider, GitHub, and any server or storage provider you choose have their own practices.

## Local storage and device authentication

Connection credentials, provider settings, chat session contents, saved terminal snippets, and the transfer-history journal are encrypted with AES-GCM using an Android Keystore key. Hardware protection depends on the device. Some metadata, such as profile labels, ports, session identifiers, trusted SSH public keys, app preferences, scheduler metadata, and health-check counters, is stored in the app's private storage without separate application encryption.

Android handles biometric or device-credential authentication. Hermes Home receives the authentication result; it does not receive your fingerprint, face template, or device PIN. App lock controls access to the interface. Scheduled background work can continue while the interface is locked.

Choosing Ask Hermes on an SFTP preview or selecting a photo or text file in Chat prepares a draft. You can review and remove it before sending. When you send, the selected AI endpoint receives the attachment along with your question or the default request to describe it. Check the destination and visible content first. The provider or its upstream services may retain the request.

Text attachments include the file name and preview text in the message. Phone documents such as Markdown or plain text must be valid UTF-8 up to 512 KB. Their content becomes part of encrypted chat history and can accompany later requests. A reply stores a reference to the selected message and sends up to 4,000 characters of its text as context, even outside the usual ten-message history window.

Photo attachments use a temporary private cache file during conversion (input up to 25 MB). The app deletes the temporary copy after processing. It sends a JPEG resized to at most 1600 pixels on the longer side, re-encoded without original EXIF location metadata. Visible details remain in the image. The app saves the message and a photo indicator in encrypted history. It does not save image bytes in that history or automatically resend them as context. After a failed request the encoded image can remain in memory for a manual retry with the same model and endpoint.

Temporary file previews may use private cache storage. Selected upload files may also be copied to private staging storage so background work can retain access. These copies are not individually encrypted by the app and consume device storage until associated history/work no longer needs them. App credentials and preferences are excluded from the app's configured Android backup/transfer rules.

Chat mode is stored locally. It changes the topic instructions sent to the provider. Switching modes does not clear the conversation: previous text, including any server details you shared, may remain in the request context. General mode does not automatically insert the configured SSH username and host into the system instructions.

## App updates

A manual check contacts the public GitHub Releases API. If you enable automatic checks, Android schedules the same request approximately every 12 hours when online. GitHub and its download infrastructure can see the device's public IP and ordinary HTTP metadata. These requests do not include your server configuration, AI credentials or chat history. Release metadata and notification preferences are stored locally. You can turn off periodic checks in Settings → App updates.

Only an explicit download retrieves the APK into private cache storage. Android can clear this cache. The app checks the package, version, SHA-256 digest and signing identity and gives the Android installer temporary read access to the APK. The install permission is used to request a user-confirmed update, not for silent installation.

## Connections and background work

While Home is visible, the app periodically requests Linux CPU, memory, root disk and uptime statistics through the active SSH session. An independent read-only Docker query retrieves container names, images and states using the same account. These readings are not stored as a history or sent to a chat provider. Service shortcuts are encrypted locally, keyed by a digest of the SSH destination, and not included in profile exports. Opening one passes the selected web address to a browser, not the SSH credentials. Use HTTPS where possible; HTTP does not encrypt browser traffic.

SSH and SFTP traffic use SSH encryption and server host-key checks. Hermes uses the HTTP(S) endpoint you configure. Public endpoints require HTTPS. Local/private HTTP remains available for self-hosted services and sends data without TLS on that network; use a trusted private network or HTTPS. The app checks HTTP destinations again after redirects.

Release builds trust Android's system certificate authorities. User-installed certificates are accepted only by development/debug builds. Use a server certificate trusted by Android for HTTPS in a release build.

Background uploads contact the selected server. An hourly task may also attempt a TCP connection to the active SSH server to check reachability. Android may delay these tasks. Notification previews can show server addresses, filenames, and transfer status, depending on your device's notification settings.

The terminal history panel sends up and down key events to the current shell. The panel keeps recent host and saved-command identifiers in memory. When opened, it checks up to 180 rows of existing terminal output for prompt lines matching common commands or saved snippets. It does not read history files on the server. It does not create a log of terminal input or clipboard text. The server may maintain its own shell history.

Terminal HP runs an interactive `/system/bin/sh` with the app’s Android UID and permissions. Its working directory (`files/home`) persists between sessions. Files you create there are not automatically encrypted by the app vault. The directory does not isolate the shell from the app’s other files. Commands can modify app data or use the network. Only insert commands you trust. The app does not automatically send local terminal output to a server or chat provider. Server commands require SSH. Opening a chat suggestion in a device session creates an editable draft.

Active terminal sessions use a foreground service with a persistent notification. Only SSH sessions request a bounded, renewed partial wake lock. Switching tabs or locking the app interface does not itself disconnect a session. Disconnecting all sessions or removing the app task stops that service; Android or network conditions can still interrupt it.

Your SSH server, selected AI provider, custom endpoint, or any upstream AI service behind a router may log or retain the data it receives. Direct provider requests go to the provider you select; custom routers can forward them according to their configuration. A model connection check sends a short chat request and may consume provider quota. You are responsible for reviewing those services. Hermes Home cannot delete their records.

## Exports, sharing, and downloads

Profile exports contain connection details and credentials inside a password-protected backup. You choose whether to save or share it through Android. Keep its password and copies secure. Legacy unencrypted backup formats can still be imported; do not share those files publicly.

Files saved to a selected local, removable, or cloud storage provider leave the app's private storage. That provider controls access and retention. Exported backups and downloaded files remain in their chosen locations when you uninstall the app.

## Retention and removal

Saved app data remains on the device until you remove it through the app where supported, clear app storage in Android Settings, or uninstall Hermes Home. Clearing app storage removes the app's local settings and saved sessions; keep a secure export if you need to restore them. It does not remove files on your server, exported copies, downloaded files, or data already sent to another service.

Do not include credentials, server addresses, personal file contents, or unredacted logs when reporting a problem. The app does not automatically send diagnostic reports.

## Contact and changes

For a general privacy question, use the [repository issue tracker](https://github.com/knxxy205/Hermes-Home/issues) without personal information. For a vulnerability or private-data concern, follow [SECURITY.md](SECURITY.md). Access to the repository depends on its visibility and your GitHub permissions.

Changes to data handling will be described in this policy and the changelog. Revisit this policy when updating the app.
