package com.dantelin.healthjournal.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.dantelin.healthjournal.data.Repository
import com.dantelin.healthjournal.data.UserError
import com.dantelin.healthjournal.domain.today
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

@Composable
fun SettingsScreen(repository: Repository, platform: PlatformActions, navigator: Navigator) {
    val members by repository.members.collectAsState(emptyList())
    var lock by remember { mutableStateOf(platform.lockEnabled) }
    ScreenScaffold("设置", onBack = { navigator.back() }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SectionTitle("我的家人（${members.size} 位）")
            members.forEach { m ->
                Card(Modifier.fillMaxWidth().clickable { navigator.push(Screen.MemberEdit(m.id)) }) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        MemberDot(m.id, 12)
                        Column(Modifier.padding(start = 12.dp).weight(1f)) {
                            Text(m.name, fontWeight = FontWeight.SemiBold)
                            val sub = listOf(m.relationship, m.birthday).filter { it.isNotBlank() }.joinToString(" · ")
                            if (sub.isNotEmpty()) Hint(sub)
                            if (m.notes.isNotBlank()) Hint(m.notes, Modifier.padding(top = 2.dp))
                        }
                        Icon(Icons.Default.ChevronRight, "编辑")
                    }
                }
            }
            OutlinedButton(onClick = { navigator.push(Screen.MemberEdit()) }) {
                Icon(Icons.Default.Add, null); Text("添加家人", Modifier.padding(start = 6.dp))
            }

            SectionTitle("安全")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("打开 app 时要求解锁")
                    Hint(if (platform.lockSupported) "用指纹、面容或手机锁屏密码。" else "手机还没设锁屏密码，暂时不能使用。")
                }
                Switch(lock, { lock = it; platform.lockEnabled = it }, enabled = platform.lockSupported)
            }
            Hint("所有记录和病例单都加密保存在这台手机里，不会上传到任何服务器。卸载 app 会删除全部数据，换手机或卸载前请先导出备份。")

            SectionTitle("记录转移")
            Card(Modifier.fillMaxWidth().clickable { navigator.push(Screen.Transfer) }) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.SwapHoriz, null)
                    Column(Modifier.padding(start = 12.dp).weight(1f)) {
                        Text("备份、换手机、导入旧数据", fontWeight = FontWeight.SemiBold)
                        Hint("导出加密备份文件，在新手机导入；也可以导入旧服务器的数据库。")
                    }
                    Icon(Icons.Default.ChevronRight, null)
                }
            }
        }
    }
}

@Composable
fun MemberEditScreen(repository: Repository, navigator: Navigator, memberId: Long?) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var relationship by remember { mutableStateOf("") }
    var birthday by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var pickBirthday by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(memberId) {
        memberId?.let { repository.member(it) }?.let {
            name = it.name; relationship = it.relationship; birthday = it.birthday; notes = it.notes
        }
    }

    ScreenScaffold(if (memberId == null) "添加家人" else "编辑家人", onBack = { navigator.back() }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
            OutlinedTextField(name, { name = it.take(100) }, label = { Text("家人称呼 *") },
                placeholder = { Text("例如：自己、妈妈、小宝") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(relationship, { relationship = it.take(100) }, label = { Text("与我的关系") },
                placeholder = { Text("例如：本人、母亲、女儿") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            PickerField("出生日期", birthday, modifier = Modifier.fillMaxWidth(), onClear = { birthday = "" }) { pickBirthday = true }
            OutlinedTextField(notes, { notes = it.take(2000) }, label = { Text("健康备注") },
                placeholder = { Text("过敏史、慢性病或其他需要留意的信息") }, minLines = 3, modifier = Modifier.fillMaxWidth())
            Button(onClick = {
                scope.launch {
                    try {
                        repository.saveMember(memberId, name, relationship, birthday, notes)
                        navigator.pop()
                    } catch (failure: UserError) {
                        error = failure.message ?: ""
                    }
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("保存家人") }
            if (memberId != null) {
                TextButton(onClick = { confirmDelete = true }) {
                    Text("删除这位家人", color = MaterialTheme.colorScheme.error)
                }
                Hint("只有还没有任何记录的家人可以删除。改称呼后，旧记录里的原称呼仍会保留。")
            }
        }
    }
    if (pickBirthday) {
        DatePickDialog(runCatching { LocalDate.parse(birthday) }.getOrNull() ?: today(), { pickBirthday = false }) {
            birthday = if (it > today()) today().toString() else it.toString()
        }
    }
    if (confirmDelete) {
        ConfirmDialog("删除这位家人？", "删除后不能恢复。", "删除", danger = true, onDismiss = { confirmDelete = false }) {
            scope.launch {
                try {
                    repository.deleteMember(memberId!!)
                    navigator.pop()
                } catch (failure: UserError) {
                    error = failure.message ?: ""
                }
            }
        }
    }
}

@Composable
fun TransferScreen(platform: PlatformActions, navigator: Navigator) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<Pair<String, String>?>(null) }
    var askPassword by remember { mutableStateOf<String?>(null) }

    fun run(label: String, action: suspend () -> String?) {
        busy = label
        scope.launch {
            try {
                action()?.let { result = "完成" to it }
            } catch (failure: UserError) {
                result = "没有完成" to (failure.message ?: "")
            } catch (failure: Exception) {
                result = "没有完成" to "出错了：${failure.message ?: failure::class.simpleName}"
            } finally {
                busy = null
            }
        }
    }

    ScreenScaffold("记录转移", onBack = { navigator.back() }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SectionTitle("导出加密备份")
            Hint("把全部家人、记录和病例单打包成一个 .chjbackup 文件，用你设定的密码加密。可以存到电脑、网盘，或发到新手机。忘记密码就无法恢复。")
            Button(onClick = { askPassword = "export" }) { Text("导出备份文件") }

            SectionTitle("导入备份（换手机）")
            Hint("选择之前导出的 .chjbackup 文件并输入密码。会合并到本机，已经存在的同一条记录不会重复导入。安卓和以后的 iOS 版用同一种文件。")
            OutlinedButton(onClick = { askPassword = "import" }) { Text("导入备份文件") }

            SectionTitle("从旧服务器导入")
            Hint("在服务器上找到数据库文件（默认 /var/lib/child-health/health.sqlite3，或每日备份目录里的快照），传到手机后在这里选择。家人、记录和病例单会全部带入；账号和登录信息不会导入。可以重复导入，不会产生重复记录。")
            OutlinedButton(onClick = { run("正在导入旧数据…") { platform.importServerDatabase() } }) { Text("选择服务器数据库文件") }
        }
    }

    askPassword?.let { mode ->
        PasswordDialog(
            confirmTwice = mode == "export",
            onDismiss = { askPassword = null },
        ) { password ->
            askPassword = null
            if (mode == "export") run("正在加密导出…") { platform.exportBackup(password) }
            else run("正在解密导入…") { platform.importBackup(password) }
        }
    }
    busy?.let { BusyOverlay(it) }
    result?.let { (title, message) -> MessageDialog(title, message) { result = null } }
}

@Composable
private fun PasswordDialog(confirmTwice: Boolean, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    val problem = when {
        first.length < 6 -> "密码至少 6 位。"
        confirmTwice && first != second -> "两次输入的密码不一样。"
        else -> null
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (confirmTwice) "设置备份密码" else "输入备份密码") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(first, { first = it }, label = { Text("密码") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                if (confirmTwice) {
                    OutlinedTextField(second, { second = it }, label = { Text("再输入一次") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                    Hint("请记好这个密码，导入时需要。忘记就无法恢复。")
                }
                if (first.isNotEmpty() && problem != null) Hint(problem)
            }
        },
        confirmButton = { TextButton(onClick = { onDone(first) }, enabled = problem == null) { Text("继续") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
