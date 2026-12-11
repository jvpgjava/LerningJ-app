package br.org.educacao.mobile.core.platform

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIViewController

private fun rootViewController(): UIViewController? =
    UIApplication.sharedApplication.keyWindow?.rootViewController

private fun present(activityViewController: UIActivityViewController) {
    val root = rootViewController() ?: return
    activityViewController.popoverPresentationController?.sourceView = root.view
    root.presentViewController(activityViewController, animated = true, completion = null)
}

actual fun shareText(text: String) {
    present(UIActivityViewController(listOf(text), null))
}

@OptIn(ExperimentalForeignApi::class)
actual fun sharePdf(bytes: ByteArray, fileName: String) {
    val path = NSTemporaryDirectory() + fileName
    val data: NSData = bytes.usePinned { pinned ->
        NSData.create(bytes = pinned.addressOf(0), length = bytes.size.toULong())
    }
    if (!data.writeToFile(path, true)) return
    val url = NSURL.fileURLWithPath(path) ?: return
    present(UIActivityViewController(listOf(url), null))
}
