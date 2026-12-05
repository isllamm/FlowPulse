import crypto from "node:crypto";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import { generateX25519KeyPair } from "./crypto.mjs";

function encodeLength(len) {
  if (len < 0x80) return Buffer.from([len]);
  const bytes = [];
  let n = len;
  while (n > 0) {
    bytes.unshift(n & 0xff);
    n >>>= 8;
  }
  return Buffer.from([0x80 | bytes.length, ...bytes]);
}

function der(tag, content) {
  return Buffer.concat([Buffer.from([tag]), encodeLength(content.length), content]);
}

function derSequence(items) {
  return der(0x30, Buffer.concat(items));
}

function derSet(items) {
  return der(0x31, Buffer.concat(items));
}

function derInt(bytes) {
  let buf = Buffer.from(bytes);
  while (buf.length > 1 && buf[0] === 0 && (buf[1] & 0x80) === 0) {
    buf = buf.subarray(1);
  }
  if (buf[0] & 0x80) {
    buf = Buffer.concat([Buffer.from([0x00]), buf]);
  }
  return der(0x02, buf);
}

function derOid(oid) {
  const parts = oid.split(".").map((s) => Number(s));
  const out = [parts[0] * 40 + parts[1]];
  for (let i = 2; i < parts.length; i++) {
    let val = parts[i];
    const encoded = [val & 0x7f];
    val >>>= 7;
    while (val > 0) {
      encoded.unshift((val & 0x7f) | 0x80);
      val >>>= 7;
    }
    out.push(...encoded);
  }
  return der(0x06, Buffer.from(out));
}

function derUtcTime(date) {
  const yy = String(date.getUTCFullYear() % 100).padStart(2, "0");
  const mm = String(date.getUTCMonth() + 1).padStart(2, "0");
  const dd = String(date.getUTCDate()).padStart(2, "0");
  const hh = String(date.getUTCHours()).padStart(2, "0");
  const mi = String(date.getUTCMinutes()).padStart(2, "0");
  const ss = String(date.getUTCSeconds()).padStart(2, "0");
  return der(0x17, Buffer.from(`${yy}${mm}${dd}${hh}${mi}${ss}Z`, "ascii"));
}

function derBitString(bytes) {
  return der(0x03, Buffer.concat([Buffer.from([0x00]), Buffer.from(bytes)]));
}

export function listLanIpv4Addresses() {
  const nets = os.networkInterfaces();
  const addrs = [];
  for (const entries of Object.values(nets)) {
    if (!entries) continue;
    for (const info of entries) {
      if (info.family === "IPv4" && !info.internal) {
        addrs.push(info.address);
      }
    }
  }
  return [...new Set(addrs)];
}

/**
 * Generates a self-signed ECDSA P-256 X.509 v3 certificate purely in Node.js (zero openssl / npm deps)
 * and returns `{ keyPem, certPem, certSha256 }` where `certSha256` is the Base64URL SHA-256 of the DER cert.
 */
export function generateSelfSignedLanCert(commonName = "flowpulse-lan", extraIps = []) {
  const { publicKey, privateKey } = crypto.generateKeyPairSync("ec", { namedCurve: "P-256" });
  const keyPem = privateKey.export({ type: "pkcs8", format: "pem" });
  const spkiDer = publicKey.export({ type: "spki", format: "der" });

  const serial = crypto.randomBytes(16);
  serial[0] = (serial[0] & 0x7f) || 0x01;

  const sigAlg = derSequence([derOid("1.2.840.10045.4.3.2")]); // ecdsa-with-SHA256
  const name = derSequence([
    derSet([derSequence([derOid("2.5.4.3"), der(0x0c, Buffer.from(commonName, "utf8"))])]),
  ]);

  const now = new Date();
  const notBefore = new Date(now.getTime() - 24 * 60 * 60 * 1000);
  const notAfter = new Date(now.getTime() + 9 * 365 * 24 * 60 * 60 * 1000);
  const validity = derSequence([derUtcTime(notBefore), derUtcTime(notAfter)]);

  const sanNames = [der(0x82, Buffer.from("flowpulse.local", "ascii"))];
  const ips = [...new Set(["127.0.0.1", ...listLanIpv4Addresses(), ...extraIps])];
  for (const ip of ips) {
    const octets = ip.split(".").map((n) => Number(n));
    if (octets.length === 4 && octets.every((n) => Number.isInteger(n) && n >= 0 && n <= 255)) {
      sanNames.push(der(0x87, Buffer.from(octets)));
    }
  }

  const extensions = derSequence([
    // BasicConstraints (CA=false)
    derSequence([derOid("2.5.29.19"), der(0x04, derSequence([]))]),
    // KeyUsage (critical, digitalSignature)
    derSequence([derOid("2.5.29.15"), der(0x01, Buffer.from([0xff])), der(0x04, Buffer.from([0x03, 0x02, 0x07, 0x80]))]),
    // ExtendedKeyUsage (serverAuth)
    derSequence([derOid("2.5.29.37"), der(0x04, derSequence([derOid("1.3.6.1.5.5.7.3.1")]))]),
    // SubjectAltName
    derSequence([derOid("2.5.29.17"), der(0x04, derSequence(sanNames))]),
  ]);

  const tbs = derSequence([
    der(0xa0, derInt(Buffer.from([0x02]))), // version v3
    derInt(serial),
    sigAlg,
    name,
    validity,
    name,
    spkiDer,
    der(0xa3, extensions),
  ]);

  const sig = crypto.sign("sha256", tbs, { key: privateKey, dsaEncoding: "der" });
  const certDer = derSequence([tbs, sigAlg, derBitString(sig)]);
  const certSha256 = crypto.createHash("sha256").update(certDer).digest("base64url");
  const lines = certDer.toString("base64").match(/.{1,64}/g) || [];
  const certPem = `-----BEGIN CERTIFICATE-----\n${lines.join("\n")}\n-----END CERTIFICATE-----\n`;
  return { keyPem, certPem, certSha256 };
}

export function configDir(env = process.env) {
  if (env.FLOWPULSE_CONFIG) return path.dirname(env.FLOWPULSE_CONFIG);
  const base = env.XDG_CONFIG_HOME || path.join(os.homedir(), ".config");
  return path.join(base, "flowpulse");
}

export function lanIdentityPath(env = process.env) {
  return env.FLOWPULSE_LAN_FILE || path.join(configDir(env), "lan.json");
}

export function lanRuntimePath(env = process.env) {
  return env.FLOWPULSE_LAN_RUNTIME || path.join(configDir(env), "lan-runtime.json");
}

function cleanHostName() {
  return os.hostname().replace(/\.local$/i, "") || "FlowPulse-Laptop";
}

function writePrivateJson(filePath, data) {
  fs.mkdirSync(path.dirname(filePath), { recursive: true, mode: 0o700 });
  fs.writeFileSync(filePath, JSON.stringify(data, null, 2) + "\n", { mode: 0o600 });
}

function isCertReusable(certPem) {
  try {
    const x509 = new crypto.X509Certificate(certPem);
    const expMs = Date.parse(x509.validTo);
    return Number.isFinite(expMs) && expMs - Date.now() > 30 * 24 * 60 * 60 * 1000;
  } catch {
    return false;
  }
}

export function loadLanIdentity(env = process.env) {
  const file = lanIdentityPath(env);
  if (!fs.existsSync(file)) return null;
  try {
    return JSON.parse(fs.readFileSync(file, "utf8"));
  } catch {
    return null;
  }
}

export function saveLanIdentity(identity, env = process.env) {
  writePrivateJson(lanIdentityPath(env), identity);
}

/** Loads or creates the laptop's persistent LAN identity (peerId, X25519 keypair, TLS cert & paired phones). */
export function loadOrCreateLanIdentity(env = process.env) {
  const existing = loadLanIdentity(env);
  if (
    existing &&
    existing.peerId &&
    existing.tlsKeyPem &&
    existing.tlsCertPem &&
    existing.certSha256 &&
    existing.cliPrivateKeyPem &&
    existing.cliPublicKeyB64 &&
    isCertReusable(existing.tlsCertPem)
  ) {
    return existing;
  }

  const peerId = existing?.peerId || crypto.randomBytes(8).toString("hex");
  const hostName = cleanHostName();
  const tls = generateSelfSignedLanCert(hostName);
  const kp = generateX25519KeyPair();
  const cliPrivateKeyPem = kp.privateKey.export({ type: "pkcs8", format: "pem" });

  const identity = {
    version: 1,
    peerId,
    hostName,
    tlsKeyPem: tls.keyPem,
    tlsCertPem: tls.certPem,
    certSha256: tls.certSha256,
    cliPrivateKeyPem,
    cliPublicKeyB64: kp.publicKeyB64,
    devices: existing?.devices || {},
  };
  saveLanIdentity(identity, env);
  return identity;
}
