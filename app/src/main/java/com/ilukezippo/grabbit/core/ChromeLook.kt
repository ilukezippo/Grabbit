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
}
