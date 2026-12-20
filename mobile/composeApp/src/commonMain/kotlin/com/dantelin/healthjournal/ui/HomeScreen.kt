package com.dantelin.healthjournal.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dantelin.healthjournal.data.RecordItem
import com.dantelin.healthjournal.data.Repository
import com.dantelin.healthjournal.domain.displayOccurred

@Composable
fun HomeScreen(repository: Repository, navigator: Navigator) {
    val records by repository.records.collectAsState(null)
    val members by repository.members.collectAsState(null)
    ScreenScaffold(
        title = "家庭健康记录",
        onBack = null,
        actions = {
            IconButton(onClick = { navigator.push(Screen.History) }) { Icon(Icons.Default.CalendarMonth, "历史记录") }
            IconButton(onClick = { navigator.push(Screen.Sleep) }) { Icon(Icons.Default.Bedtime, "睡眠统计") }
            IconButton(onClick = { navigator.push(Screen.Settings) }) { Icon(Icons.Default.Settings, "设置") }
        },
        floating = {
            ExtendedFloatingActionButton(
                onClick = { navigator.push(Screen.Edit()) },
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text("新增记录") },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (members?.isEmpty() == true) {
                item {
                    Card(Modifier.fillMaxWidth().clickable { navigator.push(Screen.Settings) }) {
                        Column(Modifier.padding(16.dp)) {
                            Text("先添加家人", style = MaterialTheme.typography.titleMedium)
                            Text("点这里到设置添加家人，或导入旧服务器数据、备份文件。")
                        }
                    }
                }
            }
            val list = records
            if (!list.isNullOrEmpty()) {
                item {
                    OutlinedButton(onClick = { navigator.push(Screen.Edit(copyFrom = list.first().id)) }) {
                        Icon(Icons.Default.ContentCopy, null)
                        Spacer(Modifier.width(8.dp))
                        Text("复制上一条")
                    }
                }
                items(list, key = { it.id }) { record ->
                    RecordCard(record) { navigator.push(Screen.Edit(recordId = record.id)) }
                }
            } else if (list != null) {
                item { Hint("还没有记录。点右下角“新增记录”开始。", Modifier.padding(top = 24.dp)) }
            }
        }
    }
}

@Composable
fun RecordCard(record: RecordItem, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MemberDot(record.memberId)
                Text(
                    record.memberName,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 8.dp).weight(1f),
                )
                if (record.attachmentCount > 0) {
                    Icon(Icons.Default.AttachFile, "病例单", Modifier.padding(end = 2.dp))
                    Text("${record.attachmentCount}", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.width(8.dp))
                }
                Text(displayOccurred(record.occurred), style = MaterialTheme.typography.bodySmall)
            }
            summaryLines(record).take(4).forEach { (label, text) ->
                Text(
                    "$label：$text",
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}
