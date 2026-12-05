import dgram from "node:dgram";
import os from "node:os";
import { listLanIpv4Addresses } from "./tls.mjs";

const MDNS_ADDR = "224.0.0.251";
const MDNS_PORT = 5353;
const TYPE_A = 1;
const TYPE_PTR = 12;
const TYPE_TXT = 16;
const TYPE_SRV = 33;
const TYPE_ANY = 255;
const CLASS_IN = 1;

export function encodeDnsName(name) {
  const trimmed = name.replace(/\.$/, "");
  if (!trimmed) return Buffer.from([0]);
  const labels = trimmed.split(".").map((label) => {
    const b = Buffer.from(label, "utf8");
    return Buffer.concat([Buffer.from([b.length]), b]);
  });
  return Buffer.concat([...labels, Buffer.from([0])]);
}

export function decodeDnsName(buf, offset) {
  const labels = [];
  let pos = offset;
  let jumped = false;
  let nextOffset = offset;
  let guard = 0;

  while (pos < buf.length && guard++ < 64) {
    const len = buf[pos];
    if (len === 0) {
      if (!jumped) nextOffset = pos + 1;
      break;
    }
    if ((len & 0xc0) === 0xc0) {
      if (pos + 1 >= buf.length) break;
      const ptr = ((len & 0x3f) << 8) | buf[pos + 1];
      if (!jumped) nextOffset = pos + 2;
      pos = ptr;
      jumped = true;
    } else {
      pos += 1;
      labels.push(buf.subarray(pos, pos + len).toString("utf8"));
      pos += len;
      if (!jumped) nextOffset = pos;
    }
  }
  return { name: labels.join("."), nextOffset };
}

export function parseDnsQuestions(buf) {
  if (!buf || buf.length < 12) return [];
  const flags = buf.readUInt16BE(2);
  if ((flags & 0x8000) !== 0) return []; // ignore responses
  const qdCount = buf.readUInt16BE(4);
  const questions = [];
  let offset = 12;
  for (let i = 0; i < qdCount && offset < buf.length; i++) {
    const { name, nextOffset } = decodeDnsName(buf, offset);
    offset = nextOffset;
    if (offset + 4 > buf.length) break;
    const qtype = buf.readUInt16BE(offset);
    const qclass = buf.readUInt16BE(offset + 2) & 0x7fff;
    offset += 4;
    questions.push({ name: name.toLowerCase(), qtype, qclass });
  }
  return questions;
}

function encodeRecord(name, type, ttl, rdata, cacheFlush = false) {
  const rrClass = cacheFlush ? (CLASS_IN | 0x8000) : CLASS_IN;
  const meta = Buffer.alloc(10);
  meta.writeUInt16BE(type, 0);
  meta.writeUInt16BE(rrClass, 2);
  meta.writeUInt32BE(ttl, 4);
  meta.writeUInt16BE(rdata.length, 8);
  return Buffer.concat([encodeDnsName(name), meta, rdata]);
}

function encodeTxtRdata(entries) {
  const chunks = entries.map((entry) => {
    const b = Buffer.from(entry, "utf8");
    return Buffer.concat([Buffer.from([b.length]), b]);
  });
  return Buffer.concat(chunks);
}

/**
 * Encodes a DNS-SD mDNS announcement/response packet advertising `_flowpulse._tcp.local`.
 */
export function encodeMdnsAnnouncement({
  peerId,
  hostName,
  port,
  certSha256,
  publicKeyB64,
  addresses = listLanIpv4Addresses(),
  ttl = 120,
}) {
  const serviceType = "_flowpulse._tcp.local";
  const enumType = "_services._dns-sd._udp.local";
  const cleanHost = (hostName || "FlowPulse-Laptop").replace(/[^a-zA-Z0-9-]/g, "-");
  const instanceName = `FlowPulse-${cleanHost}-${peerId.slice(0, 4)}.${serviceType}`;
  const targetHost = `flowpulse-${peerId.slice(0, 8)}.local`;

  const ptrService = encodeRecord(serviceType, TYPE_PTR, ttl, encodeDnsName(instanceName));
  const ptrEnum = encodeRecord(enumType, TYPE_PTR, ttl, encodeDnsName(serviceType));

  const srvHeader = Buffer.alloc(6);
  srvHeader.writeUInt16BE(0, 0); // priority
  srvHeader.writeUInt16BE(0, 2); // weight
  srvHeader.writeUInt16BE(port, 4);
  const srv = encodeRecord(instanceName, TYPE_SRV, ttl, Buffer.concat([srvHeader, encodeDnsName(targetHost)]), true);

  const txt = encodeRecord(
    instanceName,
    TYPE_TXT,
    ttl,
    encodeTxtRdata([
      "v=1",
      `id=${peerId}`,
      `host=${hostName}`,
      `fp=${certSha256}`,
      `pub=${publicKeyB64}`,
    ]),
    true,
  );

  const aRecords = addresses.map((ip) => {
    const octets = ip.split(".").map((n) => Number(n));
    return encodeRecord(targetHost, TYPE_A, ttl, Buffer.from(octets), true);
  });

  const answers = [ptrService, ptrEnum, srv, txt, ...aRecords];
  const header = Buffer.alloc(12);
  header.writeUInt16BE(0, 0); // ID 0 per mDNS
  header.writeUInt16BE(0x8400, 2); // Response + Authoritative
  header.writeUInt16BE(0, 4); // QDCOUNT
  header.writeUInt16BE(answers.length, 6); // ANCOUNT
  header.writeUInt16BE(0, 8);
  header.writeUInt16BE(0, 10);

  return {
    packet: Buffer.concat([header, ...answers]),
    instanceName: instanceName.toLowerCase(),
    targetHost: targetHost.toLowerCase(),
  };
}

/**
 * Starts an mDNS responder on UDP `224.0.0.251:5353` for `_flowpulse._tcp.local`.
 * Never throws if port 5353 is unavailable; returns `{ stop() }`.
 */
export function startMdnsResponder({ peerId, hostName, port, certSha256, publicKeyB64 }) {
  const socket = dgram.createSocket({ type: "udp4", reuseAddr: true });
  let closed = false;
  const timers = [];

  const sendPacket = (ttl = 120) => {
    if (closed) return;
    const addresses = listLanIpv4Addresses();
    if (addresses.length === 0) return;
    const { packet } = encodeMdnsAnnouncement({ peerId, hostName, port, certSha256, publicKeyB64, addresses, ttl });
    try {
      socket.send(packet, 0, packet.length, MDNS_PORT, MDNS_ADDR);
    } catch {
      // Ignore transient network interface changes
    }
  };

  socket.on("error", () => {
    // Graceful no-op if mDNS bind is blocked in sandboxed environments
  });

  socket.on("message", (msg) => {
    const questions = parseDnsQuestions(msg);
    if (questions.length === 0) return;
    const { instanceName, targetHost } = encodeMdnsAnnouncement({
      peerId,
      hostName,
      port,
      certSha256,
      publicKeyB64,
      addresses: [],
    });
    const interested = questions.some(
      (q) =>
        q.name === "_flowpulse._tcp.local" ||
        q.name === "_services._dns-sd._udp.local" ||
        q.name === instanceName ||
        q.name === targetHost ||
        (q.qtype === TYPE_ANY && q.name.includes("flowpulse")),
    );
    if (interested) sendPacket(120);
  });

  try {
    socket.bind(MDNS_PORT, () => {
      if (closed) return;
      try {
        socket.setMulticastTTL(255);
        socket.setMulticastLoopback(true);
        const nets = os.networkInterfaces();
        for (const entries of Object.values(nets)) {
          for (const info of entries || []) {
            if (info.family === "IPv4" && !info.internal) {
              try {
                socket.addMembership(MDNS_ADDR, info.address);
              } catch {
                // Ignore duplicate or unsupported interface memberships
              }
            }
          }
        }
      } catch {
        // Best-effort multicast setup
      }
      sendPacket(120);
      timers.push(setTimeout(() => sendPacket(120), 1500));
      timers.push(setTimeout(() => sendPacket(120), 4000));
      timers.push(setInterval(() => sendPacket(120), 15_000));
    });
  } catch {
    // Best-effort
  }

  return {
    stop() {
      if (closed) return;
      sendPacket(0); // mDNS goodbye
      closed = true;
      for (const t of timers) {
        clearTimeout(t);
        clearInterval(t);
      }
      try {
        socket.close();
      } catch {
        // Ignore already-closed socket
      }
    },
  };
}
