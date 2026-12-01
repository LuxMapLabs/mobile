package com.luxmap.core.sync

import com.luxmap.core.network.UserApi
import com.luxmap.core.security.TokenStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject
import javax.inject.Singleton

interface SyncOwner {
    val userId: Flow<String?>

    suspend fun resolve(): String?
}

object NoSyncOwner : SyncOwner {
    override val userId: Flow<String?> = flowOf(null)

    override suspend fun resolve(): String? = null
}

@Singleton
class SessionSyncOwner
    @Inject
    constructor(
        private val tokenStore: TokenStore,
        private val userApi: UserApi,
    ) : SyncOwner {
        override val userId: Flow<String?> = tokenStore.observeCachedUserId()

        override suspend fun resolve(): String? {
            tokenStore.cachedUserId()?.let { return it }
            val session = tokenStore.identitySessionId() ?: return null
            val id =
                try {
                    userApi.me().userId
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    return null
                }
            return id.takeIf { tokenStore.saveCachedUserIdForSession(it, session) }
        }
    }
