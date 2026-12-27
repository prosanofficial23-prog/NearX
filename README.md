# NearX — Offline Peer-to-Peer Bluetooth Messenger

NearX is a completely offline Android messenger built with **Kotlin**, **Jetpack Compose**, **Material 3**, **Hilt**, **Room**, **DataStore**, **BLE Discovery**, and **Bluetooth Classic RFCOMM sockets**.

There is **no `INTERNET` permission** in `AndroidManifest.xml`, no Wi-Fi Direct, no mobile data, no Firebase, and no cloud backend.

---

## Architecture Overview

- **Presentation (`ui/`)**: Material 3 Jetpack Compose screens with AMOLED black dark mode, crisp light mode, system default, and four custom accent palettes (Violet, Blue, Teal, Green).
- **ViewModel (`ui/viewmodel/`)**: Unidirectional `StateFlow` state management backed by Kotlin Coroutines.
- **Discovery (`bluetooth/BleDiscoveryManager.kt`)**: Uses Bluetooth Low Energy advertising and scanning solely to discover nearby NearX devices with minimal battery impact. Advertisements carry only a compact 128-bit service UUID and short peer ID hint.
- **Transport (`bluetooth/RfcommConnectionManager.kt`)**: Pauses BLE scanning during dial and establishes an authenticated **Bluetooth Classic RFCOMM** socket. Each peer runs on isolated `Dispatchers.IO` coroutines with mutex-serialized writes and heartbeats.
- **Protocol (`core/protocol/`)**: Versioned, length-prefixed binary framing (`NX` magic bytes + version + packet type + flags + 64-bit sequence counter + 32-bit length + payload + CRC32 trailer).
- **Security (`core/crypto/`)**:
  - ECDSA P-256 long-term identity key wrapped at rest by an Android Keystore AES-256-GCM key.
  - Ephemeral ECDH P-256 handshake + HKDF-SHA256 directional session keys.
  - AES-256-GCM authenticated encryption on every post-handshake frame.
  - Sliding-window `ReplayGuard` rejecting duplicate or out-of-window sequence counters.
- **Transfers (`media/FileTransferManager.kt`)**: 16 KiB chunked binary transfers via Storage Access Framework (`OpenDocument`), `StatFs` free-space checks, Room checkpoints, pause/resume/cancel, and strict SHA-256 verification before marking complete.
- **Groups (`bluetooth/GroupRouter.kt`)**: Explicit multi-hop forwarding (default max 3 hops) with bounded LRU duplicate suppression and honest reporting of unreachable members.
- **QR Pairing (`pairing/QrPairingManager.kt`)**: 100% offline ZXing QR codes containing only public fingerprint, peer ID, Bluetooth address, and a short-lived single-use random token (no private keys).

---

## Real-World Bluetooth Limitations (Honest Notes)

1. **Range**: Typical Bluetooth Classic RFCOMM range is **5–10 meters indoors** (through walls it drops quickly) and up to ~20–30 meters line of sight outdoors.
2. **Speed**: Expect **80–220 KB/s** sustained throughput over RFCOMM. A 10 MB file typically takes 45–120 seconds depending on chipset and interference.
3. **Device Compatibility**: Some budget Android handsets do not support **BLE Peripheral Advertising**. On those phones, use **QR Pairing** or Classic bonded devices to initiate connections.
4. **Group Forwarding**: Offline Bluetooth is not a global internet mesh. Messages reach directly connected members and peers within `maxHops` of a connected relay; disconnected members are queued locally and honestly displayed as unreachable.
5. **Android Background Limits**: Aggressive OEM battery savers may kill foreground services when idle. Exclude NearX from battery optimization on both test phones during long transfers.

---

## Open & Build in Android Studio

1. Open **Android Studio Ladybug (2024.2+)** or newer.
2. Select **File → Open...** and choose the repository root containing `settings.gradle.kts`.
3. Wait for **Gradle Sync** (uses Gradle 8.11.1, AGP 8.7.3, Kotlin 2.0.21, compileSdk 35, JDK 17).
4. Connect a physical Android device (API 26+ / Android 8.0–15) — emulators do not have real Bluetooth Classic RFCOMM radios.
5. Click **Run** or build from terminal:
   ```bash
   gradle assembleDebug
   ```
   Output APK: `app/build/outputs/apk/debug/app-debug.apk`.

## Two-Device Physical Integration Test Checklist

1. Install `app-debug.apk` on **Phone A** and **Phone B** (both with Airplane Mode enabled and Bluetooth turned **ON**).
2. Complete onboarding on both phones and grant Nearby Devices / Bluetooth permissions.
3. Open **Nearby** tab on both phones; tap **Scan Nearby** on Phone A and verify Phone B appears (or use **QR Generator → Scan QR**).
4. Tap **Connect**, verify the ECDH handshake succeeds and both phones show the exact same safety number fingerprint.
5. Send text messages, reply, edit, delete, and verify `sent` → `delivered` acknowledgements.
6. Attach a 2–5 MB photo or PDF, pause mid-transfer, resume, and verify the receiver marks it **COMPLETED** only after SHA-256 verification.
7. Move Phone B out of range (~15 m behind a wall), verify graceful disconnect and offline queueing, then bring it back in range and confirm queued messages flush.
