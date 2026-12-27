import avatarArjun from '../assets/images/avatar_arjun_1798396124049.jpg';
import avatarMaya from '../assets/images/avatar_maya_1798396126739.jpg';
import chatTrailPhoto from '../assets/images/chat_trail_photo_1798396126878.jpg';

export type AccentId = 'violet' | 'blue' | 'teal' | 'green';
export type ThemeModeId = 'dark' | 'light' | 'system';

export interface PreviewPeer {
  id: string;
  name: string;
  about: string;
  deviceName: string;
  btAddress: string;
  avatar?: string;
  initials: string;
  safetyNumber: string;
  rssi: number | null;
  source: 'BLE Advertisement' | 'Classic Bonded' | 'QR Paired';
  connected: boolean;
  paired: boolean;
  blocked: boolean;
}

export interface PreviewMessage {
  id: string;
  conversationId: string;
  isGroup?: boolean;
  senderName: string;
  text: string;
  image?: string;
  voiceDuration?: string;
  fileName?: string;
  fileSize?: string;
  replyPreview?: string;
  reactions?: string[];
  status: 'queued' | 'sending' | 'sent' | 'delivered' | 'read';
  time: string;
  outgoing: boolean;
  edited?: boolean;
  deleted?: boolean;
  unreachableCount?: number;
  hopCount?: number;
}

export interface PreviewTransfer {
  id: string;
  fileName: string;
  peerName: string;
  direction: 'Incoming' | 'Outgoing';
  totalBytes: number;
  transferredBytes: number;
  chunkSize: number;
  state: 'in_progress' | 'paused' | 'verifying' | 'completed' | 'failed' | 'cancelled';
  speedKbps: number;
  sha256Short: string;
  error?: string;
}

export interface PreviewGroup {
  id: string;
  name: string;
  description: string;
  memberNames: string[];
  connectedNames: string[];
  maxHops: number;
}

export const INITIAL_PEERS: PreviewPeer[] = [
  {
    id: 'NX-7A2F4910C3',
    name: 'Maya Patel',
    about: 'Off-grid hiking crew',
    deviceName: 'Pixel 8 Pro',
    btAddress: 'A4:77:33:1B:9E:04',
    avatar: avatarMaya,
    initials: 'MP',
    safetyNumber: '48291 10384 95820 71462 39011 84722',
    rssi: -54,
    source: 'BLE Advertisement',
    connected: true,
    paired: true,
    blocked: false,
  },
  {
    id: 'NX-3E81B05D2A',
    name: 'Arjun Nair',
    about: 'Radio check · camp B',
    deviceName: 'Galaxy S24',
    btAddress: '7C:2A:D4:88:12:F1',
    avatar: avatarArjun,
    initials: 'AN',
    safetyNumber: '61904 28751 44109 80322 57284 19036',
    rssi: -68,
    source: 'Classic Bonded',
    connected: true,
    paired: true,
    blocked: false,
  },
  {
    id: 'NX-9C05E14F88',
    name: 'Elena Brooks',
    about: 'Out of range at north ridge',
    deviceName: 'OnePlus 12',
    btAddress: '50:9F:27:41:C8:6D',
    initials: 'EB',
    safetyNumber: '77412 90831 12650 43987 65210 31849',
    rssi: null,
    source: 'Classic Bonded',
    connected: false,
    paired: true,
    blocked: false,
  },
  {
    id: 'NX-5B12A99C70',
    name: 'Pixel 7a (Field Unit)',
    about: 'Nearby BLE beacon',
    deviceName: 'Pixel 7a',
    btAddress: 'D8:3A:DD:62:09:B3',
    initials: 'P7',
    safetyNumber: '29518 73041 58102 91403 66824 47510',
    rssi: -79,
    source: 'BLE Advertisement',
    connected: false,
    paired: false,
    blocked: false,
  },
];

export const INITIAL_GROUPS: PreviewGroup[] = [
  {
    id: 'grp_alpine_01',
    name: 'Alpine Ridge Crew',
    description: 'Local trail coordination · max 3 RFCOMM hops',
    memberNames: ['You', 'Maya Patel', 'Arjun Nair', 'Elena Brooks'],
    connectedNames: ['Maya Patel', 'Arjun Nair'],
    maxHops: 3,
  },
];

export const INITIAL_MESSAGES: PreviewMessage[] = [
  {
    id: 'm1',
    conversationId: 'NX-7A2F4910C3',
    senderName: 'Maya Patel',
    text: 'Both phones in airplane mode, Bluetooth Classic link locked in cleanly.',
    status: 'read',
    time: '09:42',
    outgoing: false,
  },
  {
    id: 'm2',
    conversationId: 'NX-7A2F4910C3',
    senderName: 'You',
    text: 'Safety numbers match on my end. Sending the ridge overlook shot via RFCOMM chunks.',
    replyPreview: 'Both phones in airplane mode...',
    status: 'read',
    time: '09:43',
    outgoing: true,
  },
  {
    id: 'm3',
    conversationId: 'NX-7A2F4910C3',
    senderName: 'You',
    text: 'Morning ridge view — clear route past mile marker 4.',
    image: chatTrailPhoto,
    reactions: ['👍', '🏔️'],
    status: 'delivered',
    time: '09:44',
    outgoing: true,
  },
  {
    id: 'm4',
    conversationId: 'NX-7A2F4910C3',
    senderName: 'Maya Patel',
    text: '',
    voiceDuration: '0:14',
    status: 'read',
    time: '09:46',
    outgoing: false,
  },
  {
    id: 'm5',
    conversationId: 'NX-3E81B05D2A',
    senderName: 'Arjun Nair',
    text: 'Received the trail PDF. SHA-256 verified before marking complete.',
    status: 'read',
    time: '09:38',
    outgoing: false,
  },
  {
    id: 'gm1',
    conversationId: 'grp_alpine_01',
    isGroup: true,
    senderName: 'Maya Patel',
    text: 'Regroup at saddle pass before 16:00. Relaying through Arjun if needed.',
    hopCount: 1,
    unreachableCount: 1,
    status: 'delivered',
    time: '09:50',
    outgoing: false,
  },
];

export const INITIAL_TRANSFERS: PreviewTransfer[] = [
  {
    id: 'tx-101',
    fileName: 'alpine_topo_map_v3.pdf',
    peerName: 'Arjun Nair',
    direction: 'Outgoing',
    totalBytes: 4_820_000,
    transferredBytes: 3_133_000,
    chunkSize: 16_384,
    state: 'in_progress',
    speedKbps: 164,
    sha256Short: '8f3c...a91d',
  },
  {
    id: 'tx-102',
    fileName: 'ridge_overlook.jpg',
    peerName: 'Maya Patel',
    direction: 'Outgoing',
    totalBytes: 1_940_000,
    transferredBytes: 1_940_000,
    chunkSize: 16_384,
    state: 'completed',
    speedKbps: 188,
    sha256Short: '4d0e...21fb',
  },
  {
    id: 'tx-103',
    fileName: 'camp_briefing.m4a',
    peerName: 'Maya Patel',
    direction: 'Incoming',
    totalBytes: 620_000,
    transferredBytes: 310_000,
    chunkSize: 16_384,
    state: 'paused',
    speedKbps: 0,
    sha256Short: 'c91a...7e03',
  },
];
