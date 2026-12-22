@file:OptIn(ExperimentalForeignApi::class)

package com.dantelin.healthjournal.ios

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ComposeUIViewController
import com.dantelin.healthjournal.data.MAX_FILE_BYTES
import com.dantelin.healthjournal.data.NewAttachment
import com.dantelin.healthjournal.data.Repository
import com.dantelin.healthjournal.data.UserError
import com.dantelin.healthjournal.data.validateAttachment
import com.dantelin.healthjournal.domain.today
import com.dantelin.healthjournal.i18n.AppLanguage
import com.dantelin.healthjournal.i18n.Strings
import com.dantelin.healthjournal.i18n.stringsFor
import com.dantelin.healthjournal.ui.App
import com.dantelin.healthjournal.ui.HealthTheme
import com.dantelin.healthjournal.ui.LockScreen
import com.dantelin.healthjournal.ui.Navigator
import com.dantelin.healthjournal.ui.PlatformActions
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import platform.Foundation.NSDate
import platform.Foundation.NSFileManager
import platform.Foundation.NSLocale
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUserDefaults
import platform.Foundation.preferredLanguages
import platform.Foundation.timeIntervalSince1970
import platform.Foundation.writeToFile
import platform.LocalAuthentication.LAContext
import platform.LocalAuthentication.LAPolicyDeviceOwnerAuthentication
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.UIKit.UIApplicationState
import platform.UIKit.UIApplicationWillEnterForegroundNotification
import platform.UIKit.UIDocumentInteractionController
import platform.UIKit.UIDocumentInteractionControllerDelegateProtocol
import platform.UIKit.UIViewController
import platform.UniformTypeIdentifiers.UTType
import platform.UniformTypeIdentifiers.UTTypeItem
import platform.UniformTypeIdentifiers.UTTypeJPEG
import platform.UniformTypeIdentifiers.UTTypePDF
import platform.UniformTypeIdentifiers.UTTypePNG
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/** Entry point called from the Swift app (MainViewControllerKt.MainViewController()). */
fun MainViewController(): UIViewController {
    val tmp = NSTemporaryDirectory().trimEnd('/')
    listOf("open", "export", "import").forEach { removePath("$tmp/$it") }
    if (NSProcessInfo.processInfo.arguments.contains("--self-test")) return selfTestController()
    return IosApp().controller
}

private class IosApp : PlatformActions {
    private val defaults = NSUserDefaults.standardUserDefaults
    private val navigator = Navigator()
    private var languageState by mutableStateOf(AppLanguage.fromCode(defaults.stringForKey("language")))
    private var locked by mutableStateOf(false)
    private var promptWhenActive = false
    private var prompting = false
    private var backgroundAt = 0.0
    private val strings: Strings get() = stringsFor(languageState, systemLanguageTag())
    private val screens = SystemScreens { controller }
    private var preview: Pair<UIDocumentInteractionController, NSObject>? = null

    private val repository: Repository?
    private val startupError: String?

    init {
        val opened = runCatching { IosStorage().open() }
        repository = opened.getOrNull()
        startupError = opened.exceptionOrNull()?.let { it.message ?: it.toString() }
        locked = repository != null && lockEnabled
        promptWhenActive = locked
        watchLifecycle()
    }

    val controller: UIViewController = ComposeUIViewController {
        val repo = repository
        when {
            repo == null -> HealthTheme {
                Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text(strings.errorWith(startupError ?: ""))
                }
            }
            locked -> {
                LockScreen(strings, ::authenticate)
                LaunchedEffect(Unit) {
                    delay(300)
                    if (promptWhenActive && UIApplication.sharedApplication.applicationState == UIApplicationState.UIApplicationStateActive) {
                        promptWhenActive = false
                        authenticate()
                    }
                }
            }
            else -> App(repo, this, strings, navigator)
        }
    }

    private fun watchLifecycle() {
        val center = NSNotificationCenter.defaultCenter
        val main = NSOperationQueue.mainQueue
        center.addObserverForName(UIApplicationDidEnterBackgroundNotification, null, main) { _ ->
            backgroundAt = uptime()
        }
        center.addObserverForName(UIApplicationWillEnterForegroundNotification, null, main) { _ ->
            // Same rule as Android: lock again after more than a minute away.
            if (backgroundAt != 0.0 && uptime() - backgroundAt > 60 && lockEnabled) locked = true
            if (locked) promptWhenActive = true
        }
        center.addObserverForName(UIApplicationDidBecomeActiveNotification, null, main) { _ ->
            if (promptWhenActive && locked) {
                promptWhenActive = false
                authenticate()
            }
        }
    }

    private fun uptime(): Double = NSProcessInfo.processInfo.systemUptime

    private fun systemLanguageTag(): String = NSLocale.preferredLanguages.firstOrNull() as? String ?: "en"

    // ---- App lock (Face ID / Touch ID with the phone passcode as fallback) ----

    override val lockSupported: Boolean
        get() = LAContext().canEvaluatePolicy(LAPolicyDeviceOwnerAuthentication, error = null)

    override var lockEnabled: Boolean
        get() = (defaults.objectForKey("lock") == null || defaults.boolForKey("lock")) && lockSupported
        set(value) = defaults.setBool(value, forKey = "lock")

    override var language: AppLanguage
        get() = languageState
        set(value) {
            languageState = value
            defaults.setObject(value.code, forKey = "language")
        }

    private fun authenticate() {
        if (prompting) return
        if (!lockEnabled) { locked = false; return }
        prompting = true
        LAContext().evaluatePolicy(LAPolicyDeviceOwnerAuthentication, localizedReason = strings.unlockPromptTitle) { success, _ ->
            dispatch_async(dispatch_get_main_queue()) {
                prompting = false
                if (success) locked = false
            }
        }
    }

    // ---- Documents ----

    override suspend fun pickFiles(): List<NewAttachment> {
        val s = strings
        return when (screens.choose(listOf(s.fromPhotos, s.fromFiles), s.cancel)) {
            0 -> screens.pickPhotos(limit = 3).mapIndexed { index, (suggested, bytes) ->
                val stem = suggested?.substringBeforeLast('.')?.takeIf { it.isNotBlank() }
                    ?: s.photoName(today().toString(), photoNumber() + index).substringBeforeLast('.')
                NewAttachment(validateAttachment("$stem.jpg", bytes), bytes)
            }
            1 -> {
                val types = listOfNotNull(UTTypePDF, UTTypeJPEG, UTTypePNG, UTType.typeWithIdentifier("org.webmproject.webp"))
                val urls = screens.pickDocuments(types, multiple = true)
                try {
                    withContext(Dispatchers.Default) {
                        urls.map { url ->
                            val bytes = readPicked(url, MAX_FILE_BYTES)
                            NewAttachment(validateAttachment(url.lastPathComponent ?: "file", bytes), bytes)
                        }
                    }
                } finally {
                    urls.forEach { url -> url.path?.let(::removePath) }
                }
            }
            else -> emptyList()
        }
    }

    private fun photoNumber(): Long = (NSDate().timeIntervalSince1970 * 1000).toLong() % 100000

    override suspend fun takePhoto(): NewAttachment? {
        val s = strings
        if (!screens.cameraAvailable) {
            screens.message(s.noCamera, s.ok)
            return null
        }
        val bytes = screens.takePhoto() ?: return null
        return NewAttachment(validateAttachment(s.photoName(today().toString(), photoNumber()), bytes), bytes)
    }

    override fun openAttachment(filename: String, bytes: ByteArray) {
        // Only the document being viewed is kept decrypted, in the app's temporary folder.
        val dir = NSTemporaryDirectory().trimEnd('/') + "/open"
        removePath(dir)
        ensureDir(dir)
        val path = "$dir/" + filename.replace(Regex("[\\\\/:*?\"<>|]"), "_")
        check(bytes.toNSData().writeToFile(path, atomically = true)) { strings.errWriteFile }
        val document = UIDocumentInteractionController.interactionControllerWithURL(NSURL.fileURLWithPath(path))
        val listener = object : NSObject(), UIDocumentInteractionControllerDelegateProtocol {
            override fun documentInteractionControllerViewControllerForPreview(controller: UIDocumentInteractionController): UIViewController =
                generateSequence(this@IosApp.controller) { it.presentedViewController }.last()

            override fun documentInteractionControllerDidEndPreview(controller: UIDocumentInteractionController) {
                removePath(dir)
                preview = null
            }
        }
        document.delegate = listener
        preview = document to listener
        if (!document.presentPreviewAnimated(true)) {
            preview = null
            removePath(dir)
            screens.message(strings.noViewer, strings.ok)
        }
    }

    // ---- Transfer ----

    override suspend fun exportBackup(password: String): String? {
        val s = strings
        val repo = repository ?: return null
        val dir = NSTemporaryDirectory().trimEnd('/') + "/export"
        removePath(dir)
        ensureDir(dir)
        val path = "$dir/" + s.backupFileName(today().toString())
        try {
            val (members, records, documents) = withContext(Dispatchers.Default) {
                BackupCodec.export(repo, password, SystemFileSystem.sink(Path(path)).buffered())
            }
            return if (screens.exportFile(NSURL.fileURLWithPath(path))) s.exportDone(members, records, documents) else null
        } finally {
            removePath(dir)
        }
    }

    override suspend fun importBackup(password: String): String? {
        val s = strings
        val repo = repository ?: return null
        val url = screens.pickDocuments(listOf(UTTypeItem), multiple = false).firstOrNull() ?: return null
        val path = url.path ?: throw UserError { it.errReadFile }
        try {
            val counts = withContext(Dispatchers.Default) {
                BackupCodec.import(repo, password, SystemFileSystem.source(Path(path)).buffered())
            }
            return s.importDone(counts.added, counts.documents, counts.skipped, counts.members)
        } finally {
            removePath(path)
        }
    }

    override suspend fun importServerDatabase(): String? {
        val s = strings
        val repo = repository ?: return null
        val url = screens.pickDocuments(listOf(UTTypeItem), multiple = false).firstOrNull() ?: return null
        val picked = url.path ?: throw UserError { it.errReadFile }
        val dir = NSTemporaryDirectory().trimEnd('/') + "/import"
        try {
            removePath(dir)
            ensureDir(dir)
            if (!NSFileManager.defaultManager.moveItemAtPath(picked, toPath = "$dir/server.sqlite3", error = null)) {
                throw UserError { it.errReadFile }
            }
            val counts = withContext(Dispatchers.Default) { ServerImport.import(repo, dir, "server.sqlite3") }
            return s.serverImportDone(counts.added, counts.documents, counts.skipped, counts.members)
        } finally {
            removePath(picked)
            removePath(dir)
        }
    }
}
