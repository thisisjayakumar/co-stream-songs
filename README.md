# SyncPlay 🎵
> Cross-Device Synchronized Music Player for Android

**SyncPlay** is an offline-first Android music player that plays the same track across multiple paired phones in near-perfect sync (<500ms drift), with each device outputting audio independently to its own Bluetooth earbuds or speakers.

---

## 💡 Why SyncPlay?

- **Share Music Privately:** Listen to the exact same track with a friend on separate Bluetooth headphones—ideal for shared walks, silent discos, or gym sessions.
- **100% Offline & Account-Free:** Works anywhere without internet, cellular data, routers, servers, or user sign-ups.

---

## ⚡ What Makes It Special?

Most apps attempt to **stream audio over Bluetooth or Wi-Fi**, causing heavy battery drain, audio lag, quality degradation, and stuttering.

**SyncPlay takes a different approach:**
1. **Local Playback Only:** Audio files are stored locally on both devices. Audio decoding and Bluetooth output stay 100% local.
2. **Clock Sync Protocol:** Only tiny, continuous clock alignment messages travel over a direct Wi-Fi Direct / local Wi-Fi connection.
3. **Micro-Speed Auto-Correction:** Subtle, imperceptible speed nudges ($1.0 \pm 0.02\times$) continuously correct audio drift without audible jumps or seek stutters.
4. **Bluetooth Latency Auto-Calibration:** Built-in acoustic microphone measurement automatically compensates for earbud-specific A2DP latency.

---

## 🚀 Key Features

- **P2P & Local Wi-Fi Sync:** Connect via Wi-Fi Direct or mDNS Local LAN with automatic reconnect resilience.
- **Multi-Device (3+) Star Topology:** Sync playback across 3 or more devices simultaneously.
- **Collaborative Shared Queue & Voting:** Upvote/downvote upcoming songs in a shared real-time queue.
- **Synchronized Lyrics & Spectrum Visualizer:** Real-time LRC lyric lines and 64-band audio visualizer.
- **Acoustic Mic Auto-Calibration:** Auto-detects Bluetooth earbud output latency via mic chirp.

---

## 📦 Automated Releases

SyncPlay uses GitHub Actions for zero-effort automated builds.

Whenever a version tag is pushed:
```bash
git tag v1.0.0
git push origin v1.0.0
```
GitHub Actions automatically builds the production APK and attaches it to a new GitHub Release.

---

## 📖 Developer Architecture

For detailed technical design, component structure, and clock sync formulas, see [ARCHITECTURE.md](ARCHITECTURE.md).
