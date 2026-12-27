/**
 * Exact TypeScript mirror of com.nearx.core.protocol.FrameCodec
 * for live binary frame inspection in the NearX web companion.
 */

export type PacketTypeName =
  | 'HANDSHAKE_INIT'
  | 'HANDSHAKE_ACK'
  | 'CHAT_MESSAGE'
  | 'MESSAGE_ACK'
  | 'TYPING'
  | 'REACTION'
  | 'GROUP_FORWARD'
  | 'FILE_META'
  | 'FILE_CHUNK'
  | 'FILE_COMPLETE'
  | 'HEARTBEAT';

export const PACKET_TYPE_CODES: Record<PacketTypeName, number> = {
  HANDSHAKE_INIT: 0x01,
  HANDSHAKE_ACK: 0x02,
  CHAT_MESSAGE: 0x10,
  MESSAGE_ACK: 0x11,
  TYPING: 0x13,
  REACTION: 0x14,
  GROUP_FORWARD: 0x20,
  FILE_META: 0x30,
  FILE_CHUNK: 0x31,
  FILE_COMPLETE: 0x33,
  HEARTBEAT: 0x40,
};

const CRC_TABLE = new Uint32Array(256);
for (let i = 0; i < 256; i++) {
  let c = i;
  for (let j = 0; j < 8; j++) {
    c = (c & 1) !== 0 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
  }
  CRC_TABLE[i] = c >>> 0;
}

export function crc32(bytes: Uint8Array): number {
  let crc = 0xffffffff;
  for (let i = 0; i < bytes.length; i++) {
    crc = CRC_TABLE[(crc ^ bytes[i]) & 0xff] ^ (crc >>> 8);
  }
  return (crc ^ 0xffffffff) >>> 0;
}

export interface EncodedFrameInfo {
  id: string;
  type: PacketTypeName;
  typeCodeHex: string;
  sequence: number;
  encrypted: boolean;
  payloadBytes: number;
  totalBytes: number;
  crc32Hex: string;
  headerHex: string;
  payloadPreview: string;
  timestamp: string;
  rawHex: string;
}

export function encodeNearXFrame(
  type: PacketTypeName,
  sequence: number,
  payloadObj: unknown,
  encrypted = true
): EncodedFrameInfo {
  const jsonStr = typeof payloadObj === 'string' ? payloadObj : JSON.stringify(payloadObj);
  const payload = new TextEncoder().encode(jsonStr);
  const headerSize = 17;
  const body = new Uint8Array(headerSize + payload.length);
  const view = new DataView(body.buffer);

  // Magic 'NX' (0x4E, 0x58)
  body[0] = 0x4e;
  body[1] = 0x58;
  // Version 1
  body[2] = 0x01;
  // Packet type code
  const typeCode = PACKET_TYPE_CODES[type];
  body[3] = typeCode;
  // Flags (bit 0 = encrypted)
  body[4] = encrypted ? 0x01 : 0x00;
  // Sequence UInt64 big-endian
  view.setUint32(5, 0, false);
  view.setUint32(9, sequence >>> 0, false);
  // Payload length UInt32 big-endian
  view.setUint32(13, payload.length >>> 0, false);
  // Payload bytes
  body.set(payload, headerSize);

  const checksum = crc32(body);
  const full = new Uint8Array(body.length + 4);
  full.set(body, 0);
  new DataView(full.buffer).setUint32(body.length, checksum >>> 0, false);

  const toHex = (arr: Uint8Array, limit = 64) =>
    Array.from(arr.slice(0, limit))
      .map((b) => b.toString(16).padStart(2, '0').toUpperCase())
      .join(' ') + (arr.length > limit ? ' ...' : '');

  return {
    id: `${type}-${sequence}-${Date.now()}`,
    type,
    typeCodeHex: `0x${typeCode.toString(16).padStart(2, '0').toUpperCase()}`,
    sequence,
    encrypted,
    payloadBytes: payload.length,
    totalBytes: full.length,
    crc32Hex: `0x${checksum.toString(16).padStart(8, '0').toUpperCase()}`,
    headerHex: toHex(full.slice(0, 17), 17),
    payloadPreview: jsonStr.slice(0, 180),
    timestamp: new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', second: '2-digit' }),
    rawHex: toHex(full, 72),
  };
}
