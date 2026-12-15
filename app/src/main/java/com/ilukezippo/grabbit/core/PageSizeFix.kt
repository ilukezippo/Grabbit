package com.ilukezippo.grabbit.core

/**
 * FFmpeg's WebP libraries in the engine package (youtubedl-android 0.18.1) are built for 4 KB memory
 * pages; phones that use 16 KB pages refuse to load them, so FFmpeg can't start ("program alignment
 * (4096) cannot be smaller than system page size (16384)"): no joining video and audio, no converting.
 * Grabbit ships the same libraries rebuilt for 16 KB pages (they work on 4 KB phones too) and puts
 * them in place after the package is unpacked.
 */
object PageSizeFix {
    val LIBS = listOf("libsharpyuv.so", "libwebp.so", "libwebpdecoder.so", "libwebpdemux.so", "libwebpmux.so")

    /** The asset folder for the ABI the app was installed with, from its native library folder (…/lib/arm64). */
    fun assetAbi(nativeLibraryDir: String): String? = when (nativeLibraryDir.trimEnd('/').substringAfterLast('/')) {
        "arm64", "arm64-v8a" -> "arm64-v8a"
        "x86_64" -> "x86_64"
        else -> null // 32-bit phones use 4 KB pages; nothing to fix
    }
}
