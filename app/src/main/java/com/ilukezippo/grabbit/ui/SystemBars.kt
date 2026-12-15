package com.ilukezippo.grabbit.ui

import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/**
 * Android 15+ draws apps behind the status and navigation bars. Plain-view screens (the sign-in and
 * post pages) would otherwise have their top buttons hidden under the clock and camera, and the
 * keyboard would cover the password box; this keeps the content clear of them.
 */
fun View.keepClearOfSystemBars(): View = apply {
    setBackgroundColor(android.graphics.Color.BLACK)
    ViewCompat.setOnApplyWindowInsetsListener(this) { v, insets ->
        val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
        val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
        v.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, ime.bottom))
        WindowInsetsCompat.CONSUMED
    }
}
