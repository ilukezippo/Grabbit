package com.ilukezippo.grabbit.core

/**
 * Reads a download percentage from an engine output line. yt-dlp's own lines ("[download]  45.3%")
 * are read by the engine library; with fast downloads the file is fetched by aria2c, whose lines
 * look like "[#2089b0 1.2MiB/4.2MiB(28%) CN:8 DL:3.1MiB ETA:1s]" and were not read, so the
 * download sat at "Preparing…".
 */
object ProgressLine {
    private val aria = Regex("""\[#\w+ [\d.]+\w*/[\d.]+\w*\((\d{1,3})%\)""")
    private val ytdlp = Regex("""\[download]\s+(\d{1,3}(?:\.\d+)?)%""")

    fun percent(line: String): Float? =
        (aria.find(line) ?: ytdlp.find(line))?.groupValues?.get(1)?.toFloatOrNull()?.takeIf { it in 0f..100f }
}
