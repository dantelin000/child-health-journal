@file:OptIn(ExperimentalForeignApi::class)

package com.dantelin.healthjournal.ios

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.ComposeUIViewController
import com.dantelin.healthjournal.data.NewAttachment
import com.dantelin.healthjournal.data.RecordDraft
import com.dantelin.healthjournal.data.UserError
import com.dantelin.healthjournal.i18n.En
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readByteArray
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDomainMask
import platform.UIKit.UIViewController

/*
 * Launched with "--self-test" (CI only): checks the parts that only work inside the real app on
 * a simulator or phone — Keychain, SQLCipher linking, encrypted document files and the backup
 * format — on separate throw-away storage, then writes Documents/selftest.json.
 * CI puts fixture.chjbackup (made by tools/chjbackup.py) in Documents first and decrypts
 * selftest-export.chjbackup afterwards, to prove files move between the apps.
 */

internal fun selfTestController(): UIViewController {
    var status by mutableStateOf("self test running")
    CoroutineScope(Dispatchers.Default).launch {
        val result = runSelfTest()
        status = "self test finished: " + if (result) "ok" else "failed"
    }
    return ComposeUIViewController {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(status) }
    }
}

private fun documentsDir(): String =
    NSSearchPathForDirectoriesInDomains(NSDocumentDirectory, NSUserDomainMask, true).first() as String

private fun readFile(path: String): ByteArray = SystemFileSystem.source(Path(path)).buffered().use { it.readByteArray() }

private fun runSelfTest(): Boolean {
    val docs = documentsDir()
    val steps = mutableListOf<String>()
    val problems = mutableListOf<String>()
    fun step(name: String, block: () -> Unit) {
        try {
            block()
            steps += "ok: $name"
        } catch (failure: Throwable) {
            problems += "$name: ${failure::class.simpleName}: ${(failure as? UserError)?.text?.invoke(En) ?: failure.message}"
        }
    }

    val first = IosStorage("selftest")
    val second = IosStorage("selftest2")
    first.destroy()
    second.destroy()
    val pdf = "%PDF-1.7\n".encodeToByteArray() + ByteArray(1_300_000) { (it % 251).toByte() }

    step("open encrypted storage (Keychain + SQLCipher)") {
        val repo = first.open()
        runBlocking {
            repo.saveMember(null, "Self Test Kid", "daughter", "2024-02-02", "synthetic")
            val member = repo.allMembersNow().single().id
            repo.saveRecord(
                null,
                RecordDraft(member, "", "2026-12-20T07:45", "38.1", "发烧\nsynthetic", sleepTime = "20:30–06:10"),
                listOf(NewAttachment("selftest.pdf", pdf)),
                emptySet(),
            )
        }
    }
    step("database file is encrypted") {
        val head = readFile("${first.dir}/health.db").copyOfRange(0, 16).decodeToString()
        check(!head.startsWith("SQLite format 3")) { "health.db is a plain SQLite file" }
    }
    step("document file is encrypted and readable") {
        val folder = "${first.dir}/documents"
        val files = SystemFileSystem.list(Path(folder)).filter { !it.name.endsWith(".tmp") }
        check(files.size == 1) { "expected one document file, found ${files.size}" }
        val raw = readFile(files.single().toString())
        check(raw.size == pdf.size + 28) { "unexpected size ${raw.size}" }
        check(!raw.decodeToString(0, 64).contains("%PDF")) { "document stored in plain text" }
    }
    step("reopen with the Keychain key") {
        val repo = first.open()
        val record = repo.allRecordsNow().single()
        val attachment = repo.attachmentsNow(record.id).single()
        check(repo.readFile(attachment.file_key).contentEquals(pdf)) { "document changed" }
    }
    step("export backup") {
        val target = "$docs/selftest-export.chjbackup"
        removePath(target)
        val counts = BackupCodec.export(first.open(), "自检-password-1", SystemFileSystem.sink(Path(target)).buffered())
        check(counts == Triple(1, 1, 1)) { "counts $counts" }
    }
    var fixtureCounts: ImportCounts? = null
    val fixture = "$docs/fixture.chjbackup"
    if (fileExists(fixture)) {
        step("import backup made by the reference tool") {
            val password = readFile("$docs/fixture-password.txt").decodeToString().trim()
            val repo = second.open()
            fixtureCounts = BackupCodec.import(repo, password, SystemFileSystem.source(Path(fixture)).buffered())
            val again = BackupCodec.import(repo, password, SystemFileSystem.source(Path(fixture)).buffered())
            check(again.added == 0 && again.skipped == fixtureCounts!!.added) { "second import not skipped: $again" }
        }
        step("wrong password is refused") {
            val failure = runCatching {
                BackupCodec.import(second.open(), "wrong-password", SystemFileSystem.source(Path(fixture)).buffered())
            }.exceptionOrNull()
            check(failure is UserError && failure.text(En) == En.errBackupPassword) { "got $failure" }
        }
    }

    val summary = buildJsonObject {
        put("ok", JsonPrimitive(problems.isEmpty()))
        putJsonArray("steps") { steps.forEach { add(JsonPrimitive(it)) } }
        putJsonArray("problems") { problems.forEach { add(JsonPrimitive(it)) } }
        fixtureCounts?.let { put("fixture", JsonPrimitive("${it.added} records, ${it.documents} documents, ${it.members} members")) }
        val members = runCatching { second.open().allMembersNow().map { it.name } }.getOrDefault(emptyList())
        putJsonArray("fixtureMembers") { members.forEach { add(JsonPrimitive(it)) } }
    }
    first.destroy()
    second.destroy()
    SystemFileSystem.sink(Path("$docs/selftest.json")).buffered().use {
        it.write(Json.encodeToString(kotlinx.serialization.json.JsonObject.serializer(), summary).encodeToByteArray())
    }
    return problems.isEmpty()
}
