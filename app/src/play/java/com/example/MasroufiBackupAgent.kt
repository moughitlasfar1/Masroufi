package com.example

import android.app.backup.BackupAgentHelper
import com.example.platform.PlatformIntegrityBridge
import com.example.platform.RestoreCredentialManager

/**
 * Phase 3 (2027 Zero-Tap Sign-In Restoration — Play flavor only):
 *
 * Minimal [BackupAgentHelper] registering ZERO data helpers (all databases, SharedPreferences,
 * and files remain strictly excluded via `data_extraction_rules.xml` and `backup_rules.xml`).
 * Its sole responsibility is Tier 1 background sign-in restoration in [onRestoreFinished],
 * silently exchanging Android's restored FIDO2 Restore Credential for a Firebase session before
 * the user opens Masroufi on a new device.
 */
class MasroufiBackupAgent : BackupAgentHelper() {

    override fun onRestoreFinished() {
        super.onRestoreFinished()
        runCatching {
            val appContext = applicationContext ?: return
            PlatformIntegrityBridge.initializeFirebaseOnly(appContext)
            RestoreCredentialManager.attemptZeroTapRestoreBlocking(appContext)
        }
    }
}
