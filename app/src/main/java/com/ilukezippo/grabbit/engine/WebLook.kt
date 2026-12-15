package com.ilukezippo.grabbit.engine

import android.webkit.WebView
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.ilukezippo.grabbit.core.ChromeLook

/** Makes a built-in browser look like Chrome on this phone (see [ChromeLook]). */
object WebLook {
    fun asChrome(web: WebView) {
        web.settings.userAgentString = ChromeLook.userAgent(web.settings.userAgentString)
        // WebView also sends "X-Requested-With: <app name>" with every request; Chrome doesn't.
        if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
            runCatching { WebSettingsCompat.setRequestedWithHeaderOriginAllowList(web.settings, emptySet()) }
        }
    }
}
