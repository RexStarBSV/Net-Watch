package io.github.rexstarbsv.netwatch

import android.os.Build
import android.view.View
import android.view.WindowInsets

object Ui {
    fun versionText(c: android.content.Context): String {
        val i = try { c.packageManager.getPackageInfo(c.packageName, 0) } catch (e: android.content.pm.PackageManager.NameNotFoundException) { return "" }
        val code = if (Build.VERSION.SDK_INT >= 28) i.longVersionCode else @Suppress("DEPRECATION") i.versionCode.toLong()
        return "Version ${i.versionName} (build $code)"
    }

    fun versionView(c: android.content.Context) = android.widget.TextView(c).apply { text = versionText(c); textSize = 12f; alpha = 0.6f }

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
