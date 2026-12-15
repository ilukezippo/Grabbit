package com.ilukezippo.grabbit.core

object FileNames {
    private val bad = Regex("""[\\/:*?"<>|\r\n\t]""")
    private val spaces = Regex("""\s{2,}""")

    fun sanitize(name: String, max: Int = 80): String {
        val clean = name.replace(bad, "_").replace(spaces, " ").trim().trim('.')
        if (clean.isEmpty()) return "grabbit"
        val cps = clean.codePoints().toArray()
        return if (cps.size <= max) clean else String(cps, 0, max).trim()
    }

    /**
     * yt-dlp's output template. Uses the title Grabbit showed (some sites give yt-dlp a useless title
     * such as Reddit's "HLSPlaylist"); falls back to yt-dlp's own title when there is none.
     */
    fun ytDlpTemplate(shownTitle: String?): String {
        val t = shownTitle?.takeIf { it.isNotBlank() }?.let { sanitize(it, 70) }
        return (t?.replace("%", "%%") ?: "%(title).70B") + " [%(id)s].%(ext)s"
    }
}
