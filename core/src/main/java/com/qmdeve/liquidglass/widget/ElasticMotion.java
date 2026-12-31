/*
 * MIT License
 *
 * Copyright (c) 2025-2026 Donny Yang
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 *
 * ===========================================
 * Project: AndroidLiquidGlassView
 * Author: Donny Yang
 * GitHub: https://github.com/QmDeve/AndroidLiquidGlassView
 * WebSite: https://liquidglass.qmdeve.com
 * ===========================================
 */

package com.qmdeve.liquidglass.widget;

import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;

import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;

/** Stretches a view along the direction it is dragged in, and lets it spring back. */
final class ElasticMotion {
    private static final long SETTLE_DELAY_MS = 200;

    private final View view;
    private final SpringAnimation scaleX, scaleY;
    private final Runnable settle = () -> scaleTo(1f);
    private VelocityTracker velocity;

    ElasticMotion(View view) {
        this.view = view;
        scaleX = spring(DynamicAnimation.SCALE_X);
        scaleY = spring(DynamicAnimation.SCALE_Y);
    }

    private SpringAnimation spring(DynamicAnimation.ViewProperty property) {
        return new SpringAnimation(view, property)
                .setSpring(new SpringForce().setStiffness(180f).setDampingRatio(0.35f));
    }

    void onTouch(MotionEvent e) {
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            stopTracking();
            scaleTo(1f);
            return;
        }
        if (velocity == null) velocity = VelocityTracker.obtain();
        velocity.addMovement(e);
        if (action == MotionEvent.ACTION_MOVE) {
            velocity.computeCurrentVelocity(1);
            float vx = Math.abs(velocity.getXVelocity()), vy = Math.abs(velocity.getYVelocity());
            float along = stretch(Math.max(vx, vy)), across = squeeze(Math.max(vx, vy));
            boolean horizontal = vx > vy;
            scaleX.animateToFinalPosition(horizontal ? along : across);
            scaleY.animateToFinalPosition(horizontal ? across : along);
            view.removeCallbacks(settle);
            view.postDelayed(settle, SETTLE_DELAY_MS);
        }
    }

    /** Scale along the drag at the given speed in px/ms. */
    static float stretch(float speed) {
        return Math.min(1f + speed * 0.5f, 1.4f);
    }

    /** Scale across the drag at the given speed in px/ms. */
    static float squeeze(float speed) {
        return Math.max(1f - speed * 0.25f, 0.6f);
    }

    void scaleTo(float scale) {
        view.removeCallbacks(settle);
        scaleX.animateToFinalPosition(scale);
        scaleY.animateToFinalPosition(scale);
    }

    void stopTracking() {
        if (velocity != null) {
            velocity.recycle();
            velocity = null;
        }
    }

    /** Ends all motion at rest, leaving nothing scheduled that refers to the view. */
    void reset() {
        stopTracking();
        view.removeCallbacks(settle);
        scaleX.cancel();
        scaleY.cancel();
        view.setScaleX(1f);
        view.setScaleY(1f);
    }
}
