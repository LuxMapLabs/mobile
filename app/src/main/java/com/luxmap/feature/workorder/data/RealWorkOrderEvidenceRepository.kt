package com.luxmap.feature.workorder.data

import com.luxmap.core.network.WorkOrdersApi
import com.luxmap.core.offline.LocalOfflineSnapshotEntity
import com.luxmap.core.offline.OfflineSnapshotDao
import com.luxmap.core.security.TokenStore
import com.luxmap.feature.workorder.data.dto.EvidenceItemDto
import kotlinx.coroutines.CancellationException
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
            mutex.withLock {
                val session = session()
                val result = read(key(session.second, workOrderId)).orEmpty()
                ensureSession(session)
                result
            }

        override suspend fun refresh(workOrderId: String): List<EvidenceItemDto> =
            mutex.withLock {
                val session = session()
                val key = key(session.second, workOrderId)
                try {
                    val items = mutableListOf<EvidenceItemDto>()
                    var page = 1
                    do {
                        val result = api.evidence(workOrderId, page, PAGE_SIZE)
                        ensureSession(session)
                        if (result.page != page || (result.items.isEmpty() && items.size < result.total)) {
                            throw IOException("Incomplete evidence listing")
                        }
                        items.addAll(result.items)
                        page++
                    } while (items.size < result.total)
                    val distinct = items.distinctBy { it.evidenceId }
                    snapshots.put(
                        LocalOfflineSnapshotEntity(key, json.encodeToString(EvidenceSnapshot(distinct)), Instant.now()),
                    )
                    ensureSession(session)
                    distinct
                } catch (e: HttpException) {
                    ensureSession(session)
                    if (e.code() == 403 || e.code() == 404) snapshots.remove(key)
                    throw e
                } catch (e: IOException) {
                    ensureSession(session)
                    val cached = read(key)
                    ensureSession(session)
                    cached ?: throw e
                }
            }

        override suspend fun invalidate(workOrderId: String) {
            mutex.withLock {
                val session = session()
                snapshots.remove(key(session.second, workOrderId))
                ensureSession(session)
            }
        }

        private suspend fun read(key: String): List<EvidenceItemDto>? =
            snapshots.get(key)?.let { json.decodeFromString<EvidenceSnapshot>(it.json).items }

        private suspend fun session(): Pair<String, String> {
            val session = tokens.identitySessionId() ?: throw CancellationException("No active session")
            val owner = tokens.cachedUserId() ?: throw CancellationException("No current user")
            return (session to owner).also { ensureSession(it) }
        }

        private suspend fun ensureSession(expected: Pair<String, String>) {
            if (tokens.identitySessionId() != expected.first || tokens.cachedUserId() != expected.second) {
                throw CancellationException("Session changed")
            }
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
private data class EvidenceSnapshot(val items: List<EvidenceItemDto> = emptyList())
