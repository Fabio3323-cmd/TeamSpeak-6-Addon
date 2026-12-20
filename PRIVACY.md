# Data and permissions

TeamSpeak 6 1.0.0 by Fabio3323

## Local connection

The addon opens a WebSocket to the IPv4 loopback address `127.0.0.1` on the configured TeamSpeak Remote Apps port. The default is 5899. A short-lived second connection to the same loopback address refreshes channel membership after joining or moving. Both connections bypass HTTP proxies. No external API, analytics or advertising service is configured. The addon identifies itself to TeamSpeak and presents the local pairing key when available.

TeamSpeak can supply a snapshot of more than one server and channel. The addon keeps a working roster in memory to handle channel moves and server switches. It uses membership, channel names, display names, server and client identifiers, group numbers, voice activity and status flags. Only the current voice channel is displayed. The addon does not request microphone access or capture audio. The recording icon reflects a TeamSpeak status.

## Local files

Laby Client saves display preferences and any custom group labels in the addon configuration. The pairing credential is a separate local text file. It is not encrypted by the addon. Do not share it or include it in support archives.

- Windows — `%LOCALAPPDATA%\TeamSpeak6Addon\remote-<port>.key`
- Without LOCALAPPDATA — `~/.config/TeamSpeak6Addon/remote-<port>.key`

### Upgrading from a test build

On activation, the addon moves the selected port's pairing key from the former `TS6VoicePanel` folder next to `TeamSpeak6Addon`. It moves matching rank files only when **Remember ranks locally** is enabled. Moving files preserves their original expiry. Each port is handled when used. Unrelated files stay in place and empty legacy folders are removed.

Existing destination files take priority. A conflicting old key stays in the former folder. An empty `remote-<port>.migrated` marker prevents reimporting it after revocation. Files that cannot be moved are left in place for a later attempt. When removing all local data, check both folders for remaining files.

Disable the addon to stop its connection. To remove an authorization, revoke the app in TeamSpeak and delete its local key with the game closed. Changing ports creates a separate pairing. The addon does not write channel histories, chat messages or roster logs.

## Group lists and optional local cache

The addon reads group names sent via Remote Apps and matches them to server and channel group IDs. The optional server group ID display is limited to the widget editor. Streamer mode hides both ranks and IDs.

**Remember ranks locally** is off by default. When enabled it stores group IDs, names and timestamps in JSON files next to the pairing key, inside `ranks-<port>`. Each filename is a SHA-256 hash of a server identifier. The cache includes no player records or window text. Group names can themselves contain private information. The files are local and unencrypted.

The addon reuses each list for up to seven days. It checks for expired files when opening the cache. Fresh lists replace earlier data. Switching this option off stops reading and writing the cache. To remove the files, close the game and delete the corresponding ranks folder. Streamer mode does not disable Remote Apps or a separately enabled cache.

## Optional Windows ranks

When group lists are missing, the optional Windows reader uses JNA and Microsoft UI Automation to read list-item labels from the TeamSpeak window and match visible prefix or suffix text to current channel members. It runs on a separate thread, never types, clicks or takes screenshots, and keeps matches in memory. Minimized windows, hidden ranks, unverified processes and UI changes can prevent a match. Remote Apps group IDs alone cannot supply every rank name.

The addon associates labels with a server, channel ID, session alias, nickname and group IDs. A missing label expires individually after about 90 seconds. Duplicate nicknames in the same channel are skipped. No labels are shared between users or written to disk by the reader.

New installations start with the reader off. Existing users retain their saved preference. Switch off **Read missing ranks from the TS window (Windows)** to disable it. Streamer mode also pauses the reader. The local roster connection continues.

## Laby permissions

- `external_servers_access` and `external_servers_get` cover the local WebSocket exchange.
- `file_system` covers the pairing key and optional group cache. Preferences use the Laby Client configuration system.

The addon does not upload data to the author. Other software, including a screen recording or a livestream of Minecraft, may show the content of your HUD.
