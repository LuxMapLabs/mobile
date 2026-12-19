package com.luxmap.feature.workorder.data

import com.luxmap.core.security.TokenStore
import com.luxmap.feature.workorder.data.dao.WorkOrderDraftDao
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderDraftEntity
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private data class DraftFaultOutcomesEnvelope(
    val outcomes: Map<String, String> = emptyMap(),
    @SerialName("diagnosis_notes") val diagnosisNotes: Map<String, String> = emptyMap(),
    val diagnoses: Map<String, String> = emptyMap(),
)

@Singleton
class RealWorkOrderDraftRepository
    @Inject
    constructor(
        private val dao: WorkOrderDraftDao,
        private val tokenStore: TokenStore,
    ) : WorkOrderDraftRepository {
        override suspend fun ownerUserId(): String? = tokenStore.cachedUserId()

        override suspend fun load(
            ownerUserId: String,
            workOrderId: String,
        ): WorkOrderDraft? {
            checkOwner(ownerUserId)
            val row = dao.get(ownerUserId, workOrderId) ?: return null
            checkOwner(ownerUserId)
            val fault = decodeFaultOutcomes(row.faultOutcomesJson)
            return WorkOrderDraft(
                row.reportNote,
                row.materialsUsed,
                fault.outcomes,
                fault.diagnosisNotes,
                fault.diagnoses,
            )
        }

        override suspend fun save(
            ownerUserId: String,
            workOrderId: String,
            draft: WorkOrderDraft,
        ) {
            checkOwner(ownerUserId)
            val encoded =
                if (draft.faultDiagnosisNotes.isEmpty() && draft.faultDiagnoses.isEmpty()) {
                    json.encodeToString(draft.faultOutcomes)
                } else {
                    json.encodeToString(
                        DraftFaultOutcomesEnvelope(
                            outcomes = draft.faultOutcomes,
                            diagnosisNotes = draft.faultDiagnosisNotes,
                            diagnoses = draft.faultDiagnoses,
                        ),
                    )
                }
            dao.save(
                LocalWorkOrderDraftEntity(
                    ownerUserId,
                    workOrderId,
                    draft.reportNote,
                    draft.materialsUsed,
                    encoded,
                ),
            )
        }

        override suspend fun delete(
            ownerUserId: String,
            workOrderId: String,
        ) {
            checkOwner(ownerUserId)
            dao.delete(ownerUserId, workOrderId)
        }

        private suspend fun checkOwner(ownerUserId: String) {
            check(tokenStore.cachedUserId() == ownerUserId) { "Phiên đăng nhập đã thay đổi" }
        }

        private fun decodeFaultOutcomes(raw: String): DraftFaultOutcomesEnvelope {
            val element = json.parseToJsonElement(raw)
            if (element is JsonObject && element["outcomes"] is JsonObject) {
                return json.decodeFromString<DraftFaultOutcomesEnvelope>(raw)
            }
            return DraftFaultOutcomesEnvelope(outcomes = json.decodeFromString<Map<String, String>>(raw))
        }

        private companion object {
            val json = Json { ignoreUnknownKeys = true }
        }
    }
