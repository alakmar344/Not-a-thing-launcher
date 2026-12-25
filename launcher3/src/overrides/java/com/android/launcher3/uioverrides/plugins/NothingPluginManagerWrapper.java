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

import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.os.Process;
import android.util.Log;

import androidx.annotation.AnyThread;
import androidx.annotation.NonNull;

import com.android.launcher3.dagger.ApplicationContext;
import com.android.launcher3.dagger.LauncherAppSingleton;
import com.android.launcher3.util.PluginManagerWrapper;
import com.android.systemui.plugins.CustomWidgetPlugin;
import com.android.systemui.plugins.Plugin;
import com.android.systemui.plugins.PluginListener;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import javax.inject.Inject;

/**
 * In-process plugin manager for the standalone Android 16 Launcher3 build.
 *
 * <p>Bound via {@link com.android.launcher3.dagger.PluginManagerWrapperModule} so every
 * {@link CustomWidgetPlugin} declared in {@code R.array.custom_widget_providers} is instantiated
 * and connected to {@link com.android.launcher3.widget.custom.CustomWidgetManager} without
 * modifying vendored AOSP sources. Retains registered listeners so custom widgets recover cleanly
 * if {@link AppWidgetManager#getInstalledProvidersForProfile} returns empty during early boot or
 * right after install.
 */
@LauncherAppSingleton
public class NothingPluginManagerWrapper extends PluginManagerWrapper {

    private static final String TAG = "NothingPluginManager";

    private final Context mContext;
    private final CopyOnWriteArrayList<PluginListener<CustomWidgetPlugin>> mListeners =
            new CopyOnWriteArrayList<>();
    private final Map<PluginListener<CustomWidgetPlugin>, Set<String>> mConnectedByListener =
            new IdentityHashMap<>();
    private List<CustomWidgetPlugin> mWidgetPlugins;

    @Inject
    public NothingPluginManagerWrapper(@ApplicationContext Context context) {
        super();
        mContext = context.getApplicationContext() != null ? context.getApplicationContext() : context;
    }

    /** Reconnects any custom widget plugins missed during an early-boot empty provider window. */
    @AnyThread
    public static void tryReconnect(@NonNull Context context) {
        PluginManagerWrapper wrapper = PluginManagerWrapper.INSTANCE.get(context);
        if (wrapper instanceof NothingPluginManagerWrapper nothing) {
            nothing.ensurePluginsConnected();
        }
    }

    @Override
    @AnyThread
    @SuppressWarnings("unchecked")
    public <T extends Plugin> void addPluginListener(
            PluginListener<T> listener, Class<T> pluginClass, boolean allowMultiple) {
        if (pluginClass != CustomWidgetPlugin.class) return;
        PluginListener<CustomWidgetPlugin> widgetListener =
                (PluginListener<CustomWidgetPlugin>) listener;
        synchronized (mConnectedByListener) {
            if (!mConnectedByListener.containsKey(widgetListener)) {
                mListeners.add(widgetListener);
                mConnectedByListener.put(widgetListener, new HashSet<>());
            }
        }
        connectPendingPlugins(widgetListener);
    }

    @Override
    @AnyThread
    public void removePluginListener(PluginListener<? extends Plugin> listener) {
        mListeners.removeIf(l -> l == listener);
        synchronized (mConnectedByListener) {
            mConnectedByListener.remove(listener);
        }
    }

    /** Connects any plugin not yet accepted while system widget providers are available. */
    @AnyThread
    public void ensurePluginsConnected() {
        if (mListeners.isEmpty()) return;
        List<CustomWidgetPlugin> plugins = widgetPlugins();
        if (plugins.isEmpty()) return;
        if (areAllListenersConnected(plugins.size())) return;
        if (!hasInstalledWidgetProviders()) return;
        for (PluginListener<CustomWidgetPlugin> listener : mListeners) {
            connectPendingPlugins(listener, plugins);
        }
    }

    private void connectPendingPlugins(PluginListener<CustomWidgetPlugin> listener) {
        List<CustomWidgetPlugin> plugins = widgetPlugins();
        if (plugins.isEmpty() || !hasInstalledWidgetProviders()) return;
        connectPendingPlugins(listener, plugins);
    }

    private void connectPendingPlugins(
            PluginListener<CustomWidgetPlugin> listener, List<CustomWidgetPlugin> plugins) {
        if (android.os.Looper.myLooper() != android.os.Looper.getMainLooper()) {
            new android.os.Handler(android.os.Looper.getMainLooper())
                    .post(() -> connectPendingPluginsOnMain(listener, plugins));
            return;
        }
        connectPendingPluginsOnMain(listener, plugins);
    }

    private void connectPendingPluginsOnMain(
            PluginListener<CustomWidgetPlugin> listener, List<CustomWidgetPlugin> plugins) {
        for (CustomWidgetPlugin plugin : plugins) {
            String className = plugin.getClass().getName();
            synchronized (mConnectedByListener) {
                Set<String> connected = mConnectedByListener.get(listener);
                if (connected == null) return; // Removed concurrently.
                if (!connected.add(className)) continue; // Already connected or in flight.
            }
            try {
                listener.onPluginConnected(plugin, mContext);
            } catch (RuntimeException e) {
                synchronized (mConnectedByListener) {
                    Set<String> connected = mConnectedByListener.get(listener);
                    if (connected != null) connected.remove(className);
                }
                Log.e(TAG, "Failed to connect custom widget " + className, e);
            }
        }
    }

    private boolean areAllListenersConnected(int expectedCount) {
        synchronized (mConnectedByListener) {
            for (PluginListener<CustomWidgetPlugin> listener : mListeners) {
                Set<String> connected = mConnectedByListener.get(listener);
                if (connected == null || connected.size() < expectedCount) {
                    return false;
                }
            }
        }
        return true;
    }

    private boolean hasInstalledWidgetProviders() {
        try {
            AppWidgetManager awm = AppWidgetManager.getInstance(mContext);
            if (awm == null) return false;
            return !awm.getInstalledProvidersForProfile(Process.myUserHandle()).isEmpty();
        } catch (RuntimeException e) {
            Log.w(TAG, "Widget providers not ready yet", e);
            return false;
        }
    }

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
