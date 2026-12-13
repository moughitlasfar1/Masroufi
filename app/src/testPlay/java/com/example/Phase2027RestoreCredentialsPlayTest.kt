package com.example

import android.content.Context
import androidx.credentials.exceptions.restorecredential.E2eeUnavailableException
import androidx.test.core.app.ApplicationProvider
import com.example.platform.HttpsRestoreCredentialApiClient
import com.example.platform.RestoreCredentialApiClient
import com.example.platform.RestoreCredentialManager
import com.example.platform.RestoreCredentialPlatformAdapter
import com.example.platform.RestoreKeyCreationOutcome
import com.example.platform.RestoreSignInOutcome
import com.example.security.AppSecurityManager
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Play-only unit tests for Phase 3 (2027 Zero-Tap Sign-In Restoration):
 * - CreateRestoreCredentialRequest with E2eeUnavailableException -> isCloudBackupEnabled=false fallback.
 * - Marker persistence strictly inside Context.noBackupFilesDir (never in backed-up SharedPreferences).
 * - Tier 1 / Tier 2 Zero-Tap restore flow + SEC-02 Forgot-PIN interactive recovery guard.
 * - Dual Credential Manager clear + local marker deletion + server revocation on sign-out.
 * - HTTPS-only transport enforcement on HttpsRestoreCredentialApiClient.
 */
@RunWith(RobolectricTestRunner::class)
class Phase2027RestoreCredentialsPlayTest {

    private lateinit var context: Context

    private class FakeApiClient(
        var registrationCredId: String = "cred_es256_abc123",
        var mintedCustomToken: String = "firebase_custom_token_xyz"
    ) : RestoreCredentialApiClient {
        var fetchCreationCount = 0
        var verifyRegCount = 0
        var fetchAssertionCount = 0
        var verifyAssertionCount = 0
        val revokedIds = mutableListOf<String>()

        override suspend fun fetchCreationOptions(idToken: String): String {
            fetchCreationCount++
            return """{"challenge":"Y2hhbGxlbmdl","rp":{"id":"masroufi.app","name":"Masroufi"}}"""
        }

        override suspend fun verifyRegistration(idToken: String, registrationResponseJson: String): String {
            verifyRegCount++
            return registrationCredId
        }

        override suspend fun fetchAssertionOptions(): String {
            fetchAssertionCount++
            return """{"challenge":"YXNzZXJ0aW9u","rpId":"masroufi.app"}"""
        }

        override suspend fun verifyAssertion(authenticationResponseJson: String): String {
            verifyAssertionCount++
            return mintedCustomToken
        }

        override suspend fun revokeCredential(idToken: String?, credentialId: String): Boolean {
            revokedIds.add(credentialId)
            return true
        }
    }

    private class FakePlatformAdapter(
        var throwE2eeOnCloudBackup: Boolean = false,
        var assertionToReturn: String? = """{"id":"cred_es256_abc123","response":{"signature":"sig"}}"""
    ) : RestoreCredentialPlatformAdapter {
        val createCloudFlags = mutableListOf<Boolean>()
        var dualClearCount = 0

        override suspend fun createRestoreKey(
            context: Context,
            requestJson: String,
            isCloudBackupEnabled: Boolean
        ): String {
            createCloudFlags.add(isCloudBackupEnabled)
            if (isCloudBackupEnabled && throwE2eeOnCloudBackup) {
                throw E2eeUnavailableException("E2EE cloud backup unavailable on device")
            }
            return """{"id":"cred_es256_abc123","response":{"attestationObject":"att"}}"""
        }

        override suspend fun getRestoreAssertion(context: Context, requestJson: String): String? {
            return assertionToReturn
        }

        override suspend fun clearActiveAndRestoreCredentials(context: Context) {
            dualClearCount++
        }
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        RestoreCredentialManager.clearLocalMarkers(context)
        AppSecurityManager.completePinRecoveryAfterInteractiveSignIn(context)
    }

    @Test
    fun `restore key creation writes noBackupFilesDir marker and is idempotent on subsequent launches`() = runTest {
        val api = FakeApiClient()
        val adapter = FakePlatformAdapter()

        val first = RestoreCredentialManager.ensureRestoreKeyCreatedIfSignedIn(
            context = context,
            apiClient = api,
            platformAdapter = adapter,
            idTokenProvider = { "valid_firebase_id_token" }
        )
        assertTrue(first is RestoreKeyCreationOutcome.Created)
        val created = first as RestoreKeyCreationOutcome.Created
        assertTrue(created.cloudBackupEnabled)
        assertEquals("cred_es256_abc123", created.credentialId)
        assertEquals(listOf(true), adapter.createCloudFlags)
        assertTrue(RestoreCredentialManager.hasSyncedRestoreCredential(context))
        assertEquals("cred_es256_abc123", RestoreCredentialManager.readStoredCredentialId(context))
        assertTrue(
            "Marker file MUST reside in context.noBackupFilesDir",
            RestoreCredentialManager.markerFile(context).parentFile == context.noBackupFilesDir
        )

        // Second call must skip creation because local marker is already present
        val second = RestoreCredentialManager.ensureRestoreKeyCreatedIfSignedIn(
            context = context,
            apiClient = api,
            platformAdapter = adapter,
            idTokenProvider = { "valid_firebase_id_token" }
        )
        assertEquals(RestoreKeyCreationOutcome.AlreadySynced, second)
        assertEquals(1, api.fetchCreationCount)
    }

    @Test
    fun `E2eeUnavailableException automatically retries with isCloudBackupEnabled false for D2D transfer`() = runTest {
        val api = FakeApiClient()
        val adapter = FakePlatformAdapter(throwE2eeOnCloudBackup = true)

        val outcome = RestoreCredentialManager.ensureRestoreKeyCreatedIfSignedIn(
            context = context,
            apiClient = api,
            platformAdapter = adapter,
            idTokenProvider = { "valid_firebase_id_token" }
        )

        assertTrue(outcome is RestoreKeyCreationOutcome.Created)
        assertFalse((outcome as RestoreKeyCreationOutcome.Created).cloudBackupEnabled)
        assertEquals(listOf(true, false), adapter.createCloudFlags)
        assertTrue(RestoreCredentialManager.hasSyncedRestoreCredential(context))
    }

    @Test
    fun `zero-tap restore exchanges assertion for Firebase custom token and respects Forgot-PIN recovery guard`() = runTest {
        val api = FakeApiClient(mintedCustomToken = "custom_tok_restored_99")
        val adapter = FakePlatformAdapter()
        var signedInToken: String? = null

        val outcome = RestoreCredentialManager.attemptZeroTapRestore(
            context = context,
            apiClient = api,
            platformAdapter = adapter,
            isAlreadySignedIn = { false },
            signInWithCustomToken = { token -> signedInToken = token }
        )

        assertEquals(RestoreSignInOutcome.Restored, outcome)
        assertEquals("custom_tok_restored_99", signedInToken)
        assertEquals(1, api.fetchAssertionCount)
        assertEquals(1, api.verifyAssertionCount)
        assertTrue(RestoreCredentialManager.hasSyncedRestoreCredential(context))

        // SEC-02: Forgot-PIN recovery MUST block silent zero-tap restore
        AppSecurityManager.beginPinRecoverySignOut(context)
        val blocked = RestoreCredentialManager.attemptZeroTapRestore(
            context = context,
            apiClient = api,
            platformAdapter = adapter,
            isAlreadySignedIn = { false },
            signInWithCustomToken = { error("Must not sign in during PIN recovery") }
        )
        assertEquals(RestoreSignInOutcome.SkippedForInteractiveRecovery, blocked)
    }

    @Test
    fun `sign-out executes dual Credential Manager clear, deletes noBackupFilesDir markers, and revokes on server`() = runTest {
        val api = FakeApiClient()
        val adapter = FakePlatformAdapter()
        RestoreCredentialManager.markSynced(context, "cred_es256_abc123")
        assertTrue(RestoreCredentialManager.hasSyncedRestoreCredential(context))

        RestoreCredentialManager.clearRestoreCredentialOnSignOut(
            context = context,
            idTokenBeforeSignOut = "id_token_before_logout",
            apiClient = api,
            platformAdapter = adapter
        )

        assertEquals(1, adapter.dualClearCount)
        assertFalse(RestoreCredentialManager.hasSyncedRestoreCredential(context))
        assertNull(RestoreCredentialManager.readStoredCredentialId(context))
        assertEquals(listOf("cred_es256_abc123"), api.revokedIds)
    }

    @Test
    fun `https api client rejects cleartext http base url`() = runTest {
        val cleartextClient = HttpsRestoreCredentialApiClient("http://insecure.example.com")
        var rejected = false
        try {
            cleartextClient.fetchAssertionOptions()
        } catch (_: IllegalArgumentException) {
            rejected = true
        }
        assertTrue("Cleartext http:// restore endpoint MUST be rejected", rejected)
    }
}
