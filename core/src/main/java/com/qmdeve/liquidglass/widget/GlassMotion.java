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

/**
 * Makes a glass behave like a drop of gel: it swells and glows where it is touched, leans towards
 * the finger, stretches along the way it is moved in, and forms and dissolves.
 */
final class GlassMotion {
    /** The most that a glass grows beyond its size on each side, in dp. */
    private static final float SWELL = 6.5f, STRETCH = 12, LEAN = 4;
    /** All of that together, see proofs/invariants.py. */
    static final float ROOM = 26;
    /** The same for glasses that part or join: how much the old one gains, and how far the new one goes too far. */
    static final float GAIN = 10, OVERSHOOT = 6, OVERGROW = 8, FLOW = 30;

    private final LiquidGlassView view;
    private final float density;
    // Measured in Apple's own recordings.
    private final Spring swell = new Spring(0, 0.4f, 0.35f);
    private final Spring glow = new Spring(0, 0.4f, 0.95f);
    private final Spring gain = new Spring(0, 0.4f, 0.62f), haze = new Spring(0, 0.3f, 0.95f);
    private final Spring stretch = new Spring(0, 0.4f, 0.45f);  // positive is wider, negative is taller
    private final Spring leanX = new Spring(0, 0.4f, 0.6f), leanY = new Spring(0, 0.4f, 0.6f);
    private final Spring presence;
    private final Motion motion;
    private VelocityTracker velocity;
    private float downX, downY;

    GlassMotion(LiquidGlassView view) {
        this.view = view;
        density = view.getResources().getDisplayMetrics().density;
        presence = new Spring(view.presence, 0.36f, 0.54f);
        motion = new Motion(view, this::apply, swell, glow, stretch, leanX, leanY, gain, haze, presence);
    }

    void onTouch(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getRawX();
                downY = e.getRawY();
                if (view.touchEffectEnabled) press(true);
                track(e);
                break;
            case MotionEvent.ACTION_MOVE:
                track(e);
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                release();
                return;
        }
        if (view.touchEffectEnabled) {
            view.glowX = e.getX();
            view.glowY = e.getY();
        }
        motion.start();
    }

    private void track(MotionEvent e) {
        if (!view.elasticEnabled) return;
        if (velocity == null) velocity = VelocityTracker.obtain();
        // The view moves along with the finger, so only the position on the screen tells the speed.
        MotionEvent onScreen = MotionEvent.obtain(e);
        onScreen.offsetLocation(e.getRawX() - e.getX(), e.getRawY() - e.getY());
        velocity.addMovement(onScreen);
        onScreen.recycle();
        velocity.computeCurrentVelocity(1000);
        motion.pull(stretch, stretch(velocity.getXVelocity() / density, velocity.getYVelocity() / density));
        if (!view.draggableEnabled) {
            leanX.target = lean(e.getRawX() - downX);
            leanY.target = lean(e.getRawY() - downY);
        }
    }

    /** From -1, which is as tall as possible, to 1, which is as wide as possible. Takes dp per second. */
    static float stretch(float vx, float vy) {
        float x = Math.abs(vx), y = Math.abs(vy), speed = Math.max(x, y);
        return (x > y ? speed : -speed) / (speed + 500);
    }

    /** Follows less and less, and never by more than the limit. */
    private float lean(float distance) {
        float limit = LEAN * density;
        return limit * distance / (Math.abs(distance) + 60 * density);
    }

    void press(boolean pressed) {
        // Reacts at once, and swings back when the finger is gone.
        swell.tune(pressed ? 0.15f : 0.4f, pressed ? 0.8f : 0.35f);
        glow.tune(pressed ? 0.15f : 0.4f, 0.95f);
        swell.target = glow.target = pressed ? 1 : 0;
        motion.start();
    }

    /** Lets go of everything that a touch did. */
    void release() {
        stopTracking();
        stretch.target = leanX.target = leanY.target = 0;
        press(false);
    }

    void stopTracking() {
        if (velocity != null) velocity.recycle();
        velocity = null;
    }

    void setPresence(float from, float to) {
        presence.value = from;
        presence.target = to;
        presence.tune(0.36f, to == 0 ? 0.9f : 0.54f);
        haze.until = 0;
        haze.value = from == to ? 0 : Math.max(haze.value, 1 - from);
        haze.target = 1 - to;
        motion.start();
    }

    /** Another glass separates from this one or joins it: it holds all of the liquid for a moment. */
    void share() {
        if (Motion.isReduced()) return;
        motion.hold(gain, 1, 150);
        if (presence.target == 1) motion.hold(haze, 1, 180);
        motion.start();
    }

    /** Whether it parts from another glass or joins it, which takes more room. */
    boolean isFlowing() {
        return presence.value != 1 || presence.target != 1 || gain.value != 0 || gain.target != 0;
    }

    /** Goes up to the limit without ever stopping hard. */
    static float limited(float value, float limit) {
        return value * limit / (float) Math.sqrt(value * value + limit * limit);
    }

    private void apply() {
        float width = Math.max(view.getWidth(), 1), height = Math.max(view.getHeight(), 1);
        // Springs overshoot, but there is only so much room.
        float swell = LiquidGlassView.clamp(this.swell.value, -1, 1.1f), gain = LiquidGlassView.clamp(this.gain.value, -1, 1);
        float moreX = growth(width, swell, gain), moreY = growth(height, swell, gain);
        // Keeps the area, like something liquid would.
        float s = LiquidGlassView.clamp(stretch.value, -1, 1), limit = 2 * STRETCH * density, lean = LEAN * density;
        float along = 1 + Math.abs(s) * Math.min(0.5f, limit / (s > 0 ? width : height));
        view.flexX = moreX * (s > 0 ? along : 1 / along);
        view.flexY = moreY * (s > 0 ? 1 / along : along);
        view.shiftX = LiquidGlassView.clamp(leanX.value, -lean, lean);
        view.shiftY = LiquidGlassView.clamp(leanY.value, -lean, lean);
        if (presence.target == 0 && presence.value <= 0) presence.settle();
        view.presence = presence.value;
        view.haze = LiquidGlassView.clamp(haze.value, 0, 1);
        // The light starts under the finger and spreads from there.
        view.glow = Math.max(glow.value, 0);
        view.glowRadius = (24 * density + 0.6f * Math.max(width, height)) * (0.4f + 0.6f * view.glow);
        view.redraw();
        if (presence.value == 0 && presence.target == 0) view.onDissolved();
    }

    /** By what share something of the given size grows. */
    private float growth(float size, float swell, float gain) {
        return 1 + swell * Math.min(2 * SWELL * density / size, 0.17f) + gain * Math.min(2 * GAIN * density / size, 0.25f);
    }

    /** Ends all motion at rest, leaving nothing scheduled that refers to the view. */
    void reset() {
        stopTracking();
        for (Spring spring : new Spring[]{swell, glow, stretch, leanX, leanY, gain}) spring.target = 0;
        motion.stop();
    }
}
