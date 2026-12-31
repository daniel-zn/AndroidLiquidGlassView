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
            "rim", "hairline", "touch", "shadow", "glint"};
    /** Those that the shadow needs. */
    private static final List<String> BELOW = Arrays.asList("neck", "light", "shadow", "glint");
    private static final int[] SIZES = {4, 1, 1, 1, 1, 3, 2, 4, 2, 4, 3, 1};

    private final List<LiquidGlassView> shapes = new ArrayList<>();
    private final RenderNode shadow = new RenderNode("LiquidGlassShadow");
    private final float density, contrast;
    private float[] uniforms = {}, uploaded = {};
    private int[] areas = {}, sampled = {};
    /** 0 for dark glass, 1 for light glass, and whether that is decided or only a preference. */
    float appearance, decided, turn;
    /** How much of the glass is its own colour. */
    float veil;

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
        float size = 0, presence = 0, room = 0, depth = Float.MAX_VALUE;
        LiquidGlassView touched = look;
        for (LiquidGlassView shape : shapes) {
            presence = Math.max(presence, shape.presence);
            // Large glass is thick. When it separates from a small one, that takes up more and more of it.
            size = Math.max(size, Math.min(shape.getWidth(), shape.getHeight()) / density * (shapes.size() == 1 ? 1 : Math.min(shape.presence, 1)));
            float scaleX = shape == host ? 1 : Math.abs(shape.getScaleX()), scaleY = shape == host ? 1 : Math.abs(shape.getScaleY());
            room = Math.max(room, shape.room() * Math.max(scaleX, scaleY));
            float half = Math.min(shape.getWidth() * scaleX, shape.getHeight() * scaleY) / 2;
            depth = Math.min(depth, clear ? -Shaders.MIRROR * density : visibleDepth(Math.min(bevel(shape, half, false), half), bend(shape, half, false) * Math.min(shape.presence, 1)));
            if (shape.glow > touched.glow) touched = shape;
        }
        float thickness = Math.min(Math.max((size - 40) / 200, 0), 1);
        float blur = Float.isNaN(look.blurRadius) ? clear ? 0 : blurRadius(Math.max(18.6f * (float) Math.pow(thickness, 0.8), 1.5f) * density) : look.blurRadius;

        int capacity = Shaders.capacity(shapes.size());
        // Beyond twice its standard deviation, the blur hardly reaches. Clear glass also shows what is next
        // to it, frosted glass only what is further inside. The average colours need space as well.
        int margin = Math.max((int) Math.ceil(clear ? room * density + 1.2f * blur - depth : Math.max(room * density, 1.2f * blur - depth)) + Shaders.SLOT + 1,
                (Shaders.SLOT * capacity - host.getWidth() + 1) / 2);
        if (areas.length != 4 * capacity) {
            areas = new int[4 * capacity];
            uniforms = new float[PER_SHAPE * capacity + 27];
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
        // A large area that flips would be a distraction, so it follows the system. Clear glass cannot: it is too
        // thin to make up for what is behind it.
        decided = automatic && (clear || Math.min(look.getWidth(), look.getHeight()) <= 96 * density) ? 0 : 1;
        // Clear glass is dark for as long as white content has a contrast of 4.5 on it.
        turn = clear ? 0.6f : 0.44f;

        float shadowOpacity = look.shadowEnabled ? 0.05f + 0.04f * thickness : 0;
        float shadowRadius = Math.min(Math.max(size * 0.6f, 12), 40) * density, shadowOffset = 4 * density;
        // A multiple of its pixels, so that they never shift against the glass.
        int coarse = Shaders.COARSE, shadowMargin = ((int) Math.ceil((shadowRadius + shadowOffset + room * density) / coarse) + 1) * coarse;
        // On clear glass, just enough for content to be legible. A third darker, or lighter over white.
        veil = !clear ? 0.56f : look.veiled ? 0.3f : 0;
        veil += (0.92f - veil) * contrast;
        double angle = Math.toRadians(look.lightAngle());
        int at = PER_SHAPE * capacity;
        at = put(at, bounds.left, bounds.top, bounds.right, bounds.bottom);
        at = put(at, neck, Float.isNaN(look.dispersion) ? clear ? 0.7f : 0.35f : look.dispersion, veil, clear ? 0 : 0.06f * thickness);
        uniforms[at++] = appearance;
        at = put(at, decided, turn, (float) Math.sin(angle), (float) -Math.cos(angle));
        at = put(at, clear ? 0.8f : 0.5f, clear ? 0.8f : Math.min(0.15f + 1.6f * thickness * thickness, 0.7f), clear ? 0.12f : 0.35f, density);
        float glowX = margin + touched.glowX, glowY = margin + touched.glowY;
        if (touched != host) {
            glowX += touched.getLeft() + touched.getTranslationX();
            glowY += touched.getTop() + touched.getTranslationY();
        }
        at = put(at, 0.6f * density, 0.24f + 0.42f * contrast - shadowOpacity, glowX, glowY);
        at = put(at, Math.max(touched.glowRadius, 1), touched.glow, shadowOpacity, shadowRadius);
        uniforms[at] = shadowOffset;
        uniforms[at + 1] = clear ? 0.4f : 0;

        if (!Arrays.equals(uniforms, uploaded)) {
            uploaded = uniforms.clone();
            changed = true;
            createEffects(capacity, clear, margin - shadowMargin);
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
        LiquidGlassView from = view.presence == 1 || view == host ? null : ((LiquidGlassContainer) host).closestTo(view);
        if (from != null) {
            // Separates from the closest one like a drop, and takes its content along.
            view.partFrom(from);
            float towardsX = LiquidGlassContainer.centreX(from) - x, towardsY = LiquidGlassContainer.centreY(from) - y;
            float there = Math.max(view.presence, 0), beyond = Math.max(there - 1, 0);
            float back = Math.min(there, 1) < 1 ? 1 - there
                    : -GlassMotion.limited(beyond, GlassMotion.OVERSHOOT * density / Math.max((float) Math.hypot(towardsX, towardsY), 1));
            view.budX = towardsX * back;
            view.budY = towardsY * back;
            view.budScale = there < 1 ? 0.25f + 0.75f * there
                    : 1 + GlassMotion.limited(1.4f * beyond, 2 * GlassMotion.OVERGROW * density / Math.max(halfWidth, halfHeight) / 2);
            x += view.budX;
            y += view.budY;
            halfWidth *= view.budScale;
            halfHeight *= view.budScale;
        }

        float half = Math.min(halfWidth, halfHeight);
        float radius = Math.max(Math.min(view.cornerRadius, half), 0.01f);
        float bevel = Math.min(bevel(view, half, clear), half), bend = bend(view, half, clear);
        float reach = LiquidGlassView.cornerReach(radius, half);
        put(4 * i, margin + x, margin + y, halfWidth, halfHeight);
        put(4 * (capacity + i), bevel, bend, Math.min(Math.max(view.presence, 0), 1), view.gloss);
        put(4 * (2 * capacity + i), view.tintRed, view.tintGreen, view.tintBlue, view.tintAlpha);
        putCorner(i, capacity, reach, LiquidGlassView.cornerExponent(radius, reach), Math.max(radius, bevel));
    }

    /** Width of the curved edge. */
    private float bevel(LiquidGlassView view, float half, boolean clear) {
        if (!Float.isNaN(view.refractionHeight)) return view.refractionHeight;
        return clear ? Math.min(0.8f * half, 34 * density) : Math.min(0.5f * half, 20 * density);
    }

    /** How far it moves the light. */
    private float bend(LiquidGlassView view, float half, boolean clear) {
        if (!Float.isNaN(view.refractionOffset)) return view.refractionOffset;
        return clear ? Math.min(0.55f * half, 30 * density) : Math.min(0.73f * half, 34 * density);
    }

    /** How far from its edge the closest thing is that a glass shows, see proofs/invariants.py. */
    static float visibleDepth(float bevel, float bend) {
        return bend > 0 && bevel > 0 ? bevel + bend - (float) Math.sqrt(bevel * bevel / 0.98 + bend * bend) : 0;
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

    private void createEffects(int capacity, boolean clear, float origin) {
        synchronized (Shaders.class) {
            RuntimeShader glass = Shaders.glass(capacity, clear), shadow = Shaders.shadow(capacity);
            int at = 0;
            for (String name : new String[]{"shape", "edge", "tint", "corner"}) {
                float[] values = Arrays.copyOfRange(uniforms, at, at += (name.equals("corner") ? 3 : 4) * capacity);
                glass.setFloatUniform(name, values);
                shadow.setFloatUniform(name, values);
            }
            for (int i = 0; i < NAMES.length; i++) {
                float[] values = Arrays.copyOfRange(uniforms, at, at += SIZES[i]);
                if (!NAMES[i].equals("glint")) glass.setFloatUniform(NAMES[i], values);
                if (BELOW.contains(NAMES[i])) shadow.setFloatUniform(NAMES[i], values);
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
