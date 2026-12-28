package com.nothinglauncher

import android.content.Context
import android.graphics.Color
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.test.core.app.ApplicationProvider
import com.nothinglauncher.search.CommandEngine
import com.nothinglauncher.share.QrMatrixEncoder
import com.nothinglauncher.widgets.HabitMatrixWidget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.math.pow

/**
 * Regression tests for v29.0 security, privacy, reliability, accessibility, and design-system polish.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class V29_0CraftSecurityTest {

    private fun relativeLuminance(color: Int): Double {
        fun channel(v: Int): Double {
            val s = v / 255.0
            return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(Color.red(color)) +
            0.7152 * channel(Color.green(color)) +
            0.0722 * channel(Color.blue(color))
    }

    private fun contrastRatio(fg: Int, bg: Int): Double {
        val l1 = relativeLuminance(fg)
        val l2 = relativeLuminance(bg)
        return (maxOf(l1, l2) + 0.05) / (minOf(l1, l2) + 0.05)
    }

    @Test
    fun lightModeTokensAndAccents_meetWcagAaContrast() {
        val lightBg = 0xFFF4F3EE.toInt()
        val lightSurface = 0xFFFFFFFF.toInt()
        val lightTextTertiary = 0xFF5E6472.toInt()
        val lightRed = 0xFFA84742.toInt()
        val lightAmber = 0xFF945E21.toInt()
        val lightPhosphor = 0xFF336F50.toInt()
        val lightMono = 0xFF5A606E.toInt()

        assertTrue("Light text_tertiary >= 4.5 on Warm Paper", contrastRatio(lightTextTertiary, lightBg) >= 4.5)
        assertTrue("Light nothing_red >= 4.5 on Warm Paper", contrastRatio(lightRed, lightBg) >= 4.5)
        assertTrue("Light amber >= 4.5 on white surface", contrastRatio(lightAmber, lightSurface) >= 4.5)
        assertTrue("Light phosphor >= 4.5 on white surface", contrastRatio(lightPhosphor, lightSurface) >= 4.5)
        assertTrue("Light mono >= 4.5 on white surface", contrastRatio(lightMono, lightSurface) >= 4.5)

        val darkRaised = 0xFF1C2028.toInt()
        val darkTextTertiary = 0xFF8991A1.toInt()
        assertTrue("Dark text_tertiary >= 4.5 on surface_raised", contrastRatio(darkTextTertiary, darkRaised) >= 4.5)
    }

    @Test
    fun digestStrings_arePopulatedAndReadable() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        assertTrue(ctx.getString(R.string.nt_digest_empty).isNotBlank())
        assertTrue(ctx.getString(R.string.nt_digest_grant_sub).isNotBlank())
        assertTrue(ctx.getString(R.string.nt_memo_delete_cd).isNotBlank())
        assertTrue(ctx.getString(R.string.nt_cluster_open_cd, "Utilities", 12).contains("12"))
    }

    @Test
    fun habitMatrixWidget_toggleIsNotClippedTo26dpSquare() {
        val f = File("src/main/res/layout/widget_habit_matrix.xml").takeIf { it.exists() }
            ?: File("app/src/main/res/layout/widget_habit_matrix.xml")
        val xml = f.readText()
        assertTrue("habitToggle must wrap content width", xml.contains("android:layout_width=\"wrap_content\""))
        assertFalse("habitToggle must not stay fixed at 26dp width", xml.contains("android:layout_width=\"26dp\""))
    }

    @Test
    fun smartClustersRebuild_callsUpdateAdapterItemsBeforeReading() {
        val f = File("src/main/java/com/nothinglauncher/drawer/NothingAllAppsContainerView.kt").takeIf { it.exists() }
            ?: File("app/src/main/java/com/nothinglauncher/drawer/NothingAllAppsContainerView.kt")
        val src = f.readText()
        val fnIdx = src.indexOf("private fun applySmartClustersToList(")
        assertTrue(fnIdx > 0)
        val snippet = src.substring(fnIdx, (fnIdx + 600).coerceAtMost(src.length))
        assertTrue("Smart Clusters forceRebuild must refresh adapterItems from mApps", snippet.contains("list.updateAdapterItems()"))
    }

    @Test
    fun mindfulPausePicker_filtersHiddenPackagesAndTracksDialogs() {
        val f = File("src/main/java/com/nothinglauncher/mindful/MindfulPauseManager.kt").takeIf { it.exists() }
            ?: File("app/src/main/java/com/nothinglauncher/mindful/MindfulPauseManager.kt")
        val src = f.readText()
        assertTrue(src.contains("hiddenSnapshot = prefs.hiddenPackages"))
        assertTrue(src.contains("pkg in hiddenSnapshot"))
        assertTrue(src.contains("trackDialog(dialog)"))
    }

    @Test
    fun smartFolderWidget_routesLaunchesThroughMindfulPause() {
        val f = File("src/main/java/com/nothinglauncher/widgets/SmartFolderWidget.kt").takeIf { it.exists() }
            ?: File("app/src/main/java/com/nothinglauncher/widgets/SmartFolderWidget.kt")
        val src = f.readText()
        assertTrue(src.contains("LauncherBridge.maybeInterceptLaunch(ctx, cn.packageName, proceed)"))
    }

    @Test
    fun commandEngine_noteCommandCapsLength() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = NothingPrefs.get(ctx)
        val longText = "a".repeat(2500)
        val cmd = CommandEngine.evaluate(ctx, "note $longText").firstOrNull { it.badge == "NOTE" }
        assertTrue("Expected NOTE command result", cmd != null)
        cmd!!.action(ctx)
        assertEquals(2000, prefs.essentialNote.length)
    }

    @Test
    fun backupImport_validatesComponentPackagesAndStripsStaleHiddenOverrides() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = NothingPrefs.get(ctx)
        val json = """
            {
              "version": 2,
              "hiddenPackages": ["com.secret.app"],
              "maxAppComponent": "../evil/MainActivity",
              "quickFolderApps": ["bad pkg/Act", "com.ok.app/.Main", "com.secret.app/.Hidden"]
            }
        """.trimIndent()
        val status = prefs.importBackup(json, allowLegacyPlaintextVault = true)
        assertEquals(NothingPrefs.ImportStatus.SUCCESS, status)
        assertEquals("", prefs.maxAppComponent)
        assertEquals(listOf("com.ok.app/.Main"), prefs.quickFolderApps)
    }

    @Test
    fun qrMatrixEncoder_usesIso4ModuleQuietZoneAndCachesBitBuffer() {
        val f = File("src/main/java/com/nothinglauncher/share/QrMatrixEncoder.kt").takeIf { it.exists() }
            ?: File("app/src/main/java/com/nothinglauncher/share/QrMatrixEncoder.kt")
        val src = f.readText()
        assertTrue("QR quiet zone must be 4 modules per ISO 18004", src.contains("val quiet = 4"))
        assertTrue("BitBuffer must cache out.toByteArray()", src.contains("cachedBytes"))
        val matrix = QrMatrixEncoder.encode("NT2:hello-v29")
        assertTrue(matrix.size >= 21)
    }

    @Test
    fun accessibilitySemantics_onSwatchesAndWidgetControls() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val strip = LinearLayout(ctx)
        AccentTheme.populateSwatchStrip(ctx, strip) {}
        assertTrue(strip.childCount >= 5)
        val firstHit = strip.getChildAt(0)
        assertTrue(ViewCompat.hasAccessibilityDelegate(firstHit))

        val sw = NothingSwitch(ctx)
        sw.layoutDirection = View.LAYOUT_DIRECTION_RTL
        sw.setChecked(true, animate = false, notify = false)
        assertTrue(sw.isChecked)

        // Verify HabitMatrixWidget exposes safe dismissActive()
        HabitMatrixWidget.dismissActive()

        val w600Desk = File("src/main/res/layout-w600dp/activity_desk_hud.xml").takeIf { it.exists() }
            ?: File("app/src/main/res/layout-w600dp/activity_desk_hud.xml")
        val deskXml = w600Desk.readText()
        assertTrue(deskXml.contains("android:contentDescription=\"@string/timer_ring_cd\""))
        assertTrue(deskXml.contains("android:contentDescription=\"@string/media_prev_cd\""))
        assertTrue(deskXml.contains("android:contentDescription=\"@string/media_next_cd\""))

        val widgetMedia = File("src/main/res/layout/widget_media_player.xml").takeIf { it.exists() }
            ?: File("app/src/main/res/layout/widget_media_player.xml")
        val mediaXml = widgetMedia.readText()
        assertTrue(mediaXml.contains("android:contentDescription=\"@string/media_prev_cd\""))
        assertTrue(mediaXml.contains("android:contentDescription=\"@string/media_next_cd\""))
    }
}
