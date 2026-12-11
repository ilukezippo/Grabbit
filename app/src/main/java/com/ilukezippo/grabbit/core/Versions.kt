package com.ilukezippo.grabbit.core

object Versions {
    /** Version numbers plus the test number ("1.2-test4" → [1,2] + 4); a release counts as test ∞. */
    private fun parts(v: String): Pair<List<Int>, Int>? {
        val clean = v.trim().removePrefix("v").removePrefix("V")
        val base = clean.substringBefore("-test")
        val test = if ("-test" in clean) clean.substringAfter("-test").toIntOrNull() ?: return null else Int.MAX_VALUE
        return base.split('.').map { it.toIntOrNull() ?: return null } to test
    }

    /** True when [latest] is a higher version than [current] ("v1.2" > "1.2-test4" > "1.1"). Unparseable → false. */
    fun isNewer(latest: String, current: String): Boolean {
        val (a, at) = parts(latest) ?: return false
        val (b, bt) = parts(current) ?: return false
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return at > bt
    }

    /** "1.2-test4" → "1.2 test 4" for showing in the app. */
    fun display(v: String) = v.replace("-test", " test ")

    /** The APK asset that matches the phone's CPU (arm64 / armv7), else any APK. */
    fun pickApk(names: List<String>, abi: String): String? {
        val apks = names.filter { it.endsWith(".apk", true) }
        val want = if (abi.startsWith("arm64")) listOf("arm64") else if (abi.startsWith("armeabi")) listOf("armv7", "armeabi") else emptyList()
        return apks.firstOrNull { n -> want.any { n.contains(it, true) } } ?: apks.firstOrNull { !it.contains("arm64", true) && abi.startsWith("armeabi") } ?: apks.firstOrNull()
    }
}
