package com.ilukezippo.grabbit.core

/** Reads a cookies.txt file (Netscape format, as browser extensions export it). */
object CookieImport {
    /** "name=value; …" for the cookies of [domain] (and its subdomains) in [text], or null if there are none. */
    fun header(text: String, domain: String): String? {
        val d = domain.trimStart('.').lowercase()
        val pairs = linkedMapOf<String, String>()
        text.lineSequence().forEach { raw ->
            val line = raw.trim().removePrefix("#HttpOnly_")
            if (line.isEmpty() || line.startsWith("#")) return@forEach
            val f = line.split('\t')
            if (f.size < 7) return@forEach
            val host = f[0].trimStart('.').lowercase()
            if (host == d || host.endsWith(".$d")) pairs[f[5]] = f[6]
        }
        return pairs.takeIf { it.isNotEmpty() }?.entries?.joinToString("; ") { "${it.key}=${it.value}" }
    }
}
