package com.dantelin.healthjournal.android

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.fragment.app.FragmentActivity
import com.dantelin.healthjournal.data.MAX_FILE_BYTES
import com.dantelin.healthjournal.data.NewAttachment
import com.dantelin.healthjournal.data.Repository
import com.dantelin.healthjournal.data.UserError
import com.dantelin.healthjournal.data.mimeType
import com.dantelin.healthjournal.data.validateAttachment
import com.dantelin.healthjournal.domain.today
import com.dantelin.healthjournal.i18n.AppLanguage
import com.dantelin.healthjournal.i18n.Strings
import com.dantelin.healthjournal.i18n.stringsFor
import com.dantelin.healthjournal.ui.App
import com.dantelin.healthjournal.ui.LockScreen
import com.dantelin.healthjournal.ui.Navigator
import com.dantelin.healthjournal.ui.PlatformActions
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

class MainActivity : FragmentActivity(), PlatformActions {
    private lateinit var repository: Repository
    private val navigator = Navigator()
    private var locked by mutableStateOf(false)
    private var languageState by mutableStateOf(AppLanguage.SYSTEM)
    private val strings: Strings get() = stringsFor(languageState, systemLanguageTag())
    private var stoppedAt = 0L
    private var waitingForResult = false
    private var prompting = false

    private var pendingDocs: CompletableDeferred<List<Uri>>? = null
    private var pendingOne: CompletableDeferred<Uri?>? = null
    private var pendingCreate: CompletableDeferred<Uri?>? = null
    private var pendingPhoto: CompletableDeferred<Boolean>? = null

    private val openDocs = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
        pendingDocs?.complete(it)
    }
    private val openOne = registerForActivityResult(ActivityResultContracts.OpenDocument()) { pendingOne?.complete(it) }
    private val createDoc = registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) {
        pendingCreate?.complete(it)
    }
    private val takePicture = registerForActivityResult(ActivityResultContracts.TakePicture()) {
        pendingPhoto?.complete(it)
    }

    private val prefs by lazy { getSharedPreferences("settings", Context.MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        File(cacheDir, "open").deleteRecursively()
        File(cacheDir, "camera").deleteRecursively()
        File(cacheDir, "import").deleteRecursively()
        repository = Storage.repository(this)
        languageState = AppLanguage.fromCode(prefs.getString("language", null))
        locked = lockActive()
        setContent {
            if (locked) {
                LockScreen(strings, ::authenticate)
            } else {
                BackHandler(enabled = navigator.canGoBack) { navigator.back() }
                App(repository, this, strings, navigator)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (!waitingForResult && stoppedAt != 0L && SystemClock.elapsedRealtime() - stoppedAt > 60_000 && lockActive()) {
            locked = true
        }
        if (locked) authenticate()
    }

    override fun onStop() {
        super.onStop()
        stoppedAt = SystemClock.elapsedRealtime()
    }

    // ---- App lock ----

    override val lockSupported: Boolean
        get() = BiometricManager.from(this).canAuthenticate(BIOMETRIC_WEAK or DEVICE_CREDENTIAL) ==
            BiometricManager.BIOMETRIC_SUCCESS

    override var lockEnabled: Boolean
        get() = prefs.getBoolean("lock", true) && lockSupported
        set(value) { prefs.edit().putBoolean("lock", value).apply() }

    private fun lockActive() = lockEnabled

    private fun systemLanguageTag(): String {
        val locales = resources.configuration.locales
        return (if (locales.isEmpty) java.util.Locale.getDefault() else locales[0]).toLanguageTag()
    }

    override var language: AppLanguage
        get() = languageState
        set(value) {
            languageState = value
            prefs.edit().putString("language", value.code).apply()
        }

    private fun authenticate() {
        if (prompting) return
        if (!lockActive()) { locked = false; return }
        prompting = true
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                prompting = false
                locked = false
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                prompting = false
            }
        })
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(strings.unlockPromptTitle)
                .setSubtitle(strings.unlockPromptSubtitle)
                .setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL)
                .build(),
        )
    }

    // ---- Files ----

    private suspend fun <T> awaitResult(deferred: CompletableDeferred<T>, launch: () -> Unit): T {
        waitingForResult = true
        return try {
            launch()
            deferred.await()
        } finally {
            waitingForResult = false
        }
    }

    private fun displayName(uri: Uri): String =
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getString(0) else null
        } ?: "病例单"

    private fun readLimited(uri: Uri, limit: Int): ByteArray {
        val out = ByteArrayOutputStream()
        contentResolver.openInputStream(uri)?.use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                out.write(buffer, 0, n)
                if (out.size() > limit) throw UserError { it.errFileTooBig }
            }
        } ?: throw UserError { it.errReadFile }
        return out.toByteArray()
    }

    override suspend fun pickFiles(): List<NewAttachment> {
        val deferred = CompletableDeferred<List<Uri>>().also { pendingDocs = it }
        val uris = awaitResult(deferred) {
            openDocs.launch(arrayOf("application/pdf", "image/jpeg", "image/png", "image/webp"))
        }
        return withContext(Dispatchers.IO) {
            uris.map { uri ->
                var name = displayName(uri)
                if (!name.contains('.')) {
                    val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(contentResolver.getType(uri))
                    if (ext != null) name = "$name.$ext"
                }
                val bytes = readLimited(uri, MAX_FILE_BYTES)
                NewAttachment(validateAttachment(name, bytes), bytes)
            }
        }
    }

    override suspend fun takePhoto(): NewAttachment? {
        val dir = File(cacheDir, "camera").apply { mkdirs() }
        val file = File(dir, "photo-${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(this, "$packageName.files", file)
        val deferred = CompletableDeferred<Boolean>().also { pendingPhoto = it }
        val ok = awaitResult(deferred) { takePicture.launch(uri) }
        return withContext(Dispatchers.IO) {
            try {
                if (!ok || !file.exists() || file.length() == 0L) return@withContext null
                var bytes = file.readBytes()
                var sample = 2
                while (bytes.size > MAX_FILE_BYTES && sample <= 8) {
                    val bitmap = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
                    bytes = ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
                    bitmap.recycle()
                    sample *= 2
                }
                val name = strings.photoName(today().toString(), System.currentTimeMillis() % 100000)
                NewAttachment(validateAttachment(name, bytes), bytes)
            } finally {
                file.delete()
            }
        }
    }

    override fun openAttachment(filename: String, bytes: ByteArray) {
        // Only the document being viewed is kept decrypted, in the app's private cache.
        val dir = File(cacheDir, "open").apply { deleteRecursively(); mkdirs() }
        val safe = filename.replace(Regex("[\\\\/:*?\"<>|]"), "_")
        val file = File(dir, safe)
        file.writeBytes(bytes)
        val uri = FileProvider.getUriForFile(this, "$packageName.files", file)
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mimeType(filename))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            waitingForResult = true
            startActivity(Intent.createChooser(intent, strings.openDocument))
        } catch (ignored: ActivityNotFoundException) {
            waitingForResult = false
            Toast.makeText(this, strings.noViewer, Toast.LENGTH_LONG).show()
        }
    }

    override fun onResume() {
        super.onResume()
        waitingForResult = false
    }

    // ---- Transfer ----

    override suspend fun exportBackup(password: String): String? {
        val deferred = CompletableDeferred<Uri?>().also { pendingCreate = it }
        val uri = awaitResult(deferred) { createDoc.launch(strings.backupFileName(today().toString())) } ?: return null
        return withContext(Dispatchers.IO) {
            val stream = contentResolver.openOutputStream(uri, "wt") ?: throw UserError { it.errWriteFile }
            val (members, records, documents) = try {
                BackupCodec.export(repository, password, stream)
            } catch (failure: Throwable) {
                runCatching { android.provider.DocumentsContract.deleteDocument(contentResolver, uri) }
                throw failure
            }
            strings.exportDone(members, records, documents)
        }
    }

    override suspend fun importBackup(password: String): String? {
        val deferred = CompletableDeferred<Uri?>().also { pendingOne = it }
        val uri = awaitResult(deferred) { openOne.launch(arrayOf("*/*")) } ?: return null
        return withContext(Dispatchers.IO) {
            val stream = contentResolver.openInputStream(uri) ?: throw UserError { it.errReadFile }
            BackupCodec.import(repository, password, stream).let { strings.importDone(it.added, it.documents, it.skipped, it.members) }
        }
    }

    override suspend fun importServerDatabase(): String? {
        val deferred = CompletableDeferred<Uri?>().also { pendingOne = it }
        val uri = awaitResult(deferred) { openOne.launch(arrayOf("*/*")) } ?: return null
        return withContext(Dispatchers.IO) {
            val dir = File(cacheDir, "import").apply { mkdirs() }
            val copy = File(dir, "server.sqlite3")
            try {
                contentResolver.openInputStream(uri)?.use { input -> copy.outputStream().use { input.copyTo(it) } }
                    ?: throw UserError { it.errReadFile }
                ServerImport.import(repository, copy).let { strings.serverImportDone(it.added, it.documents, it.skipped, it.members) }
            } finally {
                dir.deleteRecursively()
            }
        }
    }
}
