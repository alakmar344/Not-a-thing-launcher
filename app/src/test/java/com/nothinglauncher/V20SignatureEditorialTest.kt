package com.nothinglauncher

import android.appwidget.AppWidgetHostView
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.GradientDrawable
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import androidx.test.core.app.ApplicationProvider
import com.android.launcher3.DeviceProfile
import com.android.launcher3.InvariantDeviceProfile
import com.android.launcher3.views.ActivityContext
import com.android.launcher3.views.BaseDragLayer
import com.nothinglauncher.home.NothingFolderIcon
import com.nothinglauncher.settings.NothingSettingsActivity
import com.nothinglauncher.widgets.BatteryCalendarWidget
import com.nothinglauncher.widgets.MediaWidget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V20SignatureEditorialTest {

    private lateinit var context: Context
    private lateinit var prefs: NothingPrefs

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        prefs = NothingPrefs.get(context)
        prefs.clearAllWidgetSurfaces()
    }

    @Test
    fun plusJakartaFontsLoadAndSettingsDropsFillerAndDiagnostics() {
        assertNotNull(ResourcesCompat.getFont(context, R.font.plus_jakarta_light))
        assertNotNull(ResourcesCompat.getFont(context, R.font.plus_jakarta_semibold))
        assertNotNull(ResourcesCompat.getFont(context, R.font.plus_jakarta_bold))

        val activity = Robolectric.buildActivity(NothingSettingsActivity::class.java).setup().get()
        val title = activity.findViewById<TextView>(R.id.settingsTitle)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.settingsSubtitle).visibility)
        assertEquals("Launcher Settings", title.text.toString())

        val collected = mutableListOf<String>()
        fun walk(v: View) {
            if (v is TextView && v.visibility == View.VISIBLE && v.text.isNotBlank()) {
                collected += v.text.toString()
            }
            if (v is android.view.ViewGroup) {
                for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
        }
        walk(activity.findViewById(R.id.settingsList))
        assertFalse(collected.any { it.contains("GB RAM") || it.contains("Visual quality") })
        assertFalse(collected.any { it == "Not a Thing 19" })
    }

    @Test
    fun bgTileLightStaysBrightIvoryInNightModeFixingAlabasterPreviewCard() {
        val nightThemed = ContextThemeWrapper(context, R.style.NtTheme_Backdrop_Dark)
        val sheet = LayoutInflater.from(nightThemed).inflate(R.layout.sheet_customize, null)
        val paperCard = sheet.findViewById<View>(R.id.themeCardPaper)
        val gd = paperCard.background as? GradientDrawable
        assertNotNull("bg_tile_light must resolve as crisp GradientDrawable", gd)
        val fill = gd?.color?.defaultColor ?: 0
        assertNotEquals(nightThemed.getColor(R.color.surface_frosted), fill)
        assertTrue(android.graphics.Color.luminance(fill) > 0.8f)
    }

    @Test
    fun folderIconLayoutResolvesToNothingFolderIcon() {
        val listeners = mutableListOf<DeviceProfile.OnDeviceProfileChangeListener>()
        val actCtx = object : ContextThemeWrapper(context, R.style.NtTheme_Backdrop_Dark), ActivityContext {
            private val dp by lazy { InvariantDeviceProfile.INSTANCE.get(this).getDeviceProfile(this) }
            private val lifecycleRegistry by lazy { androidx.lifecycle.LifecycleRegistry(this) }
            private val savedStateController by lazy { androidx.savedstate.SavedStateRegistryController.create(this) }
            private val cleanupSet by lazy { com.android.launcher3.util.WeakCleanupSet(this) }
            private val cache by lazy { com.android.launcher3.util.ViewCache() }
            private val component by lazy {
                com.android.launcher3.dagger.LauncherComponentProvider.get(this)
                    .activityContextComponentBuilder
                    .activityContext(this)
                    .setAllAppsPreloaded(false)
                    .build() as com.android.launcher3.dagger.ActivityContextComponent
            }
            override fun getDragLayer(): BaseDragLayer<*> = throw UnsupportedOperationException()
            override fun getDeviceProfile(): DeviceProfile = dp
            override fun getOnDeviceProfileChangeListeners(): MutableList<DeviceProfile.OnDeviceProfileChangeListener> = listeners
            override fun getActivityComponent(): com.android.launcher3.dagger.ActivityContextComponent = component
            override fun getViewCache(): com.android.launcher3.util.ViewCache = cache
            override fun getOwnerCleanupSet(): com.android.launcher3.util.WeakCleanupSet = cleanupSet
            override val savedStateRegistry: androidx.savedstate.SavedStateRegistry get() = savedStateController.savedStateRegistry
            override val lifecycle: androidx.lifecycle.Lifecycle get() = lifecycleRegistry
        }
        val inflated = LayoutInflater.from(actCtx).cloneInContext(actCtx).inflate(R.layout.folder_icon, null)
        assertTrue(inflated is NothingFolderIcon)
    }

    @Test
    fun mediaWidgetRendersIdleVinylCoverAndWeatherDrawsCleanLightTemp() {
        val themed = ContextThemeWrapper(context, R.style.NtTheme_Backdrop_Dark)
        MediaSessionRepository.stop()
        val mediaRoot = MediaWidget(themed).createView(AppWidgetHostView(themed))
        val cover = mediaRoot.findViewById<ImageView>(R.id.mediaCoverArt)
        assertEquals(View.VISIBLE, cover.visibility)
        assertNotNull(cover.drawable)

        val weather = WeatherDotsView(themed).apply {
            bind(
                WeatherRepository.Weather(
                    city = "London",
                    temperature = 21,
                    condition = "Clear",
                    high = 24,
                    low = 14,
                    isDay = true,
                    updatedAt = 0L,
                    hourlyTemps = listOf(18, 20, 22, 24, 21, 17),
                    hourlyRainProbs = listOf(0, 10, 40, 20, 5, 0),
                    windKmh = 12
                )
            )
        }
        weather.measure(View.MeasureSpec.makeMeasureSpec(640, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(280, View.MeasureSpec.EXACTLY))
        weather.layout(0, 0, 640, 280)
        weather.draw(Canvas(Bitmap.createBitmap(640, 280, Bitmap.Config.ARGB_8888)))
    }

    @Test
    fun todaySpaceAndCalendarPurgeDotRedPrefixesAndDesktopVitalsBloat() {
        val themed = ContextThemeWrapper(context, R.style.NtTheme_Backdrop_Dark)
        val today = LayoutInflater.from(themed).inflate(R.layout.essential_space_overlay, null)
        assertEquals(View.GONE, today.findViewById<View>(R.id.essentialBriefingDot).visibility)
        assertEquals(View.GONE, today.findViewById<View>(R.id.spaceVitalsCard).visibility)

        val batCal = BatteryCalendarWidget(themed).createView(AppWidgetHostView(themed))
        assertEquals(View.GONE, batCal.findViewById<View>(R.id.calDot).visibility)
        assertNotNull(batCal.findViewById<DotMatrixView>(R.id.calDay))
    }
}
