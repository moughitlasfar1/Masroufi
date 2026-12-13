package com.example.platform

import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CreateRestoreCredentialRequest
import androidx.credentials.CreateRestoreCredentialResponse
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetRestoreCredentialOption
import androidx.credentials.RestoreCredential
import androidx.credentials.exceptions.restorecredential.E2eeUnavailableException
import com.example.BuildConfig
import com.example.security.AppSecurityManager
import com.example.ui.setLocalModeEnabled
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/**
 * Outcome of a Zero-Tap Sign-In Restoration attempt (Phase 3 — 2027 Google Play compliance).
 */
sealed interface RestoreSignInOutcome {
    data object Restored : RestoreSignInOutcome
    data object AlreadySignedIn : RestoreSignInOutcome
    data object NotConfigured : RestoreSignInOutcome
    data object SkippedForInteractiveRecovery : RestoreSignInOutcome
    data object NoRestoreCredential : RestoreSignInOutcome
    data class Failed(val reason: String) : RestoreSignInOutcome
}

/**
 * Outcome of creating/syncing a device Restore Credential key.
 */
sealed interface RestoreKeyCreationOutcome {
    data class Created(val cloudBackupEnabled: Boolean, val credentialId: String) : RestoreKeyCreationOutcome
    data object AlreadySynced : RestoreKeyCreationOutcome
    data object NotConfigured : RestoreKeyCreationOutcome
    data object NotSignedIn : RestoreKeyCreationOutcome
    data class Failed(val reason: String) : RestoreKeyCreationOutcome
}

/**
 * Network contract between Masroufi's Play client and the Firebase Cloud Functions WebAuthn backend.
 */
interface RestoreCredentialApiClient {
    suspend fun fetchCreationOptions(idToken: String): String
    suspend fun verifyRegistration(idToken: String, registrationResponseJson: String): String
    suspend fun fetchAssertionOptions(): String
    suspend fun verifyAssertion(authenticationResponseJson: String): String
    suspend fun revokeCredential(idToken: String?, credentialId: String): Boolean
}

/**
 * Thin adapter over Jetpack [CredentialManager] enabling deterministic unit testing of
 * E2EE cloud-backup fallback, restore retrieval, and dual-clear sign-out semantics.
 */
interface RestoreCredentialPlatformAdapter {
    suspend fun createRestoreKey(
        context: Context,
        requestJson: String,
        isCloudBackupEnabled: Boolean
    ): String

    suspend fun getRestoreAssertion(
        context: Context,
        requestJson: String
    ): String?

    suspend fun clearActiveAndRestoreCredentials(context: Context)
}

internal object JetpackRestoreCredentialAdapter : RestoreCredentialPlatformAdapter {
    override suspend fun createRestoreKey(
        context: Context,
        requestJson: String,
        isCloudBackupEnabled: Boolean
    ): String {
        val manager = CredentialManager.create(context)
        val request = CreateRestoreCredentialRequest(
            requestJson = requestJson,
            isCloudBackupEnabled = isCloudBackupEnabled
        )
        val response = manager.createCredential(context, request) as CreateRestoreCredentialResponse
        return response.responseJson
    }

    override suspend fun getRestoreAssertion(
        context: Context,
        requestJson: String
    ): String? {
        val manager = CredentialManager.create(context)
        val option = GetRestoreCredentialOption(requestJson = requestJson)
        val request = GetCredentialRequest(listOf(option))
        val response = manager.getCredential(context, request)
        val restoreCred = response.credential as? RestoreCredential ?: return null
        return restoreCred.authenticationResponseJson
    }

    override suspend fun clearActiveAndRestoreCredentials(context: Context) {
        val manager = CredentialManager.create(context)
        runCatching {
            manager.clearCredentialState(ClearCredentialStateRequest())
        }
        runCatching {
            manager.clearCredentialState(
                ClearCredentialStateRequest(ClearCredentialStateRequest.TYPE_CLEAR_RESTORE_CREDENTIAL)
            )
        }
    }
}

/**
 * HTTPS-only client for the Masroufi WebAuthn Restore Credentials Cloud Functions endpoints.
 * Rejects any non-HTTPS URL (enforcing `usesCleartextTraffic="false"`).
 */
internal class HttpsRestoreCredentialApiClient(
    private val baseUrl: String
) : RestoreCredentialApiClient {

    private val normalizedBaseUrl: String = baseUrl.trim().trimEnd('/')

    private fun postJson(path: String, body: JSONObject, bearerToken: String? = null): JSONObject {
        require(normalizedBaseUrl.startsWith("https://")) {
            "Restore Credentials backend URL must use HTTPS"
        }
        val endpoint = URL("$normalizedBaseUrl$path")
        val conn = (endpoint.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 8_000
            readTimeout = 10_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
            if (!bearerToken.isNullOrBlank()) {
                setRequestProperty("Authorization", "Bearer $bearerToken")
            }
        }
        try {
            val payloadBytes = body.toString().toByteArray(Charsets.UTF_8)
            conn.outputStream.use { it.write(payloadBytes) }
            val status = conn.responseCode
            val stream = if (status in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                throw IllegalStateException("HTTP $status from $path")
            }
            return if (text.isBlank()) JSONObject() else JSONObject(text)
        } finally {
            conn.disconnect()
        }
    }

    override suspend fun fetchCreationOptions(idToken: String): String = withContext(Dispatchers.IO) {
        val resp = postJson("/createRestoreOptions", JSONObject(), bearerToken = idToken)
        resp.optString("requestJson").ifBlank { resp.toString() }
    }

    override suspend fun verifyRegistration(
        idToken: String,
        registrationResponseJson: String
    ): String = withContext(Dispatchers.IO) {
        val body = JSONObject().put("registrationResponseJson", registrationResponseJson)
        val resp = postJson("/verifyRestoreRegistration", body, bearerToken = idToken)
        resp.optString("credentialId")
    }

    override suspend fun fetchAssertionOptions(): String = withContext(Dispatchers.IO) {
        val resp = postJson("/getRestoreAssertionOptions", JSONObject())
        resp.optString("requestJson").ifBlank { resp.toString() }
    }

    override suspend fun verifyAssertion(authenticationResponseJson: String): String = withContext(Dispatchers.IO) {
        val body = JSONObject().put("authenticationResponseJson", authenticationResponseJson)
        val resp = postJson("/verifyRestoreAssertion", body)
        val token = resp.optString("customToken")
        require(token.isNotBlank()) { "Missing customToken in verifyRestoreAssertion response" }
        token
    }

    override suspend fun revokeCredential(idToken: String?, credentialId: String): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                val body = JSONObject().put("credentialId", credentialId)
                postJson("/revokeRestoreCredential", body, bearerToken = idToken)
                true
            }.getOrDefault(false)
        }
}

/**
 * Play-only manager for Android Credential Manager Restore Credentials (Zero-Tap Sign-In Restoration).
 *
 * Security & Lifecycle invariants:
 * - Local sync marker (`has_synced_restore_credential`) and stored `credentialId` live strictly
 *   inside [Context.getNoBackupFilesDir], NEVER in backed-up SharedPreferences.
 * - Attempts `isCloudBackupEnabled = true` first and gracefully falls back to
 *   `isCloudBackupEnabled = false` on [E2eeUnavailableException] so D2D transfers still work.
 * - Supports Tier 1 (`MasroufiBackupAgent.onRestoreFinished`) and Tier 2 (`MainActivity.onCreate`).
 * - Performs dual credential clear on sign-out (`ClearCredentialStateRequest()` and
 *   `ClearCredentialStateRequest(TYPE_CLEAR_RESTORE_CREDENTIAL)`) plus marker deletion and
 *   best-effort server-side key revocation.
 */
object RestoreCredentialManager {

    private const val TAG = "RestoreCredentials"
    internal const val MARKER_FILENAME = "has_synced_restore_credential"
    internal const val CRED_ID_FILENAME = "restore_credential_id"

    internal fun markerFile(context: Context): File = File(context.noBackupFilesDir, MARKER_FILENAME)
    internal fun credIdFile(context: Context): File = File(context.noBackupFilesDir, CRED_ID_FILENAME)

    fun hasSyncedRestoreCredential(context: Context): Boolean = runCatching {
        markerFile(context).exists()
    }.getOrDefault(false)

    fun readStoredCredentialId(context: Context): String? = runCatching {
        val file = credIdFile(context)
        if (file.exists()) file.readText(Charsets.UTF_8).trim().ifBlank { null } else null
    }.getOrNull()

    internal fun markSynced(context: Context, credentialId: String) {
        runCatching {
            val dir = context.noBackupFilesDir
            if (!dir.exists()) dir.mkdirs()
            markerFile(context).writeText("1", Charsets.UTF_8)
            if (credentialId.isNotBlank()) {
                credIdFile(context).writeText(credentialId.trim(), Charsets.UTF_8)
            }
        }
    }

    internal fun clearLocalMarkers(context: Context) {
        runCatching { markerFile(context).delete() }
        runCatching { credIdFile(context).delete() }
    }

    internal fun resolveConfiguredBaseUrl(): String {
        val raw = BuildConfig.RESTORE_CREDENTIALS_BASE_URL.trim()
        return if (raw.startsWith("https://")) raw.trimEnd('/') else ""
    }

    private fun defaultApiClientOrNull(): RestoreCredentialApiClient? {
        val baseUrl = resolveConfiguredBaseUrl()
        return if (baseUrl.isNotBlank()) HttpsRestoreCredentialApiClient(baseUrl) else null
    }

    /**
     * Ensures a device Restore Key is provisioned once per device when the user is signed in.
     * Safe to invoke after interactive Google Sign-In and silently on `MainActivity.onCreate()`.
     */
    suspend fun ensureRestoreKeyCreatedIfSignedIn(
        context: Context,
        apiClient: RestoreCredentialApiClient? = defaultApiClientOrNull(),
        platformAdapter: RestoreCredentialPlatformAdapter = JetpackRestoreCredentialAdapter,
        idTokenProvider: suspend () -> String? = {
            runCatching { Firebase.auth.currentUser?.getIdToken(false)?.await()?.token }.getOrNull()
        }
    ): RestoreKeyCreationOutcome {
        if (apiClient == null) return RestoreKeyCreationOutcome.NotConfigured
        if (hasSyncedRestoreCredential(context)) return RestoreKeyCreationOutcome.AlreadySynced
        val idToken = idTokenProvider()?.takeIf { it.isNotBlank() }
            ?: return RestoreKeyCreationOutcome.NotSignedIn

        return try {
            val requestJson = apiClient.fetchCreationOptions(idToken)
            var cloudBackupEnabled = true
            val registrationJson = try {
                platformAdapter.createRestoreKey(context, requestJson, isCloudBackupEnabled = true)
            } catch (_: E2eeUnavailableException) {
                // Device lacks E2EE cloud backup or lock-screen knowledge factor: preserve D2D transfer.
                cloudBackupEnabled = false
                platformAdapter.createRestoreKey(context, requestJson, isCloudBackupEnabled = false)
            }
            val credentialId = apiClient.verifyRegistration(idToken, registrationJson)
            markSynced(context, credentialId)
            RestoreKeyCreationOutcome.Created(
                cloudBackupEnabled = cloudBackupEnabled,
                credentialId = credentialId
            )
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) {
                Log.w(TAG, "Restore key creation skipped/failed: ${e.message}")
            }
            RestoreKeyCreationOutcome.Failed(e.message ?: "unknown")
        }
    }

    /**
     * Attempts silent Zero-Tap Sign-In Restoration using a restored credential on a new device.
     * Invoked in Tier 1 ([com.example.MasroufiBackupAgent.onRestoreFinished]) and Tier 2
     * (`MainActivity.onCreate()` fallback when unauthenticated).
     */
    suspend fun attemptZeroTapRestore(
        context: Context,
        apiClient: RestoreCredentialApiClient? = defaultApiClientOrNull(),
        platformAdapter: RestoreCredentialPlatformAdapter = JetpackRestoreCredentialAdapter,
        isAlreadySignedIn: () -> Boolean = {
            runCatching { Firebase.auth.currentUser != null }.getOrDefault(false)
        },
        signInWithCustomToken: suspend (String) -> Unit = { token ->
            Firebase.auth.signInWithCustomToken(token).await()
        }
    ): RestoreSignInOutcome {
        // SEC-02: Never auto-sign-in silently after Forgot-PIN recovery sign-out.
        if (AppSecurityManager.isForceInteractiveSignInRequired(context)) {
            return RestoreSignInOutcome.SkippedForInteractiveRecovery
        }
        if (isAlreadySignedIn()) {
            return RestoreSignInOutcome.AlreadySignedIn
        }
        if (apiClient == null) {
            return RestoreSignInOutcome.NotConfigured
        }

        return try {
            val assertionOptionsJson = apiClient.fetchAssertionOptions()
            val authenticationResponseJson = platformAdapter.getRestoreAssertion(context, assertionOptionsJson)
                ?: return RestoreSignInOutcome.NoRestoreCredential
            val customToken = apiClient.verifyAssertion(authenticationResponseJson)
            signInWithCustomToken(customToken)
            setLocalModeEnabled(context, false)
            val restoredCredId = runCatching {
                JSONObject(authenticationResponseJson).optString("id")
            }.getOrDefault("")
            markSynced(context, restoredCredId)
            RestoreSignInOutcome.Restored
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "Zero-tap restore did not authenticate: ${e.message}")
            }
            RestoreSignInOutcome.Failed(e.message ?: "unknown")
        }
    }

    /**
     * Synchronous bounded entry point for [com.example.MasroufiBackupAgent.onRestoreFinished].
     */
    fun attemptZeroTapRestoreBlocking(context: Context): RestoreSignInOutcome {
        return runCatching {
            runBlocking(Dispatchers.IO) {
                withTimeoutOrNull(15_000L) {
                    attemptZeroTapRestore(context)
                } ?: RestoreSignInOutcome.Failed("timeout")
            }
        }.getOrElse { RestoreSignInOutcome.Failed(it.message ?: "error") }
    }

    /**
     * Performs dual Credential Manager state clear (active provider state + Restore Credential),
     * deletes local `noBackupFilesDir` markers, and requests best-effort server-side deactivation.
     */
    suspend fun clearRestoreCredentialOnSignOut(
        context: Context,
        idTokenBeforeSignOut: String?,
        apiClient: RestoreCredentialApiClient? = defaultApiClientOrNull(),
        platformAdapter: RestoreCredentialPlatformAdapter = JetpackRestoreCredentialAdapter
    ) {
        val storedCredId = readStoredCredentialId(context)
        runCatching {
            platformAdapter.clearActiveAndRestoreCredentials(context)
        }
        clearLocalMarkers(context)
        if (apiClient != null && !storedCredId.isNullOrBlank()) {
            runCatching {
                apiClient.revokeCredential(idTokenBeforeSignOut, storedCredId)
            }
        }
    }
}
