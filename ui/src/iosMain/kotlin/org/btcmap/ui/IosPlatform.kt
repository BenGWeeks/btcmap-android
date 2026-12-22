@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package org.btcmap.ui

import kotlin.coroutines.resume
import kotlinx.cinterop.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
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
import platform.Foundation.*
import platform.PhotosUI.*
import platform.UIKit.*
import platform.darwin.NSObject
import platform.posix.memcpy

internal class IosPlatform(
    private val app: AppServices,
    private val scope: CoroutineScope,
    private val onPlace: (Long) -> Unit,
    private val notifyUser: (String) -> Unit,
) : AppPlatform {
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
        val host = presenter() ?: return emptyList()
        return suspendCancellableCoroutine { continuation ->
            val config = PHPickerConfiguration().apply {
                filter = PHPickerFilter.imagesFilter
                selectionLimit = 1
            }
            val picker = PHPickerViewController(config)
            delegate = object : NSObject(), PHPickerViewControllerDelegateProtocol {
                override fun picker(picker: PHPickerViewController, didFinishPicking: List<*>) {
                    picker.dismissViewControllerAnimated(true, null)
                    delegate = null
                    val selection = didFinishPicking.firstOrNull() as? PHPickerResult
                    if (selection == null) {
                        continuation.resume(emptyList())
                        return
                    }
                    selection.itemProvider.loadDataRepresentationForTypeIdentifier("public.image") { data, _ ->
                        val bytes = data?.let { image ->
                            ByteArray(image.length.toInt()).apply {
                                if (isNotEmpty()) usePinned { memcpy(it.addressOf(0), image.bytes, image.length) }
                            }
                        }
                        continuation.resume(listOfNotNull(bytes))
                    }
                }
            }
            picker.delegate = delegate
            host.presentViewController(picker, true, null)
        }
    }

    override val updateAvailable = MutableStateFlow(false)
    override val updateVersionLabel: String? = null
    override fun showUpdateDialog() = Unit
    override fun checkForUpdates(onResult: (String) -> Unit) = Unit
    override fun reportFullyDrawn() = println("BTC Map: first markers drawn")
}
