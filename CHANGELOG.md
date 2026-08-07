# 🎵 SyncPlay — Version History & Release Changelog

All notable changes, feature additions, bug fixes, and architectural improvements to **SyncPlay** are documented in this file in standard [Keep a Changelog](https://keepachangelog.com/en/1.0.0/) format.

---

## [[1.2.0]] - 2026-08-07

### 🚀 Added
- **Local HTTP Audio Stream Server (`LocalAudioStreamServer`)**: Built lightweight HTTP server on port `8890` on Host device to stream raw audio file bytes directly over local Wi-Fi to all guest devices simultaneously.
- **Host Control Locking for Guests**: Added `🔒 Controlled by Host` badge on Guest devices, locking Play/Pause, Seeker Slider, and Skip buttons so playback is strictly driven by the Host.
- **Guest Song Request Rate Limiting**: Enforced a 1-request maximum limit per guest in the shared queue until their request is accepted or removed by the Host.
- **Intra-Network WhatsApp-Style Group Chat**: Integrated real-time group chat inside the **Queue** tab backed by `SyncMessage.GroupChatMessage` and Room Database persistence (`ChatMessageEntity` & `ChatMessageDao`).
- **Session Naming & History**: Added Host session title editing (e.g., *"Friday Acoustic Party 🎉"*) and permanent session metadata logging (`SessionHistoryEntity` & `SessionTrackHistoryEntity`).
- **Calendar Session Rewind UI**: Integrated an interactive calendar rewind card in `QueueScreen` allowing users to view past session logs, dates, hosts, and played track titles.
- **Stream Cache Management (`AudioStreamCacheManager`)**: Saved temporary streamed audio to `cacheDir/stream_cache/` and added a **Clear Stream Cache** button in `SettingsScreen`.

### 🐛 Fixed
- Resolved Guest audio playback muting where seeker was moving without sound by loading stream URLs into ExoPlayer.
- Fixed 6-flow `combine` limit error in `QueueViewModel` by breaking state streams into structured tuples.

---

## [[1.1.4]] - 2026-08-07

### 🐛 Fixed
- **Guest Audio Source Preparation**: Fixed missing `SyncMessage.LoadTrack` handler in `SyncCoordinator.kt`. Guest devices now prepare matching local media items or stream URLs so track metadata (title, artist, cover art) and audio play audibly.
- **Drift Correction Guard**: Prevented position jumping on unprepared guest players by guarding `processHeartbeatAndCorrectDrift()` until track preparation completes.

---

## [[1.1.3]] - 2026-08-07

### 🧪 Test Coverage
- **Unit & Integration Test Suite**: Added 5 complete unit test suites covering `DeviceNameManagerTest`, `ProtocolSerializerTest`, `NowPlayingViewModelTest`, `ConnectionManagerTest`, and `SyncCoordinatorTest`.
- **JVM Fallback Support**: Added null-safe fallback handling for `Build.MANUFACTURER` and `Build.MODEL` in JVM environments.

---

## [[1.1.2]] - 2026-08-07

### 🚀 Added
- **Pairing Handshake & Permission Dialog**: Added `SyncMessage.ConnectionRequest` and `ConnectionResponse`. Host device displays interactive Compose `AlertDialog` ("Accept" / "Decline") when a guest requests pairing.

### 🐛 Fixed
- **Tab Navigation State Lock**: Modified `startPeerDiscovery()` in `ConnectionManager` so active `ConnectedHost` / `ConnectedGuest` socket states are preserved when switching bottom bar tabs.

---

## [[1.1.1]] - 2026-08-07

### 🚀 Added
- **Device Identification (`DeviceNameManager`)**: Auto-detects device hardware model (e.g., *"Redmi Note 7 Pro"*, *"Realme GT 7T"*) and provides custom device name editing with instant mDNS re-registration.
- **Background TCP ServerSocket**: Auto-starts background server socket on port `8888` on app launch, eliminating `ECONNREFUSED` connection refused errors.
- **Wi-Fi Direct Code 2 Handling**: Handled Wi-Fi Direct `BUSY` status code gracefully without alarming popups.

---

## [[1.1.0]] - 2026-08-07

### 🐛 Fixed
- **Library Tab Lockout**: Standardized single-top launch flags across Jetpack Compose `NavHost` bottom bar tabs.
- **Library Refresh**: Added Re-sync Local Music header button with spinning indicator in `LibraryScreen`.
- **Play/Pause Delay**: Eliminated audio position reset to `0` on resume by bypassing track re-preparation when `isSameTrack` is true.
- **Track Navigation Controls**: Bound Skip Next and Skip Previous buttons in `NowPlayingScreen`.

---

## [[1.0.0]] - 2026-08-07

### 🚀 Initial Release
- **Offline-First Architecture**: Built with Jetpack Compose, Media3 (ExoPlayer), Room Database, Hilt Dependency Injection, and Kotlin Coroutines.
- **Star Topology P2P Sync**: Monotonic clock synchronization engine achieving sub-30ms sample-accurate playback across 3+ devices.
- **Acoustic Auto-Calibration**: Microphone acoustic pulse measurement and manual Bluetooth latency offset manager (`BtLatencyManager`).
- **Visualizer & Lyrics**: 32-band animated spectrum visualizer and synchronized LRC lyrics parser.
