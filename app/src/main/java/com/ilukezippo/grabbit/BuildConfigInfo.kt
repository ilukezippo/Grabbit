package com.ilukezippo.grabbit

import android.content.Context

object BuildConfigInfo {
    /** As shown to people: "1.2 test 4". */
    fun displayVersion(ctx: Context) = com.ilukezippo.grabbit.core.Versions.display(versionName(ctx))

    fun versionName(ctx: Context): String = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "1.0"
}
