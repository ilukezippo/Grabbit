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

    /**
     * Chrome on a Windows computer, in every detail a page can read: the browser name, the extra
     * "client hints" (platform, mobile) and navigator.platform / touch points. Instagram reads all of
     * them and shows "Get the full experience with the tablet app" instead of signing in.
     */
    fun asDesktop(web: WebView, origins: Set<String>) {
        desktopLook(web)
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) runCatching {
            androidx.webkit.WebViewCompat.addDocumentStartJavaScript(web, DESKTOP_JS, origins)
        }
    }

    val INSTAGRAM_ORIGINS = setOf("https://www.instagram.com", "https://instagram.com")
    val DESKTOP_SIGN_IN_ORIGINS = INSTAGRAM_ORIGINS + setOf("https://accounts.google.com", "https://www.youtube.com", "https://m.youtube.com")

    fun isInstagram(url: String) = Regex("""^https?://([a-z0-9-]+\.)*instagram\.com(/|$)""", RegexOption.IGNORE_CASE).containsMatchIn(url)

    private val phoneMeta = java.util.WeakHashMap<WebView, androidx.webkit.UserAgentMetadata>()
    private val phoneUa = java.util.WeakHashMap<WebView, String>()

    private fun desktopLook(web: WebView) {
        if (!phoneUa.containsKey(web)) { asChrome(web); phoneUa[web] = web.settings.userAgentString }
        web.settings.userAgentString = com.ilukezippo.grabbit.core.ChromeLook.desktop(phoneUa[web]!!)
        if (WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA)) runCatching {
            val old = WebSettingsCompat.getUserAgentMetadata(web.settings)
            if (!phoneMeta.containsKey(web)) phoneMeta[web] = old
            WebSettingsCompat.setUserAgentMetadata(web.settings, androidx.webkit.UserAgentMetadata.Builder(old)
                .setPlatform("Windows").setPlatformVersion("15.0.0").setMobile(false).setModel("")
                .setArchitecture("x86").setBitness(64).setWow64(false).build())
        }
    }

    /**
     * The hidden browser visits many sites: on Instagram it must look like the computer the sign-in
     * was made on (Instagram signs in only through its computer website), elsewhere like Chrome on this phone.
     */
    fun forSite(web: WebView, url: String) {
        if (isInstagram(url)) { desktopLook(web); return }
        phoneUa[web]?.let { web.settings.userAgentString = it } ?: asChrome(web)
        phoneMeta[web]?.let { m -> if (WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA)) runCatching { WebSettingsCompat.setUserAgentMetadata(web.settings, m) } }
    }

    const val DESKTOP_JS = """(function(){try{
        var d=function(o,k,v){try{Object.defineProperty(o,k,{get:function(){return v},configurable:true})}catch(e){}};
        d(Navigator.prototype,'platform','Win32');d(Navigator.prototype,'maxTouchPoints',0);
        if(navigator.userAgentData){var u=navigator.userAgentData;d(u,'mobile',false);d(u,'platform','Windows');}
        var mm=window.matchMedia.bind(window);window.matchMedia=function(q){
          if(/pointer:\s*coarse|hover:\s*none/.test(q))return mm('(min-width: 999999px)');
          if(/pointer:\s*fine|hover:\s*hover/.test(q))return mm('all');return mm(q)};
        try{delete window.ontouchstart}catch(e){}
    }catch(e){}})();"""
}
