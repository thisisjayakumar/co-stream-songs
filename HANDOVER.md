# 🎵 LinqMusic — Project Summary & Handover Document

> **Handover Document for Future Agent Sessions**  
> **Repository:** `linqmusic`  
> **Location:** `/home/njayakumar/Documents/projects/linqmusic`  
> **Version:** `v1.3.2`  
> **Last Updated:** 2026-08-08  

---

## 1. Executive Summary & Tech Stack

**LinqMusic** (formerly SyncPlay) is an offline-first Android music player built with **Jetpack Compose**, **Media3 (ExoPlayer)**, **Room Database**, **Hilt Dependency Injection**, and **Kotlin Coroutines**. It functions as a sleek local standalone music player and allows multiple Android devices to play music in sample-accurate synchronization (<30ms drift) over local Wi-Fi / Wi-Fi Direct.

### Core Stack & Architecture
- **Language**: Kotlin 1.9 (JVM 17 target)
- **UI Framework**: Jetpack Compose with Material 3 & Navigation Compose
- **Audio Engine**: AndroidX Media3 ExoPlayer + `PlaybackForegroundService`
- **Database**: Room Database v2 (`AppDatabase`) for tracks, paired devices, chat messages, and session history
- **Dependency Injection**: Dagger Hilt 2.50
- **Network Protocol**: Custom JSON-serialized TCP sockets + mDNS NSD + HTTP Local Audio Server

---

## 2. Key Features Implemented (v1.0.0 – v1.3.2)

1. **LinqMusic Rebranding & Launcher Icon**:
   - Rebranded app identity from SyncPlay to **LinqMusic**.
   - Converted `LinqMusicIco.png` into standard launcher icons across all density tiers (`mdpi` through `xxxhdpi`).
   - Added `LinqMusicImage.png` hero banner to `README.md`.

2. **Custom Release Asset Naming (`release.yml`)**:
   - Automated GitHub Actions pipeline (`.github/workflows/release.yml`) builds and publishes versioned release binaries named `LinqMusic_${version}.apk` and `LinqMusic_${version}.aab`.

3. **Dynamic Mode Tab Filtering**:
   - In `AppMode.LOCAL`, bottom navigation displays only standalone tabs (`Library`, `Playing`, `Settings`).
   - Switching to `AppMode.P2P_GROUP` reveals `Queue` and `Sync P2P` tabs, stream cache manager, and debug logging.

4. **Vinyl Rotation & Audio Frequency Sync**:
   - Vinyl album disc rotates at 33⅓ RPM (~1.8s/turn) while playing and freezes seamlessly at its exact current angle when paused.
   - 32-band spectrum visualizer dynamically animates sub-bass kick pulses, mid-range vocal waves, and treble shimmers.

5. **Local HTTP Audio Stream Server (`LocalAudioStreamServer`)**:
   - Host runs a lightweight HTTP ServerSocket on port `8890` serving raw audio file bytes directly over local Wi-Fi.
   - Guests stream audio bytes directly into ExoPlayer and cache them temporarily in `cacheDir/stream_cache/`.

6. **Host Control Locking & Guest Queue Requests**:
   - Host device has master control over Play, Pause, Seek, Next, and Previous track actions.
   - Guest UI controls are locked with a `🔒 Controlled by Host` badge.
   - Guests are rate-limited to 1 pending song request in the Queue until accepted or removed by the Host.

7. **Intra-Network Group Chat (WhatsApp Style)**:
   - Real-time text messaging inside the Queue tab using `SyncMessage.GroupChatMessage`.
   - Messages persist across app restarts in Room Database (`ChatMessageEntity` & `ChatMessageDao`).

8. **Custom Session Naming & Calendar History Rewind**:
   - Host can edit session names (e.g. *"Friday Acoustic Party 🎉"*).
   - Permanent session track history logged in Room DB (`SessionHistoryEntity` & `SessionTrackHistoryEntity`) accessible via an interactive calendar rewind view.

9. **Minified APK Size Optimization (6.2 MB)**:
   - R8 minification and resource shrinking reduced release APK size from 47 MB down to 6.2 MB.

---

## 3. Verification & Build Commands

```bash
# Run unit test suite
JAVA_HOME=/home/njayakumar/.local_sdk/jdk-17.0.10+7 ./gradlew test

# Build Debug and Minified Release APKs
JAVA_HOME=/home/njayakumar/.local_sdk/jdk-17.0.10+7 ./gradlew assembleDebug assembleRelease
```
