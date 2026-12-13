import * as crypto from "crypto";
import * as admin from "firebase-admin";
import { onRequest } from "firebase-functions/v2/https";
import {
  generateRegistrationOptions,
  verifyRegistrationResponse,
  generateAuthenticationOptions,
  verifyAuthenticationResponse,
} from "@simplewebauthn/server";
import type {
  RegistrationResponseJSON,
  AuthenticationResponseJSON,
  AuthenticatorTransportFuture,
} from "@simplewebauthn/types";

admin.initializeApp();

const FIRESTORE_DB_ID =
  process.env.FIRESTORE_DATABASE_ID || "ai-studio-android-masroufi-91d1a70c-dc83-4bb6-a4a9-291bdc721eea";
const db = admin.firestore();
if (FIRESTORE_DB_ID && FIRESTORE_DB_ID !== "(default)") {
  db.settings({ databaseId: FIRESTORE_DB_ID });
}

// Relying Party configuration (set via Firebase Functions env/params before deployment)
const RP_NAME = process.env.WEBAUTHN_RP_NAME || "Masroufi";
const RP_ID = process.env.WEBAUTHN_RP_ID || "masroufi.app";
// Expected Android APK key hash origin: android:apk-key-hash:<base64url-sha256-of-release-signing-cert>
const ALLOWED_ORIGINS = (process.env.WEBAUTHN_ALLOWED_ORIGINS || `https://${RP_ID}`)
  .split(",")
  .map((s) => s.trim())
  .filter(Boolean);

// Collections are server-only (blocked from all mobile clients by default-deny in firestore.rules)
const CHALLENGES_COL = "restore_challenges";
const CREDENTIALS_COL = "restore_credentials";

const CHALLENGE_TTL_MS = 5 * 60 * 1000; // 5 minutes single-use challenge
const MAX_ACTIVE_KEYS_PER_USER = 5; // 1:N multidevice mapping with sliding-window orphan cleanup
const INACTIVE_KEY_TTL_MS = 90 * 24 * 60 * 60 * 1000; // 90-day sliding TTL
const REVOCATION_TRANSITION_TTL_MS = 48 * 60 * 60 * 1000; // 48h transition window for device migrations

interface StoredRestoreCredential {
  credentialId: string;
  uid: string;
  type: "restore_credential"; // Differentiated from user-facing passkeys
  publicKeyBase64Url: string;
  counter: number;
  transports: AuthenticatorTransportFuture[];
  active: boolean;
  revokedAtMs: number | null;
  transitionExpiresAtMs: number | null;
  createdAtMs: number;
  lastUsedAtMs: number;
}

function toBase64Url(buf: Buffer | Uint8Array): string {
  return Buffer.from(buf)
    .toString("base64")
    .replace(/\+/g, "-")
    .replace(/\//g, "_")
    .replace(/=+$/, "");
}

function fromBase64Url(str: string): Uint8Array {
  const padded = str.replace(/-/g, "+").replace(/_/g, "/") + "=".repeat((4 - (str.length % 4)) % 4);
  return new Uint8Array(Buffer.from(padded, "base64"));
}

async function requireFirebaseUser(authHeader: string | undefined): Promise<admin.auth.DecodedIdToken> {
  if (!authHeader || !authHeader.startsWith("Bearer ")) {
    throw new Error("MISSING_BEARER_TOKEN");
  }
  const idToken = authHeader.slice("Bearer ".length).trim();
  if (!idToken) {
    throw new Error("EMPTY_BEARER_TOKEN");
  }
  return admin.auth().verifyIdToken(idToken, true);
}

async function pruneUserOrphanedKeys(uid: string): Promise<void> {
  const now = Date.now();
  const snap = await db.collection(CREDENTIALS_COL).where("uid", "==", uid).get();
  const activeDocs: Array<{ ref: admin.firestore.DocumentReference; lastUsedAtMs: number }> = [];
  const batch = db.batch();
  let hasDeletes = false;

  for (const doc of snap.docs) {
    const data = doc.data() as StoredRestoreCredential;
    const isExpiredInactive = now - (data.lastUsedAtMs || data.createdAtMs || 0) > INACTIVE_KEY_TTL_MS;
    const isExpiredRevoked =
      !data.active && data.transitionExpiresAtMs !== null && now > data.transitionExpiresAtMs;
    if (isExpiredInactive || isExpiredRevoked) {
      batch.delete(doc.ref);
      hasDeletes = true;
    } else if (data.active) {
      activeDocs.push({ ref: doc.ref, lastUsedAtMs: data.lastUsedAtMs || data.createdAtMs || 0 });
    }
  }

  if (activeDocs.length > MAX_ACTIVE_KEYS_PER_USER) {
    activeDocs.sort((a, b) => b.lastUsedAtMs - a.lastUsedAtMs);
    for (const stale of activeDocs.slice(MAX_ACTIVE_KEYS_PER_USER)) {
      batch.delete(stale.ref);
      hasDeletes = true;
    }
  }

  if (hasDeletes) {
    await batch.commit();
  }
}

/**
 * 1. POST /createRestoreOptions (Authenticated via Firebase ID Token)
 * Generates PublicKeyCredentialCreationOptionsJSON with ES256 (-7) and unpadded Base64URL challenge/user.id.
 */
export const createRestoreOptions = onRequest({ cors: false, maxInstances: 10 }, async (req, res) => {
  if (req.method !== "POST") {
    res.status(405).json({ error: "METHOD_NOT_ALLOWED" });
    return;
  }
  try {
    const decoded = await requireFirebaseUser(req.headers.authorization);
    const uid = decoded.uid;

    const existingSnap = await db
      .collection(CREDENTIALS_COL)
      .where("uid", "==", uid)
      .where("active", "==", true)
      .get();

    const excludeCredentials = existingSnap.docs.map((d) => ({
      id: d.id,
      type: "public-key" as const,
    }));

    // Derive deterministic 32-byte user handle (strictly within W3C 1..64 bytes)
    const userIdBytes = crypto.createHash("sha256").update(uid, "utf8").digest();

    const options = await generateRegistrationOptions({
      rpName: RP_NAME,
      rpID: RP_ID,
      userID: userIdBytes,
      userName: decoded.email || uid,
      userDisplayName: decoded.name || decoded.email || "Masroufi User",
      attestationType: "none",
      supportedAlgorithmIDs: [-7, -257], // ES256 required by Google Play Services Restore Keys
      excludeCredentials,
      authenticatorSelection: {
        residentKey: "required",
        requireResidentKey: true,
        userVerification: "discouraged",
      },
    });

    const now = Date.now();
    await db.collection(CHALLENGES_COL).doc(options.challenge).set({
      kind: "registration",
      uid,
      challenge: options.challenge,
      createdAtMs: now,
      expiresAtMs: now + CHALLENGE_TTL_MS,
      consumed: false,
    });

    res.status(200).json({ requestJson: JSON.stringify(options) });
  } catch (err) {
    res.status(401).json({ error: err instanceof Error ? err.message : "UNAUTHORIZED" });
  }
});

/**
 * 2. POST /verifyRestoreRegistration (Authenticated via Firebase ID Token)
 * Verifies FIDO2 attestation and stores the ECDSA P-256 public key tagged as type="restore_credential".
 */
export const verifyRestoreRegistration = onRequest({ cors: false, maxInstances: 10 }, async (req, res) => {
  if (req.method !== "POST") {
    res.status(405).json({ error: "METHOD_NOT_ALLOWED" });
    return;
  }
  try {
    const decoded = await requireFirebaseUser(req.headers.authorization);
    const uid = decoded.uid;
    const rawJson = req.body?.registrationResponseJson;
    if (typeof rawJson !== "string" || !rawJson.trim()) {
      res.status(400).json({ error: "MISSING_REGISTRATION_RESPONSE" });
      return;
    }

    const response = JSON.parse(rawJson) as RegistrationResponseJSON;
    const clientData = JSON.parse(
      Buffer.from(fromBase64Url(response.response.clientDataJSON)).toString("utf8")
    ) as { challenge?: string };
    const challenge = clientData.challenge;
    if (!challenge) {
      res.status(400).json({ error: "MISSING_CHALLENGE" });
      return;
    }

    const challengeRef = db.collection(CHALLENGES_COL).doc(challenge);
    const challengeSnap = await challengeRef.get();
    const challengeData = challengeSnap.data();
    if (
      !challengeSnap.exists ||
      !challengeData ||
      challengeData.kind !== "registration" ||
      challengeData.uid !== uid ||
      challengeData.consumed === true ||
      Date.now() > challengeData.expiresAtMs
    ) {
      res.status(400).json({ error: "INVALID_OR_EXPIRED_CHALLENGE" });
      return;
    }

    await challengeRef.update({ consumed: true });

    const verification = await verifyRegistrationResponse({
      response,
      expectedChallenge: challenge,
      expectedOrigin: ALLOWED_ORIGINS,
      expectedRPID: RP_ID,
      requireUserVerification: false, // Restore credentials run silently without biometric prompt
    });

    if (!verification.verified || !verification.registrationInfo) {
      res.status(400).json({ error: "REGISTRATION_VERIFICATION_FAILED" });
      return;
    }

    const { credentialID, credentialPublicKey, counter } = verification.registrationInfo;
    const credentialIdB64 = typeof credentialID === "string" ? credentialID : toBase64Url(credentialID);
    const now = Date.now();

    const record: StoredRestoreCredential = {
      credentialId: credentialIdB64,
      uid,
      type: "restore_credential",
      publicKeyBase64Url: toBase64Url(credentialPublicKey),
      counter,
      transports: response.response.transports || ["internal"],
      active: true,
      revokedAtMs: null,
      transitionExpiresAtMs: null,
      createdAtMs: now,
      lastUsedAtMs: now,
    };

    await db.collection(CREDENTIALS_COL).doc(credentialIdB64).set(record);
    await pruneUserOrphanedKeys(uid);

    res.status(200).json({ credentialId: credentialIdB64 });
  } catch (err) {
    res.status(400).json({ error: err instanceof Error ? err.message : "REGISTRATION_ERROR" });
  }
});

/**
 * 3. POST /getRestoreAssertionOptions (Unauthenticated — called on fresh device during restore)
 * Mints a single-use WebAuthn authentication challenge.
 */
export const getRestoreAssertionOptions = onRequest({ cors: false, maxInstances: 10 }, async (req, res) => {
  if (req.method !== "POST") {
    res.status(405).json({ error: "METHOD_NOT_ALLOWED" });
    return;
  }
  try {
    const options = await generateAuthenticationOptions({
      rpID: RP_ID,
      userVerification: "discouraged", // Silent restore: up=true, uv=false
    });

    const now = Date.now();
    await db.collection(CHALLENGES_COL).doc(options.challenge).set({
      kind: "assertion",
      challenge: options.challenge,
      createdAtMs: now,
      expiresAtMs: now + CHALLENGE_TTL_MS,
      consumed: false,
    });

    res.status(200).json({ requestJson: JSON.stringify(options) });
  } catch (err) {
    res.status(500).json({ error: err instanceof Error ? err.message : "OPTIONS_ERROR" });
  }
});

/**
 * 4. POST /verifyRestoreAssertion (Unauthenticated — exchanges signed FIDO2 assertion for Firebase Custom Token)
 * Accepts up=true with uv=false, honors transition TTL during device migration, and mints a Firebase Custom Token.
 */
export const verifyRestoreAssertion = onRequest({ cors: false, maxInstances: 10 }, async (req, res) => {
  if (req.method !== "POST") {
    res.status(405).json({ error: "METHOD_NOT_ALLOWED" });
    return;
  }
  try {
    const rawJson = req.body?.authenticationResponseJson;
    if (typeof rawJson !== "string" || !rawJson.trim()) {
      res.status(400).json({ error: "MISSING_ASSERTION_RESPONSE" });
      return;
    }

    const response = JSON.parse(rawJson) as AuthenticationResponseJSON;
    const credentialId = response.id;
    const clientData = JSON.parse(
      Buffer.from(fromBase64Url(response.response.clientDataJSON)).toString("utf8")
    ) as { challenge?: string };
    const challenge = clientData.challenge;

    if (!credentialId || !challenge) {
      res.status(400).json({ error: "INVALID_ASSERTION_PAYLOAD" });
      return;
    }

    const challengeRef = db.collection(CHALLENGES_COL).doc(challenge);
    const challengeSnap = await challengeRef.get();
    const challengeData = challengeSnap.data();
    if (
      !challengeSnap.exists ||
      !challengeData ||
      challengeData.kind !== "assertion" ||
      challengeData.consumed === true ||
      Date.now() > challengeData.expiresAtMs
    ) {
      res.status(401).json({ error: "INVALID_OR_EXPIRED_CHALLENGE" });
      return;
    }
    await challengeRef.update({ consumed: true });

    const credRef = db.collection(CREDENTIALS_COL).doc(credentialId);
    const credSnap = await credRef.get();
    if (!credSnap.exists) {
      res.status(401).json({ error: "UNKNOWN_RESTORE_CREDENTIAL" });
      return;
    }

    const stored = credSnap.data() as StoredRestoreCredential;
    const now = Date.now();
    const withinTransitionTtl =
      !stored.active && stored.transitionExpiresAtMs !== null && now <= stored.transitionExpiresAtMs;

    if (stored.type !== "restore_credential" || (!stored.active && !withinTransitionTtl)) {
      res.status(401).json({ error: "REVOKED_RESTORE_CREDENTIAL" });
      return;
    }

    const verification = await verifyAuthenticationResponse({
      response,
      expectedChallenge: challenge,
      expectedOrigin: ALLOWED_ORIGINS,
      expectedRPID: RP_ID,
      requireUserVerification: false, // Restore credentials assert up=true, uv=false
      authenticator: {
        credentialID: stored.credentialId,
        credentialPublicKey: fromBase64Url(stored.publicKeyBase64Url),
        counter: stored.counter,
        transports: stored.transports,
      },
    });

    if (!verification.verified) {
      res.status(401).json({ error: "ASSERTION_VERIFICATION_FAILED" });
      return;
    }

    // Re-activate key on destination device (Android preserves credId across migrations) and update counter
    await credRef.update({
      counter: verification.authenticationInfo.newCounter,
      active: true,
      revokedAtMs: null,
      transitionExpiresAtMs: null,
      lastUsedAtMs: now,
    });

    const customToken = await admin.auth().createCustomToken(stored.uid, {
      authMethod: "restore_credential",
    });

    res.status(200).json({ customToken, uid: stored.uid });
  } catch (err) {
    res.status(401).json({ error: err instanceof Error ? err.message : "ASSERTION_ERROR" });
  }
});

/**
 * 5. POST /revokeRestoreCredential (Authenticated via Firebase ID Token)
 * Marks the specified restore credential inactive with a short transition TTL so a user who
 * transfers to a new phone and logs out of the old phone can still complete destination restore.
 */
export const revokeRestoreCredential = onRequest({ cors: false, maxInstances: 10 }, async (req, res) => {
  if (req.method !== "POST") {
    res.status(405).json({ error: "METHOD_NOT_ALLOWED" });
    return;
  }
  try {
    const decoded = await requireFirebaseUser(req.headers.authorization);
    const credentialId = req.body?.credentialId;
    if (typeof credentialId !== "string" || !credentialId.trim()) {
      res.status(400).json({ error: "MISSING_CREDENTIAL_ID" });
      return;
    }

    const credRef = db.collection(CREDENTIALS_COL).doc(credentialId.trim());
    const snap = await credRef.get();
    if (!snap.exists) {
      res.status(200).json({ revoked: true });
      return;
    }
    const stored = snap.data() as StoredRestoreCredential;
    if (stored.uid !== decoded.uid) {
      res.status(403).json({ error: "FORBIDDEN" });
      return;
    }

    const now = Date.now();
    await credRef.update({
      active: false,
      revokedAtMs: now,
      transitionExpiresAtMs: now + REVOCATION_TRANSITION_TTL_MS,
    });

    res.status(200).json({ revoked: true });
  } catch (err) {
    res.status(401).json({ error: err instanceof Error ? err.message : "UNAUTHORIZED" });
  }
});
