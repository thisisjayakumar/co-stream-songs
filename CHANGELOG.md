# 🎵 LinqMusic — Version History & Release Changelog

All notable changes, feature additions, bug fixes, and architectural improvements to **LinqMusic** are documented in this file in standard [Keep a Changelog](https://keepachangelog.com/en/1.0.0/) format.

---

## [[1.3.2]] - 2026-08-08

### 🚀 Added & Improved
- **Full App Rebranding to LinqMusic**: Rebranded app identity from SyncPlay to **LinqMusic** across all UI elements, top headers, settings panels, notification titles, and strings.
- **Custom Versioned Release Asset Naming**: Configured GitHub Actions release pipeline (`.github/workflows/release.yml`) to automatically compile and publish release binaries named `LinqMusic_${version}.apk` (e.g. `LinqMusic_v1.3.2.apk`) and `LinqMusic_${version}.aab`.
- **New App Icon & Hero Graphic**: Converted `LinqMusicIco.png` into standard launcher icons across all Android density tiers (`mdpi` through `xxxhdpi`) and embedded `LinqMusicImage.png` as the main header image in `README.md`.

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
