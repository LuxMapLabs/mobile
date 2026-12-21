package com.luxmap.feature.workorder.repairfixture.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import com.luxmap.core.theme.Dimens
import com.luxmap.core.theme.Spacing
import com.luxmap.core.ui.clearFocusOnTapOutside
import com.luxmap.core.ui.components.BottomActionBar
import com.luxmap.core.ui.components.LuxBanner
import com.luxmap.core.ui.components.LuxBannerTone
import com.luxmap.core.ui.components.LuxCard
import com.luxmap.core.ui.components.LuxChildTopBar
import com.luxmap.core.ui.components.LuxCollapsibleSection
import com.luxmap.core.ui.components.LuxSegment
import com.luxmap.core.ui.components.LuxSegmented
import com.luxmap.core.ui.icons.LuxIcons
import com.luxmap.feature.survey.data.PoleListItem
import com.luxmap.feature.workorder.data.EvidenceKind
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderEvidenceEntity
import com.luxmap.feature.workorder.repairfixture.data.FixtureChangeAction
import com.luxmap.feature.workorder.repairfixture.data.FixtureContext
import com.luxmap.feature.workorder.repairfixture.data.FixtureDeclaration
import com.luxmap.feature.workorder.repairfixture.data.FixtureField
import com.luxmap.feature.workorder.repairfixture.data.hasValidLampSpecs
import com.luxmap.feature.workorder.repairfixture.data.installAction
import com.luxmap.feature.workorder.repairfixture.data.matchingFixture
import com.luxmap.feature.workorder.repairfixture.data.oldFixtureStillUnderWarranty
import com.luxmap.feature.workorder.repairfixture.data.problems
import com.luxmap.feature.workorder.ui.detail.sections.CompletionEvidenceSection
import com.luxmap.feature.workorder.ui.detail.sections.CompletionFieldHeader
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FixtureDeclarationScreen(
    poleId: String,
    poleLabel: String,
    initial: FixtureDeclaration?,
    pole: PoleListItem?,
    today: LocalDate,
    contextFor: (FixtureDeclaration) -> FixtureContext,
    labelPhotos: List<LocalWorkOrderEvidenceEntity>,
    beforePhotos: List<LocalWorkOrderEvidenceEntity>,
    afterPhotos: List<LocalWorkOrderEvidenceEntity>,
    onCapture: (EvidenceKind, FixtureDeclaration) -> Unit,
    onRemovePhoto: (String) -> Unit,
    onSave: (FixtureDeclaration) -> Unit,
    onDismiss: () -> Unit,
) {
    val hasFixture = pole?.let { it.fixtureId != null }
    var draft by rememberSaveable(stateSaver = FixtureDeclarationSaver) { mutableStateOf(initial) }
    var showErrors by rememberSaveable { mutableStateOf(false) }
    var askingOldFixture by rememberSaveable { mutableStateOf(false) }
    var revealLampFields by rememberSaveable { mutableStateOf(false) }
    val showLampFields = revealLampFields || !hasValidLampSpecs(pole?.lampWatt, pole?.lampCount)
    val current = draft?.matchingFixture(hasFixture)
    val installing = current?.action?.installsFixture == true
    val oldFixtureUnanswered = askingOldFixture && !installing
    val problems = if (current != null && showErrors) current.problems(contextFor(current)) else emptySet()
    val selectAction: (FixtureChangeAction) -> Unit = { action ->
        askingOldFixture = false
        draft = switchAction(current, action, poleId, pole, today)
    }

    val close: () -> Unit = {
        draft?.matchingFixture(hasFixture)?.takeIf { it != initial }?.let(onSave)
        onDismiss()
    }

    BackHandler(onBack = close)
    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = { LuxChildTopBar(title = "Khai báo $poleLabel", onBack = close) },
            bottomBar = {
                BottomActionBar(
                    ctaText = "Lưu khai báo",
                    ctaEnabled = current != null,
                    onCtaClick = {
                        val toSave = current ?: return@BottomActionBar
                        showErrors = true
                        if (oldFixtureUnanswered) return@BottomActionBar
                        onSave(toSave)
                        val saveProblems = toSave.problems(contextFor(toSave))
                        if (FixtureField.LAMP_WATT in saveProblems || FixtureField.LAMP_COUNT in saveProblems) {
                            revealLampFields = true
                        }
                        if (saveProblems.isEmpty()) onDismiss()
                    },
                )
            },
            containerColor = MaterialTheme.colorScheme.background,
            modifier = Modifier.testTag(FIXTURE_DECLARATION_TAG),
        ) { padding ->
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .consumeWindowInsets(padding)
                        .clearFocusOnTapOutside()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = Spacing.lg, vertical = Spacing.md),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                CompletionFieldHeader(title = "Cách xử lý", required = true)
                LuxCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = Spacing.xs)) {
                    ActionOption(
                        label = FixtureChangeAction.REPAIRED_IN_PLACE.label(),
                        selected = current?.action == FixtureChangeAction.REPAIRED_IN_PLACE && !askingOldFixture,
                        onSelect = { selectAction(FixtureChangeAction.REPAIRED_IN_PLACE) },
                    )
                    ActionOption(
                        label = INSTALL_OPTION_LABEL,
                        selected = installing || askingOldFixture,
                        onSelect = {
                            when {
                                hasFixture != null -> selectAction(installAction(hasFixture))
                                !installing -> askingOldFixture = true
                            }
                        },
                    )
                    if (hasFixture == null && (installing || askingOldFixture)) {
                        OldFixtureQuestion(
                            selected = current?.action?.takeIf { installing },
                            onSelect = selectAction,
                        )
                    }
                    ActionOption(
                        label = FixtureChangeAction.NOT_FIXED.label(),
                        selected = current?.action == FixtureChangeAction.NOT_FIXED && !askingOldFixture,
                        onSelect = { selectAction(FixtureChangeAction.NOT_FIXED) },
                    )
                }
                if (showErrors && oldFixtureUnanswered) ErrorText(OLD_FIXTURE_UNANSWERED)
                if (FixtureField.ACTION in problems) ErrorText(FixtureField.ACTION.message())
                if (current != null && current.action.installsFixture) {
                    CompletionFieldHeader(title = "Bộ đèn mới", required = false)
                    LuxCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            RequiredFixtureFields(
                                draft = current,
                                earliest = contextFor(current).assignedOn,
                                today = today,
                                problems = problems,
                                showLampFields = showLampFields,
                                onChange = { draft = it },
                            )
                            if (current.oldFixtureStillUnderWarranty(pole?.warrantyExpiry)) {
                                WarrantyReminder(pole?.warrantyExpiry.orEmpty())
                            }
                        }
                    }
                    val optionalProblems = problems intersect OPTIONAL_FIELDS
                    LuxCollapsibleSection(
                        title = "Thông tin thêm",
                        summary = current.optionalSummary(),
                        expandOn = optionalProblems.ifEmpty { null } ?: Unit.takeIf { current.hasOptionalValues() },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        OptionalFixtureFields(draft = current, problems = problems, onChange = { draft = it })
                    }
                }
                if (current != null) {
                    CompletionFieldHeader(title = "Ảnh", required = false)
                    LuxCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                            if (current.action.installsFixture) {
                                CompletionEvidenceSection(
                                    title = "Ảnh tem nhãn",
                                    required = false,
                                    photos = labelPhotos,
                                    editable = true,
                                    onAdd = { onCapture(EvidenceKind.FIXTURE_LABEL, current) },
                                    onRemove = onRemovePhoto,
                                )
                                if (FixtureField.LABEL in problems) ErrorText(FixtureField.LABEL.message())
                            }
                            CompletionEvidenceSection(
                                title = "Ảnh trước sửa chữa",
                                required = false,
                                photos = beforePhotos,
                                editable = true,
                                onAdd = { onCapture(EvidenceKind.BEFORE, current) },
                                onRemove = onRemovePhoto,
                            )
                            if (current.action != FixtureChangeAction.NOT_FIXED) {
                                CompletionEvidenceSection(
                                    title = "Ảnh sau sửa chữa",
                                    required = true,
                                    photos = afterPhotos,
                                    editable = true,
                                    onAdd = { onCapture(EvidenceKind.AFTER, current) },
                                    onRemove = onRemovePhoto,
                                )
                                if (FixtureField.AFTER_PHOTO in problems) ErrorText(FixtureField.AFTER_PHOTO.message())
                            }
                        }
                    }
                    CompletionFieldHeader(title = "Ghi chú", required = current.action == FixtureChangeAction.NOT_FIXED)
                    OutlinedTextField(
                        value = current.note,
                        onValueChange = { draft = current.copy(note = it) },
                        placeholder = { Text("VD: Thiếu xe nâng, hẹn quay lại") },
                        isError = FixtureField.NOTE in problems,
                        supportingText =
                            if (FixtureField.NOTE in problems) {
                                { Text(FixtureField.NOTE.message()) }
                            } else {
                                null
                            },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

const val FIXTURE_DECLARATION_TAG = "fixture_declaration_screen"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RequiredFixtureFields(
    draft: FixtureDeclaration,
    earliest: LocalDate?,
    today: LocalDate,
    problems: Set<FixtureField>,
    showLampFields: Boolean,
    onChange: (FixtureDeclaration) -> Unit,
) {
    var picking by rememberSaveable { mutableStateOf(false) }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = Dimens.minTouchTarget)
                .clickable(role = Role.Button, onClickLabel = "Đổi ngày thay") { picking = true },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Icon(
            imageVector = LuxIcons.CalendarDays,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Ngày thay *",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(text = replacedOnLabel(draft.replacedOn, today), style = MaterialTheme.typography.bodyLarge)
        }
        Text(text = "Đổi", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
    if (FixtureField.REPLACED_ON in problems) ErrorText(FixtureField.REPLACED_ON.message())
    if (picking) {
        val state =
            rememberDatePickerState(
                initialSelectedDateMillis = draft.replacedOn?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
                yearRange = (earliest?.year ?: today.year)..today.year,
                selectableDates = ReplacementDates(earliest, today),
            )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let {
                            onChange(
                                draft.copy(replacedOn = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()),
                            )
                        }
                        picking = false
                    },
                ) { Text("Chọn") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Huỷ") } },
        ) { DatePicker(state = state) }
    }
    if (!showLampFields) return
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        NumberField(
            label = "Công suất (W) *",
            value = draft.lampWatt,
            onValueChange = { onChange(draft.copy(lampWatt = it)) },
            error = fieldError(FixtureField.LAMP_WATT, problems),
            modifier = Modifier.weight(1f),
        )
        NumberField(
            label = "Số bóng *",
            value = draft.lampCount,
            onValueChange = { onChange(draft.copy(lampCount = it)) },
            error = fieldError(FixtureField.LAMP_COUNT, problems),
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun OptionalFixtureFields(
    draft: FixtureDeclaration,
    problems: Set<FixtureField>,
    onChange: (FixtureDeclaration) -> Unit,
) {
    OutlinedTextField(
        value = draft.manufacturer,
        onValueChange = { onChange(draft.copy(manufacturer = it)) },
        label = { Text("Hãng sản xuất") },
        singleLine = true,
        isError = FixtureField.MANUFACTURER in problems,
        supportingText = fieldError(FixtureField.MANUFACTURER, problems),
        modifier = Modifier.fillMaxWidth(),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        OutlinedTextField(
            value = draft.lampModel,
            onValueChange = { onChange(draft.copy(lampModel = it)) },
            label = { Text("Model") },
            singleLine = true,
            isError = FixtureField.LAMP_MODEL in problems,
            supportingText = fieldError(FixtureField.LAMP_MODEL, problems),
            modifier = Modifier.weight(1f),
        )
        OutlinedTextField(
            value = draft.lampCode,
            onValueChange = { onChange(draft.copy(lampCode = it)) },
            label = { Text("Mã đèn") },
            singleLine = true,
            isError = FixtureField.LAMP_CODE in problems,
            supportingText = fieldError(FixtureField.LAMP_CODE, problems),
            modifier = Modifier.weight(1f),
        )
    }
    NumberField(
        label = "Bảo hành (tháng)",
        value = draft.warrantyMonths,
        onValueChange = { onChange(draft.copy(warrantyMonths = it)) },
        error = fieldError(FixtureField.WARRANTY, problems) ?: { Text("0 = không bảo hành, để trống = chưa rõ") },
        isError = FixtureField.WARRANTY in problems,
        modifier = Modifier.fillMaxWidth(),
    )
}

internal fun replacedOnLabel(
    date: LocalDate?,
    today: LocalDate,
): String =
    when (date) {
        null -> "Chưa chọn"
        today -> "Hôm nay, ${date.format(DATE_FORMAT)}"
        today.minusDays(1) -> "Hôm qua, ${date.format(DATE_FORMAT)}"
        else -> date.format(DATE_FORMAT)
    }

internal fun FixtureDeclaration.hasOptionalValues(): Boolean =
    manufacturer.isNotBlank() || lampModel.isNotBlank() || lampCode.isNotBlank() || warrantyMonths != null

internal fun FixtureDeclaration.optionalSummary(): String {
    val parts =
        listOfNotNull(
            manufacturer.trim().ifEmpty { null },
            lampModel.trim().ifEmpty { null },
            lampCode.trim().ifEmpty { null },
            warrantyMonths?.let { "Bảo hành $it tháng" },
        )
    return parts.joinToString(", ").ifEmpty { "Hãng, model, mã đèn, bảo hành (không bắt buộc)" }
}

private val OPTIONAL_FIELDS =
    setOf(FixtureField.MANUFACTURER, FixtureField.LAMP_MODEL, FixtureField.LAMP_CODE, FixtureField.WARRANTY)

@Composable
private fun NumberField(
    label: String,
    value: Int?,
    onValueChange: (Int?) -> Unit,
    error: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
    isError: Boolean = error != null,
) {
    OutlinedTextField(
        value = value?.toString().orEmpty(),
        onValueChange = { text ->
            val digits = text.filter(Char::isDigit).take(MAX_NUMBER_DIGITS)
            onValueChange(digits.toIntOrNull())
        },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        isError = isError,
        supportingText = error,
        modifier = modifier,
    )
}

@Composable
private fun WarrantyReminder(expiry: String) {
    val date = runCatching { LocalDate.parse(expiry).format(DATE_FORMAT) }.getOrDefault(expiry)
    LuxBanner(
        message = "Bộ đèn cũ còn bảo hành tới $date. Mang bộ cũ về để làm thủ tục bảo hành.",
        tone = LuxBannerTone.INFO,
    )
}

@Composable
private fun ErrorText(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
}

private fun fieldError(
    field: FixtureField,
    problems: Set<FixtureField>,
): (@Composable () -> Unit)? = if (field in problems) ({ Text(field.message()) }) else null

private fun switchAction(
    current: FixtureDeclaration?,
    action: FixtureChangeAction,
    poleId: String,
    pole: PoleListItem?,
    today: LocalDate,
): FixtureDeclaration {
    if (current == null) return newDeclaration(poleId, action, pole, today)
    if (current.action.installsFixture && action.installsFixture) return current.copy(action = action)
    return newDeclaration(current.poleId, action, pole, today).copy(note = current.note)
}

@OptIn(ExperimentalMaterial3Api::class)
internal class ReplacementDates(
    private val earliest: LocalDate?,
    private val today: LocalDate,
) : SelectableDates {
    override fun isSelectableDate(utcTimeMillis: Long): Boolean {
        val date = Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate()
        return date <= today && (earliest == null || date >= earliest)
    }

    override fun isSelectableYear(year: Int): Boolean =
        year <= today.year && (earliest == null || year >= earliest.year)
}

private val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")
private const val MAX_NUMBER_DIGITS = 5

private val FixtureDeclarationSaver =
    listSaver<FixtureDeclaration?, String?>(
        save = { value ->
            if (value == null) {
                emptyList()
            } else {
                listOf(
                    value.poleId,
                    value.action.wireValue,
                    value.replacedOn?.toString(),
                    value.manufacturer,
                    value.lampModel,
                    value.lampCode,
                    value.lampWatt?.toString(),
                    value.lampCount?.toString(),
                    value.warrantyMonths?.toString(),
                    value.labelPhotoMissingReason,
                    value.note,
                )
            }
        },
        restore = { saved ->
            val action = FixtureChangeAction.fromWire(saved.getOrNull(1))
            if (saved.isEmpty() || action == null) {
                null
            } else {
                FixtureDeclaration(
                    poleId = saved[0].orEmpty(),
                    action = action,
                    replacedOn = saved[2]?.let(LocalDate::parse),
                    manufacturer = saved[3].orEmpty(),
                    lampModel = saved[4].orEmpty(),
                    lampCode = saved[5].orEmpty(),
                    lampWatt = saved[6]?.toIntOrNull(),
                    lampCount = saved[7]?.toIntOrNull(),
                    warrantyMonths = saved[8]?.toIntOrNull(),
                    labelPhotoMissingReason = saved[9].orEmpty(),
                    note = saved[10].orEmpty(),
                )
            }
        },
    )

@Composable
private fun ActionOption(
    label: String,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = Dimens.minTouchTarget)
                .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
                .padding(horizontal = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(text = label, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun OldFixtureQuestion(
    selected: FixtureChangeAction?,
    onSelect: (FixtureChangeAction) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.xs),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Text(
            text = "Cột này đang có bộ đèn không?",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LuxSegmented(
            segments =
                listOf(
                    LuxSegment(FixtureChangeAction.REPLACED, "Có, thay bộ cũ"),
                    LuxSegment(FixtureChangeAction.INSTALLED_NEW, "Chưa có đèn"),
                ),
            selected = selected,
            onSelect = onSelect,
        )
    }
}

private const val OLD_FIXTURE_UNANSWERED = "Chọn cột này đang có bộ đèn hay chưa"
