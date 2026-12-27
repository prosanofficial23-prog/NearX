import React from 'react';
import { Bluetooth, HardDrive, Lock, Shield, Smartphone, Terminal, Users } from 'lucide-react';

export function ArchitectureView() {
  return (
    <div className="space-y-8 max-w-5xl mx-auto">
      <div className="space-y-2">
        <h2 className="text-2xl font-bold font-display tracking-tight">NearX Architecture &amp; Protocol Specification</h2>
        <p className="text-sm text-neutral-600 dark:text-neutral-400 max-w-3xl leading-relaxed">
          NearX intentionally separates low-power peer discovery from reliable encrypted data transport, keeping every byte on Bluetooth radios with zero internet permission in the Android manifest.
        </p>
      </div>

      {/* Handoff Grid */}
      <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
        {[
          {
            Icon: Bluetooth,
            step: '01. BLE Discovery',
            body: 'Advertises a compact 128-bit UUID and short peer ID hint inside the 31-byte legacy BLE packet. Never carries chat text or file bytes, preserving battery.',
          },
          {
            Icon: Shield,
            step: '02. Classic RFCOMM Handoff',
            body: 'Pauses BLE scanning to prevent radio contention, dials RFCOMM UUID 6f9619ff-..., and runs an ephemeral ECDH P-256 handshake signed with ECDSA identity keys.',
          },
          {
            Icon: Lock,
            step: '03. AES-256-GCM Framing',
            body: 'Derives directional i2r/r2i session keys via HKDF-SHA256. Every packet is wrapped in a versioned, length-prefixed frame with CRC32 and monotonic replay guard.',
          },
        ].map(({ Icon, step, body }) => (
          <div
            key={step}
            className="p-5 rounded-2xl bg-white dark:bg-[#0B0D11] border border-neutral-200 dark:border-neutral-800 space-y-2.5"
          >
            <Icon className="w-5 h-5 nx-accent-text" />
            <h3 className="text-sm font-semibold">{step}</h3>
            <p className="text-xs text-neutral-600 dark:text-neutral-400 leading-relaxed">{body}</p>
          </div>
        ))}
      </div>

      {/* Binary Frame Table */}
      <div className="rounded-2xl border border-neutral-200 dark:border-neutral-800 bg-white dark:bg-[#0B0D11] overflow-hidden">
        <div className="px-5 py-3.5 border-b border-neutral-200 dark:border-neutral-800">
          <h3 className="text-sm font-semibold">Binary Frame Format (21 bytes overhead per packet)</h3>
        </div>
        <div className="overflow-x-auto">
          <table className="w-full text-left text-xs">
            <thead className="bg-neutral-50 dark:bg-[#12151C] text-neutral-500">
              <tr>
                <th className="px-4 py-2.5 font-medium">Offset</th>
                <th className="px-4 py-2.5 font-medium">Field</th>
                <th className="px-4 py-2.5 font-medium">Size</th>
                <th className="px-4 py-2.5 font-medium">Purpose</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-neutral-100 dark:divide-neutral-900 font-mono">
              {[
                ['0..1', 'Magic Bytes', '2 B', '0x4E 0x58 ("NX") for stream resynchronization'],
                ['2', 'Version', '1 B', 'Protocol version (currently 0x01)'],
                ['3', 'Packet Type', '1 B', 'Handshake, Chat, Ack, GroupForward, FileChunk, Heartbeat'],
                ['4', 'Flags', '1 B', 'Bit 0 = AES-256-GCM encrypted payload'],
                ['5..12', 'Sequence', '8 B', 'UInt64 big-endian counter checked by ReplayGuard'],
                ['13..16', 'Payload Length', '4 B', 'UInt32 length capped at 256 KiB'],
                ['17..N', 'Payload', 'var', 'JSON control packet, binary chunk, or GCM ciphertext'],
                ['N+1..N+4', 'CRC32', '4 B', 'IEEE CRC32 trailer detecting corrupted radio frames'],
              ].map(([off, field, size, purpose]) => (
                <tr key={field}>
                  <td className="px-4 py-2.5 tabular-nums text-neutral-500">{off}</td>
                  <td className="px-4 py-2.5 font-semibold">{field}</td>
                  <td className="px-4 py-2.5 tabular-nums">{size}</td>
                  <td className="px-4 py-2.5 font-sans text-neutral-600 dark:text-neutral-400">{purpose}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>

      {/* Honest Limitations */}
      <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
        <div className="p-5 rounded-2xl bg-white dark:bg-[#0B0D11] border border-neutral-200 dark:border-neutral-800 space-y-2">
          <div className="flex items-center gap-2 text-sm font-semibold">
            <HardDrive className="w-4 h-4 nx-accent-text" /> Range, Speed &amp; Storage Reality
          </div>
          <p className="text-xs text-neutral-600 dark:text-neutral-400 leading-relaxed">
            Real Bluetooth Classic RFCOMM throughput is typically <strong>80–220 KB/s</strong> within <strong>5–10 m indoors</strong>. A 10 MB video takes ~60–120 seconds. Files are split into 16 KiB chunks with checkpoints and SHA-256 verification before completing.
          </p>
        </div>
        <div className="p-5 rounded-2xl bg-white dark:bg-[#0B0D11] border border-neutral-200 dark:border-neutral-800 space-y-2">
          <div className="flex items-center gap-2 text-sm font-semibold">
            <Users className="w-4 h-4 nx-accent-text" /> Group Forwarding Honesty
          </div>
          <p className="text-xs text-neutral-600 dark:text-neutral-400 leading-relaxed">
            Without internet relays, group messages only reach directly connected members or peers within <strong>maxHops (3)</strong> of a connected relay. Disconnected members are queued locally and explicitly shown as unreachable in the UI.
          </p>
        </div>
      </div>
    </div>
  );
}

export function BuildGuideView() {
  return (
    <div className="space-y-6 max-w-4xl mx-auto">
      <div className="space-y-2">
        <h2 className="text-2xl font-bold font-display tracking-tight">Build &amp; Two-Device Testing Guide</h2>
        <p className="text-sm text-neutral-600 dark:text-neutral-400">
          Download the project ZIP from the top right button, extract it locally, and open the folder directly in Android Studio.
        </p>
      </div>

      <div className="space-y-4">
        {[
          {
            Icon: Terminal,
            title: '1. Compatible Toolchain Versions',
            body: 'Android Studio Ladybug (2024.2+), JDK 17, Gradle 8.11.1, Android Gradle Plugin 8.7.3, Kotlin 2.0.21, Compose BOM 2024.12.01, compileSdk 35, minSdk 26 (Android 8.0 Oreo).',
            code: './gradlew assembleDebug\n# Output: app/build/outputs/apk/debug/app-debug.apk',
          },
          {
            Icon: Shield,
            title: '2. Automated GitHub Actions APK Build',
            body: 'Push the extracted repository to GitHub. The included .github/workflows/build-apk.yml runs unit tests (ProtocolFrameTest, NearXCoreLogicTest, QrPairingManagerTest) and publishes NearX-debug-apk automatically as a downloadable artifact.',
            code: 'gradle testDebugUnitTest --stacktrace\ngradle assembleDebug --stacktrace',
          },
          {
            Icon: Smartphone,
            title: '3. Two Physical Android Device Verification',
            body: 'Android emulators do not include real Bluetooth Classic RFCOMM radios. Install app-debug.apk on two physical phones, turn Airplane Mode ON, then enable Bluetooth ONLY. Test BLE discovery, QR pairing replay block, text delivery acks, mid-transfer pause/resume, and SHA-256 verification.',
          },
        ].map(({ Icon, title, body, code }) => (
          <div
            key={title}
            className="p-5 rounded-2xl bg-white dark:bg-[#0B0D11] border border-neutral-200 dark:border-neutral-800 space-y-3"
          >
            <div className="flex items-center gap-2 text-sm font-semibold">
              <Icon className="w-4 h-4 nx-accent-text" />
              {title}
            </div>
            <p className="text-xs text-neutral-600 dark:text-neutral-400 leading-relaxed">{body}</p>
            {code && (
              <pre className="p-3 rounded-xl bg-neutral-100 dark:bg-[#07080B] border border-neutral-200 dark:border-neutral-800 text-[11px] font-mono overflow-x-auto">
                {code}
              </pre>
            )}
          </div>
        ))}
      </div>
    </div>
  );
}
