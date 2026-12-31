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
import android.content.res.Configuration;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.Build;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.widget.FrameLayout;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;

import com.qmdeve.liquidglass.R;

/**
 * A control with a part that moves along a track. That part is plain at rest. While it is touched
 * it lifts off and becomes a clear lens over the track.
 */
abstract class LensControl extends FrameLayout {
    /** How far the lens spreads to each side at most, in dp. */
    private static final float STRETCH = 12;

    final float density = getResources().getDisplayMetrics().density;
    final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    /** Along the track, from 0 to 1. */
    final Spring position = new Spring(0, 0.35f, 0.8f);
    final Spring lift = new Spring(0, 0.35f, 0.65f);
    private final Spring stretch = new Spring(0, 0.4f, 0.45f);
    final Motion motion = new Motion(this, this::apply, position, lift, stretch);
    final LiquidGlassView lens;
    /** Draws the track on the screen, except for what the lens covers. */
    final View track;
    /** Draws the track for the lens. Its own drawing never reaches the screen. */
    private final Mirror mirror;
    private final Path hole = new Path();
    private VelocityTracker velocity;
    private float grabbed;
    private boolean touching, dragging;
    int accent;

    LensControl(Context context, AttributeSet attrs, int defStyleAttr, @ColorInt int accent) {
        super(context, attrs, defStyleAttr);
        setClipChildren(false);
        setClipToPadding(false);
        try (LiquidGlassView.Attributes a = new LiquidGlassView.Attributes(
                context.obtainStyledAttributes(attrs, R.styleable.LiquidGlassControl, defStyleAttr, 0))) {
            TypedArray values = a.values;
            this.accent = values.getColor(R.styleable.LiquidGlassControl_liquidGlassAccentColor, accent);
        }
        track = new Track(context);
        mirror = new Mirror(context);
        mirror.setVisibility(INVISIBLE);
        lens = new LiquidGlassView(context);
        lens.setStyle(LiquidGlassView.STYLE_CLEAR);
        lens.setLightAngle(0);
        lens.setBlurRadius(0);
        lens.veiled = false;
        lens.lensRoom = STRETCH + 2;  // the lift overshoots a little
        lens.setCornerRadius(Float.MAX_VALUE);
        lens.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        addParts();
        addView(mirror, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        addView(lens, new LayoutParams(0, 0));
        lens.bind(mirror);
    }

    /** Adds the track. */
    void addParts() {
        addView(track, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
    }

    /** Size of the lens at rest and when lifted, in px. */
    abstract float lensWidth(boolean lifted);

    abstract float lensHeight(boolean lifted);

    /** Draws the track as seen directly or through the lens. */
    abstract void drawTrack(Canvas canvas, boolean throughLens);

    /** The user moved the lens to the given position. */
    abstract void onMoved(float position, boolean released);

    /** The user tapped the given place. */
    abstract void onTapped(float x);

    /** Applies everything that changes while the lens lifts. The lift may overshoot a little. */
    void onLift(float lift) {
        lens.tintAlpha = 1 - LiquidGlassView.clamp(lift, 0, 1);
        lens.gloss = LiquidGlassView.clamp(lift, 0, 1);
    }

    /** Horizontal centre of the lens for a position. */
    float centre(float position) {
        float half = lensWidth(false) / 2;
        return half + position * (getWidth() - 2 * half);
    }

    float positionAt(float x) {
        return LiquidGlassView.clamp((x - centre(0)) / Math.max(centre(1) - centre(0), 1), 0, 1);
    }

    /** How far the finger has to move for a drag. Less is a tap. */
    float slop() {
        return 6 * density;
    }

    boolean night() {
        return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    void moveTo(float position, boolean animated) {
        this.position.target = position;
        if (animated && isLaidOut()) {
            motion.start();
        } else {
            this.position.settle();
            apply();
        }
    }

    /** Set the color of the active part */
    public void setAccentColor(@ColorInt int color) {
        accent = color;
        redraw();
    }

    void redraw() {
        track.invalidate();
        lens.invalidate();
    }

    private void apply() {
        // Lands only after it arrived.
        if (!touching && Math.abs(position.value - position.target) < 0.02f) lift.target = 0;
        float width = lensWidth(true), height = lensHeight(true);
        if (getWidth() == 0 || width == 0) return;
        float s = LiquidGlassView.clamp(stretch.value, -1, 1), along = 1 + Math.abs(s) * Math.min(0.35f, 2 * STRETCH * density / width);
        lens.flexX = (lensWidth(false) + (width - lensWidth(false)) * lift.value) / width * (s > 0 ? along : 1 / along);
        lens.flexY = (lensHeight(false) + (height - lensHeight(false)) * lift.value) / height * (s > 0 ? 1 / along : along);
        lens.setTranslationX(centre(position.value) - width / 2);
        lens.setTranslationY((getHeight() - height) / 2);
        onLift(lift.value);
        redraw();
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        LayoutParams params = (LayoutParams) lens.getLayoutParams();
        params.width = Math.round(lensWidth(true));
        params.height = Math.round(lensHeight(true));
        lens.measure(MeasureSpec.makeMeasureSpec(params.width, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(params.height, MeasureSpec.EXACTLY));
        super.onLayout(changed, l, t, r, b);
        apply();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Backdrop.showOverflow(this);
    }

    @Override
    protected void onDetachedFromWindow() {
        release();
        motion.stop();
        super.onDetachedFromWindow();
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        return true;
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (!isEnabled()) return false;
        float x = e.getX();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                touching = true;
                dragging = false;
                velocity = VelocityTracker.obtain();
                velocity.addMovement(e);
                grabbed = x;
                lift.target = 1;
                motion.start();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!touching) return true;
                velocity.addMovement(e);
                if (!dragging && Math.abs(x - grabbed) > slop()) {
                    dragging = true;
                    getParent().requestDisallowInterceptTouchEvent(true);
                    // The lens stays where it was grabbed, or comes to the finger.
                    float offset = centre(position.value) - grabbed;
                    grabbed = Math.abs(offset) < lensWidth(true) / 2 ? offset : 0;
                }
                if (dragging) {
                    position.target = positionAt(x + grabbed);
                    if (Math.abs(centre(position.target) - centre(position.value)) < lensWidth(false)) position.settle();
                    velocity.computeCurrentVelocity(1000);
                    motion.pull(stretch, GlassMotion.stretch(velocity.getXVelocity() / density, 0));
                    onMoved(position.target, false);
                    motion.start();
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (touching) {
                    if (dragging) onMoved(position.target, true);
                    else onTapped(x);
                }
                release();
                return true;
            case MotionEvent.ACTION_CANCEL:
                if (dragging) onMoved(position.target, true);
                release();
                return true;
        }
        return true;
    }

    private void release() {
        if (!touching) return;
        touching = dragging = false;
        stretch.target = 0;
        stretch.until = 0;
        velocity.recycle();
        velocity = null;
        motion.start();
    }

    private final class Track extends View {
        Track(Context context) {
            super(context);
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            // The lens shows this part itself, bent. Without this both would be visible.
            if (lens.hasEffects(canvas) && lift.value > 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                float width = lens.getWidth() * lens.flexX, height = lens.getHeight() * lens.flexY;
                LiquidGlassView.outline(hole, width, height, Float.MAX_VALUE);
                hole.offset(lens.getTranslationX() + (lens.getWidth() - width) / 2, lens.getTranslationY() + (lens.getHeight() - height) / 2);
                canvas.clipOutPath(hole);
            }
            drawTrack(canvas, false);
        }
    }

    private final class Mirror extends FrameLayout {
        Mirror(Context context) {
            super(context);
            setWillNotDraw(false);
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            drawTrack(canvas, true);
        }
    }
}
