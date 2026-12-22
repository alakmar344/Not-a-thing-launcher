/*
 * Copyright (C) 2026 Not a Thing Launcher contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file
 * except in compliance with the License. You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the
 * License is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the specific language governing
 * permissions and limitations under the License.
 */

package com.android.launcher3.uioverrides.plugins;

import android.content.Context;
import android.util.Log;

import androidx.annotation.AnyThread;

import com.android.launcher3.dagger.ApplicationContext;
import com.android.launcher3.dagger.LauncherAppSingleton;
import com.android.launcher3.util.PluginManagerWrapper;
import com.android.systemui.plugins.CustomWidgetPlugin;
import com.android.systemui.plugins.Plugin;
import com.android.systemui.plugins.PluginListener;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import javax.inject.Inject;

/**
 * In-process plugin manager for the standalone Android 16 Launcher3 build.
 *
 * <p>Bound via {@link com.android.launcher3.dagger.PluginManagerWrapperModule} so every
 * {@link CustomWidgetPlugin} declared in {@code R.array.custom_widget_providers} is instantiated
 * and connected to {@link com.android.launcher3.widget.custom.CustomWidgetManager} without
 * modifying vendored AOSP sources.
 */
@LauncherAppSingleton
public class NothingPluginManagerWrapper extends PluginManagerWrapper {

    private static final String TAG = "NothingPluginManager";

    private final Context mContext;
    private List<CustomWidgetPlugin> mWidgetPlugins;

    @Inject
    public NothingPluginManagerWrapper(@ApplicationContext Context context) {
        super();
        mContext = context.getApplicationContext() != null ? context.getApplicationContext() : context;
    }

    @Override
    @AnyThread
    @SuppressWarnings("unchecked")
    public <T extends Plugin> void addPluginListener(
            PluginListener<T> listener, Class<T> pluginClass, boolean allowMultiple) {
        if (pluginClass != CustomWidgetPlugin.class) return;
        PluginListener<CustomWidgetPlugin> widgetListener =
                (PluginListener<CustomWidgetPlugin>) listener;
        for (CustomWidgetPlugin plugin : widgetPlugins()) {
            try {
                widgetListener.onPluginConnected(plugin, mContext);
            } catch (RuntimeException e) {
                Log.e(TAG, "Failed to connect custom widget " + plugin.getClass().getName(), e);
            }
        }
    }

    @Override
    @AnyThread
    public void removePluginListener(PluginListener<? extends Plugin> listener) { }

    private synchronized List<CustomWidgetPlugin> widgetPlugins() {
        if (mWidgetPlugins != null) return mWidgetPlugins;
        List<CustomWidgetPlugin> plugins = new ArrayList<>();
        int resId = mContext.getResources().getIdentifier(
                "custom_widget_providers", "array", mContext.getPackageName());
        if (resId == 0) {
            Log.w(TAG, "Missing custom_widget_providers string-array resource");
            mWidgetPlugins = Collections.emptyList();
            return mWidgetPlugins;
        }
        for (String rawName : mContext.getResources().getStringArray(resId)) {
            if (rawName == null) continue;
            String name = rawName.trim();
            if (name.isEmpty()) continue;
            try {
                Class<?> cls = Class.forName(name);
                plugins.add((CustomWidgetPlugin) cls.getDeclaredConstructor(Context.class)
                        .newInstance(mContext));
            } catch (ReflectiveOperationException | RuntimeException e) {
                Log.e(TAG, "Could not create custom widget " + name, e);
            }
        }
        mWidgetPlugins = Collections.unmodifiableList(plugins);
        return mWidgetPlugins;
    }
}
