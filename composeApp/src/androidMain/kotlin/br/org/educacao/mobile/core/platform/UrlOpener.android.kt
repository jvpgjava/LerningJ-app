package br.org.educacao.mobile.core.platform

import android.content.Context
import android.content.Intent
import android.net.Uri

/** Contexto de aplicação, instalado por MainActivity.onCreate. */
object AndroidAppContext {
    var context: Context? = null
}

actual fun openUrl(url: String) {
    val context = AndroidAppContext.context ?: return
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    if (intent.resolveActivity(context.packageManager) != null) {
        context.startActivity(intent)
    }
}
