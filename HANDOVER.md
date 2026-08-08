# 🎵 SyncPlay — Project Summary & Handover Document

> **Handover Document for Future Agent Sessions**  
> **Repository:** `thisisjayakumar/co-stream-songs`  
> **Version:** `v1.3.1`  
> **Last Updated:** 2026-08-08  

---

## 1. Executive Summary & Tech Stack

**SyncPlay** is an offline-first Android music player built with **Jetpack Compose**, **Media3 (ExoPlayer)**, **Room Database**, **Hilt Dependency Injection**, and **Kotlin Coroutines**. It allows multiple Android devices to play music in sample-accurate synchronization (<30ms drift) over local Wi-Fi / Wi-Fi Direct.

### Core Stack & Architecture
- **Language**: Kotlin 1.9 (JVM 17 target)
- **UI Framework**: Jetpack Compose with Material 3 & Navigation Compose
- **Audio Engine**: AndroidX Media3 ExoPlayer + `PlaybackForegroundService`
- **Database**: Room Database v2 (`AppDatabase`) for tracks, paired devices, chat messages, and session history
- **Dependency Injection**: Dagger Hilt 2.50
- **Network Protocol**: Custom JSON-serialized TCP sockets + mDNS NSD + HTTP Local Audio Server

---

## 2. Key Features Implemented (v1.0.0 – v1.2.0)

1. **Local HTTP Audio Stream Server (`LocalAudioStreamServer`)**:
   - Host runs a lightweight HTTP ServerSocket on port `8890` serving raw audio file bytes directly over local Wi-Fi.
   - Guests stream audio bytes directly into ExoPlayer and cache them temporarily in `cacheDir/stream_cache/`.

2. **Host Control Locking & Guest Queue Requests**:
   - Host device has master control over Play, Pause, Seek, Next, and Previous track actions.
   - Guest UI controls are locked with a `🔒 Controlled by Host` badge.
   - Guests are rate-limited to 1 pending song request in the Queue until accepted or removed by the Host.

3. **Intra-Network Group Chat (WhatsApp Style)**:
   - Real-time text messaging inside the Queue tab using `SyncMessage.GroupChatMessage`.
   - Messages persist across app restarts in Room Database (`ChatMessageEntity` & `ChatMessageDao`).

4. **Custom Session Naming & Calendar History Rewind**:
   - Host can edit session names (e.g. *"Friday Acoustic Party 🎉"*).
   - Session metadata (`SessionHistoryEntity`) and played song logs (`SessionTrackHistoryEntity`) persist permanently.
   - Interactive calendar rewind card lets users select any past date to view sessions joined and songs played.

5. **Device Identity & Pair Request Handshake**:
   - Hardware model auto-detection (`DeviceNameManager`, e.g. *"Redmi Note 7 Pro"*, *"Realme GT 7T"*) with editable identity.
   - Host receives a Compose `AlertDialog` popup ("Accept" / "Decline") when a guest requests pairing.
   - Single-click **"Pair All"** button on Host to invite all nearby LAN devices simultaneously.

6. **Stream Cache Management**:
   - Users can clear temporary audio stream cache anytime via the **Settings** tab.

7. **App Mode Switch (`Local` <-> `Broadcast P2P Group`) & Session Creation**:
   - Single device / local mode acts as a standalone local music player without creating any default P2P session.
   - P2P Group mode enables network sync, session creation, pairing handshake with session title, host auto-designation, and session track logging.

---

## 3. Network Ports & Protocols

- **Port `8888`**: Single P2P TCP Socket for control messages (`PlayAt`, `PauseAt`, `SeekTo`, `Heartbeat`, `ConnectionRequest`).
- **Port `8889`**: Star Topology Host ServerSocket handling 3+ multi-guest connections simultaneously.
- **Port `8890`**: Local HTTP Audio Stream Server serving audio bytes over local Wi-Fi.

---

## 4. Key Source Files Map

- `app/src/main/java/com/syncplay/app/sync/coordinator/SyncCoordinator.kt`: Central clock sync coordinator and message router.
- `app/src/main/java/com/syncplay/app/core/media/LocalAudioStreamServer.kt`: Host HTTP audio streaming server.
- `app/src/main/java/com/syncplay/app/sync/connection/ConnectionManager.kt`: Connection state, background ServerSocket, and pairing request handshake.
- `app/src/main/java/com/syncplay/app/feature/queue/QueueCoordinator.kt`: Shared queue, 1-request rate limiter, group chat, and session history recorder.
- `app/src/main/java/com/syncplay/app/feature/queue/QueueScreen.kt`: Queue UI, intra-network group chat window, and Session Calendar Rewind card.
- `app/src/main/java/com/syncplay/app/feature/nowplaying/NowPlayingScreen.kt`: Vinyl album art, 32-band spectrum visualizer, lyrics, host control lock badge, and file transfer request button.
- `app/src/main/java/com/syncplay/app/core/database/AppDatabase.kt`: Room Database v2 declaration.
- `CHANGELOG.md`: Standard Keep a Changelog version history.
- `README.md`: Project overview and feature documentation.

---

## 5. Verification Commands

Run unit tests and build APKs anytime using JDK 17:

```bash
# 1. Run full unit and integration test suite
JAVA_HOME=/home/njayakumar/.local_sdk/jdk-17.0.10+7 ./gradlew test

# 2. Build Debug and Release APKs
JAVA_HOME=/home/njayakumar/.local_sdk/jdk-17.0.10+7 ./gradlew assembleDebug assembleRelease
```

---

## 6. Prompt to Start Next Session

If you start a new chat session with the AI agent, simply send the following prompt:

```text
Hi! I am continuing work on the SyncPlay project (repo: thisisjayakumar/co-stream-songs). Please read HANDOVER.md, CHANGELOG.md, and README.md in the root directory to understand our complete workflow, architecture, and current state. Here is the bug/feature I want to address next: [DESCRIBE ISSUE HERE]
```
