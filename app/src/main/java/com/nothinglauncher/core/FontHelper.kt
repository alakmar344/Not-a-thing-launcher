package com.nothinglauncher.core

import android.content.Context
import android.graphics.Typeface
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.nothinglauncher.R
import com.nothinglauncher.core.data.BootPrefs

/**
 * Resolves the active v1.0 font family (`Geist` default, `Plus Jakarta Sans`, or `Space Grotesk`
 * selectable inside Pixel Lab) across regular, medium, and semibold optical weights.
 */
object FontHelper {

    enum class Weight { REGULAR, MEDIUM, SEMIBOLD }

    fun resolveTypeface(
        context: Context,
        weight: Weight = Weight.REGULAR,
        family: BootPrefs.FontFamily = BootPrefs.snapshot.fontFamily
    ): Typeface? {
        val resId = when (family) {
            BootPrefs.FontFamily.GEIST -> when (weight) {
                Weight.REGULAR -> R.font.geist
                Weight.MEDIUM -> R.font.geist_medium
                Weight.SEMIBOLD -> R.font.geist_semibold
            }
            BootPrefs.FontFamily.PLUS_JAKARTA -> when (weight) {
                Weight.REGULAR -> R.font.plus_jakarta
                Weight.MEDIUM -> R.font.plus_jakarta_medium
                Weight.SEMIBOLD -> R.font.plus_jakarta_semibold
            }
            BootPrefs.FontFamily.SPACE_GROTESK -> when (weight) {
                Weight.REGULAR -> R.font.space_grotesk
                Weight.MEDIUM -> R.font.space_grotesk_medium
                Weight.SEMIBOLD -> R.font.space_grotesk_bold
            }
        }
        return try {
            ResourcesCompat.getFont(context, resId)
        } catch (_: Throwable) {
            try {
                ResourcesCompat.getFont(context, R.font.geist)
            } catch (_: Throwable) {
                null
            }
        }
    }

    fun applySelected(view: TextView, weight: Weight = Weight.REGULAR) {
        resolveTypeface(view.context, weight)?.let { view.typeface = it }
    }
}
