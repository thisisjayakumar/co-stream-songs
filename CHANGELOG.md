# 🎵 SyncPlay — Version History & Release Changelog

All notable changes, feature additions, bug fixes, and architectural improvements to **SyncPlay** are documented in this file in standard [Keep a Changelog](https://keepachangelog.com/en/1.0.0/) format.

---

## [[1.3.1]] - 2026-08-08

### 🚀 Added & Improved
- **Mode-Based Dynamic Tab Filtering**: In `AppMode.LOCAL` (Local Standalone Player), only local player tabs (`Library`, `Playing`, `Settings`) are visible. `Queue` and `Sync P2P` tabs appear only after switching to `AppMode.P2P_GROUP`.
- **Vinyl Album Rotation & Audio Frequency Rhythm Sync**: Re-engineered vinyl record animation to spin smoothly at standard 33⅓ RPM (~1800ms full rotation) while playing and freeze seamlessly at its exact current angle when paused. Added dynamic beat scale pulsing matching the audio beat frequency.
- **Enhanced 32-Band Audio Spectrum Visualizer**: Redesigned spectrum visualizer with distinct sub-bass/kick pulses, mid-range vocal waves, and treble shimmers synchronized with playback phase and position.

### 🗑️ Removed Features
- **Microphone Auto-Calibration & Manual Nudge Offset**: Completely removed microphone acoustic chirp auto-calibration and manual nudge latency offset controls from the app UI and settings.

---

## [[1.3.0]] - 2026-08-07

### 🚀 Added
- **App Mode Switch (`Local` <-> `Broadcast / P2P Group`)**: Added top bar mode toggle (`AppModeHeader`) allowing users to dynamically switch between normal standalone local music player mode and P2P broadcast group mode.
- **Session Requirement for P2P Mode**: Single device / local mode no longer creates default sessions. In P2P mode, playback strictly requires an active P2P session. Attempting playback prompts the host to name and create a session.
- **Auto-Host & Session Title Propagation**: Initiating P2P pairing automatically designates the user as Host, auto-creates/names the session, and includes `sessionTitle` in pairing requests so guests see the session name while pairing.
- **Session Lifecycle & Multiple Session Transitions**: Users can end or leave sessions and start/join new sessions seamlessly. Tracks played in P2P mode are logged under that specific active session ID only.
- **Interactive `CreateSessionDialog`**: Custom Compose dialog for creating and naming P2P sessions on demand.

### ⚡ APK Size Optimization
- **87% APK Size Reduction (47 MB ➔ 6.2 MB)**: Enabled R8 code minification (`isMinifyEnabled = true`), resource shrinking (`isShrinkResources = true`), and custom ProGuard rules ([`proguard-rules.pro`](file:///home/njayakumar/Documents/projects/co-stream/app/proguard-rules.pro)). Removed unused `material-icons-extended` vector classes and unreferenced library bytecode from DEX files.

### 🧪 Test Coverage
- Added `AppModeSessionTest` unit test suite covering single mode (no-session default), mode switching, P2P session creation, track logging, session renaming, and end session lifecycle.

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
