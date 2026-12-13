# Masroufi Restore Credentials Backend (Firebase Cloud Functions v2)

WebAuthn / FIDO2 relying-party backend for Masroufi's Play-flavor **Zero-Tap Sign-In Restoration** (2027 Google Play compliance).

## Endpoints

1. `POST /createRestoreOptions` *(Bearer Firebase ID Token)* — Mints a 5-minute single-use WebAuthn registration challenge (`ES256`, unpadded Base64URL `challenge` and 32-byte `user.id`).
2. `POST /verifyRestoreRegistration` *(Bearer Firebase ID Token)* — Verifies the attestation and stores the public key in `restore_credentials/{credId}` tagged with `type: "restore_credential"`.
3. `POST /getRestoreAssertionOptions` *(Unauthenticated)* — Mints a single-use authentication challenge for silent background/first-launch restoration.
4. `POST /verifyRestoreAssertion` *(Unauthenticated)* — Verifies the ECDSA P-256 signature (`up = true`, `uv = false`), updates the counter, and mints a Firebase Custom Token via Firebase Admin SDK.
5. `POST /revokeRestoreCredential` *(Bearer Firebase ID Token)* — Deactivates the device's restore key on sign-out while honoring a 48-hour transition TTL for in-flight device migrations.

## Deployment Checklist

1. **Host Digital Asset Links (`/.well-known/assetlinks.json`)** on your relying-party domain (`WEBAUTHN_RP_ID`, e.g., `masroufi.app`) declaring `delegate_permission/common.get_login_creds` for `com.masroufi.app` with your Play App Signing SHA-256 certificate fingerprint.
2. **Configure environment variables** before deploying:
   - `WEBAUTHN_RP_ID=masroufi.app`
   - `WEBAUTHN_RP_NAME=Masroufi`
   - `WEBAUTHN_ALLOWED_ORIGINS=https://masroufi.app,android:apk-key-hash:<BASE64URL_SHA256_CERT>`
   - `FIRESTORE_DATABASE_ID=ai-studio-android-masroufi-91d1a70c-dc83-4bb6-a4a9-291bdc721eea`
3. **Install & deploy**:
   ```bash
   cd functions && npm install && npm run build && firebase deploy --only functions
   ```
4. **Wire into Android Play release builds**:
   Pass `-PRESTORE_CREDENTIALS_BASE_URL=https://<region>-<project>.cloudfunctions.net` (or set the `RESTORE_CREDENTIALS_BASE_URL` environment variable in CI).

## Security Notes
- `restore_challenges` and `restore_credentials` are server-only Firestore collections blocked from all mobile client SDKs by the default-deny rule in `firestore.rules`.
- Supports `1:N` multi-device keys (max 5 active keys/user, 90-day sliding orphan cleanup).
- Never display `type == "restore_credential"` records in any user-facing passkey management UI.
