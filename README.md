# LinqMusic 🎵

![LinqMusic Header Image](assets/LinqMusicImage.png)

> **LinqMusic** — Local Standalone Music Player & Cross-Device Synchronized Music Streaming Engine for Android

**LinqMusic** is an offline-first Android music player built with Jetpack Compose, Media3 (ExoPlayer), Room Database, Hilt, and Kotlin Coroutines. It functions as a sleek local offline music player and allows playing tracks across multiple paired phones in sample-accurate sync (<30ms drift) over local Wi-Fi / Wi-Fi Direct.

---

## 💡 Key Highlights & Features

- 🎧 **Local Standalone Player Mode**: Standard offline local music player layout (`Library`, `Playing`, `Settings`).
- 📡 **Multi-Device P2P Group Mode**: Star topology sync, shared collaborative queue, intra-network group chat, and custom session naming.
- 🌐 **Real-Time Local HTTP Audio Streaming**: Host device serves raw audio bytes over HTTP local LAN directly to guest devices in real time (`LocalAudioStreamServer`).
- 🔒 **Host Control Locking**: Master playback controls on Host device with `🔒 Controlled by Host` lock badges on Guest devices.
- 💬 **Intra-Network WhatsApp-Style Group Chat**: Real-time text messaging over local P2P network stored permanently in Room Database (`ChatMessageEntity`).
- 📅 **Custom Session Naming & Calendar Rewind**: Host session title editing and permanent session track history rewind.
- 🚀 **87% Minified APK Size (6.2 MB)**: Optimized with R8 tree-shaking and resource shrinking.

---

## 🧪 Verification Commands

```bash
# Run unit and integration test suite
JAVA_HOME=/home/njayakumar/.local_sdk/jdk-17.0.10+7 ./gradlew test

# Build Debug and Release APKs
JAVA_HOME=/home/njayakumar/.local_sdk/jdk-17.0.10+7 ./gradlew assembleDebug assembleRelease
```

---

## 📜 Release History & Handover

For detailed version history and architectural document, see [CHANGELOG.md](CHANGELOG.md) and [HANDOVER.md](HANDOVER.md).
