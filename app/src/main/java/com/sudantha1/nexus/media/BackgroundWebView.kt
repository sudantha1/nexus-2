package com.sudantha1.nexus.media

import android.content.Context
import android.view.View
import android.webkit.WebView

class BackgroundWebView(context: Context) : WebView(context) {

    @Volatile
    var keepAliveInBackground: Boolean = false

    override fun onWindowVisibilityChanged(visibility: Int) {
        if (keepAliveInBackground && visibility != View.VISIBLE) {
            super.onWindowVisibilityChanged(View.VISIBLE)
            return
        }
        super.onWindowVisibilityChanged(visibility)
    }
}
