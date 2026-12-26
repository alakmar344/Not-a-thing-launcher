package com.nothinglauncher

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.ColorDrawable
import androidx.test.core.app.ApplicationProvider
import com.android.launcher3.dagger.LauncherComponentProvider
import com.android.launcher3.graphics.NothingIconThemeBridge
import com.android.launcher3.graphics.NothingIconThemeController
import com.android.launcher3.graphics.NothingIconThemeFactory
import com.android.launcher3.graphics.RenderedThemedBitmap
import com.android.launcher3.graphics.ThemeManager
import com.android.launcher3.icons.BaseIconFactory
import com.android.launcher3.icons.BitmapInfo
import com.android.launcher3.icons.IconShape
import com.android.launcher3.icons.SourceHint
import com.android.launcher3.icons.ThemedBitmap
import com.android.launcher3.icons.cache.LauncherActivityCachingLogic
import com.android.launcher3.util.ComponentKey
import com.nothinglauncher.icons.NothingIconLogic
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V27IconThemeFactoryTest {

    private lateinit var context: Context
    private lateinit var prefs: NothingPrefs

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        prefs = NothingPrefs.get(context)
        NothingIconLogic.registerThemeBridge()
    }

    @After
    fun tearDown() {
        NothingIconLogic.registerThemeBridge()
    }

    @Test
    fun daggerBindsNothingIconThemeFactoryInThemeManager() {
        val themePref = LauncherComponentProvider.get(context).themePreference
        val target = NothingIconLogic.currentThemeValue(context)
        assertEquals(NothingIconThemeBridge.FACTORY_ID, target.factoryId)
        themePref.setValue(target)

        val controller = ThemeManager.INSTANCE.get(context).themeController
        assertNotNull("Expected Dagger-bound NothingIconThemeController", controller)
        assertTrue(controller is NothingIconThemeController)
        assertEquals(target.themeId, controller?.themeID)
    }

    @Test
    fun currentThemeValueEncodesStyleShapeAndIconPack() {
        prefs.iconStyle = NothingPrefs.IconStyle.MONO
        prefs.iconShape = NothingPrefs.IconShape.SQUIRCLE
        prefs.iconPackPackage = ""
        val monoSquircle = NothingIconLogic.currentThemeValue(context)

        prefs.iconStyle = NothingPrefs.IconStyle.GLASS
        val glassSquircle = NothingIconLogic.currentThemeValue(context)

        prefs.iconShape = NothingPrefs.IconShape.CIRCLE
        val glassCircle = NothingIconLogic.currentThemeValue(context)

        prefs.iconPackPackage = "com.example.iconpack"
        val withPack = NothingIconLogic.currentThemeValue(context)

        assertNotEquals(monoSquircle.themeId, glassSquircle.themeId)
        assertNotEquals(glassSquircle.themeId, glassCircle.themeId)
        assertNotEquals(glassCircle.themeId, withPack.themeId)
        assertTrue(glassSquircle.themeId.startsWith("v2-glass-squircle-"))
    }

    @Test
    fun controllerCreatesSerializesAndDecodesThemedBitmap() {
        prefs.iconStyle = NothingPrefs.IconStyle.DOTS
        val factory = BaseIconFactory(context, 480, 64)
        val adaptive = AdaptiveIconDrawable(ColorDrawable(Color.DKGRAY), ColorDrawable(Color.WHITE))
        val info = BitmapInfo(Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888), Color.BLUE, defaultIconShape = IconShape.EMPTY)
        val hint = SourceHint(
            ComponentKey(ComponentName("com.example.app", "com.example.app.Main"), android.os.Process.myUserHandle()),
            LauncherActivityCachingLogic,
        )
        val controller = NothingIconThemeFactory(context).createController("dots-squircle-dark")!!
        val themed = controller.createThemedBitmap(adaptive, info, factory, hint)
        assertTrue("Expected RenderedThemedBitmap", themed is RenderedThemedBitmap)

        val bytes = themed.serialize()
        assertTrue("Expected non-empty PNG payload", bytes.isNotEmpty())

        val decoded = controller.decode(bytes, info, factory, hint)
        assertTrue("Expected decoded RenderedThemedBitmap", decoded is RenderedThemedBitmap)
    }

    @Test
    fun controllerFailsClosedWhenDelegateThrows() {
        NothingIconThemeBridge.register(object : NothingIconThemeBridge.IconRendererDelegate {
            override fun renderIconBitmap(
                context: Context,
                icon: AdaptiveIconDrawable,
                info: BitmapInfo,
                factory: BaseIconFactory,
                sourceHint: SourceHint?,
                themeId: String,
            ): Bitmap {
                throw IllegalStateException("Simulated broken icon pack")
            }
        })
        val factory = BaseIconFactory(context, 480, 64)
        val adaptive = AdaptiveIconDrawable(ColorDrawable(Color.DKGRAY), ColorDrawable(Color.WHITE))
        val info = BitmapInfo(Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888), Color.BLUE, defaultIconShape = IconShape.EMPTY)
        val controller = NothingIconThemeFactory(context).createController("mono-squircle-dark")!!
        val themed = controller.createThemedBitmap(adaptive, info, factory, null)
        assertSame(ThemedBitmap.NOT_SUPPORTED, themed)
    }
}
