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

import android.app.UiModeManager;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.RuntimeShader;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.RequiresApi;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Draws one glass, or all glasses of a container as a single one. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
final class GlassRenderer extends Backdrop {
    private static final int PER_SHAPE = 15;
    private static final String[] NAMES = {"bounds", "neck", "dispersion", "veil", "spill", "appearance", "light",
            "rim", "hairline", "shadow", "touch"};
    private static final int[] SIZES = {4, 1, 1, 1, 1, 2, 2, 3, 2, 3, 4};

    private final List<LiquidGlassView> shapes = new ArrayList<>();
    private final RenderNode shadow = new RenderNode("LiquidGlassShadow");
    private final float density, contrast;
    private float[] uniforms = {}, uploaded = {};
    private int[] areas = {}, sampled = {};
    /** 0 for dark glass, 1 for light glass, and whether that is decided or only a preference. */
    float appearance, decided;

    GlassRenderer(ViewGroup host, ViewGroup target) {
        super(host, target);
        density = host.getResources().getDisplayMetrics().density;
        contrast = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
                ? Math.max(host.getContext().getSystemService(UiModeManager.class).getContrast(), 0f) : 0f;
    }

    @Override
    void update() {
        shapes.clear();
        float neck = 0;
        if (host instanceof LiquidGlassContainer) {
            neck = ((LiquidGlassContainer) host).collect(shapes);
        } else {
            shapes.add((LiquidGlassView) host);
        }
        if (shapes.isEmpty()) {
            node.discardDisplayList();
            shadow.discardDisplayList();
            return;
        }

        // The first one decides on everything that all of them have to share.
        LiquidGlassView look = shapes.get(0);
        boolean clear = look.style == LiquidGlassView.STYLE_CLEAR;
        float size = Math.min(look.getWidth(), look.getHeight()) / density;
        float thickness = Math.min(Math.max((size - 40) / 200, 0), 1);
        float presence = 0, room = 0;
        LiquidGlassView touched = look;
        for (LiquidGlassView shape : shapes) {
            presence = Math.max(presence, shape.presence);
            room = Math.max(room, shape.room() * (shape == host ? 1 : Math.max(Math.abs(shape.getScaleX()), Math.abs(shape.getScaleY()))));
            if (shape.glow > touched.glow) touched = shape;
        }
        float blur = Float.isNaN(look.blurRadius) ? blurRadius((clear ? 1.2f : 3 + 9 * thickness) * density) : look.blurRadius;

        int capacity = Shaders.capacity(shapes.size());
        // Beyond twice its standard deviation, the blur hardly reaches. The average colours need space as well.
        int margin = Math.max((int) Math.ceil(Math.max(room * density, 1.2f * blur)) + Shaders.SLOT + 1,
                (Shaders.SLOT * capacity - host.getWidth() + 1) / 2);
        if (areas.length != 4 * capacity) {
            areas = new int[4 * capacity];
            uniforms = new float[PER_SHAPE * capacity + 24];
        }
        for (int i = 0; i < capacity; i++) {
            if (i < shapes.size()) describe(i, capacity, margin, clear);
            else describeNothing(i, capacity);
        }
        boolean areasChanged = !Arrays.equals(areas, sampled);
        if (areasChanged) sampled = areas.clone();
        boolean changed = sample(margin, blur * Math.min(presence, 1), areas, areasChanged);

        boolean night = (host.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        boolean automatic = look.appearance == LiquidGlassView.APPEARANCE_AUTO;
        appearance = (automatic ? night : look.appearance == LiquidGlassView.APPEARANCE_DARK) ? 0 : 1;
        // A large area that flips would be a distraction, so it follows the system.
        decided = automatic && size <= 96 ? 0 : 1;

        float shadowOpacity = look.shadowEnabled ? 0.05f + 0.04f * thickness : 0;
        float shadowRadius = Math.min(Math.max(size * 0.6f, 12), 40) * density, shadowOffset = 4 * density;
        // A multiple of its pixels, so that they never shift against the glass.
        int coarse = Shaders.COARSE, shadowMargin = ((int) Math.ceil((shadowRadius + shadowOffset + room * density) / coarse) + 1) * coarse;
        float veil = clear ? 0 : 0.56f;
        double angle = Math.toRadians(look.lightAngle());
        int at = PER_SHAPE * capacity;
        at = put(at, bounds.left, bounds.top, bounds.right, bounds.bottom);
        at = put(at, neck, look.dispersion, veil + (0.92f - veil) * contrast, clear ? 0 : 0.06f * thickness);
        at = put(at, appearance, decided, (float) Math.sin(angle), (float) -Math.cos(angle));
        at = put(at, clear ? 0.8f : 0.7f, clear ? 0.12f : 0.35f, density, 0.6f * density);
        at = put(at, 0.34f + 0.6f * contrast - shadowOpacity, shadowOpacity, shadowRadius, shadowOffset);
        put(at, margin + touched.glowX, margin + touched.glowY, Math.max(touched.glowRadius, 1), touched.glow);
        if (touched != host) {
            uniforms[at] += touched.getLeft() + touched.getTranslationX();
            uniforms[at + 1] += touched.getTop() + touched.getTranslationY();
        }

        if (!Arrays.equals(uniforms, uploaded)) {
            uploaded = uniforms.clone();
            changed = true;
            createEffects(capacity, margin - shadowMargin);
        }
        if (!look.shadowEnabled) shadow.discardDisplayList();
        else if (changed || !shadow.hasDisplayList()) recordShadow(shadowMargin);
        if (changed) {
            GlassSource.contentChanged(host);
            if (look.changed != null) look.changed.run();
            for (int i = 0; i < shapes.size(); i++) shapes.get(i).updateInk(this, i);
        }
    }

    private int put(int at, float a, float b, float c, float d) {
        uniforms[at] = a;
        uniforms[at + 1] = b;
        uniforms[at + 2] = c;
        uniforms[at + 3] = d;
        return at + 4;
    }

    private void describe(int i, int capacity, int margin, boolean clear) {
        LiquidGlassView view = shapes.get(i);
        float width = view.getWidth(), height = view.getHeight(), left = 0, top = 0, scaleX = 1, scaleY = 1;
        if (view != host) {
            scaleX = Math.abs(view.getScaleX());
            scaleY = Math.abs(view.getScaleY());
            left = view.getLeft() + view.getTranslationX() + view.getPivotX() * (1 - view.getScaleX());
            top = view.getTop() + view.getTranslationY() + view.getPivotY() * (1 - view.getScaleY());
        }
        areas[4 * i] = Math.round(left - width * scaleX / 4);
        areas[4 * i + 1] = Math.round(top - height * scaleY / 4);
        areas[4 * i + 2] = Math.round(1.5f * width * scaleX);
        areas[4 * i + 3] = Math.round(1.5f * height * scaleY);

        float x = left + scaleX * (width / 2 + view.shiftX), y = top + scaleY * (height / 2 + view.shiftY);
        float halfWidth = Math.max(width * scaleX * view.flexX / 2, 0.5f);
        float halfHeight = Math.max(height * scaleY * view.flexY / 2, 0.5f);
        view.budX = view.budY = 0;
        view.budScale = 1;
        if (view.presence < 1 && shapes.size() > 1) {
            // Separates from the closest one like a drop, and takes its content along.
            LiquidGlassView from = closest(view);
            float there = Math.max(view.presence, 0);
            view.budX = (centreX(from) - x) * (1 - there);
            view.budY = (centreY(from) - y) * (1 - there);
            view.budScale = 0.4f + 0.6f * there;
            x += view.budX;
            y += view.budY;
            halfWidth *= view.budScale;
            halfHeight *= view.budScale;
        }

        float half = Math.min(halfWidth, halfHeight);
        float radius = Math.max(Math.min(view.cornerRadius, half), 0.01f);
        float bevel = Float.isNaN(view.refractionHeight) ? clear ? Math.min(0.3f * half, 16 * density) : Math.min(0.4f * half, 20 * density)
                : Math.min(view.refractionHeight, half);
        float bend = Float.isNaN(view.refractionOffset) ? Math.min(0.8f * half, 40 * density) : view.refractionOffset;
        float reach = LiquidGlassView.cornerReach(radius, half);
        put(4 * i, margin + x, margin + y, halfWidth, halfHeight);
        put(4 * (capacity + i), bevel, bend, Math.min(Math.max(view.presence, 0), 1), view.gloss);
        put(4 * (2 * capacity + i), view.tintRed, view.tintGreen, view.tintBlue, view.tintAlpha);
        putCorner(i, capacity, reach, LiquidGlassView.cornerExponent(radius, reach), Math.max(radius, bevel));
    }

    /** Somewhere far away. */
    private void describeNothing(int i, int capacity) {
        areas[4 * i + 2] = 0;
        put(4 * i, -1e5f, -1e5f, 1, 1);
        put(4 * (capacity + i), 1, 0, 0, 0);
        put(4 * (2 * capacity + i), 0, 0, 0, 0);
        putCorner(i, capacity, 1, 2, 1);
    }

    private void putCorner(int i, int capacity, float reach, float exponent, float normalRadius) {
        int at = 12 * capacity + 3 * i;
        uniforms[at] = reach;
        uniforms[at + 1] = exponent;
        uniforms[at + 2] = normalRadius;
    }

    private LiquidGlassView closest(LiquidGlassView view) {
        LiquidGlassView closest = view;
        double shortest = Double.MAX_VALUE;
        for (LiquidGlassView other : shapes) {
            if (other == view || other.presence < view.presence) continue;
            double distance = Math.hypot(centreX(other) - centreX(view), centreY(other) - centreY(view));
            if (distance < shortest) {
                shortest = distance;
                closest = other;
            }
        }
        return closest;
    }

    private static float centreX(View view) {
        return view.getLeft() + view.getTranslationX() + view.getWidth() / 2f;
    }

    private static float centreY(View view) {
        return view.getTop() + view.getTranslationY() + view.getHeight() / 2f;
    }

    /** The radius that the system turns into the given standard deviation. */
    private static float blurRadius(float sigma) {
        return Math.max((sigma - 0.5f) * 1.7320508f, 0);
    }

    private void recordShadow(int margin) {
        int coarse = Shaders.COARSE, width = Math.max((host.getWidth() + 2 * margin) / coarse + 1, averages.getWidth());
        shadow.setPosition(-margin, -margin, width - margin, (host.getHeight() + 2 * margin) / coarse + 1 - margin);
        shadow.setPivotX(0);
        shadow.setPivotY(0);
        shadow.setScaleX(coarse);
        shadow.setScaleY(coarse);
        shadow.beginRecording().drawRenderNode(averages);
        shadow.endRecording();
    }

    private void createEffects(int capacity, float origin) {
        synchronized (Shaders.class) {
            RuntimeShader glass = Shaders.glass(capacity), shadow = Shaders.shadow(capacity);
            int at = 0;
            for (String name : new String[]{"shape", "edge", "tint", "corner"}) {
                float[] values = Arrays.copyOfRange(uniforms, at, at += (name.equals("corner") ? 3 : 4) * capacity);
                glass.setFloatUniform(name, values);
                shadow.setFloatUniform(name, values);
            }
            for (int i = 0; i < NAMES.length; i++) {
                float[] values = Arrays.copyOfRange(uniforms, at, at += SIZES[i]);
                glass.setFloatUniform(NAMES[i], values);
                if (NAMES[i].equals("neck") || NAMES[i].equals("shadow")) shadow.setFloatUniform(NAMES[i], values);
            }
            shadow.setFloatUniform("origin", origin, origin);
            node.setRenderEffect(RenderEffect.createRuntimeShaderEffect(glass, "content"));
            this.shadow.setRenderEffect(RenderEffect.createRuntimeShaderEffect(shadow, "content"));
        }
    }

    @Override
    void draw(Canvas canvas) {
        if (shadow.hasDisplayList()) canvas.drawRenderNode(shadow);
        super.draw(canvas);
    }

    @Override
    void release() {
        shadow.discardDisplayList();
        super.release();
    }
}
