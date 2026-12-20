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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.dantelin.healthjournal.data.Repository
import com.dantelin.healthjournal.data.UserError
import com.dantelin.healthjournal.domain.today
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import com.dantelin.healthjournal.i18n.LocalStrings
import com.dantelin.healthjournal.i18n.AppLanguage

@Composable
fun SettingsScreen(repository: Repository, platform: PlatformActions, navigator: Navigator) {
    val s = LocalStrings.current
    val members by repository.members.collectAsState(emptyList())
    var lock by remember { mutableStateOf(platform.lockEnabled) }
    ScreenScaffold(s.settings, onBack = { navigator.back() }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SectionTitle(s.membersCount(members.size))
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
                        Icon(Icons.Default.ChevronRight, s.edit)
                    }
                }
            }
            OutlinedButton(onClick = { navigator.push(Screen.MemberEdit()) }) {
                Icon(Icons.Default.Add, null); Text(s.addMember, Modifier.padding(start = 6.dp))
            }

            SectionTitle(s.language)
            var language by remember { mutableStateOf(platform.language) }
            DropdownField(
                s.language,
                language,
                AppLanguage.entries.map { Choice(it, if (it == AppLanguage.SYSTEM) s.followSystem else it.nativeName) },
                Modifier.fillMaxWidth(),
            ) { language = it; platform.language = it }

            SectionTitle(s.security)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(s.lockOnOpen)
                    Hint(if (platform.lockSupported) s.lockSupported else s.lockUnsupported)
                }
                Switch(lock, { lock = it; platform.lockEnabled = it }, enabled = platform.lockSupported)
            }
            Hint(s.privacyNote)

            SectionTitle(s.transfer)
            Card(Modifier.fillMaxWidth().clickable { navigator.push(Screen.Transfer) }) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.SwapHoriz, null)
                    Column(Modifier.padding(start = 12.dp).weight(1f)) {
                        Text(s.transferEntry, fontWeight = FontWeight.SemiBold)
                        Hint(s.transferEntryHint)
                    }
                    Icon(Icons.Default.ChevronRight, null)
                }
            }
        }
    }
}

@Composable
fun MemberEditScreen(repository: Repository, navigator: Navigator, memberId: Long?) {
    val s = LocalStrings.current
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

    ScreenScaffold(if (memberId == null) s.addMember else s.editMember, onBack = { navigator.back() }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
            OutlinedTextField(name, { name = it.take(100) }, label = { Text(s.memberName) },
                placeholder = { Text(s.memberNameHint) }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("memberName"))
            OutlinedTextField(relationship, { relationship = it.take(100) }, label = { Text(s.relationship) },
                placeholder = { Text(s.relationshipHint) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            PickerField(s.birthday, birthday, modifier = Modifier.fillMaxWidth(), onClear = { birthday = "" }) { pickBirthday = true }
            OutlinedTextField(notes, { notes = it.take(2000) }, label = { Text(s.healthNotes) },
                placeholder = { Text(s.healthNotesHint) }, minLines = 3, modifier = Modifier.fillMaxWidth())
            Button(onClick = {
                scope.launch {
                    try {
                        repository.saveMember(memberId, name, relationship, birthday, notes)
                        navigator.pop()
                    } catch (failure: UserError) {
                        error = failure.text(s)
                    }
                }
            }, modifier = Modifier.fillMaxWidth()) { Text(s.saveMember) }
            if (memberId != null) {
                TextButton(onClick = { confirmDelete = true }) {
                    Text(s.deleteMember, color = MaterialTheme.colorScheme.error)
                }
                Hint(s.deleteMemberHint)
            }
        }
    }
    if (pickBirthday) {
        DatePickDialog(runCatching { LocalDate.parse(birthday) }.getOrNull() ?: today(), { pickBirthday = false }) {
            birthday = if (it > today()) today().toString() else it.toString()
        }
    }
    if (confirmDelete) {
        ConfirmDialog(s.deleteMemberTitle, s.cannotUndo, s.delete, danger = true, onDismiss = { confirmDelete = false }) {
            scope.launch {
                try {
                    repository.deleteMember(memberId!!)
                    navigator.pop()
                } catch (failure: UserError) {
                    error = failure.text(s)
                }
            }
        }
    }
}

@Composable
fun TransferScreen(platform: PlatformActions, navigator: Navigator) {
    val s = LocalStrings.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<Pair<String, String>?>(null) }
    var askPassword by remember { mutableStateOf<String?>(null) }

    fun run(label: String, action: suspend () -> String?) {
        busy = label
        scope.launch {
            try {
                action()?.let { result = s.done to it }
            } catch (failure: UserError) {
                result = s.notDone to failure.text(s)
            } catch (failure: Exception) {
                result = s.notDone to s.errorWith(failure.message ?: failure::class.simpleName ?: "")
            } finally {
                busy = null
            }
        }
    }

    ScreenScaffold(s.transfer, onBack = { navigator.back() }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SectionTitle(s.exportTitle)
            Hint(s.exportHint)
            Button(onClick = { askPassword = "export" }) { Text(s.exportButton) }

            SectionTitle(s.importTitle)
            Hint(s.importHint)
            OutlinedButton(onClick = { askPassword = "import" }) { Text(s.importButton) }

            SectionTitle(s.serverTitle)
            Hint(s.serverHint)
            OutlinedButton(onClick = { run(s.importingServer) { platform.importServerDatabase() } }) { Text(s.serverButton) }
        }
    }

    askPassword?.let { mode ->
        PasswordDialog(
            confirmTwice = mode == "export",
            onDismiss = { askPassword = null },
        ) { password ->
            askPassword = null
            if (mode == "export") run(s.exporting) { platform.exportBackup(password) }
            else run(s.importing) { platform.importBackup(password) }
        }
    }
    busy?.let { BusyOverlay(it) }
    result?.let { (title, message) -> MessageDialog(title, message) { result = null } }
}

@Composable
private fun PasswordDialog(confirmTwice: Boolean, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    val s = LocalStrings.current
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    val problem = when {
        first.length < 6 -> s.passwordTooShort
        confirmTwice && first != second -> s.passwordMismatch
        else -> null
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (confirmTwice) s.setBackupPassword else s.enterBackupPassword) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(first, { first = it }, label = { Text(s.password) }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                if (confirmTwice) {
                    OutlinedTextField(second, { second = it }, label = { Text(s.passwordAgain) }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                    Hint(s.passwordRemember)
                }
                if (first.isNotEmpty() && problem != null) Hint(problem)
            }
        },
        confirmButton = { TextButton(onClick = { onDone(first) }, enabled = problem == null) { Text(s.continueLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(s.cancel) } },
    )
}
