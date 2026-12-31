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
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.os.Build;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.qmdeve.liquidglass.R;

import java.util.List;

/**
 * Draws the glasses among its direct children as one, up to 16 of them. Those that come close to
 * each other merge like drops, and light that one of them is touched with reaches the others.
 *
 * <p>Glass cannot sample other glass, so everything that is close together belongs into one of
 * these. Bind the container instead of its children. Style, appearance, blur, dispersion, light and
 * shadow are those of the first glass. Unless set, the blur follows the size of the largest one.
 */
public class LiquidGlassContainer extends FrameLayout {
    /** What the shaders are made for. */
    static final int MAX_SHAPES = 16;

    final Binding binding = new Binding(this);
    private float spacing = 20 * getResources().getDisplayMetrics().density;

    public LiquidGlassContainer(@NonNull Context context) {
        this(context, null);
    }

    public LiquidGlassContainer(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public LiquidGlassContainer(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setClipChildren(false);
        setClipToPadding(false);
        try (LiquidGlassView.Attributes a = new LiquidGlassView.Attributes(
                context.obtainStyledAttributes(attrs, R.styleable.LiquidGlassContainer, defStyleAttr, 0))) {
            TypedArray values = a.values;
            spacing = values.getDimension(R.styleable.LiquidGlassContainer_liquidGlassSpacing, spacing);
        }
    }

    /**
     * Bind sampling source
     *
     * @param source the view to show through the glasses. It must not contain this view. Null unbinds.
     */
    public void bind(@Nullable ViewGroup source) {
        binding.bind(source);
    }

    /**
     * Set the gap between two glasses below which they merge
     *
     * @param px float
     */
    public void setSpacing(float px) {
        spacing = LiquidGlassView.clamp(px, 0f, 10_000f);
        super.invalidate();
    }

    /** The glass that the given one separates from, or null. */
    @Nullable
    LiquidGlassView closestTo(LiquidGlassView view) {
        LiquidGlassView closest = null;
        double shortest = Double.MAX_VALUE;
        for (int i = 0; i < getChildCount(); i++) {
            if (!(getChildAt(i) instanceof LiquidGlassView)) continue;
            LiquidGlassView other = (LiquidGlassView) getChildAt(i);
            if (other == view || other.getVisibility() != VISIBLE || other.presence < Math.min(view.presence, 1)) continue;
            double distance = Math.hypot(centreX(other) - centreX(view), centreY(other) - centreY(view));
            if (distance < shortest) {
                shortest = distance;
                closest = other;
            }
        }
        return closest;
    }

    static float centreX(View view) {
        return view.getLeft() + view.getTranslationX() + view.getWidth() / 2f;
    }

    static float centreY(View view) {
        return view.getTop() + view.getTranslationY() + view.getHeight() / 2f;
    }

    /** Adds all glasses to draw to the list and returns the spacing. */
    float collect(List<LiquidGlassView> glasses) {
        for (int i = 0; i < getChildCount() && glasses.size() < MAX_SHAPES; i++) {
            View child = getChildAt(i);
            if (child instanceof LiquidGlassView && child.getVisibility() == VISIBLE && child.getWidth() > 0
                    && child.getHeight() > 0 && ((LiquidGlassView) child).presence > 0) {
                glasses.add((LiquidGlassView) child);
            }
        }
        return spacing;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Backdrop.showOverflow(this);
    }

    /** See {@link LiquidGlassView#invalidate()}. */
    @Override
    public void invalidate() {
        super.invalidate();
        if (binding != null) binding.invalidateSource();
    }

    @Override
    protected void dispatchDraw(@NonNull Canvas canvas) {
        if (binding.backdrop != null && canvas.isHardwareAccelerated() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            binding.backdrop.draw(canvas);
        }
        super.dispatchDraw(canvas);
    }
}
