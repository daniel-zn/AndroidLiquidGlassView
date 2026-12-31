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

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.Build;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

public class LiquidGlassView extends ViewGroup {

    private final float density = getResources().getDisplayMetrics().density;
    private float cornerRadius = 40 * density;
    float refractionHeight = 20 * density, refractionOffset = 70 * density;
    float dispersion = 0.5f, blurRadius;
    float tintRed = 1f, tintGreen = 1f, tintBlue = 1f, tintAlpha;

    private boolean draggableEnabled, elasticEnabled, touchEffectEnabled;
    private float downX, downY, startTx, startTy;
    private ElasticMotion motion;  // created by the first touch that needs it

    private ViewGroup source;
    private GlassRenderer glass;  // present exactly while attached and bound, on Android 13+

    private final Path clip = new Path();
    private boolean pressed;
    private float glowX, glowY;
    private Paint glowPaint;
    private RadialGradient glow;
    private Matrix glowMatrix;

    public LiquidGlassView(Context context) {
        this(context, null);
    }

    public LiquidGlassView(Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public LiquidGlassView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setClipToPadding(false);
        setClipChildren(false);
    }

    /**
     * Bind sampling source
     *
     * @param source the view to show through the glass. It must not contain this view. Null unbinds.
     */
    public void bind(@Nullable ViewGroup source) {
        if (this.source == source) return;
        disconnect();
        this.source = source;
        connect();
    }

    private void connect() {
        if (source != null && isAttachedToWindow() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            glass = new GlassRenderer(this, source);
        }
        super.invalidate();
    }

    private void disconnect() {
        if (glass != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            glass.release();
            glass = null;
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        connect();
    }

    @Override
    protected void onDetachedFromWindow() {
        disconnect();
        pressed = false;
        if (motion != null) motion.reset();
        super.onDetachedFromWindow();
    }

    /**
     * Set the corner radius px. The glass uses at most half of its shorter side.
     *
     * @param px float
     */
    public void setCornerRadius(float px) {
        cornerRadius = clamp(px, 0f, Float.MAX_VALUE);
        updateClip();
        updateGlass();
    }

    /**
     * Set the refraction height px
     *
     * @param px float (12dp-50dp)
     */
    public void setRefractionHeight(float px) {
        refractionHeight = clamp(px, 12 * density, 50 * density);
        updateGlass();
    }

    /**
     * Set the refraction offset px
     *
     * @param px float (20dp-120dp)
     */
    public void setRefractionOffset(float px) {
        refractionOffset = clamp(px, 20 * density, 120 * density);
        updateGlass();
    }

    /**
     * Set the tint color (R)
     *
     * @param red float (0f-1f)
     */
    public void setTintColorRed(float red) {
        tintRed = clamp(red, 0f, 1f);
        updateGlass();
    }

    /**
     * Set the tint color (G)
     *
     * @param green float (0f-1f)
     */
    public void setTintColorGreen(float green) {
        tintGreen = clamp(green, 0f, 1f);
        updateGlass();
    }

    /**
     * Set the tint color (B)
     *
     * @param blue float (0f-1f)
     */
    public void setTintColorBlue(float blue) {
        tintBlue = clamp(blue, 0f, 1f);
        updateGlass();
    }

    /**
     * Set the tint Alpha
     *
     * @param alpha float (0f-1f)
     */
    public void setTintAlpha(float alpha) {
        tintAlpha = clamp(alpha, 0f, 1f);
        updateGlass();
    }

    /**
     * Set dispersion
     *
     * @param dispersion float (0f-1f)
     */
    public void setDispersion(float dispersion) {
        this.dispersion = clamp(dispersion, 0f, 1f);
        updateGlass();
    }

    /**
     * Set the blur radius
     *
     * @param radius float (0f-50f)
     */
    public void setBlurRadius(float radius) {
        blurRadius = clamp(radius, 0f, 50f);
        updateGlass();
    }

    /**
     * Set whether the View is draggable or not
     *
     * @param enabled boolean
     */
    public void setDraggableEnabled(boolean enabled) {
        draggableEnabled = enabled;
        if (!enabled && motion != null) motion.stopTracking();
    }

    /**
     * Set whether elastic effect is needed or not
     *
     * @param enabled boolean
     */
    public void setElasticEnabled(boolean enabled) {
        elasticEnabled = enabled;
        if (!enabled && motion != null) motion.stopTracking();
    }

    /**
     * Set whether the touch effect (iOS style press animation) is enabled
     *
     * @param enabled boolean
     */
    public void setTouchEffectEnabled(boolean enabled) {
        touchEffectEnabled = enabled;
        if (!enabled && pressed) release();
    }

    private void updateGlass() {
        if (glass != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) glass.invalidateEffect();
        super.invalidate();
    }

    /**
     * Draws the glass again and also what is behind it. Changes behind the glass are noticed by
     * themselves, unless a parent of the bound view was drawn by hand to a hardware canvas since.
     */
    @Override
    public void invalidate() {
        super.invalidate();
        if (glass != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) glass.invalidateSource();
    }

    float effectiveCornerRadius() {
        return Math.min(cornerRadius, Math.min(getWidth(), getHeight()) / 2f);
    }

    private void updateClip() {
        float radius = effectiveCornerRadius();
        clip.rewind();
        clip.addRoundRect(0, 0, getWidth(), getHeight(), radius, radius, Path.Direction.CW);
    }

    /** Unlike Math.min and Math.max, never lets a NaN through. */
    private static float clamp(float value, float min, float max) {
        return value > min ? Math.min(value, max) : min;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        updateClip();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        measureChildren(widthMeasureSpec, heightMeasureSpec);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int left = getPaddingLeft(), top = getPaddingTop();
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child.getVisibility() != GONE) {
                child.layout(left, top, left + child.getMeasuredWidth(), top + child.getMeasuredHeight());
            }
        }
    }

    @Override
    protected void dispatchDraw(@NonNull Canvas canvas) {
        int save = canvas.save();
        canvas.clipPath(clip);
        if (glass != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) glass.draw(canvas);
        super.dispatchDraw(canvas);
        if (pressed) drawGlow(canvas);
        canvas.restoreToCount(save);
    }

    private void drawGlow(Canvas canvas) {
        if (glow == null) {
            glow = new RadialGradient(0f, 0f, 1f, Color.argb(60, 255, 255, 255), Color.TRANSPARENT, Shader.TileMode.CLAMP);
            glowMatrix = new Matrix();
            glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        }
        float radius = Math.max(getWidth(), getHeight()) * 0.8f;
        glowMatrix.setScale(radius, radius);
        glowMatrix.postTranslate(glowX, glowY);
        glow.setLocalMatrix(glowMatrix);
        glowPaint.setShader(glow);
        canvas.drawRect(0, 0, getWidth(), getHeight(), glowPaint);
    }

    private ElasticMotion motion() {
        if (motion == null) motion = new ElasticMotion(this);
        return motion;
    }

    private void release() {
        pressed = false;
        motion().scaleTo(1f);
        super.invalidate();
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (!draggableEnabled && !touchEffectEnabled) return super.onTouchEvent(e);
        if (elasticEnabled) motion().onTouch(e);

        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (touchEffectEnabled) {
                    pressed = true;
                    motion().scaleTo(1.02f);
                    moveGlow(e);
                }
                downX = e.getRawX();
                downY = e.getRawY();
                startTx = getTranslationX();
                startTy = getTranslationY();
                break;
            case MotionEvent.ACTION_MOVE:
                if (touchEffectEnabled) moveGlow(e);
                if (draggableEnabled) dragTo(startTx + e.getRawX() - downX, startTy + e.getRawY() - downY);
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (pressed) release();
                break;
        }

        if (!draggableEnabled) super.onTouchEvent(e);
        return true;
    }

    private void moveGlow(MotionEvent e) {
        glowX = e.getX();
        glowY = e.getY();
        super.invalidate();
    }

    /** Keeps the view inside its parent or, if it is the larger one, keeps the parent covered. */
    private void dragTo(float tx, float ty) {
        ViewParent parent = getParent();
        if (parent instanceof View && ((View) parent).getWidth() > 0 && ((View) parent).getHeight() > 0) {
            tx = clampToParent(tx, getLeft(), getWidth(), ((View) parent).getWidth());
            ty = clampToParent(ty, getTop(), getHeight(), ((View) parent).getHeight());
        }
        setTranslationX(tx);
        setTranslationY(ty);
    }

    static float clampToParent(float translation, int start, int size, int parentSize) {
        float atStart = -start, atEnd = parentSize - start - size;
        return clamp(translation, Math.min(atStart, atEnd), Math.max(atStart, atEnd));
    }
}
