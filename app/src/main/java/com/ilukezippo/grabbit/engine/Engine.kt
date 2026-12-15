package com.ilukezippo.grabbit.engine

import kotlinx.coroutines.sync.withLock

import android.content.Context
import com.ilukezippo.grabbit.instagram.InstagramSession
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

sealed interface EngineState {
    data object Loading : EngineState
    data class Ready(val version: String) : EngineState
    data class Failed(val message: String) : EngineState
}

object Engine {
    private val _state = MutableStateFlow<EngineState>(EngineState.Loading)
    val state: StateFlow<EngineState> = _state

    /** The multi-connection downloader is available. */
    @Volatile var aria2Ready = false
        private set

    fun init(ctx: Context) {
        _state.value = try {
            YoutubeDL.getInstance().init(ctx)
            FFmpeg.getInstance().init(ctx)
            pageFixNote = runCatching { fixFfmpegForBigPages(ctx) }.getOrElse { "error: ${it.message ?: it}" }
            aria2Ready = runCatching { com.yausername.aria2c.Aria2c.getInstance().init(ctx) }.isSuccess
            EngineState.Ready(YoutubeDL.getInstance().versionName(ctx) ?: YoutubeDL.getInstance().version(ctx) ?: "?")
        } catch (e: Throwable) {
            EngineState.Failed(e.message ?: e.toString())
        }
    }

    /** True while the engine is being replaced by a newer version; nothing should run it meanwhile. */
    private val replacing = MutableStateFlow(false)

    suspend fun awaitReady() {
        val s = _state.first { it !is EngineState.Loading }
        if (s is EngineState.Failed) throw IllegalStateException(s.message)
        replacing.first { !it }
    }

    /** Adds options every yt-dlp call should have (cookies, UA niceties). */
    fun baseRequest(ctx: Context, url: String): YoutubeDLRequest = YoutubeDLRequest(url).apply {
        com.ilukezippo.grabbit.accounts.SiteSessions.cookieFile(ctx)?.let { addOption("--cookies", it.absolutePath) }
        addOption("--no-mtime")
        addOption("--no-warnings")
    }

    suspend fun info(ctx: Context, url: String): MediaInfo = withContext(Dispatchers.IO) {
        awaitReady()
        val req = baseRequest(ctx, url).apply {
            addOption("-J")
            addOption("--flat-playlist")
            addOption("--no-playlist")
            addOption("--skip-download")
        }
        val resp = YoutubeDL.getInstance().execute(req, null, null)
        MediaInfo.fromJson(JSONObject(resp.out.trim().lines().last { it.startsWith("{") }), url)
    }

    private val updating = kotlinx.coroutines.sync.Mutex()

    suspend fun update(ctx: Context): String = withContext(Dispatchers.IO) {
        awaitReady()
        updating.withLock {
            replacing.value = true
            val status = try { YoutubeDL.getInstance().updateYoutubeDL(ctx, YoutubeDL.UpdateChannel.STABLE) } finally { replacing.value = false }
            val v = YoutubeDL.getInstance().versionName(ctx) ?: YoutubeDL.getInstance().version(ctx) ?: "?"
            com.ilukezippo.grabbit.ui.Prefs(ctx).engineUpdatedAt = System.currentTimeMillis()
            _state.value = EngineState.Ready(v)
            "${status?.name ?: "DONE"}|$v"
        }
    }

    /**
     * Keeps the engine current without the user doing anything: right after a fresh install (the
     * copy inside the app is old, and YouTube refuses old versions) and then every few days.
     * Quiet: if there's no network it simply tries again next time.
     */
    suspend fun autoUpdate(ctx: Context) {
        val prefs = com.ilukezippo.grabbit.ui.Prefs(ctx)
        if (!com.ilukezippo.grabbit.core.EnginePolicy.due(prefs.engineUpdatedAt, System.currentTimeMillis())) return
        runCatching { update(ctx) }
    }

    /** See [com.ilukezippo.grabbit.core.PageSizeFix]: puts 16 KB-page WebP libraries into FFmpeg's unpacked package. */
    /** What the 16 KB fix did at start (shown in Settings on emulator test copies). */
    @Volatile var pageFixNote = ""
        private set

    private fun fixFfmpegForBigPages(ctx: Context): String {
        val abi = com.ilukezippo.grabbit.core.PageSizeFix.assetAbi(ctx.applicationInfo.nativeLibraryDir)
            ?: return "skipped (${ctx.applicationInfo.nativeLibraryDir})"
        val dir = File(ctx.noBackupFilesDir, "youtubedl-android/packages/ffmpeg/usr/lib")
        if (!dir.isDirectory) return "no folder $dir"
        var replaced = 0
        for (name in com.ilukezippo.grabbit.core.PageSizeFix.LIBS) {
            val bytes = ctx.assets.open("webp16/$abi/$name").use { it.readBytes() }
            val target = File(dir, name)
            if (target.isFile && target.length() == bytes.size.toLong()) continue
            val tmp = File(dir, "$name.new")
            tmp.writeBytes(bytes)
            if (!tmp.renameTo(target)) { target.delete(); tmp.renameTo(target) }
            replaced++
        }
        return "$abi: replaced $replaced"
    }

    fun ffmpegLibDirs(ctx: Context): String {
        val pk = File(ctx.noBackupFilesDir, "youtubedl-android/packages")
        return listOf(File(pk, "python/usr/lib"), File(pk, "ffmpeg/usr/lib"), File(ctx.applicationInfo.nativeLibraryDir))
            .joinToString(":") { it.absolutePath }
    }
}
