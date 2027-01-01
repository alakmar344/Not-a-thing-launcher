package com.nothinglauncher.core

import android.content.Context
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.nothinglauncher.R
import com.nothinglauncher.core.data.BootPrefs

/**
 * FontHelper v2 — unified typography router across XML, programmatic views, sheets, and custom Canvas.
 *
 * Preserves semantic optical weight (`REGULAR`, `MEDIUM`, `SEMIBOLD`) and monospace intent via
 * view tags (`R.id.nt_font_weight_tag`, `R.id.nt_font_mono_tag`) so switching fonts live inside
 * Pixel Lab or Customize updates every surface immediately without flattening weights.
 */
object FontHelper {

    enum class Weight { REGULAR, MEDIUM, SEMIBOLD }

    /** Implemented by custom Canvas views so live font changes refresh their Paint typefaces. */
    interface FontAware {
        fun onFontFamilyChanged(family: BootPrefs.FontFamily)
    }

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
        return loadFont(context, resId) ?: loadFont(context, R.font.geist)
    }

    fun resolveMonoTypeface(context: Context, bold: Boolean = false): Typeface? {
        val resId = if (bold) {
            com.nothinglauncher.core.design.R.font.geist_mono_bold
        } else {
            com.nothinglauncher.core.design.R.font.geist_mono_regular
        }
        return loadFont(context, resId) ?: Typeface.MONOSPACE
    }

    private fun loadFont(context: Context, resId: Int): Typeface? = try {
        ResourcesCompat.getFont(context, resId)
    } catch (_: Throwable) {
        null
    }

    fun applySelected(view: TextView, weight: Weight = Weight.REGULAR) {
        view.setTag(R.id.nt_font_weight_tag, weight)
        view.setTag(R.id.nt_font_mono_tag, false)
        resolveTypeface(view.context, weight)?.let { view.typeface = it }
    }

    fun applyMono(view: TextView, bold: Boolean = false) {
        view.setTag(R.id.nt_font_mono_tag, true)
        view.setTag(R.id.nt_font_weight_tag, if (bold) Weight.SEMIBOLD else Weight.REGULAR)
        resolveMonoTypeface(view.context, bold)?.let { view.typeface = it }
    }

    /** Infers optical weight from an XML `android:fontFamily` attribute name. */
    fun inferWeightFromResourceName(resName: String?): Weight {
        if (resName.isNullOrBlank()) return Weight.REGULAR
        val lower = resName.lowercase()
        return when {
            lower.contains("semibold") || lower.contains("bold") -> Weight.SEMIBOLD
            lower.contains("medium") -> Weight.MEDIUM
            else -> Weight.REGULAR
        }
    }

    private fun inferWeightFromExisting(view: TextView): Weight {
        (view.getTag(R.id.nt_font_weight_tag) as? Weight)?.let { return it }
        val tf = view.typeface ?: return Weight.REGULAR
        return when {
            tf.isBold -> Weight.SEMIBOLD
            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P && tf.weight >= 600 -> Weight.SEMIBOLD
            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P && tf.weight >= 500 -> Weight.MEDIUM
            else -> Weight.REGULAR
        }
    }

    /** Recursively updates every TextView and [FontAware] Canvas view while preserving weights and mono. */
    fun applyRecursivePreservingWeight(root: View?, family: BootPrefs.FontFamily = BootPrefs.snapshot.fontFamily) {
        if (root == null) return
        if (root is FontAware) {
            root.onFontFamilyChanged(family)
        }
        if (root is TextView) {
            val isMono = root.getTag(R.id.nt_font_mono_tag) as? Boolean ?: false
            val weight = inferWeightFromExisting(root)
            if (isMono) {
                resolveMonoTypeface(root.context, weight == Weight.SEMIBOLD)?.let { root.typeface = it }
            } else {
                root.setTag(R.id.nt_font_weight_tag, weight)
                resolveTypeface(root.context, weight, family)?.let { root.typeface = it }
            }
        }
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                applyRecursivePreservingWeight(root.getChildAt(i), family)
            }
        }
    }

    /**
     * Tags and styles XML-inflated TextViews automatically when a [LayoutInflater.Factory2] hooks
     * inflation so all 43+ XML layouts respect Pixel Lab's live font choice seamlessly.
     */
    fun tagAndApplyFromAttrs(view: View, attrs: AttributeSet?) {
        if (view !is TextView || attrs == null) return
        var fontResId = 0
        for (i in 0 until attrs.attributeCount) {
            val name = attrs.getAttributeName(i)
            if (name == "fontFamily") {
                fontResId = attrs.getAttributeResourceValue(i, 0)
                break
            }
        }
        if (fontResId == 0) {
            applySelected(view, inferWeightFromExisting(view))
            return
        }
        val entryName = try {
            view.resources.getResourceEntryName(fontResId)
        } catch (_: Throwable) {
            null
        }
        if (entryName != null && entryName.contains("mono", ignoreCase = true)) {
            applyMono(view, entryName.contains("bold", ignoreCase = true))
        } else {
            applySelected(view, inferWeightFromResourceName(entryName))
        }
    }

    /** Creates standard text view instances tagged for live FontHelper updates when inflating XML. */
    fun createTaggedTextView(name: String, context: Context, attrs: AttributeSet): View? = when (name) {
        "TextView", "android.widget.TextView" -> TextView(context, attrs).also { tagAndApplyFromAttrs(it, attrs) }
        "Button", "android.widget.Button" -> Button(context, attrs).also { tagAndApplyFromAttrs(it, attrs) }
        "EditText", "android.widget.EditText" -> EditText(context, attrs).also { tagAndApplyFromAttrs(it, attrs) }
        "CheckBox", "android.widget.CheckBox" -> CheckBox(context, attrs).also { tagAndApplyFromAttrs(it, attrs) }
        else -> null
    }
}
