package com.ilukezippo.grabbit.core

/**
 * When Grabbit updates its download engine (yt-dlp) by itself. The copy inside the app gets old
 * quickly, and sites like YouTube refuse old versions (HTTP 403), so a fresh install updates at
 * once and then every few days.
 */
object EnginePolicy {
    const val EVERY_MS = 3L * 24 * 3600 * 1000
    const val AFTER_REFUSAL_MS = 3600L * 1000

    /** Update now? [lastUpdate] 0 = never updated on this phone. */
    fun due(lastUpdate: Long, now: Long): Boolean = lastUpdate <= 0 || now - lastUpdate >= EVERY_MS

    /** A download failed because the site refused the engine: worth updating and retrying, unless it was just updated. */
    fun retryAfterUpdate(error: String?, lastUpdate: Long, now: Long): Boolean =
        error != null && refused(error) && now - lastUpdate >= AFTER_REFUSAL_MS

    fun refused(error: String): Boolean =
        "HTTP Error 403" in error || "Sign in to confirm" in error || "nsig extraction failed" in error
}
