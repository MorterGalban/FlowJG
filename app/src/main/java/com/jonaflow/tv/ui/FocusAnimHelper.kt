package com.jonaflow.tv.ui

import android.view.View

/**
 * Applies lightweight hardware-accelerated scale transitions (1.04x in 120ms)
 * for TV D-Pad and DualShock 4 focus navigation.
 */
object FocusAnimHelper {
    private const val FOCUS_SCALE = 1.04f
    private const val DURATION_MS = 120L

    fun attachFocusScale(vararg views: View) {
        for (view in views) {
            view.setOnFocusChangeListener { v, hasFocus ->
                val target = if (hasFocus) FOCUS_SCALE else 1.0f
                v.animate()
                    .scaleX(target)
                    .scaleY(target)
                    .setDuration(DURATION_MS)
                    .start()
            }
        }
    }
}
