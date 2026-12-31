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

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.view.Surface;

/** Keeps the light above the glass however the device is turned, as if it came from the room. */
final class DeviceLight implements SensorEventListener {
    /** How far the light turns, in degrees, before the glass is drawn again. */
    private static final float STEP = 2;

    private final LiquidGlassView view;
    private final SensorManager sensors;
    private float x, y;
    /** Clockwise from the top of the screen, in degrees. */
    float angle;

    DeviceLight(LiquidGlassView view) {
        this.view = view;
        sensors = (SensorManager) view.getContext().getSystemService(Context.SENSOR_SERVICE);
    }

    void start() {
        Sensor gravity = sensors.getDefaultSensor(Sensor.TYPE_GRAVITY);
        if (gravity != null) sensors.registerListener(this, gravity, SensorManager.SENSOR_DELAY_UI);
    }

    void stop() {
        sensors.unregisterListener(this);
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        x += 0.2f * (event.values[0] - x);
        y += 0.2f * (event.values[1] - y);
        if (Math.hypot(x, y) < 2) return;  // lies flat, so no side is up
        int rotation = view.getDisplay() == null ? Surface.ROTATION_0 : view.getDisplay().getRotation();
        double up = Math.toDegrees(Math.atan2(x, y)) - 90 * rotation;
        float turned = (float) Math.IEEEremainder(up - angle, 360);
        if (Math.abs(turned) >= STEP) {
            angle += turned;
            view.redraw();
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }
}
