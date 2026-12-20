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
        busy = "正在保存…"
        scope.launch {
            try {
                repository.saveRecord(screen.recordId, draft, added.toList(), removed.toSet())
                navigator.backInterceptor = null
                navigator.pop()
            } catch (failure: UserError) {
                error = failure.message ?: "保存失败"
            } catch (failure: Exception) {
                error = "保存失败：${failure.message}"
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
                if (total > MAX_RECORD_ATTACHMENTS) throw UserError("每条记录最多保存 20 个病例单，请新建另一条记录。")
                added.addAll(files)
                error = ""
            } catch (failure: UserError) {
                error = failure.message ?: ""
            }
        }
    }

    ScreenScaffold(
        title = when {
            editing -> "编辑记录"
            screen.copyFrom != null -> "检查并保存新记录"
            else -> "新增记录"
        },
        onBack = { navigator.back() },
        actions = {
            TextButton(onClick = { save() }, enabled = initial != null && busy == null) { Text("保存") }
            if (editing) {
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "更多") }
                    DropdownMenu(menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text("复制为新记录") },
                            leadingIcon = { Icon(Icons.Default.ContentCopy, null) },
                            onClick = { menu = false; navigator.push(Screen.Edit(copyFrom = screen.recordId)) },
                        )
                        DropdownMenuItem(
                            text = { Text("删除这条记录") },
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
                Hint("已带入所选记录的家人和文字内容，时间设为现在。请检查，尤其是体温和用药；病例单不会复制。点“保存”后才会新增。")
            }
            if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
            if (members.isEmpty() && form.legacyChild.isEmpty()) {
                OutlinedButton(onClick = { navigator.push(Screen.Settings) }) { Text("还没有家人，先到设置添加") }
            }

            val choices = buildList {
                if (form.legacyChild.isNotEmpty()) add(Choice<Long?>(null, "${form.legacyChild}（原记录称呼）"))
                members.forEach { add(Choice<Long?>(it.id, it.label)) }
            }
            DropdownField("家人 *", form.memberId, choices, Modifier.fillMaxWidth()) { form = form.copy(memberId = it) }

            var pickDate by remember { mutableStateOf(false) }
            var pickTime by remember { mutableStateOf(false) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PickerField("记录日期 *", form.occurred.date.toString(), modifier = Modifier.weight(1f)) { pickDate = true }
                PickerField("时间 *", clock(form.occurred.hour, form.occurred.minute), modifier = Modifier.weight(1f)) {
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
                label = { Text("体温") }, placeholder = { Text("例如：38.2 °C，耳温") },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
            )

            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("🌙 睡眠时间（可留空）", style = MaterialTheme.typography.titleSmall)
                    if (form.sleepLegacy.isNotEmpty()) {
                        Text("原有睡眠记录：${form.sleepLegacy}", style = MaterialTheme.typography.bodyMedium)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(form.replaceSleep, { form = form.copy(replaceSleep = it) })
                            Text("用下面选择的时间替换原有睡眠记录")
                        }
                    }
                    var pickStart by remember { mutableStateOf(false) }
                    var pickEnd by remember { mutableStateOf(false) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PickerField("入睡时间", form.sleepStart, "--:--", Modifier.weight(1f),
                            onClear = { form = form.copy(sleepStart = "") }) { pickStart = true }
                        PickerField("醒来时间", form.sleepEnd, "--:--", Modifier.weight(1f),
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
                    Hint("可以只填一个。醒来时间早于入睡时间时按次日计算。")
                }
            }

            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("症状（可多选）", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SYMPTOM_OPTIONS.forEach { option ->
                            val on = option.key in form.symptoms
                            FilterChip(
                                selected = on,
                                onClick = {
                                    form = form.copy(symptoms = if (on) form.symptoms - option.key else form.symptoms + option.key)
                                },
                                label = { Text("${option.icon} ${option.label}") },
                            )
                        }
                    }
                    OutlinedTextField(
                        form.symptomDetails, { form = form.copy(symptomDetails = it) },
                        label = { Text("其他症状 / 补充说明") },
                        placeholder = { Text("何时开始、持续多久、咳嗽频率等") },
                        minLines = 2, modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            OutlinedTextField(form.medication, { form = form.copy(medication = it) }, label = { Text("用药") },
                placeholder = { Text("药名、剂量、用药时间及反应") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(form.care, { form = form.copy(care = it) }, label = { Text("就医与护理") },
                placeholder = { Text("就诊情况、检查结果、护理措施") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(form.notes, { form = form.copy(notes = it) }, label = { Text("备注") },
                placeholder = { Text("饮水、精神状态或其他观察") }, minLines = 2, modifier = Modifier.fillMaxWidth())

            Text("病例单（${saved.size - removed.size + added.size} / $MAX_RECORD_ATTACHMENTS）", style = MaterialTheme.typography.titleSmall)
            saved.forEach { file ->
                val gone = file.id in removed
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = {
                            scope.launch {
                                runCatching { platform.openAttachment(file.filename, repository.readAttachment(file)) }
                                    .onFailure { error = "打不开病例单：${it.message}" }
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
                        Icon(if (gone) Icons.Default.Undo else Icons.Default.Close, if (gone) "撤销删除" else "删除")
                    }
                }
            }
            added.forEachIndexed { index, file ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("新：${file.filename}", maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Hint(formatSize(file.bytes.size.toLong()))
                    IconButton(onClick = { added.removeAt(index) }) { Icon(Icons.Default.Close, "移除") }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { addFiles { platform.pickFiles() } }) {
                    Icon(Icons.Default.AttachFile, null); Spacer(Modifier.width(6.dp)); Text("选文件")
                }
                OutlinedButton(onClick = { addFiles { listOfNotNull(platform.takePhoto()) } }) {
                    Icon(Icons.Default.CameraAlt, null); Spacer(Modifier.width(6.dp)); Text("拍照")
                }
            }
            Hint("支持 PDF、JPG、PNG、WebP；每个最多 10 MB，每条记录最多 20 个。病例单加密保存在本机。")
            Button(onClick = { save() }, enabled = initial != null && busy == null, modifier = Modifier.fillMaxWidth()) {
                Text("保存记录")
            }
            Spacer(Modifier.padding(24.dp))
        }
    }

    busy?.let { BusyOverlay(it) }
    when (dialog) {
        "discard" -> ConfirmDialog("放弃修改？", "这条记录还有没保存的内容。", "放弃", danger = true,
            onDismiss = { dialog = null }) { navigator.backInterceptor = null; navigator.pop() }
        "delete" -> ConfirmDialog("删除这条记录？", "记录和它的病例单都会从这台手机删除，不能恢复。", "删除", danger = true,
            onDismiss = { dialog = null }) {
            scope.launch {
                repository.deleteRecord(screen.recordId!!)
                navigator.backInterceptor = null
                navigator.pop()
            }
        }
    }
}
