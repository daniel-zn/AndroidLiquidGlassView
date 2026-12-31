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

import android.animation.ValueAnimator;
import android.os.Build;
import android.view.View;
import android.view.animation.AnimationUtils;

/** Advances springs, one step for each frame, until all of them are at rest. */
final class Motion implements Runnable {
    /** Lets a pull end if the finger rests without leaving. */
    private static final long REST_MS = 60;

    private final View view;
    private final Runnable apply;
    private final Spring[] springs;
    private long lastFrame;
    private boolean running;

    /** @param apply called after each step and after each start */
    Motion(View view, Runnable apply, Spring... springs) {
        this.view = view;
        this.apply = apply;
        this.springs = springs;
    }

    void start() {
        if (!running) {
            running = true;
            lastFrame = AnimationUtils.currentAnimationTimeMillis();
            view.postOnAnimation(this);
        }
        apply.run();
    }

    /** Sets a target that lasts only for as long as this is called again and again. */
    void pull(Spring spring, float target) {
        hold(spring, target, REST_MS);
    }

    /** Sets a target for a while. After that it goes back to 0. */
    void hold(Spring spring, float target, long duration) {
        spring.target = target;
        spring.until = AnimationUtils.currentAnimationTimeMillis() + duration;
    }

    /** Whether the user asked for less motion. */
    static boolean isReduced() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !ValueAnimator.areAnimatorsEnabled();
    }

    @Override
    public void run() {
        long now = AnimationUtils.currentAnimationTimeMillis();
        float seconds = Math.min(now - lastFrame, 64) / 1000f;
        lastFrame = now;
        running = false;
        boolean reduced = isReduced();
        for (Spring spring : springs) {
            if (spring.until != 0 && now >= spring.until) spring.target = spring.until = 0;
            running |= spring.until != 0;
            if (reduced) spring.settle();
            else running |= spring.advance(seconds);
        }
        apply.run();
        if (running) view.postOnAnimation(this);
    }

    /** Jumps to where all springs want to be, leaving nothing scheduled that refers to the view. */
    void stop() {
        view.removeCallbacks(this);
        running = false;
        for (Spring spring : springs) {
            if (spring.until != 0) spring.target = spring.until = 0;
            spring.settle();
        }
        apply.run();
    }
}
