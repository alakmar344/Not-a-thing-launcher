package com.nothinglauncher.core

import android.content.Context
import android.graphics.Typeface
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.nothinglauncher.R
import com.nothinglauncher.core.data.BootPrefs

/**
 * Resolves the active V0 font family (`Geist` default, `Plus Jakarta Sans`, or `Space Grotesk`
 * selectable inside Pixel Lab).
 */
object FontHelper {

    fun resolveTypeface(context: Context, family: BootPrefs.FontFamily = BootPrefs.snapshot.fontFamily): Typeface? {
        val resId = when (family) {
            BootPrefs.FontFamily.GEIST -> R.font.geist
            BootPrefs.FontFamily.PLUS_JAKARTA -> R.font.plus_jakarta
            BootPrefs.FontFamily.SPACE_GROTESK -> R.font.space_grotesk
        }
        return try {
            ResourcesCompat.getFont(context, resId)
        } catch (_: Throwable) {
            null
        }
    }

    fun applySelected(view: TextView) {
        resolveTypeface(view.context)?.let { view.typeface = it }
    }
}
