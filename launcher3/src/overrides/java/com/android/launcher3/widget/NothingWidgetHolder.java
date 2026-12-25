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

package com.android.launcher3.widget;

import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Context;
import android.view.View;

import androidx.annotation.NonNull;

import com.android.launcher3.model.data.LauncherAppWidgetInfo;
import com.android.launcher3.uioverrides.plugins.NothingPluginManagerWrapper;
import com.android.launcher3.widget.custom.CustomWidgetManager;

import dagger.assisted.Assisted;
import dagger.assisted.AssistedFactory;
import dagger.assisted.AssistedInject;

import java.util.WeakHashMap;

/**
 * Derivative {@link LauncherWidgetHolder} bound via Dagger {@code WidgetModule}.
 *
 * <p>Fixes two AOSP 16 widget-hosting failures without modifying {@code third_party/aosp/**}:
 * <ol>
 *   <li>{@link #attachViewToHostAndGetAttachedView(LauncherAppWidgetHostView)} unconditionally
 *       calls {@link #recycleExistingView(LauncherAppWidgetHostView)} for every non-pending host
 *       view. Custom in-process widgets carry {@code appWidgetId == INVALID_APPWIDGET_ID (-1)} and
 *       {@code initialLayout == 0}, so recycling them either replaces the live view with a blank
 *       {@link PendingAppWidgetHostView} (before {@code startListening()} completes on cold boot)
 *       or sends {@code -1} to {@code AppWidgetHost.createView()}, rendering AOSP's
 *       {@code "Can't load widget"} error view. Custom widgets are now returned untouched.</li>
 *   <li>For real system app widgets, {@code super.recycleExistingView()} drops {@code tag},
 *       focusability, and focus listener — causing {@link PendingAppWidgetHostView#reInflate()} to
 *       return early forever on {@code tag == null}. This subclass preserves those properties and
 *       attaches a one-shot attach guard in case {@code startListening()} completes before the
 *       deferred placeholder is attached to the window.</li>
 * </ol>
 */
public class NothingWidgetHolder extends LauncherWidgetHolder {

    private final WeakHashMap<PendingAppWidgetHostView, Boolean> mDeferredGuarded =
            new WeakHashMap<>();

    @AssistedInject
    public NothingWidgetHolder(@Assisted("UI_CONTEXT") @NonNull Context context) {
        super(context, APPWIDGET_HOST_ID);
    }

    @Override
    @NonNull
    public AppWidgetHostView createView(
            int appWidgetId, @NonNull LauncherAppWidgetProviderInfo appWidget) {
        if (appWidget.isCustomWidget()) {
            AppWidgetHostView view = super.createView(appWidgetId, appWidget);
            if (view.getChildCount() == 0 && view instanceof LauncherAppWidgetHostView lahv) {
                NothingPluginManagerWrapper.tryReconnect(mContext);
                CustomWidgetManager.INSTANCE.get(mContext).onViewCreated(lahv);
            }
            return view;
        }
        return super.createView(appWidgetId, appWidget);
    }

    @Override
    protected LauncherAppWidgetHostView recycleExistingView(LauncherAppWidgetHostView view) {
        if (isCustomWidgetView(view)) {
            return view;
        }
        LauncherAppWidgetHostView recycled = super.recycleExistingView(view);
        if (recycled != view && recycled != null) {
            if (recycled.getTag() == null && view.getTag() != null) {
                recycled.setTag(view.getTag());
            }
            recycled.setFocusable(view.isFocusable());
            if (recycled.getOnFocusChangeListener() == null
                    && view.getOnFocusChangeListener() != null) {
                recycled.setOnFocusChangeListener(view.getOnFocusChangeListener());
            }
        }
        attachDeferredReinflateGuard(recycled);
        return recycled;
    }

    @Override
    @NonNull
    protected LauncherAppWidgetHostView createViewInternal(
            int appWidgetId, @NonNull LauncherAppWidgetProviderInfo appWidget) {
        LauncherAppWidgetHostView view = super.createViewInternal(appWidgetId, appWidget);
        attachDeferredReinflateGuard(view);
        return view;
    }

    private void attachDeferredReinflateGuard(LauncherAppWidgetHostView view) {
        if (!(view instanceof PendingAppWidgetHostView pv) || !pv.isDeferredWidget()) {
            return;
        }
        if (pv.isAttachedToWindow()) {
            if (isListening()) {
                pv.post(() -> {
                    if (pv.isAttachedToWindow() && pv.getTag() != null) {
                        pv.reInflate();
                    }
                });
            }
            return;
        }
        if (mDeferredGuarded.containsKey(pv)) {
            return;
        }
        mDeferredGuarded.put(pv, Boolean.TRUE);
        pv.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(@NonNull View v) {
                pv.removeOnAttachStateChangeListener(this);
                mDeferredGuarded.remove(pv);
                if (isListening()) {
                    pv.post(() -> {
                        if (pv.isAttachedToWindow() && pv.getTag() != null) {
                            pv.reInflate();
                        }
                    });
                }
            }

            @Override
            public void onViewDetachedFromWindow(@NonNull View v) {
                pv.removeOnAttachStateChangeListener(this);
                mDeferredGuarded.remove(pv);
            }
        });
    }

    static boolean isCustomWidgetView(@NonNull LauncherAppWidgetHostView view) {
        AppWidgetProviderInfo info = view.getAppWidgetInfo();
        if (info instanceof LauncherAppWidgetProviderInfo lInfo && lInfo.isCustomWidget()) {
            return true;
        }
        if (info != null
                && info.provider != null
                && info.provider.getClassName()
                        .startsWith(LauncherAppWidgetProviderInfo.CLS_CUSTOM_WIDGET_PREFIX)) {
            return true;
        }
        Object tag = view.getTag();
        return tag instanceof LauncherAppWidgetInfo item && item.isCustomWidget();
    }

    @AssistedFactory
    public interface Factory extends WidgetHolderFactory {
        @Override
        NothingWidgetHolder newInstance(@Assisted("UI_CONTEXT") @NonNull Context context);
    }
}
