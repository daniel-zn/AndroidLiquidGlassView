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
import android.util.AttributeSet;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Checkable;
import android.widget.Switch;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/** A switch whose knob turns into a lens while it moves. */
public class LiquidGlassSwitch extends LensControl implements Checkable {
    public interface OnCheckedChangeListener {
        void onCheckedChanged(@NonNull LiquidGlassSwitch view, boolean isChecked);
    }

    private OnCheckedChangeListener listener;
    private boolean checked;

    public LiquidGlassSwitch(@NonNull Context context) {
        this(context, null);
    }

    public LiquidGlassSwitch(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public LiquidGlassSwitch(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr, 0xFF34C759);
        setFocusable(true);
        setOnClickListener(v -> toggle());
    }

    @Override
    public boolean isChecked() {
        return checked;
    }

    @Override
    public void setChecked(boolean checked) {
        moveTo(checked ? 1 : 0, true);
        if (this.checked == checked) return;
        this.checked = checked;
        if (listener != null) listener.onCheckedChanged(this, checked);
        sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_CLICKED);
    }

    @Override
    public void toggle() {
        setChecked(!checked);
    }

    public void setOnCheckedChangeListener(@Nullable OnCheckedChangeListener listener) {
        this.listener = listener;
    }

    @Override
    float lensWidth(boolean lifted) {
        return (lifted ? 57 : 39) * density;
    }

    @Override
    float lensHeight(boolean lifted) {
        return (lifted ? 38 : 24) * density;
    }

    /** The knob keeps a gap of 2dp to the outline. */
    @Override
    float centre(float position) {
        float half = lensWidth(false) / 2 + 2 * density;
        return half + position * (getWidth() - 2 * half);
    }

    @Override
    void drawTrack(Canvas canvas, boolean throughLens) {
        float middle = getHeight() / 2f, half = 14 * density;
        float on = LiquidGlassView.clamp(position.value, 0, 1);
        paint.setColor(0x33787880);
        canvas.drawRoundRect(0, middle - half, getWidth(), middle + half, half, half, paint);
        paint.setColor(accent);
        paint.setAlpha(Math.round(paint.getAlpha() * on));
        canvas.drawRoundRect(0, middle - half, getWidth(), middle + half, half, half, paint);
    }

    @Override
    void onMoved(float position, boolean released) {
        if (released) setChecked(position > 0.5f);
    }

    @Override
    void onTapped(float x) {
        performClick();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(MeasureSpec.makeMeasureSpec(Math.round(63 * density), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(resolveSize(Math.round(44 * density), heightMeasureSpec), MeasureSpec.EXACTLY));
    }

    @Override
    public CharSequence getAccessibilityClassName() {
        return Switch.class.getName();
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setCheckable(true);
        info.setChecked(checked);
    }
}
