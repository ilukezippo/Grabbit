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

    private fun pythonDir(ctx: Context) = File(ctx.noBackupFilesDir, "youtubedl-android/packages/python")

    /** Files the engine can't start without ("CANNOT LINK EXECUTABLE … libandroid-support.so not found"). */
    private val pythonEssentials = listOf("usr/lib/libandroid-support.so", "usr/lib/libffi.so", "usr/lib/libssl.so.3", "usr/lib/libsqlite3.so.3.50.4")

    /** The unpacked engine exists but is missing a file it needs. The library never re-checks it by itself. */
    fun pythonBroken(ctx: Context): Boolean {
        val d = pythonDir(ctx)
        return d.isDirectory && pythonEssentials.any { !File(d, it).exists() }
    }

    /** Unpacks the engine's Python again from the app (a few seconds). */
    fun repairPython(ctx: Context) {
        val d = pythonDir(ctx)
        d.deleteRecursively()
        YoutubeDL.getInstance().initPython(ctx, d)
        lastRepair = "repaired at " + java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(java.util.Date())
    }

    /** What the phone shows about the unpacked engine, added to this error so it can be diagnosed. */
    fun pythonDiag(ctx: Context): String {
        val d = pythonDir(ctx)
        val lib = File(d, "usr/lib/libandroid-support.so")
        val libDir = File(d, "usr/lib")
        val free = runCatching { ctx.noBackupFilesDir.usableSpace / (1024 * 1024) }.getOrDefault(-1)
        val canRead = runCatching { lib.inputStream().use { it.read() >= 0 } }.getOrDefault(false)
        return "diag: lib=" + (if (lib.exists()) "${lib.length()}B read=$canRead" else "missing") +
            " libs=" + (libDir.list()?.size ?: -1) + " free=${free}MB android=${android.os.Build.VERSION.SDK_INT}" +
            " ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} repair=$lastRepair"
    }

    /** True when an engine run failed because its unpacked files are damaged. */
    fun isBrokenEngine(message: String?) = message?.contains("CANNOT LINK EXECUTABLE") == true

    @Volatile var lastRepair = ""
        private set

    fun init(ctx: Context) {
        _state.value = try {
            // A damaged unpacked engine is deleted first; init then unpacks it fresh.
            if (pythonBroken(ctx)) { pythonDir(ctx).deleteRecursively(); lastRepair = "repaired at start" }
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

    /** YouTube is refusing the request as a suspected bot (a flagged connection). */
    fun isYoutubeBotCheck(message: String?): Boolean {
        val m = message?.lowercase() ?: return false
        return "confirm you" in m && "not a bot" in m || "sign in to confirm" in m
    }

    /**
     * Grabbit's own proof-of-origin token for YouTube, when it's needed and the user isn't signed in
     * to YouTube (a sign-in works on its own). [force] generates one; otherwise only a cached one is used.
     */
    suspend fun youtubePot(ctx: Context, url: String, force: Boolean): String? {
        if (!YoutubePoToken.isYoutube(url)) return null
        if (com.ilukezippo.grabbit.core.Sites.byId("youtube")?.let { com.ilukezippo.grabbit.accounts.SiteSessions.isSignedIn(ctx, it) } == true) return null
        val t = if (force) YoutubePoToken.get(ctx) else YoutubePoToken.peek()
        return t?.let { YoutubePoToken.extractorArgs(it) }
    }

    suspend fun info(ctx: Context, url: String): MediaInfo = withContext(Dispatchers.IO) {
        awaitReady()
        fun run(pot: String?): MediaInfo {
            val req = baseRequest(ctx, url).apply {
                addOption("-J"); addOption("--flat-playlist"); addOption("--no-playlist"); addOption("--skip-download")
                pot?.let { addOption("--extractor-args", it) }
            }
            val resp = YoutubeDL.getInstance().execute(req, null, null)
            return MediaInfo.fromJson(JSONObject(resp.out.trim().lines().last { it.startsWith("{") }), url)
        }
        try {
            run(youtubePot(ctx, url, force = false))
        } catch (e: Throwable) {
            if (isBrokenEngine(e.message)) {
                repairPython(ctx)
                return@withContext try { run(youtubePot(ctx, url, force = false)) }
                catch (e2: Throwable) { throw IllegalStateException((e2.message ?: "") + "\n" + pythonDiag(ctx), e2) }
            }
            val pot = if (isYoutubeBotCheck(e.message)) youtubePot(ctx, url, force = true) else null
            if (pot != null) run(pot) else throw e
        }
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
