@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

package com.dantelin.healthjournal.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dantelin.healthjournal.data.AttachmentItem
import com.dantelin.healthjournal.data.MAX_RECORD_ATTACHMENTS
import com.dantelin.healthjournal.data.NewAttachment
import com.dantelin.healthjournal.data.RecordDraft
import com.dantelin.healthjournal.data.Repository
import com.dantelin.healthjournal.data.UserError
import com.dantelin.healthjournal.data.formatSize
import com.dantelin.healthjournal.domain.SYMPTOM_OPTIONS
import com.dantelin.healthjournal.domain.formatOccurred
import com.dantelin.healthjournal.domain.formatSleep
import com.dantelin.healthjournal.domain.joinSymptoms
import com.dantelin.healthjournal.domain.nowLocal
import com.dantelin.healthjournal.domain.parseOccurred
import com.dantelin.healthjournal.domain.parseSleep
import com.dantelin.healthjournal.domain.splitSymptoms
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDateTime
import com.dantelin.healthjournal.i18n.LocalStrings

private data class Form(
    val memberId: Long? = null,
    val legacyChild: String = "",
    val occurred: LocalDateTime = nowLocal(),
    val temperature: String = "",
    val sleepStart: String = "",
    val sleepEnd: String = "",
    val sleepLegacy: String = "",
    val replaceSleep: Boolean = false,
    val symptoms: Set<String> = emptySet(),
    val symptomDetails: String = "",
    val medication: String = "",
    val care: String = "",
    val notes: String = "",
)

@Composable
fun EditScreen(repository: Repository, platform: PlatformActions, navigator: Navigator, screen: Screen.Edit) {
    val s = LocalStrings.current
    val members by repository.members.collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    var form by remember(screen) { mutableStateOf(Form()) }
    var initial by remember(screen) { mutableStateOf<Form?>(null) }
    val saved = remember(screen) { mutableStateListOf<AttachmentItem>() }
    val removed = remember(screen) { mutableStateListOf<Long>() }
    val added = remember(screen) { mutableStateListOf<NewAttachment>() }
    var error by remember(screen) { mutableStateOf("") }
    var busy by remember(screen) { mutableStateOf<String?>(null) }
    var dialog by remember(screen) { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }
    val editing = screen.recordId != null

    LaunchedEffect(screen) {
        val sourceId = screen.recordId ?: screen.copyFrom
        val source = sourceId?.let { repository.record(it) }
        var loaded = Form()
        if (source != null) {
            val (chosen, details) = splitSymptoms(source.symptoms)
            val sleep = parseSleep(source.sleepTime)
            loaded = Form(
                memberId = source.memberId,
                legacyChild = if (source.memberId == null) source.child else "",
                occurred = if (editing) parseOccurred(source.occurred) ?: nowLocal() else nowLocal(),
                temperature = source.temperature,
                sleepStart = sleep.start,
                sleepEnd = sleep.end,
                sleepLegacy = sleep.legacy,
                symptoms = chosen,
                symptomDetails = details,
                medication = source.medication,
                care = source.care,
                notes = source.notes,
            )
            if (editing) saved.addAll(repository.attachments(source.id))
        } else if (screen.recordId == null) {
            val all = repository.allMembersNow()
            if (all.size == 1) loaded = loaded.copy(memberId = all.first().id)
        }
        form = loaded
        initial = loaded
    }

    val dirty = initial != null && (form != initial || added.isNotEmpty() || removed.isNotEmpty())
    DisposableEffect(dirty) {
        navigator.backInterceptor = { if (dirty) { dialog = "discard"; true } else false }
        onDispose { navigator.backInterceptor = null }
    }

    fun save() {
        val sleep = if (form.sleepLegacy.isNotEmpty() && !form.replaceSleep) form.sleepLegacy
        else formatSleep(form.sleepStart, form.sleepEnd)
        val draft = RecordDraft(
            memberId = form.memberId,
            child = form.legacyChild,
            occurred = formatOccurred(form.occurred),
            temperature = form.temperature,
            symptoms = joinSymptoms(form.symptoms, form.symptomDetails),
            medication = form.medication,
            care = form.care,
            notes = form.notes,
            sleepTime = sleep,
        )
        busy = s.saving
        scope.launch {
            try {
                repository.saveRecord(screen.recordId, draft, added.toList(), removed.toSet())
                navigator.backInterceptor = null
                navigator.pop()
            } catch (failure: UserError) {
                error = failure.text(s)
            } catch (failure: Exception) {
                error = s.saveFailedWith(failure.message ?: "")
            } finally {
                busy = null
            }
        }
    }

    fun addFiles(pick: suspend () -> List<NewAttachment>) {
        scope.launch {
            try {
                val files = pick()
                val total = saved.size - removed.size + added.size + files.size
                if (total > MAX_RECORD_ATTACHMENTS) throw UserError { it.errTooManyFiles }
                added.addAll(files)
                error = ""
            } catch (failure: UserError) {
                error = failure.text(s)
            }
        }
    }

    ScreenScaffold(
        title = when {
            editing -> s.editRecord
            screen.copyFrom != null -> s.checkCopiedRecord
            else -> s.newRecord
        },
        onBack = { navigator.back() },
        actions = {
            TextButton(onClick = { save() }, enabled = initial != null && busy == null) { Text(s.save) }
            if (editing) {
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, s.more) }
                    DropdownMenu(menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text(s.copyAsNew) },
                            leadingIcon = { Icon(Icons.Default.ContentCopy, null) },
                            onClick = { menu = false; navigator.push(Screen.Edit(copyFrom = screen.recordId)) },
                        )
                        DropdownMenuItem(
                            text = { Text(s.deleteRecord) },
                            leadingIcon = { Icon(Icons.Default.Delete, null) },
                            onClick = { menu = false; dialog = "delete" },
                        )
                    }
                }
            }
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (screen.copyFrom != null) {
                Hint(s.copiedHint)
            }
            if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
            if (members.isEmpty() && form.legacyChild.isEmpty()) {
                OutlinedButton(onClick = { navigator.push(Screen.Settings) }) { Text(s.noMembersGoSettings) }
            }

            val choices = buildList {
                if (form.legacyChild.isNotEmpty()) add(Choice<Long?>(null, s.legacyName(form.legacyChild)))
                members.forEach { add(Choice<Long?>(it.id, it.label)) }
            }
            DropdownField(s.memberRequired, form.memberId, choices, Modifier.fillMaxWidth()) { form = form.copy(memberId = it) }

            var pickDate by remember { mutableStateOf(false) }
            var pickTime by remember { mutableStateOf(false) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PickerField(s.recordDate, form.occurred.date.toString(), modifier = Modifier.weight(1f)) { pickDate = true }
                PickerField(s.recordTime, clock(form.occurred.hour, form.occurred.minute), modifier = Modifier.weight(1f)) {
                    pickTime = true
                }
            }
            if (pickDate) DatePickDialog(form.occurred.date, { pickDate = false }) {
                form = form.copy(occurred = LocalDateTime(it.year, it.month, it.dayOfMonth, form.occurred.hour, form.occurred.minute))
            }
            if (pickTime) TimePickDialog(form.occurred.hour, form.occurred.minute, { pickTime = false }) { h, m ->
                val d = form.occurred.date
                form = form.copy(occurred = LocalDateTime(d.year, d.month, d.dayOfMonth, h, m))
            }

            OutlinedTextField(
                form.temperature, { form = form.copy(temperature = it) },
                label = { Text(s.temperature) }, placeholder = { Text(s.temperatureHint) },
                singleLine = true, modifier = Modifier.fillMaxWidth().testTag("temperature"),
            )

            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(s.sleepSection, style = MaterialTheme.typography.titleSmall)
                    if (form.sleepLegacy.isNotEmpty()) {
                        Text(s.legacySleep(form.sleepLegacy), style = MaterialTheme.typography.bodyMedium)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(form.replaceSleep, { form = form.copy(replaceSleep = it) })
                            Text(s.replaceSleep)
                        }
                    }
                    var pickStart by remember { mutableStateOf(false) }
                    var pickEnd by remember { mutableStateOf(false) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PickerField(s.sleepStart, form.sleepStart, "--:--", Modifier.weight(1f),
                            onClear = { form = form.copy(sleepStart = "") }) { pickStart = true }
                        PickerField(s.sleepEnd, form.sleepEnd, "--:--", Modifier.weight(1f),
                            onClear = { form = form.copy(sleepEnd = "") }) { pickEnd = true }
                    }
                    if (pickStart) {
                        val (h, m) = form.sleepStart.ifEmpty { "21:00" }.split(":").map { it.toInt() }
                        TimePickDialog(h, m, { pickStart = false }) { hh, mm -> form = form.copy(sleepStart = clock(hh, mm)) }
                    }
                    if (pickEnd) {
                        val (h, m) = form.sleepEnd.ifEmpty { "07:00" }.split(":").map { it.toInt() }
                        TimePickDialog(h, m, { pickEnd = false }) { hh, mm -> form = form.copy(sleepEnd = clock(hh, mm)) }
                    }
                    Hint(s.sleepHint)
                }
            }

            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(s.symptomSection, style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SYMPTOM_OPTIONS.forEach { option ->
                            val on = option.key in form.symptoms
                            FilterChip(
                                selected = on,
                                onClick = {
                                    form = form.copy(symptoms = if (on) form.symptoms - option.key else form.symptoms + option.key)
                                },
                                label = { Text("${option.icon} ${s.symptomLabel(option.key)}") },
                            )
                        }
                    }
                    OutlinedTextField(
                        form.symptomDetails, { form = form.copy(symptomDetails = it) },
                        label = { Text(s.symptomDetails) },
                        placeholder = { Text(s.symptomDetailsHint) },
                        minLines = 2, modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            OutlinedTextField(form.medication, { form = form.copy(medication = it) }, label = { Text(s.medicationField) },
                placeholder = { Text(s.medicationHint) }, minLines = 2, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(form.care, { form = form.copy(care = it) }, label = { Text(s.careField) },
                placeholder = { Text(s.careHint) }, minLines = 2, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(form.notes, { form = form.copy(notes = it) }, label = { Text(s.notesField) },
                placeholder = { Text(s.notesHint) }, minLines = 2, modifier = Modifier.fillMaxWidth().testTag("notes"))

            Text(s.documentsCount(saved.size - removed.size + added.size, MAX_RECORD_ATTACHMENTS), style = MaterialTheme.typography.titleSmall)
            saved.forEach { file ->
                val gone = file.id in removed
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = {
                            scope.launch {
                                runCatching { platform.openAttachment(file.filename, repository.readAttachment(file)) }
                                    .onFailure { error = s.cannotOpen(it.message ?: "") }
                            }
                        },
                        enabled = !gone,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            file.filename, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            textDecoration = if (gone) TextDecoration.LineThrough else null,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Hint(formatSize(file.size))
                    IconButton(onClick = { if (gone) removed.remove(file.id) else removed.add(file.id) }) {
                        Icon(if (gone) Icons.Default.Undo else Icons.Default.Close, if (gone) s.undoDelete else s.delete)
                    }
                }
            }
            added.forEachIndexed { index, file ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s.newFile(file.filename), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Hint(formatSize(file.bytes.size.toLong()))
                    IconButton(onClick = { added.removeAt(index) }) { Icon(Icons.Default.Close, s.remove) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { addFiles { platform.pickFiles() } }) {
                    Icon(Icons.Default.AttachFile, null); Spacer(Modifier.width(6.dp)); Text(s.pickFiles)
                }
                OutlinedButton(onClick = { addFiles { listOfNotNull(platform.takePhoto()) } }) {
                    Icon(Icons.Default.CameraAlt, null); Spacer(Modifier.width(6.dp)); Text(s.takePhoto)
                }
            }
            Hint(s.attachmentHint)
            Button(onClick = { save() }, enabled = initial != null && busy == null, modifier = Modifier.fillMaxWidth()) {
                Text(s.saveRecord)
            }
            Spacer(Modifier.padding(24.dp))
        }
    }

    busy?.let { BusyOverlay(it) }
    when (dialog) {
        "discard" -> ConfirmDialog(s.discardTitle, s.discardBody, s.discard, danger = true,
            onDismiss = { dialog = null }) { navigator.backInterceptor = null; navigator.pop() }
        "delete" -> ConfirmDialog(s.deleteRecordTitle, s.deleteRecordBody, s.delete, danger = true,
            onDismiss = { dialog = null }) {
            scope.launch {
                repository.deleteRecord(screen.recordId!!)
                navigator.backInterceptor = null
                navigator.pop()
            }
        }
    }
}
