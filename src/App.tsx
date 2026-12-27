import React, { useEffect, useState } from 'react';
import { Download, Moon, Sun, Monitor, Check } from 'lucide-react';
import { MobilePreview, ScreenId } from './components/MobilePreview';
import { SourceExplorer } from './components/SourceExplorer';
import { ArchitectureView, BuildGuideView } from './components/DocsViews';
import { AccentId, ThemeModeId } from './data/previewData';
import { EncodedFrameInfo, encodeNearXFrame, PacketTypeName } from './utils/protocolFrame';
import { downloadAndroidProjectZip } from './utils/androidProjectFiles';

type TopSection = 'preview' | 'source' | 'architecture' | 'build';

export default function App() {
  const [section, setSection] = useState<TopSection>('preview');
  const [themeMode, setThemeMode] = useState<ThemeModeId>('dark');
  const [accent, setAccent] = useState<AccentId>('violet');
  const [activeScreen, setActiveScreen] = useState<ScreenId>('home');
  const [seq, setSeq] = useState(1);
  const [packets, setPackets] = useState<EncodedFrameInfo[]>(() => [
    encodeNearXFrame('HANDSHAKE_INIT', 0, { kex: 'ECDH-P256', cipher: 'AES-256-GCM', version: 1 }, false),
    encodeNearXFrame('CHAT_MESSAGE', 1, { text: 'Both phones in airplane mode, RFCOMM locked.' }, true),
  ]);
  const [downloading, setDownloading] = useState(false);
  const [downloadedCount, setDownloadedCount] = useState<number | null>(null);

  // Apply Tailwind v4 .dark class and accent CSS variable dataset
  useEffect(() => {
    const root = document.documentElement;
    const prefersDark = window.matchMedia?.('(prefers-color-scheme: dark)').matches ?? true;
    const isDark = themeMode === 'dark' || (themeMode === 'system' && prefersDark);
    root.classList.toggle('dark', isDark);
    root.dataset.accent = accent;
  }, [themeMode, accent]);

  function handleEmitPacket(type: PacketTypeName, payload: unknown, encrypted = true) {
    setSeq((current) => {
      const next = current + 1;
      const frame = encodeNearXFrame(type, next, payload, encrypted);
      setPackets((prev) => [frame, ...prev.slice(0, 7)]);
      return next;
    });
  }

  async function handleDownloadZip() {
    setDownloading(true);
    try {
      const count = await downloadAndroidProjectZip();
      setDownloadedCount(count);
      setTimeout(() => setDownloadedCount(null), 3500);
    } finally {
      setDownloading(false);
    }
  }

  return (
    <div className="min-h-screen bg-[#F4F5F8] dark:bg-black text-neutral-900 dark:text-neutral-100 transition-colors">
      {/* Strict 3-Zone Top Bar Contract */}
      <header className="sticky top-0 z-40 bg-white/90 dark:bg-black/90 backdrop-blur-md border-b border-neutral-200 dark:border-neutral-900">
        <div className="max-w-[1400px] mx-auto px-6 h-16 flex items-center justify-between gap-8">
          <a
            href="#preview"
            onClick={(e) => {
              e.preventDefault();
              setSection('preview');
            }}
            className="text-xl font-bold font-display tracking-tight whitespace-nowrap shrink-0"
          >
            NearX
          </a>

          <nav className="hidden md:flex items-center gap-6 text-sm font-medium text-neutral-600 dark:text-neutral-400">
            {(
              [
                { id: 'preview', label: 'Interactive Preview' },
                { id: 'source', label: 'Source Explorer' },
                { id: 'architecture', label: 'Architecture' },
                { id: 'build', label: 'Build Guide' },
              ] as const
            ).map((item) => (
              <button
                key={item.id}
                onClick={() => setSection(item.id)}
                className={`whitespace-nowrap shrink-0 py-1 border-b-2 transition-colors cursor-pointer ${
                  section === item.id
                    ? 'text-neutral-900 dark:text-white nx-accent-border font-semibold'
                    : 'border-transparent hover:text-neutral-900 dark:hover:text-white'
                }`}
              >
                {item.label}
              </button>
            ))}
          </nav>

          <button
            onClick={handleDownloadZip}
            disabled={downloading}
            className="px-4 py-2 rounded-lg text-xs font-semibold nx-accent-bg flex items-center gap-2 whitespace-nowrap shrink-0 transition-colors cursor-pointer disabled:opacity-70"
          >
            {downloadedCount !== null ? (
              <>
                <Check className="w-3.5 h-3.5" />
                Exported {downloadedCount} Files
              </>
            ) : (
              <>
                <Download className="w-3.5 h-3.5" />
                {downloading ? 'Packaging...' : 'Download Project ZIP'}
              </>
            )}
          </button>
        </div>

        {/* Mobile Nav Switcher */}
        <div className="md:hidden flex items-center gap-4 px-6 pb-2.5 overflow-x-auto text-xs font-medium text-neutral-500">
          {(
            [
              { id: 'preview', label: 'Preview' },
              { id: 'source', label: 'Source' },
              { id: 'architecture', label: 'Architecture' },
              { id: 'build', label: 'Build' },
            ] as const
          ).map((item) => (
            <button
              key={item.id}
              onClick={() => setSection(item.id)}
              className={`whitespace-nowrap shrink-0 ${section === item.id ? 'nx-accent-text font-semibold' : ''}`}
            >
              {item.label}
            </button>
          ))}
        </div>
      </header>

      {/* Main Content */}
      <main className="max-w-[1400px] mx-auto px-6 py-8">
        {section === 'preview' && (
          <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-start">
            {/* Left Workspace Overview & Controls */}
            <div className="lg:col-span-4 space-y-6">
              <div className="space-y-3">
                <h1 className="text-3xl font-bold font-display tracking-tight leading-tight" style={{ textWrap: 'balance' }}>
                  Offline Peer-to-Peer Bluetooth Messenger
                </h1>
                <p className="text-sm text-neutral-600 dark:text-neutral-400 leading-relaxed">
                  Complete Kotlin, Jetpack Compose, Material 3, Room, Hilt, BLE discovery, and Classic RFCOMM Android Studio project. No internet permission, Firebase, or cloud servers.
                </p>
                <div className="text-xs text-neutral-500 flex flex-wrap items-center gap-2">
                  <span>API 26–35</span>
                  <span aria-hidden="true">·</span>
                  <span>ECDH P-256</span>
                  <span aria-hidden="true">·</span>
                  <span>AES-256-GCM</span>
                  <span aria-hidden="true">·</span>
                  <span>Offline ZXing QR</span>
                </div>
              </div>

              {/* Theme & Accent Controls */}
              <div className="p-5 rounded-2xl bg-white dark:bg-[#0B0D11] border border-neutral-200 dark:border-neutral-800 space-y-4">
                <div className="space-y-2">
                  <div className="text-xs font-semibold text-neutral-500">Appearance</div>
                  <div className="grid grid-cols-3 gap-1.5 p-1 rounded-xl bg-neutral-100 dark:bg-[#14171E]">
                    {(
                      [
                        { id: 'dark', label: 'AMOLED', Icon: Moon },
                        { id: 'light', label: 'Light', Icon: Sun },
                        { id: 'system', label: 'System', Icon: Monitor },
                      ] as const
                    ).map(({ id, label, Icon }) => (
                      <button
                        key={id}
                        onClick={() => setThemeMode(id)}
                        className={`flex items-center justify-center gap-1.5 py-1.5 text-xs font-medium rounded-lg transition-colors cursor-pointer ${
                          themeMode === id
                            ? 'bg-white dark:bg-[#232732] text-neutral-900 dark:text-white shadow-sm'
                            : 'text-neutral-600 dark:text-neutral-400'
                        }`}
                      >
                        <Icon className="w-3.5 h-3.5" />
                        {label}
                      </button>
                    ))}
                  </div>
                </div>

                <div className="space-y-2">
                  <div className="text-xs font-semibold text-neutral-500">Accent Color</div>
                  <div className="grid grid-cols-4 gap-2">
                    {(
                      [
                        { id: 'violet', label: 'Violet', hex: '#7C5CFF' },
                        { id: 'blue', label: 'Blue', hex: '#2563EB' },
                        { id: 'teal', label: 'Teal', hex: '#0D9488' },
                        { id: 'green', label: 'Green', hex: '#16A34A' },
                      ] as const
                    ).map((item) => (
                      <button
                        key={item.id}
                        onClick={() => setAccent(item.id)}
                        className={`py-2 px-2 rounded-lg text-xs font-medium border flex items-center justify-center gap-1.5 cursor-pointer transition-colors ${
                          accent === item.id
                            ? 'border-neutral-900 dark:border-white bg-neutral-100 dark:bg-[#161922]'
                            : 'border-neutral-200 dark:border-neutral-800 hover:bg-neutral-50 dark:hover:bg-[#14171E]'
                        }`}
                      >
                        <span className="w-2.5 h-2.5 rounded-full shrink-0" style={{ backgroundColor: item.hex }} />
                        <span>{item.label}</span>
                      </button>
                    ))}
                  </div>
                </div>

                <div className="space-y-2">
                  <div className="text-xs font-semibold text-neutral-500">Jump to Screen</div>
                  <div className="grid grid-cols-2 gap-1.5">
                    {(
                      [
                        { id: 'home', label: 'Home Tabs' },
                        { id: 'chat', label: 'Direct Chat' },
                        { id: 'qr_generate', label: 'QR Generator' },
                        { id: 'qr_scan', label: 'QR Validator' },
                        { id: 'onboarding', label: 'Onboarding' },
                        { id: 'permissions', label: 'Permissions' },
                        { id: 'profile', label: 'Profile' },
                        { id: 'settings', label: 'Settings' },
                      ] as const
                    ).map((s) => (
                      <button
                        key={s.id}
                        onClick={() => setActiveScreen(s.id)}
                        className={`px-3 py-1.5 rounded-lg text-xs font-medium text-left border cursor-pointer transition-colors ${
                          activeScreen === s.id
                            ? 'nx-accent-soft border-transparent font-semibold'
                            : 'border-neutral-200 dark:border-neutral-800 hover:bg-neutral-50 dark:hover:bg-[#14171E]'
                        }`}
                      >
                        {s.label}
                      </button>
                    ))}
                  </div>
                </div>
              </div>

              <div className="p-4 rounded-2xl bg-neutral-200/60 dark:bg-[#0B0D11] border border-neutral-200 dark:border-neutral-800 text-xs text-neutral-600 dark:text-neutral-400 leading-relaxed">
                <strong>Browser Preview Note:</strong> Web browsers cannot open raw Android Bluetooth Classic RFCOMM sockets. This device frame previews the NearX interface and binary protocol locally. Open the <strong>Source Explorer</strong> tab or click <strong>Download Project ZIP</strong> for the full Kotlin/Android Studio project.
              </div>
            </div>

            {/* Center Interactive Android Device */}
            <div className="lg:col-span-4 flex justify-center">
              <MobilePreview
                themeMode={themeMode}
                accent={accent}
                onThemeChange={setThemeMode}
                onAccentChange={setAccent}
                activeScreen={activeScreen}
                onScreenChange={setActiveScreen}
                onEmitPacket={handleEmitPacket}
              />
            </div>

            {/* Right Live Binary Protocol Frame Inspector */}
            <div className="lg:col-span-4 rounded-2xl border border-neutral-200 dark:border-neutral-800 bg-white dark:bg-[#0B0D11] overflow-hidden flex flex-col max-h-[740px]">
              <div className="px-4 py-3.5 border-b border-neutral-200 dark:border-neutral-800 shrink-0">
                <h2 className="text-sm font-semibold">Live Protocol Frame Inspector</h2>
                <p className="text-[11px] text-neutral-500 mt-0.5">
                  Exact NearX v1 binary length-prefixed framing with real IEEE CRC32 checksums
                </p>
              </div>
              <div className="flex-1 overflow-y-auto nx-scroll divide-y divide-neutral-100 dark:divide-neutral-900">
                {packets.map((pkt) => (
                  <div key={pkt.id} className="p-4 space-y-2 text-xs">
                    <div className="flex items-center justify-between gap-2">
                      <span className="font-mono font-semibold nx-accent-text">{pkt.type}</span>
                      <span className="text-[11px] font-mono tabular-nums text-neutral-500">
                        seq #{pkt.sequence} · {pkt.totalBytes} B
                      </span>
                    </div>
                    <div className="text-[11px] font-mono text-neutral-500 flex flex-wrap gap-x-2">
                      <span>Type {pkt.typeCodeHex}</span>
                      <span>·</span>
                      <span>CRC32 {pkt.crc32Hex}</span>
                      <span>·</span>
                      <span>{pkt.encrypted ? 'AES-GCM' : 'Handshake'}</span>
                    </div>
                    <div className="p-2.5 rounded-lg bg-neutral-100 dark:bg-[#07080B] border border-neutral-200 dark:border-neutral-800 font-mono text-[10px] leading-relaxed text-neutral-700 dark:text-neutral-300 break-all">
                      {pkt.rawHex}
                    </div>
                    <div className="text-[11px] font-mono text-neutral-500 truncate">{pkt.payloadPreview}</div>
                  </div>
                ))}
              </div>
            </div>
          </div>
        )}

        {section === 'source' && <SourceExplorer />}
        {section === 'architecture' && <ArchitectureView />}
        {section === 'build' && <BuildGuideView />}
      </main>
    </div>
  );
}
