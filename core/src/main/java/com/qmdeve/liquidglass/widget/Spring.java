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

/** A damped spring that is solved exactly, so its motion does not depend on the frame rate. */
final class Spring {
    private float decay, swing;  // 1/s, rad/s
    float value, velocity, target;
    /** When the target goes back to 0 by itself, or 0 for never. */
    long until;

    /**
     * @param response time of one swing in seconds
     * @param damping  0 swings forever, just under 1 does not overshoot
     */
    Spring(float value, float response, float damping) {
        this.value = target = value;
        tune(response, damping);
    }

    /** Changes how it moves from here on. It keeps its speed. */
    void tune(float response, float damping) {
        float frequency = (float) (2 * Math.PI / response);
        decay = damping * frequency;
        swing = frequency * (float) Math.sqrt(1 - damping * damping);
    }

    /** Moves on by the given number of seconds. Returns whether it is still moving. */
    boolean advance(float seconds) {
        double fade = Math.exp(-decay * seconds), cos = Math.cos(swing * seconds), sin = Math.sin(swing * seconds);
        double offset = value - target, push = (velocity + decay * offset) / swing;
        velocity = (float) (fade * (velocity * cos - (decay * push + swing * offset) * sin));
        value = target + (float) (fade * (offset * cos + push * sin));
        if (Math.abs(value - target) > 0.001f || Math.abs(velocity) > 0.01f) return true;
        settle();
        return false;
    }

    void settle() {
        value = target;
        velocity = 0;
    }
}
