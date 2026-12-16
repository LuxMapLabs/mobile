package com.luxmap.core.security

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Base64

@RunWith(AndroidJUnit4::class)
class TokenStoreIdentityTest {
    @Test
    fun refresh_preserves_identity_and_clear_removes_it() =
        runTest {
            val store = TokenStore(ApplicationProvider.getApplicationContext(), TokenCipher())
            store.clear()
            try {
                store.saveSession("access", "refresh", 3600, true, "A")
                val sessionA = store.identitySessionId()!!
                assertTrue(store.saveCachedUserIdForSession("user-A", sessionA))
                store.saveSession("access-2", "refresh-2", 3600)
                assertEquals("user-A", store.cachedUserId())
                assertEquals(sessionA, store.identitySessionId())
                store.saveSession("access-B", "refresh-B", 3600, true, "B")
                assertNull(store.cachedUserId())
                assertFalse(store.saveCachedUserIdForSession("user-A", sessionA))
                assertNull(store.cachedUserId())
                store.saveCachedUserId("user-B")
                store.clear()
                assertNull(store.cachedUserId())
            } finally {
                store.clear()
            }
        }

    @Test
    fun signing_in_knows_the_user_from_the_access_token_without_the_network() =
        runTest {
            val store = TokenStore(ApplicationProvider.getApplicationContext(), TokenCipher())
            store.clear()
            try {
                store.saveSession(jwt("USR-A"), "refresh", 3600, true, "A")
                assertEquals("USR-A", store.cachedUserId())
                store.saveSession(jwt("USR-A"), "refresh-2", 3600)
                assertEquals("USR-A", store.cachedUserId())
                store.saveSession(jwt("USR-B"), "refresh-B", 3600, true, "B")
                assertEquals("USR-B", store.cachedUserId())
            } finally {
                store.clear()
            }
        }

    @Test
    fun the_commune_inactive_notice_is_false_when_never_marked_and_true_only_once_after_marking() =
        runTest {
            val store = TokenStore(ApplicationProvider.getApplicationContext(), TokenCipher())
            store.clear()
            try {
                assertFalse(store.consumeCommuneInactive())
                store.markCommuneInactive()
                assertTrue(store.consumeCommuneInactive())
                assertFalse(store.consumeCommuneInactive())
            } finally {
                store.clear()
            }
        }

    private fun jwt(sub: String): String {
        val encoder = Base64.getUrlEncoder().withoutPadding()
        val header = encoder.encodeToString("""{"alg":"HS256"}""".toByteArray())
        val payload = encoder.encodeToString("""{"sub":"$sub"}""".toByteArray())
        return "$header.$payload.signature"
    }
}
