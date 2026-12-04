package com.alexliu.positionnotify

import android.view.View
import android.view.ViewGroup
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding

/**
 * Since Android 15 apps draw behind the status and navigation bars. These helpers
 * keep content clear of them (and of the keyboard) by adding the inset to the
 * view's original padding or margins.
 */
private val BARS = WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()

fun View.padTopForSystemBars() {
    val start = paddingTop
    ViewCompat.setOnApplyWindowInsetsListener(this) { v, insets ->
        val bars = insets.getInsets(BARS)
        v.updatePadding(top = start + bars.top, left = bars.left, right = bars.right)
        insets
    }
}

fun View.padBottomForSystemBarsAndKeyboard() {
    val start = paddingBottom
    ViewCompat.setOnApplyWindowInsetsListener(this) { v, insets ->
        val bars = insets.getInsets(BARS or WindowInsetsCompat.Type.ime())
        v.updatePadding(bottom = start + bars.bottom, left = bars.left, right = bars.right)
        insets
    }
}

fun View.marginBottomForSystemBars() {
    val original = layoutParams as ViewGroup.MarginLayoutParams
    val startBottom = original.bottomMargin
    val startRight = original.rightMargin
    ViewCompat.setOnApplyWindowInsetsListener(this) { v, insets ->
        val bars = insets.getInsets(BARS)
        v.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            bottomMargin = startBottom + bars.bottom
            rightMargin = startRight + bars.right
        }
        insets
    }
}
