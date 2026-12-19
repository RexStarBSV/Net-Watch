package io.github.rexstarbsv.netwatch

import android.os.Build
import android.view.View
import android.view.WindowInsets

object Ui {
    /**
     * Android 15 draws apps edge to edge for targetSdk 35, so the status bar, cutout and navigation
     * bar sit on top of the content. Put their sizes back as padding on the content.
     */
    @Suppress("DEPRECATION")
    fun fitSystemBars(outer: View, content: View, pad: Int) {
        outer.setOnApplyWindowInsetsListener { _, w ->
            val l: Int; val t: Int; val r: Int; val b: Int
            if (Build.VERSION.SDK_INT >= 30) {
                val i = w.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                l = i.left; t = i.top; r = i.right; b = i.bottom
            } else {
                l = w.systemWindowInsetLeft; t = w.systemWindowInsetTop; r = w.systemWindowInsetRight; b = w.systemWindowInsetBottom
            }
            content.setPadding(pad + l, pad + t, pad + r, pad + b)
            w
        }
        outer.requestApplyInsets()
    }
}
