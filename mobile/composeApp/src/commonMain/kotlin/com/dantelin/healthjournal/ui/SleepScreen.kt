package com.dantelin.healthjournal.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dantelin.healthjournal.data.Repository
import com.dantelin.healthjournal.domain.occurredDate
import com.dantelin.healthjournal.domain.parseSleep
import com.dantelin.healthjournal.domain.sleepMinutes
import com.dantelin.healthjournal.domain.today
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import com.dantelin.healthjournal.i18n.LocalStrings

@Composable
fun SleepScreen(repository: Repository, navigator: Navigator) {
    val s = LocalStrings.current
    val records by repository.records.collectAsState(emptyList())
    val members by repository.members.collectAsState(emptyList())
    var member by remember { mutableStateOf<Long?>(null) }
    var start by remember { mutableStateOf<LocalDate?>(today().minus(DatePeriod(days = 29))) }
    var end by remember { mutableStateOf<LocalDate?>(today()) }
    var picking by remember { mutableStateOf<String?>(null) }

    val invalid = start != null && end != null && start!! > end!!
    val rows = records.filter { r ->
        val d = occurredDate(r.occurred)
        r.sleepTime.isNotBlank() && d != null && (member == null || r.memberId == member) &&
            (start == null || d >= start!!) && (end == null || d <= end!!)
    }.map { r ->
        val sleep = parseSleep(r.sleepTime)
        Triple(r, sleep, if (sleep.legacy.isEmpty()) sleepMinutes(sleep.start, sleep.end) else null)
    }
    val counted = rows.mapNotNull { it.third }

    ScreenScaffold(s.sleepReport, onBack = { navigator.back() }) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp, 0.dp, 16.dp, 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                DropdownField(
                    s.member, member,
                    listOf(Choice<Long?>(null, s.allMembers)) + members.map { Choice<Long?>(it.id, it.name) },
                    Modifier.fillMaxWidth(),
                ) { member = it }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PickerField(s.startDate, start?.toString() ?: "", modifier = Modifier.weight(1f), onClear = { start = null }) { picking = "start" }
                    PickerField(s.endDate, end?.toString() ?: "", modifier = Modifier.weight(1f), onClear = { end = null }) { picking = "end" }
                }
                TextButton(onClick = { start = today().minus(DatePeriod(days = 29)); end = today() }) { Text(s.last30Days) }
            }
            if (invalid) {
                item { Text(s.startAfterEnd, color = MaterialTheme.colorScheme.error) }
            } else {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Card(Modifier.weight(1f)) {
                            Column(Modifier.padding(14.dp)) {
                                Text("${rows.size}", style = MaterialTheme.typography.headlineSmall)
                                Hint(s.sleepRecordsLabel)
                            }
                        }
                        Card(Modifier.weight(1f)) {
                            Column(Modifier.padding(14.dp)) {
                                Text(
                                    if (counted.isEmpty()) "—" else s.duration((counted.sum().toDouble() / counted.size).let { kotlin.math.round(it).toInt() }),
                                    style = MaterialTheme.typography.titleLarge,
                                )
                                Hint(s.averageLabel(counted.size))
                            }
                        }
                    }
                }
                item { Hint(s.sleepNote) }
                items(rows, key = { it.first.id }) { (r, sleep, minutes) ->
                    Card(Modifier.fillMaxWidth().clickable { navigator.push(Screen.Edit(recordId = r.id)) }) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            MemberDot(r.memberId)
                            Column(Modifier.padding(start = 10.dp).weight(1f)) {
                                Text("${r.occurred.take(10)} · ${r.memberName}", fontWeight = FontWeight.SemiBold)
                                Text(
                                    if (sleep.legacy.isNotEmpty()) sleep.legacy
                                    else "🌙 ${sleep.start.ifEmpty { "—" }}  →  ${sleep.end.ifEmpty { "—" }}",
                                )
                            }
                            Text(minutes?.let { s.duration(it) } ?: "—")
                        }
                    }
                }
                if (rows.isEmpty()) item { Hint(s.noSleepRecords) }
            }
        }
    }
    when (picking) {
        "start" -> DatePickDialog(start ?: today(), { picking = null }) { start = it }
        "end" -> DatePickDialog(end ?: today(), { picking = null }) { end = it }
    }
}
