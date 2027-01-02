/*
 * Copyright (C) 2018 The Android Open Source Project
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
package com.android.launcher3.views;

import android.content.Context;
import android.graphics.Canvas;
import android.util.AttributeSet;
import android.widget.EdgeEffect;
import android.widget.RelativeLayout;

import androidx.annotation.NonNull;
import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.RecyclerView.EdgeEffectFactory;

/**
 * View group to allow rendering overscroll effect in a child at the parent level
 */
public class SpringRelativeLayout extends RelativeLayout {

    // NT-v2.1: Elastic rubber-band vertical spring overscroll toggled by product layer.
    public static boolean sUseRubberBandOverscroll = false;
    private static final float MAX_PULL_PX_FACTOR = 0.085f;

    // fixed edge at the time force is applied
    private final EdgeEffect mEdgeGlowTop;
    private final EdgeEffect mEdgeGlowBottom;
    private SpringAnimation mDampedScrollSpring;

    public SpringRelativeLayout(Context context) {
        this(context, null);
    }

    public SpringRelativeLayout(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public SpringRelativeLayout(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        mEdgeGlowTop = new EdgeEffect(context, attrs);
        mEdgeGlowBottom = new EdgeEffect(context, attrs);
        setWillNotDraw(false);
    }

    private void applyRubberPull(float deltaDistance, boolean topEdge) {
        float h = Math.max(getHeight(), 1);
        float maxPull = h * MAX_PULL_PX_FACTOR;
        float dir = topEdge ? 1f : -1f;
        float step = deltaDistance * h * 0.45f;
        float next = getTranslationY() + dir * step;
        float clamped = Math.max(-maxPull, Math.min(maxPull, next));
        if (mDampedScrollSpring != null && mDampedScrollSpring.isRunning()) {
            mDampedScrollSpring.cancel();
        }
        setTranslationY(clamped);
    }

    private void settleRubberPull(float startVelocity) {
        if (getTranslationY() == 0f && startVelocity == 0f) return;
        if (mDampedScrollSpring == null) {
            mDampedScrollSpring = new SpringAnimation(this, DynamicAnimation.TRANSLATION_Y, 0f);
            SpringForce force = new SpringForce(0f);
            force.setStiffness(380f);
            force.setDampingRatio(0.78f);
            mDampedScrollSpring.setSpring(force);
        }
        if (startVelocity != 0f) {
            mDampedScrollSpring.setStartVelocity(startVelocity);
        }
        mDampedScrollSpring.animateToFinalPosition(0f);
    }

    @Override
    public void draw(Canvas canvas) {
        super.draw(canvas);
        if (!mEdgeGlowTop.isFinished()) {
            final int restoreCount = canvas.save();
            canvas.translate(0, 0);
            mEdgeGlowTop.setSize(getWidth(), getHeight());
            if (mEdgeGlowTop.draw(canvas)) {
                postInvalidateOnAnimation();
            }
            canvas.restoreToCount(restoreCount);
        }
        if (!mEdgeGlowBottom.isFinished()) {
            final int restoreCount = canvas.save();
            final int width = getWidth();
            final int height = getHeight();
            canvas.translate(-width, height);
            canvas.rotate(180, width, 0);
            mEdgeGlowBottom.setSize(width, height);
            if (mEdgeGlowBottom.draw(canvas)) {
                postInvalidateOnAnimation();
            }
            canvas.restoreToCount(restoreCount);
        }
    }


    /**
     * Absorbs the velocity as a result for swipe-up fling
     */
    protected void absorbSwipeUpVelocity(int velocity) {
        if (sUseRubberBandOverscroll) {
            settleRubberPull(-Math.min(Math.abs(velocity), 1800f));
            return;
        }
        mEdgeGlowBottom.onAbsorb(velocity);
        invalidate();
    }

    protected void absorbPullDeltaDistance(float deltaDistance, float displacement) {
        if (sUseRubberBandOverscroll) {
            applyRubberPull(deltaDistance, false);
            return;
        }
        mEdgeGlowBottom.onPull(deltaDistance, displacement);
        invalidate();
    }

    public void onRelease() {
        if (sUseRubberBandOverscroll) {
            settleRubberPull(0f);
        }
        mEdgeGlowBottom.onRelease();
    }

    public EdgeEffectFactory createEdgeEffectFactory() {
        return new ProxyEdgeEffectFactory();
    }

    private class ProxyEdgeEffectFactory extends EdgeEffectFactory {

        @NonNull @Override
        protected EdgeEffect createEdgeEffect(RecyclerView view, int direction) {
            if (direction == DIRECTION_TOP) {
                return new EdgeEffectProxy(getContext(), mEdgeGlowTop, true);
            }
            if (sUseRubberBandOverscroll && direction == DIRECTION_BOTTOM) {
                return new EdgeEffectProxy(getContext(), mEdgeGlowBottom, false);
            }
            return super.createEdgeEffect(view, direction);
        }
    }

    private class EdgeEffectProxy extends EdgeEffect {

        private final EdgeEffect mParent;
        private final boolean mTopEdge;

        EdgeEffectProxy(Context context, EdgeEffect parent, boolean topEdge) {
            super(context);
            mParent = parent;
            mTopEdge = topEdge;
        }

        @Override
        public boolean draw(Canvas canvas) {
            return false;
        }

        private void invalidateParentScrollEffect() {
            if (!mParent.isFinished()) {
                invalidate();
            }
        }

        @Override
        public void onAbsorb(int velocity) {
            if (sUseRubberBandOverscroll) {
                float dir = mTopEdge ? 1f : -1f;
                settleRubberPull(dir * Math.min(Math.abs(velocity), 1800f));
                return;
            }
            mParent.onAbsorb(velocity);
            invalidateParentScrollEffect();
        }

        @Override
        public void onPull(float deltaDistance) {
            if (sUseRubberBandOverscroll) {
                applyRubberPull(deltaDistance, mTopEdge);
                return;
            }
            mParent.onPull(deltaDistance);
            invalidateParentScrollEffect();
        }

        @Override
        public void onPull(float deltaDistance, float displacement) {
            if (sUseRubberBandOverscroll) {
                applyRubberPull(deltaDistance, mTopEdge);
                return;
            }
            mParent.onPull(deltaDistance, displacement);
            invalidateParentScrollEffect();
        }

        @Override
        public void onRelease() {
            if (sUseRubberBandOverscroll) {
                settleRubberPull(0f);
                return;
            }
            mParent.onRelease();
            invalidateParentScrollEffect();
        }

        @Override
        public void finish() {
            mParent.finish();
        }

        @Override
        public boolean isFinished() {
            return mParent.isFinished();
        }
    }
}