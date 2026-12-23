@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package org.btcmap.ui

import kotlin.coroutines.resume
import kotlinx.cinterop.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path.Companion.toPath
import org.btcmap.api.ActivityFeedItem
import org.btcmap.api.getPlaceOsmId
import org.btcmap.db.table.event.Event
import org.btcmap.event.calendarFileName
import org.btcmap.event.toIcs
import org.btcmap.place.toOsmUrl
import org.btcmap.util.rethrowIfCancellation
import org.btcmap.util.userFacingMessage
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.*
import platform.PhotosUI.*
import platform.UIKit.*
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.posix.memcpy

// Caches is excluded from iCloud backup. Eviction may allow an earlier repeat.
private object IosAlertStorage : AlertStorage {
    private val file get() = (NSHomeDirectory() + "/Library/Caches/nearby-alerts").toPath()
    override fun read(): String? = if (FileSystem.SYSTEM.exists(file)) {
        FileSystem.SYSTEM.read(file) { readUtf8() }
    } else null

    override fun write(value: String?) {
        if (value == null) FileSystem.SYSTEM.delete(file)
        else FileSystem.SYSTEM.write(file) { writeUtf8(value) }
    }
}

internal class IosPlatform(
    private val app: AppServices,
    private val scope: CoroutineScope,
    override val nearbyStarter: NearbyStarter,
    private val onPlace: (Long) -> Unit,
    private val notifyUser: (String) -> Unit,
) : AppPlatform {
    override val nearbySession = NearbySession(app.db, app.settings, IosAlertStorage)
    override fun showMessage(message: String) = notifyUser(message)

    override fun showError(throwable: Throwable) =
        showMessage(throwable.userFacingMessage("Unable to complete the action."))

    override fun logError(throwable: Throwable) = throwable.printStackTrace()

    private fun open(url: String, error: String = "No app can open this link.") {
        val target = NSURL.URLWithString(url) ?: return showMessage(error)
        UIApplication.sharedApplication.openURL(target, emptyMap<Any?, Any>()) {
            if (!it) showMessage(error)
        }
    }

    override fun openUrl(url: String) {
        if (url.startsWith("https://", true) || url.startsWith("http://", true)) open(url)
    }

    override fun openOnBtcmap(url: String) = openUrl(url)
    override fun openLightningWallet(bolt11: String) = open("lightning:$bolt11", "No Lightning wallet installed.")
    override fun openDirections(lat: Double, lon: Double) = open("https://maps.apple.com/?daddr=$lat,$lon")
    override fun openDialer(phone: String?) {
        if (!phone.isNullOrBlank()) open("tel:" + phone.filter { it.isDigit() || it == '+' })
    }
    override fun openEmail(email: String?) {
        if (!email.isNullOrBlank()) open("mailto:$email")
    }
    override fun copyBolt11(label: String, bolt11: String) {
        UIPasteboard.generalPasteboard.string = bolt11
    }

    override fun openPlace(placeId: Long) = onPlace(placeId)

    override fun openFeedItem(item: ActivityFeedItem) {
        if (item.type != ActivityFeedItem.TYPE_PLACE_DELETED) return openPlace(item.placeId)
        scope.launch {
            try {
                val id = app.db.place.selectByIdIncludingDeleted(item.placeId)?.osmId
                    ?: app.api.getPlaceOsmId(item.placeId)
                id?.toOsmUrl()?.let(::openUrl)
            } catch (e: Exception) {
                e.rethrowIfCancellation()
                showError(e)
            }
        }
    }

    private fun presenter(): UIViewController? {
        var root = UIApplication.sharedApplication.keyWindow?.rootViewController ?: return null
        while (true) root = root.presentedViewController ?: return root
    }

    private fun share(item: Any) {
        val host = presenter() ?: return
        val sheet = UIActivityViewController(listOf(item), null)
        sheet.popoverPresentationController?.sourceView = host.view
        host.presentViewController(sheet, true, null)
    }

    override fun shareText(text: String) = share(text)

    override fun addEventToCalendar(event: Event) {
        try {
            val file = NSTemporaryDirectory().toPath() / event.calendarFileName()
            FileSystem.SYSTEM.write(file) { writeUtf8(event.toIcs()) }
            share(NSURL.fileURLWithPath(file.toString()))
        } catch (e: Exception) {
            showError(e)
        }
    }

    // PHPicker holds a weak delegate until the selection finishes.
    private var delegate: PHPickerViewControllerDelegateProtocol? = null

    override suspend fun pickPhotos(): List<ByteArray> {
        val provider = withContext(Dispatchers.Main.immediate) { pickImage() } ?: return emptyList()
        return suspendCancellableCoroutine { continuation ->
            val progress = provider.loadDataRepresentationForTypeIdentifier("public.image") { data, _ ->
                if (continuation.isActive) continuation.resume(listOfNotNull(data?.encodePhoto()))
            }
            continuation.invokeOnCancellation { progress.cancel() }
        }
    }

    private suspend fun pickImage(): NSItemProvider? {
        if (delegate != null) return null
        val host = presenter() ?: return null
        return suspendCancellableCoroutine { continuation ->
            val config = PHPickerConfiguration().apply {
                filter = PHPickerFilter.imagesFilter
                selectionLimit = 1
            }
            val picker = PHPickerViewController(config)
            val handler = object : NSObject(), PHPickerViewControllerDelegateProtocol,
                UIAdaptivePresentationControllerDelegateProtocol {
                // Both UIKit callbacks and cancellation release the same picker on the main queue.
                fun detach(): Boolean {
                    if (delegate !== this) return false
                    delegate = null
                    picker.delegate = null
                    picker.presentationController?.delegate = null
                    return true
                }

                override fun picker(picker: PHPickerViewController, didFinishPicking: List<*>) {
                    if (!detach()) return
                    picker.dismissViewControllerAnimated(true, null)
                    val selection = didFinishPicking.firstOrNull() as? PHPickerResult
                    continuation.resume(selection?.itemProvider)
                }

                override fun presentationControllerDidDismiss(presentationController: UIPresentationController) {
                    if (detach()) continuation.resume(null)
                }
            }
            delegate = handler
            picker.delegate = handler
            picker.presentationController?.delegate = handler
            host.presentViewController(picker, true, null)
            continuation.invokeOnCancellation {
                dispatch_async(dispatch_get_main_queue()) {
                    if (handler.detach()) picker.dismissViewControllerAnimated(true, null)
                }
            }
        }
    }

    override val updateAvailable = MutableStateFlow(false)
    override val updateVersionLabel: String? = null
    override fun showUpdateDialog() = Unit
    override fun checkForUpdates(onResult: (String) -> Unit) = Unit
    override fun reportFullyDrawn() = println("BTC Map: first markers drawn")
}

// Match the Android and desktop upload limits. The picker may return HEIC, but
// the shared report preview and avatar cropper expect PNG or JPEG.
private const val MAX_PHOTO_DIMENSION = 2048.0

private fun NSData.encodePhoto(): ByteArray? {
    val image = UIImage.imageWithData(this) ?: return null
    val scaled = if (image.size.useContents { maxOf(width, height) } > MAX_PHOTO_DIMENSION) {
        image.imageByPreparingThumbnailOfSize(CGSizeMake(MAX_PHOTO_DIMENSION, MAX_PHOTO_DIMENSION)) ?: return null
    } else {
        image
    }
    val jpeg = UIImageJPEGRepresentation(scaled, 0.85) ?: return null
    return ByteArray(jpeg.length.toInt()).apply {
        usePinned { memcpy(it.addressOf(0), jpeg.bytes, jpeg.length) }
    }
}
