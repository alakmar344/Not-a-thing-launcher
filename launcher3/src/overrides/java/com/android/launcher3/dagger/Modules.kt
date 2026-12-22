/*
 * Copyright (C) 2025 The Android Open Source Project
 * Modifications copyright (C) 2026 Not a Thing Launcher contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.launcher3.dagger

import android.content.Context
import com.android.launcher3.dragndrop.SystemDragController
import com.android.launcher3.dragndrop.SystemDragControllerStub
import com.android.launcher3.graphics.NothingIconThemeBridge
import com.android.launcher3.graphics.NothingIconThemeFactory
import com.android.launcher3.graphics.ThemeManager.Companion.ICON_FACTORY_DAGGER_KEY
import com.android.launcher3.graphics.theme.IconThemeFactory
import com.android.launcher3.homescreenfiles.HomeScreenFilesNoOpProvider
import com.android.launcher3.homescreenfiles.HomeScreenFilesProvider
import com.android.launcher3.uioverrides.plugins.NothingPluginManagerWrapper
import com.android.launcher3.util.PluginManagerWrapper
import com.android.launcher3.util.window.RefreshRateTracker
import com.android.launcher3.util.window.RefreshRateTracker.RefreshRateTrackerImpl
import com.android.launcher3.widget.LauncherWidgetHolder.WidgetHolderFactory
import com.android.launcher3.widget.LauncherWidgetHolder.WidgetHolderFactoryImpl
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.multibindings.IntoMap
import dagger.multibindings.StringKey
import javax.inject.Named

private object Modules {}

@Module abstract class WindowManagerProxyModule {}

@Module abstract class ActivityContextModule {}

@Module abstract class ApiWrapperModule {}

@Module
abstract class WidgetModule {
    @Binds
    abstract fun bindWidgetHolderFactory(factor: WidgetHolderFactoryImpl): WidgetHolderFactory
}

@Module
abstract class PluginManagerWrapperModule {
    @Binds
    abstract fun bindPluginManagerWrapper(impl: NothingPluginManagerWrapper): PluginManagerWrapper
}

@Module
abstract class StaticObjectModule {
    @Binds abstract fun bindRefreshRateTracker(tracker: RefreshRateTrackerImpl): RefreshRateTracker
}

@Module
object SystemDragModule {
    @Provides
    @LauncherAppSingleton
    fun provideSystemDragController(): SystemDragController = SystemDragControllerStub()
}

// Module containing bindings for the final derivative app
@Module
abstract class AppModule {
    companion object {
        @Provides
        @IntoMap
        @StringKey(NothingIconThemeBridge.FACTORY_ID)
        @Named(ICON_FACTORY_DAGGER_KEY)
        @JvmStatic
        fun nothingIconFactory(@ApplicationContext context: Context): IconThemeFactory =
            NothingIconThemeFactory(context)
    }
}

// Module containing bindings of [ActivityContext] for the final derivative app
@Module abstract class AppActivityContextModule {}

@Module abstract class PerDisplayModule {}

@Module abstract class LauncherConcurrencyModule {}

/** A dagger module responsible for managing files on the home screen. */
@Module
object HomeScreenFilesModule {
    @Provides
    @LauncherAppSingleton
    fun provideHomeScreenFilesProvider(): HomeScreenFilesProvider = HomeScreenFilesNoOpProvider()
}
