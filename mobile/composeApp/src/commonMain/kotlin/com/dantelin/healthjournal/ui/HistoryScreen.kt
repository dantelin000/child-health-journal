@file:OptIn(ExperimentalLayoutApi::class)

package com.dantelin.healthjournal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dantelin.healthjournal.data.Member
import com.dantelin.healthjournal.data.RecordItem
import com.dantelin.healthjournal.data.Repository
import com.dantelin.healthjournal.domain.occurredDate
import com.dantelin.healthjournal.domain.today
import com.dantelin.healthjournal.domain.weekdayLabel
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

private val WEEK_HEAD = listOf("一", "二", "三", "四", "五", "六", "日")

fun memberLabelFor(record: RecordItem, members: List<Member>): String {
    val member = members.firstOrNull { it.id == record.memberId }
    return listOfNotNull(member?.name, member?.relationship).joinToString(" ")
}

@Composable
fun HistoryScreen(repository: Repository, navigator: Navigator) {
    val records by repository.records.collectAsState(emptyList())
    val members by repository.members.collectAsState(emptyList())
    var tab by rememberSaveable { mutableStateOf(0) }
    var memberFilter by remember { mutableStateOf<Long?>(null) }
    var keyword by rememberSaveable { mutableStateOf("") }
    var start by remember { mutableStateOf<LocalDate?>(null) }
    var end by remember { mutableStateOf<LocalDate?>(null) }
    var month by remember { mutableStateOf(today().let { LocalDate(it.year, it.month, 1) }) }
    var day by remember { mutableStateOf<LocalDate?>(today()) }

    val filtered = records.filter { r ->
        (memberFilter == null || r.memberId == memberFilter) && matches(r, keyword, memberLabelFor(r, members))
    }

    ScreenScaffold("历史记录", onBack = { navigator.back() }) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp, 0.dp, 16.dp, 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                TabRow(selectedTabIndex = tab) {
                    Tab(tab == 0, { tab = 0 }, text = { Text("月历") })
                    Tab(tab == 1, { tab = 1 }, text = { Text("列表搜索") })
                }
            }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(memberFilter == null, { memberFilter = null }, label = { Text("全部家人") })
                    members.forEach { m ->
                        FilterChip(
                            memberFilter == m.id,
                            { memberFilter = if (memberFilter == m.id) null else m.id },
                            label = { Text(m.name) },
                            leadingIcon = { MemberDot(m.id) },
                        )
                    }
                }
            }
            item {
                OutlinedTextField(
                    keyword, { keyword = it.take(200) }, label = { Text("关键词") },
                    placeholder = { Text("症状、用药、病例单文件名…") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (tab == 0) {
                val inMonth = filtered.filter { occurredDate(it.occurred)?.let { d -> d.year == month.year && d.month == month.month } == true }
                val byDay = inMonth.groupBy { occurredDate(it.occurred)!! }
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { month = month.minus(DatePeriod(months = 1)) }) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "上个月")
                        }
                        Text("${month.year} 年 ${month.monthNumber} 月", style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                        IconButton(onClick = { month = month.plus(DatePeriod(months = 1)) }) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "下个月")
                        }
                        TextButton(onClick = { val t = today(); month = LocalDate(t.year, t.month, 1); day = t }) { Text("本月") }
                    }
                }
                item { MonthGrid(month, byDay, day) { day = it } }
                if (keyword.isNotBlank() && inMonth.isEmpty()) {
                    val latest = filtered.firstOrNull()?.let { occurredDate(it.occurred) }
                    item {
                        if (latest != null) {
                            TextButton(onClick = { month = LocalDate(latest.year, latest.month, 1); day = latest }) {
                                Text("本月没有匹配，跳到最近匹配的 ${latest.year}-${latest.monthNumber} 月")
                            }
                        } else Hint("没有符合条件的记录。")
                    }
                }
                val selected = day
                if (selected != null && selected.year == month.year && selected.month == month.month) {
                    val list = byDay[selected].orEmpty().sortedBy { it.occurred }
                    item { SectionTitle("$selected ${weekdayLabel(selected)} · ${list.size} 条") }
                    items(list, key = { it.id }) { RecordCard(it) { navigator.push(Screen.Edit(recordId = it.id)) } }
                }
            } else {
                item {
                    var picking by remember { mutableStateOf<String?>(null) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PickerField("开始日期", start?.toString() ?: "", modifier = Modifier.weight(1f),
                            onClear = { start = null }) { picking = "start" }
                        PickerField("结束日期", end?.toString() ?: "", modifier = Modifier.weight(1f),
                            onClear = { end = null }) { picking = "end" }
                    }
                    when (picking) {
                        "start" -> DatePickDialog(start ?: today(), { picking = null }) { start = it }
                        "end" -> DatePickDialog(end ?: today(), { picking = null }) { end = it }
                    }
                }
                val list = filtered.filter { r ->
                    val d = occurredDate(r.occurred)
                    d != null && (start == null || d >= start!!) && (end == null || d <= end!!)
                }
                item {
                    if (start != null && end != null && start!! > end!!) Text("开始日期不能晚于结束日期。", color = MaterialTheme.colorScheme.error)
                    else Hint("共 ${list.size} 条")
                }
                items(list, key = { it.id }) { RecordCard(it) { navigator.push(Screen.Edit(recordId = it.id)) } }
            }
        }
    }
}

@Composable
private fun MonthGrid(
    month: LocalDate,
    byDay: Map<LocalDate, List<RecordItem>>,
    selected: LocalDate?,
    onPick: (LocalDate) -> Unit,
) {
    val first = LocalDate(month.year, month.month, 1)
    val lead = first.dayOfWeek.ordinal // Monday = 0
    val next = first.plus(DatePeriod(months = 1))
    val days = generateSequence(first) { it.plus(DatePeriod(days = 1)) }.takeWhile { it < next }.toList()
    val cells: List<LocalDate?> = List(lead) { null } + days + List((7 - (lead + days.size) % 7) % 7) { null }
    val now = today()
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            WEEK_HEAD.forEach { Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall) }
        }
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { date ->
                    Box(Modifier.weight(1f).aspectRatio(0.8f).padding(1.dp)) {
                        if (date != null) {
                            val list = byDay[date].orEmpty().sortedBy { it.occurred }
                            val isSelected = date == selected
                            Column(
                                Modifier.fillMaxSize()
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                        MaterialTheme.shapes.small,
                                    )
                                    .then(if (date == now) Modifier.border(1.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small) else Modifier)
                                    .clickable { onPick(date) }
                                    .padding(3.dp),
                            ) {
                                Text("${date.dayOfMonth}", style = MaterialTheme.typography.labelMedium)
                                list.take(2).forEach { r ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        MemberDot(r.memberId, 6)
                                        Text(
                                            r.memberName, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Clip,
                                            modifier = Modifier.padding(start = 2.dp),
                                        )
                                    }
                                }
                                if (list.size > 2) Text("+${list.size - 2}", fontSize = 9.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}
