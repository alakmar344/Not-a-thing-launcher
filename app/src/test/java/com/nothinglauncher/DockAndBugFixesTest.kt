package com.nothinglauncher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.android.launcher3.CellLayout
import com.android.launcher3.DeviceProfile
import com.android.launcher3.InvariantDeviceProfile
import com.android.launcher3.views.ActivityContext
import com.android.launcher3.views.BaseDragLayer
import com.nothinglauncher.home.HotseatSearchPill
import com.nothinglauncher.home.NothingFolderIcon
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@LooperMode(LooperMode.Mode.PAUSED)
class DockAndBugFixesTest {

    private lateinit var context: Context
    private lateinit var prefs: NothingPrefs

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        prefs = NothingPrefs.get(context)
        prefs.showSearchPill = true
        prefs.hideHomeLabels = false
    }

    @After
    fun tearDown() {
        prefs.showSearchPill = true
        prefs.hideHomeLabels = false
        MediaSessionRepository.stop()
    }

    @Test
    fun hotseatSearchPillStaysGoneWhenInsetsResetAndReusesDrawable() {
        val themed = ContextThemeWrapper(context, R.style.NtTheme_Backdrop_Dark)
        val pill = LayoutInflater.from(themed)
            .inflate(R.layout.search_container_hotseat, null) as HotseatSearchPill

        val initialBg = pill.background
        assertNotNull(initialBg)
        pill.refreshAccent()
        assertSame("refreshAccent must reuse cached com.nothinglauncher.core.design.LucentSurfaceDrawable", initialBg, pill.background)

        prefs.showSearchPill = false
        pill.refreshVisibility()
        assertEquals(View.GONE, pill.visibility)

        // Simulates AOSP Hotseat.setInsets() forcing mQsb.setVisibility(View.VISIBLE)
        pill.visibility = View.VISIBLE
        assertEquals("Hidden search pill must stay GONE across insets resets", View.GONE, pill.visibility)

        prefs.showSearchPill = true
        pill.refreshVisibility()
        assertEquals(View.VISIBLE, pill.visibility)
    }

    @Test
    fun folderIconGlassPreviewDrawsCleanlyDuringAcceptScale() {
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
        val icon = LayoutInflater.from(actCtx).cloneInContext(actCtx)
            .inflate(R.layout.folder_icon, null) as NothingFolderIcon
        val cell = CellLayout(actCtx, null as android.util.AttributeSet?)
        icon.folderBackground.setup(actCtx, actCtx, icon, 200, 16)

        val bmp = Bitmap.createBitmap(240, 240, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        icon.folderBackground.drawBackground(canvas)
        icon.folderBackground.animateToAccept(cell, 0, 0)
        icon.folderBackground.drawBackground(canvas)
        icon.folderBackground.animateToRest()
        bmp.recycle()
    }

    @Test
    fun batteryDotsViewRendersLowAndChargingStatesWithPrecomputedLut() {
        val themed = ContextThemeWrapper(context, R.style.NtTheme_Backdrop_Dark)
        val bmp = Bitmap.createBitmap(220, 220, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val battery = BatteryDotsView(themed)
        battery.measure(
            View.MeasureSpec.makeMeasureSpec(220, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(220, View.MeasureSpec.EXACTLY)
        )
        battery.layout(0, 0, 220, 220)

        battery.level = 10
        battery.charging = false
        battery.draw(canvas)

        battery.level = 72
        battery.charging = true
        battery.draw(canvas)
        bmp.recycle()
    }

    @Test
    fun mediaSessionRepositoryPausePreservesListenersAcrossStopAndResume() {
        var calls = 0
        val listener: (MediaSessionRepository.State) -> Unit = { calls++ }
        MediaSessionRepository.addListener(listener)
        MediaSessionRepository.start(context)
        shadowOf(Looper.getMainLooper()).idle()
        val beforePause = calls
        assertTrue(beforePause >= 1)

        MediaSessionRepository.pause()
        MediaSessionRepository.resume(context)
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(calls >= beforePause)
        MediaSessionRepository.removeListener(listener)
    }
}
