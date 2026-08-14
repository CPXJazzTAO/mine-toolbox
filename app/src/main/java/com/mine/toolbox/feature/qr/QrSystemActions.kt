package com.mine.toolbox.feature.qr

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.mine.toolbox.feature.qr.domain.DefaultQrProcessor

object QrSystemActions {
    fun copyText(context: Context, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("QR code text", text))
    }

    fun createDocumentIntent(fileName: String): Intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
        addCategory(Intent.CATEGORY_OPENABLE)
        type = "image/png"
        putExtra(Intent.EXTRA_TITLE, fileName)
    }

    fun shareIntent(uri: Uri): Intent {
        require(uri.scheme == "content") { "Only content:// URIs may be shared" }
        return Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun viewIntent(text: String): Intent? {
        val uri = DefaultQrProcessor().safeHttpUri(text) ?: return null
        return Intent(Intent.ACTION_VIEW, Uri.parse(uri.toASCIIString()))
    }

    fun appSettingsIntent(packageName: String): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
}
