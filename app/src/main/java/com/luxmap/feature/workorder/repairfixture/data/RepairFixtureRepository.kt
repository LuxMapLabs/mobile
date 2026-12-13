package com.luxmap.feature.workorder.repairfixture.data

import com.luxmap.core.security.TokenStore
import com.luxmap.feature.workorder.data.WorkOrderFixtureChange
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

interface RepairFixtureRepository {
    fun observe(workOrderId: String): Flow<List<FixtureDeclaration>>

    suspend fun declarations(workOrderId: String): List<FixtureDeclaration>

    suspend fun save(
        workOrderId: String,
        declaration: FixtureDeclaration,
    )

    suspend fun remove(
        workOrderId: String,
        poleId: String,
    )

    suspend fun seedFromServer(
        workOrderId: String,
        reports: List<WorkOrderFixtureChange>,
    )

    suspend fun markServerErrors(
        workOrderId: String,
        code: String,
        poleIds: List<String>,
    )

    suspend fun markSubmitted(workOrderId: String)
}

@Singleton
class RealRepairFixtureRepository
    @Inject
    constructor(
        private val dao: RepairFixtureDao,
        private val tokenStore: TokenStore,
    ) : RepairFixtureRepository {
        override fun observe(workOrderId: String): Flow<List<FixtureDeclaration>> =
            flow {
                val owner = tokenStore.cachedUserId()
                if (owner == null) {
                    emit(emptyList())
                } else {
                    emitAll(dao.observe(owner, workOrderId).map { rows -> rows.mapNotNull { it.toDeclaration() } })
                }
            }

        override suspend fun declarations(workOrderId: String): List<FixtureDeclaration> {
            val owner = tokenStore.cachedUserId() ?: return emptyList()
            return dao.all(owner, workOrderId).mapNotNull { it.toDeclaration() }
        }

        override suspend fun save(
            workOrderId: String,
            declaration: FixtureDeclaration,
        ) {
            val owner = tokenStore.cachedUserId() ?: return
            dao.upsert(declaration.copy(serverErrorCode = null).toEntity(owner, workOrderId))
        }

        override suspend fun remove(
            workOrderId: String,
            poleId: String,
        ) {
            val owner = tokenStore.cachedUserId() ?: return
            dao.delete(owner, workOrderId, poleId)
        }

        override suspend fun seedFromServer(
            workOrderId: String,
            reports: List<WorkOrderFixtureChange>,
        ) {
            val owner = tokenStore.cachedUserId() ?: return
            if (reports.isEmpty()) return
            val rows =
                reports.mapNotNull { it.toDeclaration() }.map {
                    it.toEntity(
                        owner,
                        workOrderId,
                        submitted = true,
                    )
                }
            dao.replaceWhen(owner, workOrderId, rows, ::canReplaceWithServer)
        }

        override suspend fun markServerErrors(
            workOrderId: String,
            code: String,
            poleIds: List<String>,
        ) {
            val owner = tokenStore.cachedUserId() ?: return
            if (poleIds.isNotEmpty()) dao.markError(owner, workOrderId, poleIds, code)
        }

        override suspend fun markSubmitted(workOrderId: String) {
            val owner = tokenStore.cachedUserId() ?: return
            dao.markSubmitted(owner, workOrderId)
        }
    }

internal fun canReplaceWithServer(rows: List<LocalRepairFixtureChangeEntity>): Boolean =
    rows.all { it.submitted && it.serverErrorCode == null }

private fun FixtureDeclaration.toEntity(
    owner: String,
    workOrderId: String,
    submitted: Boolean = false,
) = LocalRepairFixtureChangeEntity(
    ownerUserId = owner,
    workOrderId = workOrderId,
    poleId = poleId,
    action = action.wireValue,
    replacedOn = replacedOn?.toString(),
    manufacturer = manufacturer,
    lampModel = lampModel,
    lampCode = lampCode,
    lampWatt = lampWatt,
    lampCount = lampCount,
    warrantyMonths = warrantyMonths,
    labelPhotoMissingReason = labelPhotoMissingReason,
    note = note,
    serverErrorCode = serverErrorCode,
    submitted = submitted,
)

private fun LocalRepairFixtureChangeEntity.toDeclaration(): FixtureDeclaration? {
    val parsed = FixtureChangeAction.fromWire(action) ?: return null
    return FixtureDeclaration(
        poleId = poleId,
        action = parsed,
        replacedOn = replacedOn?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
        manufacturer = manufacturer,
        lampModel = lampModel,
        lampCode = lampCode,
        lampWatt = lampWatt,
        lampCount = lampCount,
        warrantyMonths = warrantyMonths,
        labelPhotoMissingReason = labelPhotoMissingReason,
        note = note,
        serverErrorCode = serverErrorCode,
    )
}
