package com.nothinglauncher

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import androidx.test.core.app.ApplicationProvider
import com.android.launcher3.BubbleTextView
import com.android.launcher3.allapps.search.AppsSearchContainerLayout
import com.android.launcher3.folder.Folder
import com.android.launcher3.folder.PreviewBackground
import com.android.launcher3.popup.ArrowPopup
import com.android.launcher3.views.ScrimView
import com.nothinglauncher.core.data.BootPrefs
import com.nothinglauncher.core.design.LucentGlassShader
import com.nothinglauncher.drawer.DrawerFolderStore
import com.nothinglauncher.home.BatchEditBar
import com.nothinglauncher.home.FolderCoverStore
import com.nothinglauncher.search.CommandEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V20CustomAospTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        BootPrefs.init(context)
    }

    @Test
    fun folderCoverStore_togglesAndPersistsIds() {
        FolderCoverStore.setCover(context, 42L, false)
        assertFalse(FolderCoverStore.isCover(context, 42L))
        assertTrue(FolderCoverStore.toggle(context, 42L))
        assertTrue(FolderCoverStore.isCover(context, 42L))
        assertTrue(42L in FolderCoverStore.listCoverIds(context))
        assertFalse(FolderCoverStore.toggle(context, 42L))
        assertFalse(FolderCoverStore.isCover(context, 42L))
    }

    @Test
    fun drawerFolderStore_crudAndEncodingRoundTrip() {
        val created = DrawerFolderStore.saveFolder(context, "Work", listOf("com.a", "com.b", "com.a"))
        assertNotNull(created)
        assertEquals(listOf("com.a", "com.b"), created!!.packages)
        val listed = DrawerFolderStore.list(context)
        assertTrue(listed.any { it.id == created.id && it.name == "Work" })
        val encoded = DrawerFolderStore.encode(listed)
        val decoded = DrawerFolderStore.decode(encoded)
        assertEquals(listed, decoded)
        assertTrue(DrawerFolderStore.deleteFolder(context, created.id))
        assertFalse(DrawerFolderStore.list(context).any { it.id == created.id })
    }

    @Test
    fun lucentSnapshotCache_reusesInstanceAndInvalidatesOnBootChange() {
        val s1 = LucentSurfaces.snapshot(context)
        val s2 = LucentSurfaces.snapshot(context)
        assertSame("Unchanged ThemeSnapshot should return cached instance", s1, s2)

        val origFrost = BootPrefs.snapshot.frostLevelPct
        try {
            val nextFrost = if (origFrost == 70) 80 else 70
            BootPrefs.update(context) { it.copy(frostLevelPct = nextFrost) }
            val s3 = LucentSurfaces.snapshot(context)
            assertEquals(nextFrost, s3.frostPct)
        } finally {
            BootPrefs.update(context) { it.copy(frostLevelPct = origFrost) }
        }
    }

    @Test
    fun bootPrefs_noOpUpdateSkipsRevisionBumpAndStaleRevisionGuardWorks() {
        val rev0 = BootPrefs.revision
        BootPrefs.update(context) { it }
        assertEquals("No-op BootPrefs.update must not bump revision", rev0, BootPrefs.revision)

        val origFrost = BootPrefs.snapshot.frostLevelPct
        try {
            BootPrefs.update(context) { it.copy(frostLevelPct = if (origFrost == 65) 75 else 65) }
            val rev1 = BootPrefs.revision
            assertTrue(rev1 > rev0)
            BootPrefs.updateIfRevisionMatches(context, rev0) { it.copy(frostLevelPct = 10) }
            assertEquals("Stale revision hydration must not overwrite newer user edit", rev1, BootPrefs.revision)
        } finally {
            BootPrefs.update(context) { it.copy(frostLevelPct = origFrost) }
        }
    }

    @Test
    fun baseAospV2Seams_arePresentAndSafe() {
        assertNotNull(LucentGlassShader.grainShader())
        assertTrue(BubbleTextView.sThemeAllDisplays)
        assertTrue(Folder.sUseCustomTypography)
        assertTrue(ArrowPopup.sUseUnifiedGlassCard)
        assertNotNull(AppsSearchContainerLayout::class.java.getMethod("getSearchBarController"))
        assertNotNull(PreviewBackground::class.java.getMethod("getScale"))

        // ScrimView must no longer throw IllegalStateException on non-ColorDrawable backgrounds.
        val scrim = ScrimView(context, null)
        scrim.background = GradientDrawable().apply { setColor(Color.BLACK) }
        val bgField = ScrimView::class.java.getDeclaredField("mBackgroundColor").apply { isAccessible = true }
        val isDarkMethod = ScrimView::class.java.getDeclaredMethod("isScrimDark").apply { isAccessible = true }
        bgField.setInt(scrim, Color.BLACK)
        assertTrue(isDarkMethod.invoke(scrim) as Boolean)
        bgField.setInt(scrim, Color.WHITE)
        assertFalse(isDarkMethod.invoke(scrim) as Boolean)
    }

    @Test
    fun batchEditBar_syncsCountVisibility() {
        val bar = BatchEditBar(context, {}, {}, {}, {})
        assertEquals(android.view.View.GONE, bar.visibility)
        bar.syncCount(3)
        assertEquals(android.view.View.VISIBLE, bar.visibility)
        bar.syncCount(0)
        assertEquals(android.view.View.GONE, bar.visibility)
    }

    @Test
    fun commandEngine_capsOversizedMathExpression() {
        val huge = "1+".repeat(100) + "1"
        assertNull(CommandEngine.evaluateInstant(context, huge).firstOrNull { it.kind == CommandEngine.Kind.ANSWER })
    }
}
