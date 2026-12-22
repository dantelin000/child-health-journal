@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package com.dantelin.healthjournal.ios

import com.dantelin.healthjournal.data.MAX_FILE_BYTES
import com.dantelin.healthjournal.data.UserError
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import kotlinx.coroutines.CompletableDeferred
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSize
import platform.Foundation.NSItemProvider
import platform.Foundation.NSNumber
import platform.Foundation.NSURL
import platform.Foundation.dataWithContentsOfURL
import platform.PhotosUI.PHPickerConfiguration
import platform.PhotosUI.PHPickerFilter
import platform.PhotosUI.PHPickerResult
import platform.PhotosUI.PHPickerViewController
import platform.PhotosUI.PHPickerViewControllerDelegateProtocol
import platform.UIKit.UIAlertAction
import platform.UIKit.UIAlertActionStyleCancel
import platform.UIKit.UIAlertActionStyleDefault
import platform.UIKit.UIAlertController
import platform.UIKit.UIAlertControllerStyleActionSheet
import platform.UIKit.UIAlertControllerStyleAlert
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIGraphicsImageRenderer
import platform.UIKit.UIGraphicsImageRendererFormat
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.UIImageOrientation
import platform.UIKit.UIImagePickerController
import platform.UIKit.UIImagePickerControllerDelegateProtocol
import platform.UIKit.UIImagePickerControllerOriginalImage
import platform.UIKit.UIImagePickerControllerSourceType
import platform.UIKit.UINavigationControllerDelegateProtocol
import platform.UIKit.UIViewController
import platform.UIKit.popoverPresentationController
import platform.UniformTypeIdentifiers.UTType
import platform.darwin.NSObject

/** Shows system screens (pickers, camera, alerts) over the app and waits for the user. */
internal class SystemScreens(private val root: () -> UIViewController) {
    // Delegates are weak references in UIKit, so the one in use is kept here.
    private var delegate: NSObject? = null

    private fun top(): UIViewController = generateSequence(root()) { it.presentedViewController }.last()

    private fun present(controller: UIViewController) {
        val host = top()
        controller.popoverPresentationController?.let { popover ->
            // iPad shows sheets as popovers, which need an anchor.
            popover.sourceView = host.view
            host.view.bounds.useContents { popover.sourceRect = CGRectMake(size.width / 2, size.height - 40.0, 1.0, 1.0) }
        }
        host.presentViewController(controller, animated = true, completion = null)
    }

    fun message(text: String, ok: String) {
        val alert = UIAlertController.alertControllerWithTitle(null, text, UIAlertControllerStyleAlert)
        alert.addAction(UIAlertAction.actionWithTitle(ok, UIAlertActionStyleDefault, null))
        present(alert)
    }

    /** Asks which of [options] to use; returns its index, or null when cancelled. */
    suspend fun choose(options: List<String>, cancel: String): Int? {
        val result = CompletableDeferred<Int?>()
        val sheet = UIAlertController.alertControllerWithTitle(null, null, UIAlertControllerStyleActionSheet)
        options.forEachIndexed { index, label ->
            sheet.addAction(UIAlertAction.actionWithTitle(label, UIAlertActionStyleDefault) { _ -> result.complete(index) })
        }
        sheet.addAction(UIAlertAction.actionWithTitle(cancel, UIAlertActionStyleCancel) { _ -> result.complete(null) })
        present(sheet)
        return result.await()
    }

    /** Opens the Files picker; the chosen files are copied into the app's temporary folder. */
    suspend fun pickDocuments(types: List<UTType>, multiple: Boolean): List<NSURL> {
        val result = CompletableDeferred<List<NSURL>>()
        val picker = UIDocumentPickerViewController(forOpeningContentTypes = types, asCopy = true)
        picker.allowsMultipleSelection = multiple
        val listener = object : NSObject(), UIDocumentPickerDelegateProtocol {
            override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
                result.complete(didPickDocumentsAtURLs.filterIsInstance<NSURL>())
            }

            override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
                result.complete(emptyList())
            }
        }
        picker.delegate = listener
        delegate = listener
        present(picker)
        return result.await().also { delegate = null }
    }

    /** Lets the user save [url] somewhere in Files. Returns false when cancelled. */
    suspend fun exportFile(url: NSURL): Boolean {
        val result = CompletableDeferred<Boolean>()
        val picker = UIDocumentPickerViewController(forExportingURLs = listOf(url), asCopy = true)
        val listener = object : NSObject(), UIDocumentPickerDelegateProtocol {
            override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
                result.complete(didPickDocumentsAtURLs.isNotEmpty())
            }

            override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
                result.complete(false)
            }
        }
        picker.delegate = listener
        delegate = listener
        present(picker)
        return result.await().also { delegate = null }
    }

    /** Opens the photo library; returns the chosen images (HEIC and others are converted to JPEG). */
    suspend fun pickPhotos(limit: Long): List<Pair<String?, ByteArray>> {
        val result = CompletableDeferred<List<PHPickerResult>>()
        val configuration = PHPickerConfiguration()
        configuration.selectionLimit = limit
        configuration.filter = PHPickerFilter.imagesFilter
        val picker = PHPickerViewController(configuration = configuration)
        val listener = object : NSObject(), PHPickerViewControllerDelegateProtocol {
            override fun picker(picker: PHPickerViewController, didFinishPicking: List<*>) {
                picker.dismissViewControllerAnimated(true, completion = null)
                result.complete(didFinishPicking.filterIsInstance<PHPickerResult>())
            }
        }
        picker.delegate = listener
        delegate = listener
        present(picker)
        val chosen = result.await()
        delegate = null
        return chosen.mapNotNull { item ->
            val provider = item.itemProvider
            loadImageData(provider)?.let { data ->
                val image = UIImage.imageWithData(data) ?: return@mapNotNull null
                provider.suggestedName to jpeg(image)
            }
        }
    }

    private suspend fun loadImageData(provider: NSItemProvider): NSData? {
        val result = CompletableDeferred<NSData?>()
        provider.loadDataRepresentationForTypeIdentifier("public.image") { data, _ -> result.complete(data) }
        return result.await()
    }

    val cameraAvailable: Boolean
        get() = UIImagePickerController.isSourceTypeAvailable(
            UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypeCamera,
        )

    /** Opens the camera; returns a JPEG, or null when cancelled. */
    suspend fun takePhoto(): ByteArray? {
        val result = CompletableDeferred<UIImage?>()
        val picker = UIImagePickerController()
        picker.sourceType = UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypeCamera
        val listener = object : NSObject(), UIImagePickerControllerDelegateProtocol, UINavigationControllerDelegateProtocol {
            override fun imagePickerController(picker: UIImagePickerController, didFinishPickingMediaWithInfo: Map<Any?, *>) {
                picker.dismissViewControllerAnimated(true, completion = null)
                result.complete(didFinishPickingMediaWithInfo[UIImagePickerControllerOriginalImage] as? UIImage)
            }

            override fun imagePickerControllerDidCancel(picker: UIImagePickerController) {
                picker.dismissViewControllerAnimated(true, completion = null)
                result.complete(null)
            }
        }
        picker.delegate = listener
        delegate = listener
        present(picker)
        val image = result.await()
        delegate = null
        return image?.let { jpeg(it) }
    }
}

private fun redraw(image: UIImage, factor: Double): UIImage {
    val (width, height) = image.size.useContents { width * factor to height * factor }
    val format = UIGraphicsImageRendererFormat.defaultFormat()
    format.scale = 1.0
    val renderer = UIGraphicsImageRenderer(size = CGSizeMake(width, height), format = format)
    return renderer.imageWithActions { _ -> image.drawInRect(CGRectMake(0.0, 0.0, width, height)) }
}

/** Upright JPEG under the 10 MB document limit, made smaller step by step if needed. */
internal fun jpeg(original: UIImage): ByteArray {
    var image = if (original.imageOrientation == UIImageOrientation.UIImageOrientationUp) original else redraw(original, 1.0)
    var bytes = UIImageJPEGRepresentation(image, 0.85)?.toByteArray() ?: throw UserError { it.errReadFile }
    var tries = 0
    while (bytes.size > MAX_FILE_BYTES && tries < 4) {
        image = redraw(image, 0.7)
        bytes = UIImageJPEGRepresentation(image, 0.85)?.toByteArray() ?: throw UserError { it.errReadFile }
        tries++
    }
    return bytes
}

/** Reads a picked file, refusing ones over [limit] bytes before loading them. */
internal fun readPicked(url: NSURL, limit: Int): ByteArray {
    val path = url.path ?: throw UserError { it.errReadFile }
    val size = (NSFileManager.defaultManager.attributesOfItemAtPath(path, error = null)?.get(NSFileSize) as? NSNumber)?.longLongValue
    if (size != null && size > limit) throw UserError { it.errFileTooBig }
    return NSData.dataWithContentsOfURL(url)?.toByteArray() ?: throw UserError { it.errReadFile }
}
