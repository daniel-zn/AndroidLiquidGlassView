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
import android.graphics.Canvas;
import android.os.Bundle;
import android.util.AttributeSet;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.SeekBar;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/** A slider whose knob turns into a lens while it is moved. Its value goes from 0 to 1. */
public class LiquidGlassSlider extends LensControl {
    public interface OnValueChangeListener {
        void onValueChanged(@NonNull LiquidGlassSlider slider, float value, boolean fromUser);
    }

    private OnValueChangeListener listener;

    public LiquidGlassSlider(@NonNull Context context) {
        this(context, null);
    }

    public LiquidGlassSlider(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public LiquidGlassSlider(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr, 0xFF007AFF);
        setFocusable(true);
    }

    /**
     * Set the value
     *
     * @param value float (0f-1f)
     */
    public void setValue(float value) {
        setValue(value, false);
    }

    public float getValue() {
        return position.target;
    }

    public void setOnValueChangeListener(@Nullable OnValueChangeListener listener) {
        this.listener = listener;
    }

    private void setValue(float value, boolean fromUser) {
        float previous = position.target;
        moveTo(LiquidGlassView.clamp(value, 0, 1), fromUser);
        if (position.target != previous) notifyListener(fromUser);
    }

    private void notifyListener(boolean fromUser) {
        if (listener != null) listener.onValueChanged(this, position.target, fromUser);
        sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_SELECTED);
    }

    @Override
    float lensWidth(boolean lifted) {
        return (lifted ? 50 : 38) * density;
    }

    @Override
    float lensHeight(boolean lifted) {
        return (lifted ? 39 : 26) * density;
    }

    @Override
    void drawTrack(Canvas canvas, boolean throughLens) {
        float middle = getHeight() / 2f, half = 3 * density, knob = centre(position.value);
        paint.setColor(0x33787880);
        canvas.drawRoundRect(0, middle - half, getWidth(), middle + half, half, half, paint);
        paint.setColor(accent);
        canvas.drawRoundRect(0, middle - half, knob, middle + half, half, half, paint);
    }

    @Override
    void onMoved(float position, boolean released) {
        if (!released) notifyListener(true);
    }

    @Override
    void onTapped(float x) {
        setValue(positionAt(x), true);
    }

    @Override
    float slop() {
        return 0;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(MeasureSpec.makeMeasureSpec(getDefaultSize(Math.round(200 * density), widthMeasureSpec), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(resolveSize(Math.round(44 * density), heightMeasureSpec), MeasureSpec.EXACTLY));
    }

    @Override
    public CharSequence getAccessibilityClassName() {
        return SeekBar.class.getName();
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setRangeInfo(AccessibilityNodeInfo.RangeInfo.obtain(AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_FLOAT, 0, 1, getValue()));
        if (!isEnabled()) return;
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS);
        if (getValue() < 1) info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
        if (getValue() > 0) info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
    }

    @Override
    public boolean performAccessibilityAction(int action, @Nullable Bundle arguments) {
        if (super.performAccessibilityAction(action, arguments)) return true;
        if (!isEnabled()) return false;
        if (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) {
            setValue(getValue() + 0.1f, true);
        } else if (action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) {
            setValue(getValue() - 0.1f, true);
        } else if (action == android.R.id.accessibilityActionSetProgress && arguments != null) {
            setValue(arguments.getFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE), true);
        } else {
            return false;
        }
        return true;
    }
}
