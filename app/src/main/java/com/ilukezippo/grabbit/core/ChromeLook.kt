package com.ilukezippo.grabbit.core

/**
 * How Grabbit's built-in browser introduces itself. Android's WebView says it is an app's browser
 * ("; wv", "Version/4.0", the build number), and sites such as Instagram, Facebook and Google then
 * refuse to finish a sign-in and send people to their app instead. Chrome on a phone says none of that.
 */
object ChromeLook {
    private val build = Regex("""\s*Build/[^;)]*""")

    fun userAgent(webViewUa: String): String = webViewUa
        .replace("; wv", "")
        .replace(" Version/4.0", "")
        .replace(build, "")
        .replace(Regex("""\s*;\s*\)"""), ")")
        .replace(Regex("""\s{2,}"""), " ")

    /** Chrome on a Windows computer, with the same Chrome version as this phone's. */
    fun desktop(phoneUa: String): String {
        val major = Regex("""Chrome/(\d+)""").find(phoneUa)?.groupValues?.get(1) ?: "143"
        return "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$major.0.0.0 Safari/537.36"
    }
}
