package com.ilukezippo.grabbit.ui

import android.content.Context
import com.ilukezippo.grabbit.core.AudioFormat
import com.ilukezippo.grabbit.core.VideoContainer

/** Remembered download defaults. height 0 = best. */
class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("prefs", Context.MODE_PRIVATE)
    var audioMode: Boolean
        get() = sp.getBoolean("audio", false); set(v) = sp.edit().putBoolean("audio", v).apply()
    var height: Int
        get() = sp.getInt("height", 1080); set(v) = sp.edit().putInt("height", v).apply()
    var container: VideoContainer
        get() = runCatching { VideoContainer.valueOf(sp.getString("container", "MP4")!!) }.getOrDefault(VideoContainer.MP4)
        set(v) = sp.edit().putString("container", v.name).apply()
    var audioFormat: AudioFormat
        get() = runCatching { AudioFormat.valueOf(sp.getString("afmt", "MP3")!!) }.getOrDefault(AudioFormat.MP3)
        set(v) = sp.edit().putString("afmt", v.name).apply()
    /** true: grabbing a link downloads straight away with the saved defaults. */
    var autoDownload: Boolean
        get() = sp.getBoolean("auto", false); set(v) = sp.edit().putBoolean("auto", v).apply()
    fun defaultChoice(heights: List<Int>) = com.ilukezippo.grabbit.core.DefaultChoice.pick(audioMode, height, container, audioFormat, heights)
    /** The last link the user grabbed, so the clipboard card doesn't offer it again. */
    var lastGrabbed: String?
        get() = sp.getString("lastGrabbed", null); set(v) = sp.edit().putString("lastGrabbed", v).apply()
    /** An update version the user chose to skip ("Later"). */
    var skippedUpdate: String?
        get() = sp.getString("skipUpdate", null); set(v) = sp.edit().putString("skipUpdate", v).apply()
    /** Seconds to count down before a screen recording starts (0 = off). */
    var recCountdown: Int
        get() = sp.getInt("recCountdown", 3); set(v) = sp.edit().putInt("recCountdown", v).apply()
    /** Keep the "Screen recorder · Record" notification in the shade. */
    var recShortcut: Boolean
        get() = sp.getBoolean("recShortcut", true); set(v) = sp.edit().putBoolean("recShortcut", v).apply()
    /** Several connections per file and several pieces at once. */
    var fastDownloads: Boolean
        get() = sp.getBoolean("fast", true); set(v) = sp.edit().putBoolean("fast", v).apply()
    /** How many downloads run at the same time (1–4). */
    var parallel: Int
        get() = sp.getInt("parallel", 2).coerceIn(1, 4); set(v) = sp.edit().putInt("parallel", v.coerceIn(1, 4)).apply()
    /** The first-launch walkthrough has been seen. */
    var tourSeen: Boolean
        get() = sp.getBoolean("tourSeen", false); set(v) = sp.edit().putBoolean("tourSeen", v).apply()
    /** When the download engine was last updated on this phone (0 = never). */
    var engineUpdatedAt: Long
        get() = sp.getLong("engineUpdatedAt", 0L); set(v) = sp.edit().putLong("engineUpdatedAt", v).apply()
    var recordAudio: Boolean
        get() = sp.getBoolean("recAudio", true); set(v) = sp.edit().putBoolean("recAudio", v).apply()
}
