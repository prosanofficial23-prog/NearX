import React, { useEffect, useMemo, useRef, useState } from 'react';
import QRCode from 'qrcode';
import {
  ArrowLeft,
  Bluetooth,
  Check,
  CheckCheck,
  Copy,
  Edit3,
  FileText,
  Image as ImageIcon,
  Lock,
  MessageSquare,
  Mic,
  Pause,
  Play,
  Plus,
  QrCode,
  RefreshCw,
  Reply,
  ScanLine,
  Search,
  Send,
  Settings,
  Shield,
  Smartphone,
  Smile,
  Square,
  Trash2,
  User,
  Users,
  WifiOff,
  X,
  ArrowUpDown,
} from 'lucide-react';
import {
  AccentId,
  INITIAL_GROUPS,
  INITIAL_MESSAGES,
  INITIAL_PEERS,
  INITIAL_TRANSFERS,
  PreviewGroup,
  PreviewMessage,
  PreviewPeer,
  PreviewTransfer,
  ThemeModeId,
} from '../data/previewData';
import { PacketTypeName } from '../utils/protocolFrame';

export type ScreenId =
  | 'onboarding'
  | 'permissions'
  | 'home'
  | 'chat'
  | 'qr_generate'
  | 'qr_scan'
  | 'profile'
  | 'settings';

export type HomeTab = 'chats' | 'nearby' | 'groups' | 'transfers';

interface MobilePreviewProps {
  themeMode: ThemeModeId;
  accent: AccentId;
  onThemeChange: (mode: ThemeModeId) => void;
  onAccentChange: (accent: AccentId) => void;
  activeScreen: ScreenId;
  onScreenChange: (s: ScreenId) => void;
  onEmitPacket: (type: PacketTypeName, payload: unknown, encrypted?: boolean) => void;
}

const QUICK_REACTIONS = ['👍', '❤️', '🔥', '😂', '👌'];

export function MobilePreview({
  themeMode,
  accent,
  onThemeChange,
  onAccentChange,
  activeScreen,
  onScreenChange,
  onEmitPacket,
}: MobilePreviewProps) {
  const [homeTab, setHomeTab] = useState<HomeTab>('chats');
  const [peers, setPeers] = useState<PreviewPeer[]>(INITIAL_PEERS);
  const [groups, setGroups] = useState<PreviewGroup[]>(INITIAL_GROUPS);
  const [messages, setMessages] = useState<PreviewMessage[]>(INITIAL_MESSAGES);
  const [transfers, setTransfers] = useState<PreviewTransfer[]>(INITIAL_TRANSFERS);

  const [selectedConversation, setSelectedConversation] = useState<{
    id: string;
    title: string;
    isGroup: boolean;
  }>({ id: 'NX-7A2F4910C3', title: 'Maya Patel', isGroup: false });

  const [searchQuery, setSearchQuery] = useState('');
  const [draft, setDraft] = useState('');
  const [replyTo, setReplyTo] = useState<PreviewMessage | null>(null);
  const [editingMsg, setEditingMsg] = useState<PreviewMessage | null>(null);
  const [selectedMsgId, setSelectedMsgId] = useState<string | null>(null);
  const [lightboxImg, setLightboxImg] = useState<string | null>(null);

  const [isScanning, setIsScanning] = useState(false);
  const [btEnabled, setBtEnabled] = useState(true);
  const [isRecording, setIsRecording] = useState(false);
  const [recordSeconds, setRecordSeconds] = useState(0);
  const [playingVoiceId, setPlayingVoiceId] = useState<string | null>(null);

  const [username, setUsername] = useState('Sanchit Soni');
  const [about, setAbout] = useState('Available over Bluetooth');
  const [maxFileMb, setMaxFileMb] = useState(50);

  // QR generator & replay-protected scanner state
  const [qrSeed, setQrSeed] = useState(1);
  const [qrDataUrl, setQrDataUrl] = useState('');
  const [qrSecondsLeft, setQrSecondsLeft] = useState(120);
  const [scanInput, setScanInput] = useState('');
  const [scanStatus, setScanStatus] = useState<{ ok: boolean; msg: string } | null>(null);
  const consumedTokensRef = useRef<Set<string>>(new Set());

  const chatEndRef = useRef<HTMLDivElement>(null);

  // Smooth simulated transfer tick for active in_progress item
  useEffect(() => {
    const timer = setInterval(() => {
      setTransfers((prev) =>
        prev.map((tx) => {
          if (tx.state !== 'in_progress') return tx;
          const nextBytes = Math.min(tx.totalBytes, tx.transferredBytes + 82_000);
          if (nextBytes >= tx.totalBytes) {
            return { ...tx, transferredBytes: nextBytes, state: 'completed', speedKbps: 0 };
          }
          return { ...tx, transferredBytes: nextBytes };
        })
      );
    }, 1200);
    return () => clearInterval(timer);
  }, []);

  // Voice recording timer
  useEffect(() => {
    if (!isRecording) return;
    const t = setInterval(() => setRecordSeconds((s) => s + 1), 1000);
    return () => clearInterval(t);
  }, [isRecording]);

  // Real QR code generation via `qrcode`
  const activeQrPayload = useMemo(() => {
    const token = `NXtkn${qrSeed}v9A7qB2mK4xR8pL`;
    return {
      uri: `nearx://pair/v1/${JSON.stringify({
        version: 1,
        peerId: 'NX-LOCAL-01',
        displayName: username,
        btAddress: '02:00:00:44:55:66',
        publicKeyFingerprint: '48291 10384 95820',
        token,
        expiresAtMs: Date.now() + 120_000,
      })}`,
      token,
    };
  }, [qrSeed, username]);

  useEffect(() => {
    QRCode.toDataURL(activeQrPayload.uri, {
      margin: 1,
      width: 220,
      color: { dark: '#000000', light: '#FFFFFF' },
    })
      .then(setQrDataUrl)
      .catch(() => setQrDataUrl(''));
    setQrSecondsLeft(120);
  }, [activeQrPayload]);

  useEffect(() => {
    if (activeScreen !== 'qr_generate') return;
    const t = setInterval(() => setQrSecondsLeft((s) => (s > 0 ? s - 1 : 0)), 1000);
    return () => clearInterval(t);
  }, [activeScreen]);

  useEffect(() => {
    if (activeScreen === 'chat') {
      chatEndRef.current?.scrollIntoView({ behavior: 'smooth' });
    }
  }, [messages.length, activeScreen]);

  const connectedCount = peers.filter((p) => p.connected).length;

  const filteredConversations = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    const list = [
      ...peers
        .filter((p) => p.paired)
        .map((p) => {
          const thread = messages.filter((m) => m.conversationId === p.id);
          const last = thread[thread.length - 1];
          return {
            id: p.id,
            title: p.name,
            isGroup: false,
            avatar: p.avatar,
            initials: p.initials,
            connected: p.connected,
            preview: last ? (last.deleted ? 'Message deleted' : last.voiceDuration ? `Voice note (${last.voiceDuration})` : last.text) : p.about,
            time: last?.time ?? '',
          };
        }),
      ...groups.map((g) => {
        const thread = messages.filter((m) => m.conversationId === g.id);
        const last = thread[thread.length - 1];
        return {
          id: g.id,
          title: g.name,
          isGroup: true,
          avatar: undefined,
          initials: 'GR',
          connected: g.connectedNames.length > 0,
          preview: last ? `${last.senderName}: ${last.text}` : `${g.memberNames.length} members`,
          time: last?.time ?? '',
        };
      }),
    ];
    return q ? list.filter((c) => c.title.toLowerCase().includes(q) || c.preview.toLowerCase().includes(q)) : list;
  }, [peers, groups, messages, searchQuery]);

  const activeThreadMessages = useMemo(
    () => messages.filter((m) => m.conversationId === selectedConversation.id),
    [messages, selectedConversation.id]
  );

  function handleSend() {
    const text = draft.trim();
    if (!text) return;
    if (editingMsg) {
      setMessages((prev) => prev.map((m) => (m.id === editingMsg.id ? { ...m, text, edited: true } : m)));
      onEmitPacket('CHAT_MESSAGE', { action: 'edit', messageId: editingMsg.id, text });
      setEditingMsg(null);
      setDraft('');
      return;
    }

    const now = new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
    const groupObj = selectedConversation.isGroup ? groups.find((g) => g.id === selectedConversation.id) : undefined;
    const unreachable = groupObj ? groupObj.memberNames.length - 1 - groupObj.connectedNames.length : 0;

    const newMsg: PreviewMessage = {
      id: `m-${Date.now()}`,
      conversationId: selectedConversation.id,
      isGroup: selectedConversation.isGroup,
      senderName: 'You',
      text,
      replyPreview: replyTo?.text.slice(0, 48),
      status: btEnabled ? 'delivered' : 'queued',
      time: now,
      outgoing: true,
      unreachableCount: unreachable > 0 ? unreachable : undefined,
      hopCount: selectedConversation.isGroup ? 0 : undefined,
    };

    setMessages((prev) => [...prev, newMsg]);
    setDraft('');
    setReplyTo(null);
    onEmitPacket(
      selectedConversation.isGroup ? 'GROUP_FORWARD' : 'CHAT_MESSAGE',
      {
        messageId: newMsg.id,
        conversationId: selectedConversation.id,
        text,
        replyTo: replyTo?.id ?? null,
        maxHops: selectedConversation.isGroup ? 3 : 0,
      },
      true
    );
  }

  function handleToggleReaction(msgId: string, emoji: string) {
    setMessages((prev) =>
      prev.map((m) => {
        if (m.id !== msgId) return m;
        const curr = m.reactions ?? [];
        const next = curr.includes(emoji) ? curr.filter((e) => e !== emoji) : [...curr, emoji];
        return { ...m, reactions: next };
      })
    );
    onEmitPacket('REACTION', { messageId: msgId, emoji });
    setSelectedMsgId(null);
  }

  function handleStopVoice() {
    setIsRecording(false);
    const dur = `0:${String(Math.max(1, recordSeconds)).padStart(2, '0')}`;
    const newMsg: PreviewMessage = {
      id: `v-${Date.now()}`,
      conversationId: selectedConversation.id,
      senderName: 'You',
      text: '',
      voiceDuration: dur,
      status: 'sent',
      time: new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }),
      outgoing: true,
    };
    setMessages((prev) => [...prev, newMsg]);
    setRecordSeconds(0);
    onEmitPacket('FILE_META', { type: 'voice_m4a', duration: dur, chunkSize: 16384 });
  }

  function handleConnectPeer(peerId: string) {
    setPeers((prev) =>
      prev.map((p) => (p.id === peerId ? { ...p, connected: !p.connected, paired: true } : p))
    );
    const target = peers.find((p) => p.id === peerId);
    onEmitPacket('HANDSHAKE_INIT', {
      peerId: target?.id,
      kex: 'ECDH-P256',
      cipher: 'AES-256-GCM',
      handoff: 'BLE -> RFCOMM',
    }, false);
  }

  function handleValidateQr(rawText?: string) {
    const raw = (rawText ?? scanInput).trim();
    if (!raw.startsWith('nearx://pair/v1/')) {
      setScanStatus({ ok: false, msg: 'Invalid QR format. Must start with nearx://pair/v1/.' });
      return;
    }
    try {
      const parsed = JSON.parse(raw.slice('nearx://pair/v1/'.length));
      if (parsed.expiresAtMs && Date.now() > parsed.expiresAtMs) {
        setScanStatus({ ok: false, msg: 'Pairing token has expired. Regenerate a fresh code.' });
        return;
      }
      if (consumedTokensRef.current.has(parsed.token)) {
        setScanStatus({ ok: false, msg: 'Token already consumed — replay attack blocked.' });
        return;
      }
      consumedTokensRef.current.add(parsed.token);
      setScanStatus({
        ok: true,
        msg: `Verified token for ${parsed.displayName || 'Peer'} (${parsed.publicKeyFingerprint || 'P-256'}). Ready to connect RFCOMM.`,
      });
      onEmitPacket('HANDSHAKE_ACK', { peerId: parsed.peerId, tokenVerified: true });
    } catch {
      setScanStatus({ ok: false, msg: 'Corrupted pairing JSON payload.' });
    }
  }

  return (
    <div className="relative mx-auto w-full max-w-[390px] rounded-[42px] border-[8px] border-neutral-800 dark:border-neutral-900 bg-neutral-100 dark:bg-black shadow-2xl overflow-hidden flex flex-col h-[740px]">
      {/* Top Android Status Bar */}
      <div className="flex items-center justify-between px-6 pt-3 pb-2 text-[11px] font-medium text-neutral-700 dark:text-neutral-300 bg-white dark:bg-black shrink-0 select-none">
        <span className="tabular-nums">09:52</span>
        <div className="w-20 h-4 rounded-full bg-neutral-900 dark:bg-neutral-900" />
        <div className="flex items-center gap-1.5">
          <WifiOff className="w-3 h-3 opacity-70" aria-label="Offline" />
          <Bluetooth className={`w-3 h-3 ${btEnabled ? 'nx-accent-text' : 'opacity-40'}`} />
          <span className="tabular-nums">94%</span>
        </div>
      </div>

      {/* Screen Content */}
      <div className="flex-1 overflow-hidden flex flex-col bg-[#F7F8FA] dark:bg-black text-neutral-900 dark:text-neutral-100 relative">
        {activeScreen === 'onboarding' && (
          <div className="flex-1 flex flex-col justify-between p-6 overflow-y-auto nx-scroll">
            <div className="space-y-4 pt-4">
              <div className="w-12 h-12 rounded-2xl nx-accent-soft flex items-center justify-center">
                <WifiOff className="w-6 h-6" />
              </div>
              <h2 className="text-2xl font-bold font-display tracking-tight">Welcome to NearX</h2>
              <p className="text-sm text-neutral-600 dark:text-neutral-400 leading-relaxed">
                Offline peer-to-peer messaging over Bluetooth. No internet, Wi-Fi, mobile data, or cloud accounts.
              </p>
              <div className="space-y-3 pt-2">
                <label className="block text-xs font-medium text-neutral-500">
                  Display Name
                  <input
                    value={username}
                    onChange={(e) => setUsername(e.target.value)}
                    className="mt-1 w-full px-3.5 py-2.5 rounded-xl bg-white dark:bg-[#0E1014] border border-neutral-200 dark:border-neutral-800 text-sm outline-none focus:border-[var(--nx-accent)]"
                  />
                </label>
                <label className="block text-xs font-medium text-neutral-500">
                  About / Status
                  <input
                    value={about}
                    onChange={(e) => setAbout(e.target.value)}
                    className="mt-1 w-full px-3.5 py-2.5 rounded-xl bg-white dark:bg-[#0E1014] border border-neutral-200 dark:border-neutral-800 text-sm outline-none focus:border-[var(--nx-accent)]"
                  />
                </label>
              </div>
              <div className="p-4 rounded-2xl bg-white dark:bg-[#0E1014] border border-neutral-200 dark:border-neutral-800 space-y-2 text-xs text-neutral-600 dark:text-neutral-400">
                <p className="font-semibold text-neutral-900 dark:text-neutral-100">Dual-Protocol Architecture</p>
                <p>BLE discovery advertises a compact UUID hint with low power draw.</p>
                <p>Classic RFCOMM sockets carry encrypted chat and 16 KiB file chunks.</p>
              </div>
            </div>
            <button
              onClick={() => onScreenChange('permissions')}
              className="w-full py-3 rounded-xl text-sm font-semibold nx-accent-bg transition-colors cursor-pointer"
            >
              Create Local Identity
            </button>
          </div>
        )}

        {activeScreen === 'permissions' && (
          <div className="flex-1 flex flex-col justify-between p-6 overflow-y-auto nx-scroll">
            <div className="space-y-4 pt-4">
              <div className="w-12 h-12 rounded-2xl nx-accent-soft flex items-center justify-center">
                <Bluetooth className="w-6 h-6" />
              </div>
              <h2 className="text-2xl font-bold font-display tracking-tight">Nearby Device Access</h2>
              <p className="text-sm text-neutral-600 dark:text-neutral-400 leading-relaxed">
                NearX never silently turns on Bluetooth. Grant runtime permissions explicitly for discovery and RFCOMM transport.
              </p>
              <div className="space-y-2.5">
                {[
                  { title: 'BLUETOOTH_SCAN / ADVERTISE', desc: 'Android 12+ nearby BLE discovery (neverForLocation)' },
                  { title: 'BLUETOOTH_CONNECT', desc: 'Opens authenticated RFCOMM data sockets' },
                  { title: 'CAMERA / RECORD_AUDIO', desc: 'Optional — requested only when scanning QR or recording voice' },
                ].map((item) => (
                  <div
                    key={item.title}
                    className="p-3.5 rounded-xl bg-white dark:bg-[#0E1014] border border-neutral-200 dark:border-neutral-800"
                  >
                    <p className="text-xs font-semibold font-mono">{item.title}</p>
                    <p className="text-xs text-neutral-500 mt-0.5">{item.desc}</p>
                  </div>
                ))}
              </div>
            </div>
            <div className="space-y-2.5">
              <button
                onClick={() => {
                  setBtEnabled(true);
                  onScreenChange('home');
                }}
                className="w-full py-3 rounded-xl text-sm font-semibold nx-accent-bg cursor-pointer"
              >
                Grant &amp; Continue to NearX
              </button>
              <button
                onClick={() => setBtEnabled((b) => !b)}
                className="w-full py-2.5 rounded-xl text-xs font-medium border border-neutral-300 dark:border-neutral-800 hover:bg-neutral-200/50 dark:hover:bg-neutral-900 cursor-pointer"
              >
                Bluetooth Hardware: {btEnabled ? 'Enabled' : 'Disabled'}
              </button>
            </div>
          </div>
        )}

        {activeScreen === 'home' && (
          <>
            {/* Top App Bar */}
            <div className="flex items-center justify-between px-4 py-3 bg-white dark:bg-black border-b border-neutral-200/80 dark:border-neutral-900 shrink-0">
              <div>
                <div className="text-lg font-bold font-display tracking-tight leading-none">NearX</div>
                <div className="text-[11px] text-neutral-500 mt-0.5 tabular-nums">
                  {btEnabled ? `${connectedCount} connected · Offline` : 'Bluetooth off'}
                </div>
              </div>
              <div className="flex items-center gap-1">
                <button
                  onClick={() => onScreenChange('qr_scan')}
                  aria-label="Scan QR"
                  className="p-2 rounded-lg hover:bg-neutral-100 dark:hover:bg-neutral-900 cursor-pointer"
                >
                  <ScanLine className="w-4 h-4" />
                </button>
                <button
                  onClick={() => onScreenChange('profile')}
                  aria-label="Profile"
                  className="p-2 rounded-lg hover:bg-neutral-100 dark:hover:bg-neutral-900 cursor-pointer"
                >
                  <User className="w-4 h-4" />
                </button>
                <button
                  onClick={() => onScreenChange('settings')}
                  aria-label="Settings"
                  className="p-2 rounded-lg hover:bg-neutral-100 dark:hover:bg-neutral-900 cursor-pointer"
                >
                  <Settings className="w-4 h-4" />
                </button>
              </div>
            </div>

            {/* Body by tab */}
            <div className="flex-1 overflow-y-auto nx-scroll">
              {homeTab === 'chats' && (
                <div className="p-3 space-y-2">
                  <div className="relative">
                    <Search className="w-3.5 h-3.5 absolute left-3 top-1/2 -translate-y-1/2 text-neutral-400" />
                    <input
                      value={searchQuery}
                      onChange={(e) => setSearchQuery(e.target.value)}
                      placeholder="Search local chats"
                      className="w-full pl-9 pr-3 py-2 rounded-xl bg-white dark:bg-[#0E1014] border border-neutral-200 dark:border-neutral-800 text-xs outline-none"
                    />
                  </div>
                  <div className="divide-y divide-neutral-200/70 dark:divide-neutral-900">
                    {filteredConversations.map((c) => (
                      <button
                        key={c.id}
                        onClick={() => {
                          setSelectedConversation({ id: c.id, title: c.title, isGroup: c.isGroup });
                          onScreenChange('chat');
                        }}
                        className="w-full flex items-center gap-3 py-3 px-1.5 text-left hover:bg-neutral-200/40 dark:hover:bg-neutral-900/60 rounded-xl transition-colors cursor-pointer"
                      >
                        <div className="relative w-11 h-11 rounded-full overflow-hidden shrink-0 bg-neutral-200 dark:bg-neutral-800 flex items-center justify-center text-xs font-semibold">
                          {c.avatar ? (
                            <img src={c.avatar} alt={c.title} className="w-full h-full object-cover" referrerPolicy="no-referrer" />
                          ) : (
                            <span>{c.initials}</span>
                          )}
                        </div>
                        <div className="flex-1 min-w-0">
                          <div className="flex items-center justify-between gap-2">
                            <span className="text-sm font-semibold truncate">{c.title}</span>
                            <span className="text-[11px] text-neutral-500 tabular-nums shrink-0">{c.time}</span>
                          </div>
                          <div className="text-xs text-neutral-500 truncate mt-0.5">
                            {c.connected ? 'Connected' : 'Offline'} · {c.preview}
                          </div>
                        </div>
                      </button>
                    ))}
                  </div>
                </div>
              )}

              {homeTab === 'nearby' && (
                <div className="p-3 space-y-3">
                  <div className="p-4 rounded-2xl bg-white dark:bg-[#0E1014] border border-neutral-200 dark:border-neutral-800 space-y-2.5">
                    <div className="flex items-center justify-between">
                      <span className="text-sm font-semibold">BLE Discovery</span>
                      <span className="text-[11px] text-neutral-500">
                        {isScanning ? 'Scanning...' : 'Idle'}
                      </span>
                    </div>
                    <p className="text-xs text-neutral-500 leading-relaxed">
                      BLE scans find nearby NearX beacons. Connecting hands off to Bluetooth Classic RFCOMM for reliable encrypted data.
                    </p>
                    <div className="flex items-center gap-2">
                      <button
                        onClick={() => {
                          setIsScanning((s) => !s);
                          onEmitPacket('HEARTBEAT', { action: isScanning ? 'stop_ble_scan' : 'start_ble_scan' }, false);
                        }}
                        className="flex-1 py-2 px-3 rounded-xl text-xs font-semibold nx-accent-bg cursor-pointer"
                      >
                        {isScanning ? 'Stop Scan' : 'Scan Nearby'}
                      </button>
                      <button
                        onClick={() => onScreenChange('qr_generate')}
                        className="py-2 px-3 rounded-xl text-xs font-medium border border-neutral-200 dark:border-neutral-800 flex items-center gap-1.5 cursor-pointer"
                      >
                        <QrCode className="w-3.5 h-3.5" />
                        My QR
                      </button>
                    </div>
                  </div>

                  <div className="space-y-2">
                    {peers.map((p) => (
                      <div
                        key={p.id}
                        className="p-3 rounded-xl bg-white dark:bg-[#0E1014] border border-neutral-200 dark:border-neutral-800 flex items-center gap-3"
                      >
                        <div className="w-9 h-9 rounded-full bg-neutral-200 dark:bg-neutral-800 overflow-hidden flex items-center justify-center text-xs font-semibold shrink-0">
                          {p.avatar ? (
                            <img src={p.avatar} alt={p.name} className="w-full h-full object-cover" referrerPolicy="no-referrer" />
                          ) : (
                            p.initials
                          )}
                        </div>
                        <div className="flex-1 min-w-0">
                          <div className="text-xs font-semibold truncate">{p.name}</div>
                          <div className="text-[11px] text-neutral-500 tabular-nums truncate">
                            {p.source} {p.rssi !== null ? `· ${p.rssi} dBm` : '· Out of range'}
                          </div>
                        </div>
                        <button
                          onClick={() => handleConnectPeer(p.id)}
                          className={`px-3 py-1.5 rounded-lg text-[11px] font-semibold cursor-pointer ${
                            p.connected
                              ? 'border border-neutral-300 dark:border-neutral-700 text-neutral-700 dark:text-neutral-300'
                              : 'nx-accent-bg'
                          }`}
                        >
                          {p.connected ? 'Disconnect' : 'Connect'}
                        </button>
                      </div>
                    ))}
                  </div>
                </div>
              )}

              {homeTab === 'groups' && (
                <div className="p-3 space-y-3">
                  <div className="flex items-center justify-between px-1">
                    <span className="text-xs font-medium text-neutral-500">Multi-Hop Groups</span>
                    <button
                      onClick={() => {
                        const id = `grp_${Date.now()}`;
                        setGroups((prev) => [
                          ...prev,
                          {
                            id,
                            name: `Field Team ${prev.length + 1}`,
                            description: 'Local P2P forwarding',
                            memberNames: ['You', 'Maya Patel', 'Arjun Nair'],
                            connectedNames: ['Maya Patel', 'Arjun Nair'],
                            maxHops: 3,
                          },
                        ]);
                      }}
                      className="text-xs font-semibold nx-accent-text flex items-center gap-1 cursor-pointer"
                    >
                      <Plus className="w-3.5 h-3.5" /> New Group
                    </button>
                  </div>
                  {groups.map((g) => (
                    <button
                      key={g.id}
                      onClick={() => {
                        setSelectedConversation({ id: g.id, title: g.name, isGroup: true });
                        onScreenChange('chat');
                      }}
                      className="w-full text-left p-4 rounded-2xl bg-white dark:bg-[#0E1014] border border-neutral-200 dark:border-neutral-800 space-y-1.5 cursor-pointer"
                    >
                      <div className="flex items-center justify-between">
                        <span className="text-sm font-semibold">{g.name}</span>
                        <span className="text-[11px] text-neutral-500 tabular-nums">Max {g.maxHops} hops</span>
                      </div>
                      <p className="text-xs text-neutral-500">{g.description}</p>
                      <p className="text-[11px] text-neutral-500 pt-1">
                        {g.connectedNames.length} reachable · {g.memberNames.length - 1 - g.connectedNames.length} unreachable (queued locally)
                      </p>
                    </button>
                  ))}
                </div>
              )}

              {homeTab === 'transfers' && (
                <div className="p-3 space-y-2.5">
                  <div className="flex items-center justify-between px-1">
                    <span className="text-xs font-medium text-neutral-500">Chunked RFCOMM Queue</span>
                    <button
                      onClick={() => {
                        const tx: PreviewTransfer = {
                          id: `tx-${Date.now()}`,
                          fileName: 'waypoints_notes.gpx',
                          peerName: 'Maya Patel',
                          direction: 'Outgoing',
                          totalBytes: 1_240_000,
                          transferredBytes: 82_000,
                          chunkSize: 16_384,
                          state: 'in_progress',
                          speedKbps: 158,
                          sha256Short: '7a19...3f20',
                        };
                        setTransfers((prev) => [tx, ...prev]);
                        onEmitPacket('FILE_META', { fileName: tx.fileName, totalBytes: tx.totalBytes, chunkSize: 16384 });
                      }}
                      className="text-xs font-semibold nx-accent-text cursor-pointer"
                    >
                      + Test Transfer
                    </button>
                  </div>
                  {transfers.map((tx) => {
                    const pct = Math.round((tx.transferredBytes / tx.totalBytes) * 100);
                    return (
                      <div
                        key={tx.id}
                        className="p-3.5 rounded-xl bg-white dark:bg-[#0E1014] border border-neutral-200 dark:border-neutral-800 space-y-2"
                      >
                        <div className="flex items-center justify-between gap-2">
                          <div className="flex items-center gap-2 min-w-0">
                            <FileText className="w-4 h-4 text-neutral-400 shrink-0" />
                            <span className="text-xs font-semibold truncate">{tx.fileName}</span>
                          </div>
                          <span className="text-[11px] font-mono tabular-nums text-neutral-500">{pct}%</span>
                        </div>
                        <div className="h-1.5 w-full rounded-full bg-neutral-200 dark:bg-neutral-800 overflow-hidden">
                          <div className="h-full nx-accent-bg transition-all" style={{ width: `${pct}%` }} />
                        </div>
                        <div className="flex items-center justify-between text-[11px] text-neutral-500 tabular-nums">
                          <span>
                            {tx.direction} · {tx.state === 'completed' ? 'SHA-256 verified' : `${tx.speedKbps} KB/s`}
                          </span>
                          {tx.state !== 'completed' && (
                            <button
                              onClick={() =>
                                setTransfers((prev) =>
                                  prev.map((item) =>
                                    item.id === tx.id
                                      ? {
                                          ...item,
                                          state: item.state === 'in_progress' ? 'paused' : 'in_progress',
                                          speedKbps: item.state === 'in_progress' ? 0 : 162,
                                        }
                                      : item
                                  )
                                )
                              }
                              className="font-semibold nx-accent-text cursor-pointer"
                            >
                              {tx.state === 'in_progress' ? 'Pause' : 'Resume'}
                            </button>
                          )}
                        </div>
                      </div>
                    );
                  })}
                </div>
              )}
            </div>

            {/* Bottom Navigation */}
            <div className="grid grid-cols-4 border-t border-neutral-200 dark:border-neutral-900 bg-white dark:bg-black py-2 shrink-0">
              {(
                [
                  { id: 'chats', label: 'Chats', Icon: MessageSquare },
                  { id: 'nearby', label: 'Nearby', Icon: Bluetooth },
                  { id: 'groups', label: 'Groups', Icon: Users },
                  { id: 'transfers', label: 'Transfers', Icon: ArrowUpDown },
                ] as const
              ).map(({ id, label, Icon }) => {
                const active = homeTab === id;
                return (
                  <button
                    key={id}
                    onClick={() => setHomeTab(id)}
                    className={`flex flex-col items-center justify-center gap-0.5 py-1 text-[10px] font-medium cursor-pointer ${
                      active ? 'nx-accent-text' : 'text-neutral-500'
                    }`}
                  >
                    <Icon className="w-[18px] h-[18px]" />
                    <span>{label}</span>
                  </button>
                );
              })}
            </div>
          </>
        )}

        {activeScreen === 'chat' && (
          <>
            <div className="flex items-center gap-2 px-2 py-2.5 bg-white dark:bg-black border-b border-neutral-200 dark:border-neutral-900 shrink-0">
              <button
                onClick={() => onScreenChange('home')}
                aria-label="Back"
                className="p-2 rounded-lg hover:bg-neutral-100 dark:hover:bg-neutral-900 cursor-pointer"
              >
                <ArrowLeft className="w-4 h-4" />
              </button>
              <div className="flex-1 min-w-0">
                <div className="text-sm font-semibold truncate">{selectedConversation.title}</div>
                <div className="text-[11px] text-neutral-500 truncate flex items-center gap-1">
                  <Lock className="w-2.5 h-2.5" />
                  {selectedConversation.isGroup ? 'Multi-hop RFCOMM · max 3 hops' : 'RFCOMM · AES-256-GCM'}
                </div>
              </div>
              <button
                onClick={() => {
                  setMessages((prev) => prev.filter((m) => m.conversationId !== selectedConversation.id));
                }}
                aria-label="Clear chat"
                className="p-2 rounded-lg text-neutral-500 hover:bg-neutral-100 dark:hover:bg-neutral-900 cursor-pointer"
              >
                <Trash2 className="w-4 h-4" />
              </button>
            </div>

            <div className="flex-1 overflow-y-auto nx-scroll p-3 space-y-2.5">
              {activeThreadMessages.map((m) => (
                <div key={m.id} className={`flex flex-col ${m.outgoing ? 'items-end' : 'items-start'}`}>
                  <div
                    onClick={() => setSelectedMsgId(selectedMsgId === m.id ? null : m.id)}
                    className={`max-w-[82%] rounded-2xl px-3.5 py-2 text-xs leading-relaxed cursor-pointer ${
                      m.outgoing
                        ? 'nx-accent-bg'
                        : 'bg-white dark:bg-[#14171E] border border-neutral-200 dark:border-neutral-800 text-neutral-900 dark:text-neutral-100'
                    }`}
                  >
                    {m.isGroup && !m.outgoing && (
                      <div className="text-[10px] font-semibold nx-accent-text mb-0.5">{m.senderName}</div>
                    )}
                    {m.replyPreview && (
                      <div className="mb-1.5 px-2 py-1 rounded-lg bg-black/15 text-[10px] truncate">
                        {m.replyPreview}
                      </div>
                    )}
                    {m.image && (
                      <img
                        src={m.image}
                        alt="Shared ridge"
                        onClick={(e) => {
                          e.stopPropagation();
                          setLightboxImg(m.image!);
                        }}
                        className="w-full rounded-xl mb-1.5 object-cover max-h-36"
                        referrerPolicy="no-referrer"
                      />
                    )}
                    {m.voiceDuration ? (
                      <div className="flex items-center gap-2 py-0.5">
                        <button
                          onClick={(e) => {
                            e.stopPropagation();
                            setPlayingVoiceId(playingVoiceId === m.id ? null : m.id);
                          }}
                          className="w-7 h-7 rounded-full bg-black/15 flex items-center justify-center cursor-pointer"
                        >
                          {playingVoiceId === m.id ? <Pause className="w-3.5 h-3.5" /> : <Play className="w-3.5 h-3.5" />}
                        </button>
                        <div className="w-24 h-1.5 rounded-full bg-black/15 overflow-hidden">
                          <div className={`h-full bg-current ${playingVoiceId === m.id ? 'w-2/3' : 'w-1/4'} transition-all`} />
                        </div>
                        <span className="text-[10px] tabular-nums">{m.voiceDuration}</span>
                      </div>
                    ) : (
                      <span>{m.deleted ? 'Message deleted' : m.text}</span>
                    )}

                    <div className={`mt-1 flex items-center justify-end gap-1 text-[10px] ${m.outgoing ? 'opacity-80' : 'text-neutral-500'}`}>
                      {m.edited && <span>edited</span>}
                      {m.hopCount !== undefined && <span>hop {m.hopCount}</span>}
                      <span className="tabular-nums">{m.time}</span>
                      {m.outgoing &&
                        (m.status === 'read' || m.status === 'delivered' ? (
                          <CheckCheck className="w-3 h-3" />
                        ) : (
                          <Check className="w-3 h-3" />
                        ))}
                    </div>
                  </div>

                  {m.unreachableCount ? (
                    <div className="text-[10px] text-amber-600 dark:text-amber-400 mt-0.5 px-1">
                      {m.unreachableCount} member unreachable — queued locally
                    </div>
                  ) : null}

                  {m.reactions && m.reactions.length > 0 && (
                    <div className="flex gap-1 mt-0.5 px-1 text-xs">{m.reactions.join(' ')}</div>
                  )}

                  {selectedMsgId === m.id && !m.deleted && (
                    <div className="mt-1 flex items-center gap-1 bg-white dark:bg-[#14171E] border border-neutral-200 dark:border-neutral-800 rounded-xl px-2 py-1 shadow-sm">
                      {QUICK_REACTIONS.map((emoji) => (
                        <button
                          key={emoji}
                          onClick={() => handleToggleReaction(m.id, emoji)}
                          className="text-sm px-1 hover:scale-110 transition-transform cursor-pointer"
                        >
                          {emoji}
                        </button>
                      ))}
                      <button
                        onClick={() => {
                          setReplyTo(m);
                          setSelectedMsgId(null);
                        }}
                        aria-label="Reply"
                        className="p-1 text-neutral-500 hover:text-neutral-900 dark:hover:text-white cursor-pointer"
                      >
                        <Reply className="w-3.5 h-3.5" />
                      </button>
                      {m.outgoing && m.text && (
                        <button
                          onClick={() => {
                            setEditingMsg(m);
                            setDraft(m.text);
                            setSelectedMsgId(null);
                          }}
                          aria-label="Edit"
                          className="p-1 text-neutral-500 cursor-pointer"
                        >
                          <Edit3 className="w-3.5 h-3.5" />
                        </button>
                      )}
                      {m.text && (
                        <button
                          onClick={() => {
                            navigator.clipboard?.writeText(m.text);
                            setSelectedMsgId(null);
                          }}
                          aria-label="Copy"
                          className="p-1 text-neutral-500 cursor-pointer"
                        >
                          <Copy className="w-3.5 h-3.5" />
                        </button>
                      )}
                      <button
                        onClick={() => {
                          setMessages((prev) => prev.map((x) => (x.id === m.id ? { ...x, deleted: true, text: '' } : x)));
                          setSelectedMsgId(null);
                        }}
                        aria-label="Delete"
                        className="p-1 text-rose-500 cursor-pointer"
                      >
                        <Trash2 className="w-3.5 h-3.5" />
                      </button>
                    </div>
                  )}
                </div>
              ))}
              <div ref={chatEndRef} />
            </div>

            {(replyTo || editingMsg) && (
              <div className="px-3 py-1.5 bg-neutral-200/70 dark:bg-[#14171E] flex items-center justify-between text-[11px]">
                <span className="truncate">
                  {editingMsg ? 'Editing message' : `Replying to: ${replyTo?.text}`}
                </span>
                <button
                  onClick={() => {
                    setReplyTo(null);
                    setEditingMsg(null);
                  }}
                  className="p-1 cursor-pointer"
                >
                  <X className="w-3 h-3" />
                </button>
              </div>
            )}

            {/* Composer */}
            <div className="p-2.5 bg-white dark:bg-black border-t border-neutral-200 dark:border-neutral-900 flex items-center gap-1.5 shrink-0">
              <button
                onClick={() => {
                  const tx: PreviewTransfer = {
                    id: `tx-${Date.now()}`,
                    fileName: 'field_photo.jpg',
                    peerName: selectedConversation.title,
                    direction: 'Outgoing',
                    totalBytes: 1_560_000,
                    transferredBytes: 160_000,
                    chunkSize: 16_384,
                    state: 'in_progress',
                    speedKbps: 172,
                    sha256Short: 'b29c...81e4',
                  };
                  setTransfers((prev) => [tx, ...prev]);
                  onEmitPacket('FILE_META', { fileName: tx.fileName, bytes: tx.totalBytes, chunkSize: 16384 });
                  setHomeTab('transfers');
                  onScreenChange('home');
                }}
                aria-label="Attach image"
                className="p-2 rounded-lg text-neutral-500 hover:bg-neutral-100 dark:hover:bg-neutral-900 cursor-pointer"
              >
                <ImageIcon className="w-4 h-4" />
              </button>
              <input
                value={draft}
                onChange={(e) => setDraft(e.target.value)}
                onKeyDown={(e) => {
                  if (e.key === 'Enter') handleSend();
                }}
                placeholder={isRecording ? `Recording 0:${String(recordSeconds).padStart(2, '0')}...` : 'Message over Bluetooth'}
                className="flex-1 min-w-0 px-3 py-2 rounded-full bg-neutral-100 dark:bg-[#14171E] text-xs outline-none"
              />
              {draft.trim() ? (
                <button
                  onClick={handleSend}
                  aria-label="Send message"
                  className="p-2 rounded-full nx-accent-bg cursor-pointer"
                >
                  <Send className="w-4 h-4" />
                </button>
              ) : isRecording ? (
                <button
                  onClick={handleStopVoice}
                  aria-label="Stop recording"
                  className="p-2 rounded-full bg-rose-600 text-white cursor-pointer"
                >
                  <Square className="w-3.5 h-3.5 fill-current" />
                </button>
              ) : (
                <button
                  onClick={() => {
                    setRecordSeconds(0);
                    setIsRecording(true);
                  }}
                  aria-label="Record voice note"
                  className="p-2 rounded-full text-neutral-600 dark:text-neutral-300 hover:bg-neutral-100 dark:hover:bg-neutral-900 cursor-pointer"
                >
                  <Mic className="w-4 h-4" />
                </button>
              )}
            </div>
          </>
        )}

        {activeScreen === 'qr_generate' && (
          <div className="flex-1 flex flex-col">
            <div className="flex items-center gap-2 px-2 py-2.5 bg-white dark:bg-black border-b border-neutral-200 dark:border-neutral-900">
              <button onClick={() => onScreenChange('home')} className="p-2 rounded-lg cursor-pointer">
                <ArrowLeft className="w-4 h-4" />
              </button>
              <span className="text-sm font-semibold">Pair with QR Code</span>
            </div>
            <div className="flex-1 flex flex-col items-center justify-center p-6 text-center space-y-4">
              <p className="text-xs text-neutral-500 leading-relaxed">
                Public identity fingerprint + ephemeral single-use token only. No private keys are ever embedded.
              </p>
              <div className="p-4 rounded-2xl bg-white shadow-sm border border-neutral-200">
                {qrDataUrl && <img src={qrDataUrl} alt="NearX QR code" className="w-48 h-48" />}
              </div>
              <div className="text-xs font-mono tabular-nums text-neutral-500">
                Expires in {qrSecondsLeft}s · {username}
              </div>
              <button
                onClick={() => setQrSeed((s) => s + 1)}
                className="w-full py-2.5 rounded-xl text-xs font-semibold nx-accent-bg flex items-center justify-center gap-1.5 cursor-pointer"
              >
                <RefreshCw className="w-3.5 h-3.5" /> Regenerate Token
              </button>
              <button
                onClick={() => {
                  setScanInput(activeQrPayload.uri);
                  onScreenChange('qr_scan');
                }}
                className="w-full py-2.5 rounded-xl text-xs font-medium border border-neutral-300 dark:border-neutral-800 cursor-pointer"
              >
                Test in Scanner Validator
              </button>
            </div>
          </div>
        )}

        {activeScreen === 'qr_scan' && (
          <div className="flex-1 flex flex-col">
            <div className="flex items-center gap-2 px-2 py-2.5 bg-white dark:bg-black border-b border-neutral-200 dark:border-neutral-900">
              <button onClick={() => onScreenChange('home')} className="p-2 rounded-lg cursor-pointer">
                <ArrowLeft className="w-4 h-4" />
              </button>
              <span className="text-sm font-semibold">Validate Pairing QR</span>
            </div>
            <div className="p-4 space-y-3 overflow-y-auto nx-scroll">
              <div className="p-3 rounded-xl bg-white dark:bg-[#0E1014] border border-neutral-200 dark:border-neutral-800 text-xs text-neutral-500">
                CameraX + ZXing offline decoder runs on Android. Paste or click below to test single-use replay protection.
              </div>
              <textarea
                value={scanInput}
                onChange={(e) => setScanInput(e.target.value)}
                rows={5}
                placeholder="nearx://pair/v1/{...}"
                className="w-full p-3 rounded-xl bg-white dark:bg-[#0E1014] border border-neutral-200 dark:border-neutral-800 font-mono text-[11px] outline-none"
              />
              <button
                onClick={() => handleValidateQr()}
                className="w-full py-2.5 rounded-xl text-xs font-semibold nx-accent-bg cursor-pointer"
              >
                Validate Token (Try Twice to Test Replay Block)
              </button>
              <button
                onClick={() => {
                  setScanInput(activeQrPayload.uri);
                  handleValidateQr(activeQrPayload.uri);
                }}
                className="w-full py-2 rounded-xl text-xs font-medium border border-neutral-300 dark:border-neutral-800 cursor-pointer"
              >
                Load Fresh Token &amp; Validate
              </button>
              {scanStatus && (
                <div
                  className={`p-3 rounded-xl text-xs border ${
                    scanStatus.ok
                      ? 'bg-emerald-500/10 border-emerald-500/30 text-emerald-700 dark:text-emerald-300'
                      : 'bg-rose-500/10 border-rose-500/30 text-rose-700 dark:text-rose-300'
                  }`}
                >
                  {scanStatus.msg}
                </div>
              )}
            </div>
          </div>
        )}

        {activeScreen === 'profile' && (
          <div className="flex-1 flex flex-col">
            <div className="flex items-center gap-2 px-2 py-2.5 bg-white dark:bg-black border-b border-neutral-200 dark:border-neutral-900">
              <button onClick={() => onScreenChange('home')} className="p-2 rounded-lg cursor-pointer">
                <ArrowLeft className="w-4 h-4" />
              </button>
              <span className="text-sm font-semibold">Local Identity</span>
            </div>
            <div className="p-5 space-y-4 overflow-y-auto nx-scroll">
              <div className="flex items-center gap-3">
                <div className="w-14 h-14 rounded-full nx-accent-soft flex items-center justify-center font-bold text-lg">
                  {username.slice(0, 2).toUpperCase()}
                </div>
                <div>
                  <div className="font-semibold">{username}</div>
                  <div className="text-xs font-mono text-neutral-500">NX-LOCAL-01</div>
                </div>
              </div>
              <div className="p-3.5 rounded-xl bg-white dark:bg-[#0E1014] border border-neutral-200 dark:border-neutral-800 space-y-1">
                <div className="text-[11px] text-neutral-500 flex items-center gap-1">
                  <Shield className="w-3.5 h-3.5" /> Identity Fingerprint (ECDSA P-256)
                </div>
                <div className="text-xs font-mono tracking-wider tabular-nums">48291 10384 95820 71462</div>
              </div>
              <label className="block text-xs font-medium text-neutral-500">
                Username
                <input
                  value={username}
                  onChange={(e) => setUsername(e.target.value)}
                  className="mt-1 w-full px-3 py-2 rounded-xl bg-white dark:bg-[#0E1014] border border-neutral-200 dark:border-neutral-800 text-sm outline-none"
                />
              </label>
              <label className="block text-xs font-medium text-neutral-500">
                About
                <input
                  value={about}
                  onChange={(e) => setAbout(e.target.value)}
                  className="mt-1 w-full px-3 py-2 rounded-xl bg-white dark:bg-[#0E1014] border border-neutral-200 dark:border-neutral-800 text-sm outline-none"
                />
              </label>
              <button
                onClick={() => onScreenChange('qr_generate')}
                className="w-full py-2.5 rounded-xl text-xs font-semibold nx-accent-bg cursor-pointer"
              >
                Share QR Identity Code
              </button>
            </div>
          </div>
        )}

        {activeScreen === 'settings' && (
          <div className="flex-1 flex flex-col">
            <div className="flex items-center gap-2 px-2 py-2.5 bg-white dark:bg-black border-b border-neutral-200 dark:border-neutral-900">
              <button onClick={() => onScreenChange('home')} className="p-2 rounded-lg cursor-pointer">
                <ArrowLeft className="w-4 h-4" />
              </button>
              <span className="text-sm font-semibold">Settings</span>
            </div>
            <div className="p-4 space-y-4 overflow-y-auto nx-scroll text-xs">
              <div className="space-y-2">
                <div className="font-semibold">Theme</div>
                <div className="grid grid-cols-3 gap-1.5">
                  {(['dark', 'light', 'system'] as ThemeModeId[]).map((m) => (
                    <button
                      key={m}
                      onClick={() => onThemeChange(m)}
                      className={`py-2 rounded-lg font-medium border cursor-pointer capitalize ${
                        themeMode === m ? 'nx-accent-bg border-transparent' : 'border-neutral-200 dark:border-neutral-800'
                      }`}
                    >
                      {m === 'dark' ? 'AMOLED' : m}
                    </button>
                  ))}
                </div>
              </div>
              <div className="space-y-2">
                <div className="font-semibold">Accent Color</div>
                <div className="grid grid-cols-4 gap-1.5">
                  {(['violet', 'blue', 'teal', 'green'] as AccentId[]).map((a) => (
                    <button
                      key={a}
                      onClick={() => onAccentChange(a)}
                      className={`py-2 rounded-lg font-medium border cursor-pointer capitalize ${
                        accent === a ? 'nx-accent-bg border-transparent' : 'border-neutral-200 dark:border-neutral-800'
                      }`}
                    >
                      {a}
                    </button>
                  ))}
                </div>
              </div>
              <div className="space-y-2">
                <div className="font-semibold">Max File Size Limit ({maxFileMb} MB)</div>
                <div className="grid grid-cols-4 gap-1.5">
                  {[10, 25, 50, 100].map((mb) => (
                    <button
                      key={mb}
                      onClick={() => setMaxFileMb(mb)}
                      className={`py-1.5 rounded-lg border tabular-nums cursor-pointer ${
                        maxFileMb === mb ? 'nx-accent-bg border-transparent' : 'border-neutral-200 dark:border-neutral-800'
                      }`}
                    >
                      {mb}M
                    </button>
                  ))}
                </div>
              </div>
              <div className="p-3.5 rounded-xl bg-white dark:bg-[#0E1014] border border-neutral-200 dark:border-neutral-800 space-y-1">
                <div className="font-semibold flex items-center gap-1.5">
                  <Smartphone className="w-3.5 h-3.5" /> Bluetooth Diagnostics
                </div>
                <p className="text-neutral-500">Transport: Classic RFCOMM UUID 6f9619ff...</p>
                <p className="text-neutral-500">Discovery: BLE UUID 8a4d2c10...</p>
                <p className="text-neutral-500">INTERNET permission: Absent from Manifest</p>
              </div>
            </div>
          </div>
        )}

        {/* Image Lightbox */}
        {lightboxImg && (
          <div
            onClick={() => setLightboxImg(null)}
            className="absolute inset-0 bg-black/95 flex items-center justify-center p-4 z-50 cursor-pointer"
          >
            <img src={lightboxImg} alt="Preview" className="max-w-full max-h-full rounded-xl" />
          </div>
        )}
      </div>

      {/* Bottom Gesture Pill */}
      <div className="py-2 bg-white dark:bg-black flex justify-center shrink-0">
        <div className="w-28 h-1 rounded-full bg-neutral-300 dark:bg-neutral-800" />
      </div>
    </div>
  );
}
