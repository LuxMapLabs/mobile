package com.luxmap.feature.workorder.repairfixture.ui

import com.luxmap.feature.survey.data.PoleListItem
import com.luxmap.feature.workorder.repairfixture.data.FixtureChangeAction
import com.luxmap.feature.workorder.repairfixture.data.FixtureDeclaration
import com.luxmap.feature.workorder.repairfixture.data.FixtureField
import java.time.LocalDate

fun FixtureChangeAction.label(): String =
    when (this) {
        FixtureChangeAction.REPAIRED_IN_PLACE -> "Sửa tại chỗ"
        FixtureChangeAction.REPLACED -> "Thay bộ đèn"
        FixtureChangeAction.INSTALLED_NEW -> "Lắp mới"
        FixtureChangeAction.NOT_FIXED -> "Chưa sửa được"
    }

fun FixtureField.message(): String =
    when (this) {
        FixtureField.ACTION -> "Cách xử lý không khớp tình trạng bộ đèn của cột"
        FixtureField.REPLACED_ON -> "Ngày thay phải từ ngày nhận lệnh tới hôm nay"
        FixtureField.MANUFACTURER -> "Nhập hãng, hoặc chọn \"Không rõ\""
        FixtureField.LAMP_MODEL -> "Model tối đa 128 ký tự"
        FixtureField.LAMP_CODE -> "Mã đèn tối đa 64 ký tự"
        FixtureField.LAMP_WATT -> "Công suất từ 1 đến 10000 W"
        FixtureField.LAMP_COUNT -> "Số bóng từ 1 đến 4"
        FixtureField.WARRANTY -> "Bảo hành từ 0 đến 120 tháng"
        FixtureField.LABEL -> "Chụp ảnh tem nhãn, hoặc ghi lý do không chụp được"
        FixtureField.AFTER_PHOTO -> "Chụp ít nhất 1 ảnh sau sửa chữa của cột này"
        FixtureField.NOTE -> "Ghi rõ lý do chưa sửa được (tối đa 2000 ký tự)"
    }

fun fixtureServerErrorMessage(code: String): String {
    val field = code.substringAfter("VALIDATION_FAILED:", missingDelimiterValue = "")
    FIELD_BY_WIRE[field]?.let { return it.message() }
    return when (code.substringBefore(':')) {
        "FIXTURE_CHANGES_REQUIRED" -> "Cột này chưa được khai báo."
        "FIXTURE_NOT_IN_SERVICE" -> "Cột không còn bộ đèn đang lắp. Hãy chọn \"Lắp mới\"."
        "FIXTURE_ALREADY_IN_SERVICE" -> "Cột đã có bộ đèn. Hãy chọn \"Thay bộ đèn\"."
        "FIXTURE_LABEL_REQUIRED" -> "Máy chủ chưa nhận ảnh tem nhãn. Chụp lại hoặc ghi lý do."
        "AFTER_EVIDENCE_REQUIRED" -> "Máy chủ chưa nhận ảnh sau sửa chữa của cột này. Chụp ảnh sau rồi lưu lại."
        "LAMP_CODE_TAKEN" -> "Mã đèn đã được dùng ở cột khác trong xã."
        else -> "Thông tin khai báo chưa hợp lệ. Kiểm tra ngày thay và các số liệu."
    }
}

private val FIELD_BY_WIRE =
    mapOf(
        "replaced_on" to FixtureField.REPLACED_ON,
        "manufacturer" to FixtureField.MANUFACTURER,
        "lamp_model" to FixtureField.LAMP_MODEL,
        "lamp_code" to FixtureField.LAMP_CODE,
        "lamp_watt" to FixtureField.LAMP_WATT,
        "lamp_count" to FixtureField.LAMP_COUNT,
        "warranty_months" to FixtureField.WARRANTY,
        "label_photo_missing_reason" to FixtureField.LABEL,
        "note" to FixtureField.NOTE,
    )

fun FixtureDeclaration.summary(): String {
    if (!action.installsFixture) return action.label()
    val parts = mutableListOf(action.label())
    manufacturer.trim().takeIf { it.isNotEmpty() }?.let(parts::add)
    if (lampWatt != null && lampCount != null) parts += "$lampCount × ${lampWatt}W"
    when (warrantyMonths) {
        null -> Unit
        0 -> parts += "Không bảo hành"
        else -> parts += "BH $warrantyMonths tháng"
    }
    return parts.joinToString(" · ")
}

fun newDeclaration(
    poleId: String,
    action: FixtureChangeAction,
    pole: PoleListItem?,
    today: LocalDate,
): FixtureDeclaration =
    if (action.installsFixture) {
        FixtureDeclaration(poleId, action, replacedOn = today, lampWatt = pole?.lampWatt, lampCount = pole?.lampCount)
    } else {
        FixtureDeclaration(poleId, action)
    }
