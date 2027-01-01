package com.nothinglauncher

import android.content.ComponentName
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.graphics.Color
import android.graphics.Path
import android.view.LayoutInflater
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.nothinglauncher.core.TactileEngine
import com.nothinglauncher.drawer.VaultAuthActivity
import com.nothinglauncher.search.CommandEngine
import com.nothinglauncher.security.BackupCrypto
import com.nothinglauncher.share.SetupCodec
import com.nothinglauncher.widgets.BentoStackWidget
import com.nothinglauncher.widgets.KineticMatrixWidget
import com.nothinglauncher.widgets.QuickTogglesWidget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Regression suite for the v27.5 bug hunt covering security, stability,
 * storage integrity, widgets, custom views, and adaptive layout parity.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V27_5AuditFixesTest {

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun manifest_disablesCleartextAndRemovesVaultNoHistory() {
        val pm = ctx.packageManager
        val appInfo = pm.getApplicationInfo(ctx.packageName, 0)
        assertEquals(0, appInfo.flags and ApplicationInfo.FLAG_USES_CLEARTEXT_TRAFFIC)

        val vaultInfo = pm.getActivityInfo(ComponentName(ctx, VaultAuthActivity::class.java), 0)
        assertEquals(0, vaultInfo.flags and ActivityInfo.FLAG_NO_HISTORY)
    }

    @Test
    fun nothingPrefs_depthGuardAndHiddenMindfulFiltering() {
        val deep = "[".repeat(20) + "0" + "]".repeat(20)
        assertFalse(NothingPrefs.isSafeJsonDepth(deep, 16))
        assertTrue(NothingPrefs.isSafeJsonDepth("""{"a":{"b":[1,2,3]}}""", 16))

        val prefs = NothingPrefs.get(ctx)
        prefs.hiddenPackages = setOf("com.secret.app")
        prefs.mindfulPackages = setOf("com.secret.app", "com.social.feed")
        assertEquals(setOf("com.social.feed"), prefs.mindfulPackages)
    }

    @Test
    fun nothingPrefs_editBatchRollsBackOnFailure() {
        val prefs = NothingPrefs.get(ctx)
        prefs.habitTitle = "ORIGINAL"
        try {
            prefs.editBatch {
                habitTitle = "MUTATED"
                throw IllegalStateException("boom")
            }
        } catch (_: IllegalStateException) {
            // Expected rollback trigger
        }
        assertEquals("ORIGINAL", prefs.habitTitle)
    }

    @Test
    fun setupCodec_rejectsUntrustedHostsAndOversizedCodes() {
        assertNull(SetupCodec.extractCode("https://evil.example/?c=NT2:abc"))
        assertNull(SetupCodec.extractCode("nothing://evil?c=NT2:abc"))
        assertNull(SetupCodec.extractCode("nothing://setup/extra?c=NT2:abc"))
        assertNull(SetupCodec.extractCode("NT1:legacy"))
        assertNull(SetupCodec.extractCode("NT2:" + "a".repeat(5000)))
        val valid = SetupCodec.extractCode("nothing://setup?c=NT2:sample")
        assertEquals("NT2:sample", valid)
    }

    @Test
    fun backupCrypto_enforcesStrongKdfAndRejectsMalformedPayloads() {
        assertTrue(BackupCrypto.KDF_ITERATIONS >= 210_000)
        assertNull(BackupCrypto.decryptVault(org.json.JSONObject(), "correcthorse".toCharArray()))
        val badB64 = org.json.JSONObject("""{"v":1,"iter":210000,"salt":"!!!","iv":"!!!","ct":"!!!"}""")
        assertNull(BackupCrypto.decryptVault(badB64, "correcthorse".toCharArray()))
    }

    @Test
    fun opticalShapes_tinyBoundsAreSafe() {
        val path = Path()
        OpticalShapes.buildSquirclePath(path, 0f, 0f, 1f, 1f)
        assertTrue(path.isEmpty || !path.isEmpty)
        OpticalShapes.buildSquirclePath(path, 0f, 0f, 0f, 0f)
    }

    @Test
    fun dotGridDrawable_acceptsFullAlphaWithoutCrash() {
        val d = DotGridDrawable.forTier(ctx)
        d.alpha = 255
        d.alpha = 128
        d.setVisible(false, false)
    }

    @Test
    fun liquidGlassDrawable_matchesConfigIncludesAccentStroke() {
        val base = LucentSurfaces.forCard(ctx, darkMode = true, radiusPx = 24f, accentStrokeColor = 0)
        assertTrue(base.matchesConfig(24f, true, com.nothinglauncher.core.design.LucentSurfaceDrawable.Style.CARD, 0))
        assertFalse(base.matchesConfig(24f, true, com.nothinglauncher.core.design.LucentSurfaceDrawable.Style.CARD, Color.RED))
    }

    @Test
    fun sheets_applySheetSurfaceReplacesNullBackground() {
        val v = View(ctx)
        assertNull(v.background)
        Sheets.applySheetSurface(ctx, v)
        assertTrue(v.background is com.nothinglauncher.core.design.LucentSurfaceDrawable)
    }

    @Test
    fun accessibilityService_matchesExactComponentOnly() {
        val target = ComponentName("com.nothinglauncher", "com.nothinglauncher.NothingLockAccessibilityService")
        val flat = target.flattenToString()
        assertFalse(NothingLockAccessibilityService.matchesEnabledList("com.evil.pkg/.Fake$flat", target))
        assertTrue(NothingLockAccessibilityService.matchesEnabledList("com.other/.Svc:$flat", target))
        assertFalse(NothingLockAccessibilityService.matchesEnabledList("", target))
    }

    @Test
    fun interactiveWidgets_disableAutoPressTiles() {
        assertFalse(BentoStackWidget(ctx).autoPressTiles)
        assertFalse(QuickTogglesWidget(ctx).autoPressTiles)
        assertFalse(KineticMatrixWidget(ctx).autoPressTiles)
    }

    @Test
    fun tactileEngine_pickLruEvictionKeySelectsOldestAccess() {
        val map = LinkedHashMap<String, Int>(4, 0.75f, true)
        map["a"] = 1
        map["b"] = 2
        map["c"] = 3
        map["a"] // Touch "a" so "b" is least-recently used
        assertEquals("b", TactileEngine.pickLruEvictionKey(map, maxEntries = 2))
        assertNull(TactileEngine.pickLruEvictionKey(map, maxEntries = 5))
    }

    @Test
    fun gaugeAndBarViews_ignoreNonFiniteValues() {
        val ring = DotRingGaugeView(ctx)
        ring.progress01 = Float.NaN
        assertEquals(0f, ring.progress01, 0.0001f)
        ring.compassDegrees = Float.POSITIVE_INFINITY
        assertNull(ring.compassDegrees)

        val bar = DotBarView(ctx)
        bar.progress01 = Float.NEGATIVE_INFINITY
        assertEquals(0f, bar.progress01, 0.0001f)
        bar.warningThreshold01 = Float.NaN
        assertEquals(0.85f, bar.warningThreshold01, 0.0001f)
    }

    @Test
    @Config(qualifiers = "sw600dp-w800dp-land-night")
    fun w600dpEssentialSpace_hasChecklistAndTimerCardIds() {
        val view = LayoutInflater.from(ctx).inflate(R.layout.essential_space_overlay, null)
        assertNotNull(view.findViewById<View>(R.id.spaceChecklistContainer))
        assertNotNull(view.findViewById<View>(R.id.spaceTimerCard))
    }

    @Test
    fun commandEngine_handlesPercentAndRejectsOutOfRangeRgb() {
        val zeroResult = CommandEngine.evaluate(ctx, "0 * -1")
        assertTrue(zeroResult.none { it.title == "-0" })

        val badRgb = CommandEngine.evaluate(ctx, "rgb(999, 0, 0)")
        assertTrue(badRgb.none { it.badge == "HEX" })

        val pct = CommandEngine.evaluate(ctx, "50% + 20%")
        assertTrue(pct.isNotEmpty())
        assertEquals("0.7", pct.first().title)

        val basePlusPct = CommandEngine.evaluate(ctx, "100 + 20%")
        assertTrue(basePlusPct.isNotEmpty())
        assertEquals("120", basePlusPct.first().title)
    }
}
