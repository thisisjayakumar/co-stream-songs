package com.syncplay.app.core.session

enum class AppMode {
    LOCAL,      // Standalone single device player mode (no P2P session)
    P2P_GROUP   // Multi-device P2P Broadcast Group mode (session required)
}
