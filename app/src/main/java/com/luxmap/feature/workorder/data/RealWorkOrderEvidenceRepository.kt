package com.luxmap.feature.workorder.data

import com.luxmap.core.network.WorkOrdersApi
import com.luxmap.core.offline.LocalOfflineSnapshotEntity
import com.luxmap.core.offline.OfflineSnapshotDao
import com.luxmap.core.security.TokenStore
import com.luxmap.feature.workorder.data.dto.EvidenceItemDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.io.IOException
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RealWorkOrderEvidenceRepository
    @Inject
    constructor(
        private val api: WorkOrdersApi,
        private val snapshots: OfflineSnapshotDao,
        private val tokens: TokenStore,
    ) : WorkOrderEvidenceRepository {
        private val mutex = Mutex()
        private val json = Json { ignoreUnknownKeys = true }

        override suspend fun cached(workOrderId: String): List<EvidenceItemDto> =
            readCached(workOrderId)?.items.orEmpty()

        override suspend fun cachedSnapshot(workOrderId: String): List<EvidenceItemDto>? =
            readCached(workOrderId)?.takeIf { it.complete }?.items

        @OptIn(ExperimentalCoroutinesApi::class)
        override fun observeCachedSnapshot(workOrderId: String): Flow<List<EvidenceItemDto>?> =
            tokens.observeCachedUserId().flatMapLatest { owner ->
                if (owner == null) return@flatMapLatest flowOf(null)
                snapshots.observe(key(owner, workOrderId))
                    .map { snapshot ->
                        snapshot?.takeIf { sessionOrNull()?.second == owner }
                            ?.let { json.decodeFromString<EvidenceSnapshot>(it.json) }
                            ?.takeIf { it.complete }
                            ?.items
                    }
                    .onStart { emit(null) }
            }.distinctUntilChanged()

        private suspend fun readCached(workOrderId: String): EvidenceSnapshot? =
            mutex.withLock {
                val session = session()
                val result = read(key(session.second, workOrderId))
                ensureSession(session)
                result
            }

        override suspend fun refresh(workOrderId: String): List<EvidenceItemDto> =
            refresh(workOrderId, allowCachedFallback = true)

        override suspend fun refreshFromServer(workOrderId: String): List<EvidenceItemDto> =
            refresh(workOrderId, allowCachedFallback = false)

        private suspend fun refresh(
            workOrderId: String,
            allowCachedFallback: Boolean,
        ): List<EvidenceItemDto> =
            mutex.withLock {
                val session = session()
                val key = key(session.second, workOrderId)
                try {
                    val items = fetchCompleteListing(workOrderId, session)
                    snapshots.put(
                        LocalOfflineSnapshotEntity(
                            key,
                            json.encodeToString(EvidenceSnapshot(items, complete = true)),
                            Instant.now(),
                        ),
                    )
                    ensureSession(session)
                    items
                } catch (e: HttpException) {
                    ensureSession(session)
                    if (e.code() == 403 || e.code() == 404) snapshots.remove(key)
                    throw e
                } catch (e: IOException) {
                    ensureSession(session)
                    if (!allowCachedFallback) throw e
                    val cached = read(key)
                    ensureSession(session)
                    cached?.items ?: throw e
                }
            }

        private suspend fun fetchCompleteListing(
            workOrderId: String,
            session: Pair<String, String>,
        ): List<EvidenceItemDto> {
            val items = mutableListOf<EvidenceItemDto>()
            val ids = mutableSetOf<String>()
            var page = 1
            var total = 0
            do {
                val result = api.evidence(workOrderId, page, PAGE_SIZE)
                ensureSession(session)
                if (page == 1) total = result.total
                if (result.page != page || result.total != total ||
                    (result.items.isEmpty() && items.size < total) || items.size + result.items.size > total ||
                    result.items.any { !ids.add(it.evidenceId) }
                ) {
                    throw IOException("Incomplete evidence listing")
                }
                items.addAll(result.items)
                page++
            } while (items.size < total)
            return items
        }

        override suspend fun invalidate(workOrderId: String) {
            mutex.withLock {
                val session = session()
                snapshots.remove(key(session.second, workOrderId))
                ensureSession(session)
            }
        }

        private suspend fun read(key: String): EvidenceSnapshot? =
            snapshots.get(key)?.let { json.decodeFromString<EvidenceSnapshot>(it.json) }

        private suspend fun sessionOrNull(): Pair<String, String>? {
            val session = tokens.identitySessionId() ?: return null
            val owner = tokens.cachedUserId() ?: return null
            return (session to owner).takeIf { isCurrentSession(it) }
        }

        private suspend fun session(): Pair<String, String> =
            sessionOrNull() ?: throw CancellationException("No active signed-in user")

        private suspend fun isCurrentSession(expected: Pair<String, String>): Boolean =
            tokens.identitySessionId() == expected.first && tokens.cachedUserId() == expected.second

        private suspend fun ensureSession(expected: Pair<String, String>) {
            if (!isCurrentSession(expected)) throw CancellationException("Session changed")
        }

        private fun key(
            owner: String,
            workOrderId: String,
        ) = "work_order_evidence:$owner:$workOrderId"

        private companion object {
            const val PAGE_SIZE = 100
        }
    }

@Serializable
private data class EvidenceSnapshot(
    val items: List<EvidenceItemDto> = emptyList(),
    val complete: Boolean = false,
)
