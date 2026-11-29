import crypto from "node:crypto";

const HKDF_INFO = Buffer.from("flowpulse-e2e-v1", "utf8");

/** Generates an RFC 7748 X25519 key pair, exporting raw 32-byte public key as Base64URL. */
export function generateX25519KeyPair() {
  const { publicKey, privateKey } = crypto.generateKeyPairSync("x25519");
  const pubJwk = publicKey.export({ format: "jwk" });
  return { publicKey, privateKey, publicKeyB64: pubJwk.x };
}

/** Derives the 32-byte E2E key matching Kotlin `RelayCrypto.deriveSymmetricKey` byte-for-byte. */
export function deriveSymmetricKey(myPrivateKey, peerPublicKeyB64, phonePublicKeyB64, cliPublicKeyB64) {
  const peerPublicKey = crypto.createPublicKey({
    key: { kty: "OKP", crv: "X25519", x: peerPublicKeyB64 },
    format: "jwk",
  });
  const shared = crypto.diffieHellman({ privateKey: myPrivateKey, publicKey: peerPublicKey });
  if (shared.every((b) => b === 0)) {
    throw new Error("Invalid low-order X25519 public key");
  }
  const phonePubBytes = Buffer.from(phonePublicKeyB64, "base64url");
  const cliPubBytes = Buffer.from(cliPublicKeyB64, "base64url");
  const salt = crypto.createHash("sha256").update(Buffer.concat([phonePubBytes, cliPubBytes])).digest();
  return Buffer.from(crypto.hkdfSync("sha256", shared, salt, HKDF_INFO, 32));
}

/** Encrypts UTF-8 JSON with RFC 8439 ChaCha20-Poly1305 using `deviceToken` as AAD. */
export function sealPayload(symKey, plaintextJson, deviceToken) {
  const nonce = crypto.randomBytes(12);
  const plaintext = Buffer.from(plaintextJson, "utf8");
  const aad = Buffer.from(deviceToken, "utf8");
  const cipher = crypto.createCipheriv("chacha20-poly1305", symKey, nonce, { authTagLength: 16 });
  cipher.setAAD(aad, { plaintextLength: plaintext.length });
  const ciphertext = Buffer.concat([cipher.update(plaintext), cipher.final(), cipher.getAuthTag()]);
  return {
    nonce: nonce.toString("base64url"),
    ciphertext: ciphertext.toString("base64url"),
  };
}

/** Decrypts a ChaCha20-Poly1305 box (used in self-tests). */
export function openPayload(symKey, nonceB64, ciphertextB64, deviceToken) {
  const nonce = Buffer.from(nonceB64, "base64url");
  const sealed = Buffer.from(ciphertextB64, "base64url");
  if (sealed.length < 16) return null;
  const ct = sealed.subarray(0, sealed.length - 16);
  const tag = sealed.subarray(sealed.length - 16);
  const decipher = crypto.createDecipheriv("chacha20-poly1305", symKey, nonce, { authTagLength: 16 });
  decipher.setAAD(Buffer.from(deviceToken, "utf8"), { plaintextLength: ct.length });
  decipher.setAuthTag(tag);
  return Buffer.concat([decipher.update(ct), decipher.final()]).toString("utf8");
}

export function randomSecretB64() {
  return crypto.randomBytes(32).toString("base64url");
}

export function sha256B64Url(text) {
  return crypto.createHash("sha256").update(text, "utf8").digest("base64url");
}
