package com.nothinglauncher

import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.android.launcher3.widget.WidgetSections
import com.nothinglauncher.core.data.NothingDatabase
import com.nothinglauncher.feature.space.CollectorStore
import com.nothinglauncher.widgets.AwayTimeWidget
import com.nothinglauncher.widgets.BatteryCalendarWidget
import com.nothinglauncher.widgets.BentoStackWidget
import com.nothinglauncher.widgets.ClockWidget
import com.nothinglauncher.widgets.CollectorWidget
import com.nothinglauncher.widgets.CompanionWidget
import com.nothinglauncher.widgets.CompassStepWidget
import com.nothinglauncher.widgets.DeskBriefingWidget
import com.nothinglauncher.widgets.EssentialNoteWidget
import com.nothinglauncher.widgets.FocusTimerWidget
import com.nothinglauncher.widgets.HabitMatrixWidget
import com.nothinglauncher.widgets.IntentionWidget
import com.nothinglauncher.widgets.KineticMatrixWidget
import com.nothinglauncher.widgets.MediaWidget
import com.nothinglauncher.widgets.NothingWidget
import com.nothinglauncher.widgets.QuickTile1x1Widget
import com.nothinglauncher.widgets.QuickTogglesWidget
import com.nothinglauncher.widgets.SmartFolderWidget
import com.nothinglauncher.widgets.VitalsWidget
import com.nothinglauncher.widgets.WeatherWidget
import com.nothinglauncher.widgets.YearDotsWidget
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V1WidgetsAndCollectorTest {

    private lateinit var context: Context
    private lateinit var prefs: NothingPrefs

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        prefs = NothingPrefs.get(context)
    }

    @Test
    fun widgetRegistryPreserves20AppendOnlyEntriesAndHides7LegacyWidgetsFromPicker() {
        val registry = context.resources.getStringArray(R.array.custom_widget_providers)
        assertEquals(20, registry.size)
        assertEquals("com.nothinglauncher.widgets.CompanionWidget", registry[15])

        val widgets: List<NothingWidget> = registry.map { className ->
            Class.forName(className)
                .getDeclaredConstructor(Context::class.java)
                .newInstance(context) as NothingWidget
        }
        val visible = widgets.filter { !it.hiddenFromPicker }
        val hidden = widgets.filter { it.hiddenFromPicker }
        assertEquals("Expected 13 flagship visible widgets", 13, visible.size)
        assertEquals("Expected 7 hidden legacy widgets", 7, hidden.size)

        val expectedHidden = setOf(
            CompassStepWidget::class.java.name,
            DeskBriefingWidget::class.java.name,
            CompanionWidget::class.java.name,
            IntentionWidget::class.java.name,
            AwayTimeWidget::class.java.name,
            CollectorWidget::class.java.name,
            QuickTile1x1Widget::class.java.name
        )
        assertEquals(expectedHidden, hidden.map { it.javaClass.name }.toSet())

        // Verify WIDGET_FEATURE_HIDE_FROM_PICKER is set for legacy widgets and cleared for flagships.
        hidden.forEach { w ->
            val info = AppWidgetProviderInfo()
            w.updateWidgetInfo(info, context)
            assertTrue(
                "${w.javaClass.simpleName} must set WIDGET_FEATURE_HIDE_FROM_PICKER",
                (info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_HIDE_FROM_PICKER) != 0
            )
        }
        visible.forEach { w ->
            val info = AppWidgetProviderInfo()
            w.updateWidgetInfo(info, context)
            assertEquals(
                "${w.javaClass.simpleName} must remain visible in picker",
                0,
                info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_HIDE_FROM_PICKER
            )
        }

        // Verify AccentTheme.WIDGET_SURFACE_KEYS covers all 13 flagship keys.
        val surfaceKeys = AccentTheme.WIDGET_SURFACE_KEYS.map { it.first }.toSet()
        listOf(
            "clock", "weather", "media", "toggles", "timer", "note", "habit",
            "folder", "bento_stack", "battery", "vitals", "year_dots", "kinetic"
        ).forEach { key ->
            assertTrue("Missing surface key: $key", key in surfaceKeys)
        }
    }

    @Test
    fun widgetSectionsGroups9EssentialsAnd4Extras() {
        val sections = WidgetSections.getWidgetSections(context)
        assertNotNull(sections.get(10))
        assertNotNull(sections.get(11))
        assertEquals("Essentials", context.getString(sections.get(10).mSectionTitle))
        assertEquals("Extras", context.getString(sections.get(11).mSectionTitle))

        val map = WidgetSections.getWidgetsToCategory(context)
        val essentials = map.filterValues { it.contains(10) }
        val extras = map.filterValues { it.contains(11) }
        assertEquals(9, essentials.size)
        assertEquals(4, extras.size)
    }

    @Test
    fun smartFolderPrefsIsolateMultipleWidgetInstances() {
        prefs.quickFolderTitle = "GLOBAL"
        prefs.quickFolderApps = listOf("com.global/.Main")

        prefs.setQuickFolderTitleFor(101, "WORK")
        prefs.setQuickFolderAppsFor(101, listOf("com.work/.A", "com.work/.B"))
        prefs.setQuickFolderTitleFor(202, "MEDIA")
        prefs.setQuickFolderAppsFor(202, listOf("com.media/.Player"))

        assertEquals("WORK", prefs.quickFolderTitleFor(101))
        assertEquals(listOf("com.work/.A", "com.work/.B"), prefs.quickFolderAppsFor(101))
        assertEquals("MEDIA", prefs.quickFolderTitleFor(202))
        assertEquals(listOf("com.media/.Player"), prefs.quickFolderAppsFor(202))
        // Unconfigured instance falls back to legacy global defaults cleanly.
        assertEquals("GLOBAL", prefs.quickFolderTitleFor(303))
        assertEquals(listOf("com.global/.Main"), prefs.quickFolderAppsFor(303))
    }

    @Test
    fun widgetSubModesPersistInNothingPrefs() {
        prefs.weatherDetailMode = 2
        assertEquals(2, prefs.weatherDetailMode)
        prefs.weatherDetailMode = 9
        assertEquals(2, prefs.weatherDetailMode)

        prefs.vitalsMode = 3
        assertEquals(3, prefs.vitalsMode)

        prefs.yearDotsShowRemaining = true
        assertTrue(prefs.yearDotsShowRemaining)
        prefs.yearDotsShowRemaining = false
        assertFalse(prefs.yearDotsShowRemaining)
    }

    @Test
    fun collectorStoreCrudSupportsImportRenameReorderAndDelete() {
        runBlocking {
        val db = NothingDatabase.get(context)
        val tmp = File(context.cacheDir, "test_sticker.png")
        val src = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply {
            eraseColor(0xFFC41926.toInt())
        }
        FileOutputStream(tmp).use { src.compress(Bitmap.CompressFormat.PNG, 95, it) }
        src.recycle()

        val first = CollectorStore.importFromUri(context, Uri.fromFile(tmp), "One")
        val second = CollectorStore.importFromUri(context, Uri.fromFile(tmp), "Two")
        assertNotNull(first)
        assertNotNull(second)

        CollectorStore.renameItem(context, first!!.id, "Signal")
        CollectorStore.reorderItems(context, listOf(second!!.id, first.id))

        val listed = CollectorStore.listItems(context)
        assertEquals(2, listed.size)
        assertEquals(second.id, listed[0].id)
        assertEquals("Signal", listed[1].label)

        CollectorStore.removeItem(context, first)
        CollectorStore.removeItem(context, second)
        assertEquals(0, db.collectorDao().getAll().size)
        tmp.delete()
        }
    }
}
