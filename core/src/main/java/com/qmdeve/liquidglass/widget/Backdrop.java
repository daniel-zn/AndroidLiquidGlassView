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

import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;

import androidx.annotation.RequiresApi;

/**
 * What is behind a view, blurred, together with its average colours. Each step is redone only when
 * something it depends on changed: the source, the blurred copy, and the effect on top of it.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
abstract class Backdrop implements ViewTreeObserver.OnDrawListener {
    final ViewGroup host;
    /** Shows the effect. It is larger than the host by the margin on each side. */
    final RenderNode node = new RenderNode("LiquidGlass");
    /** The average colours, each in a slot of its own. */
    final RenderNode averages = new RenderNode("LiquidGlassAverages");
    /** Where in the node the source is, inset by half a pixel. */
    final RectF bounds = new RectF();
    private final GlassSource source;
    private final RenderNode blurred = new RenderNode("LiquidGlassBackdrop");
    private final int[] location = new int[2];
    private int x, y, version, width, height, margin, coarse = 1;
    private float blur;

    Backdrop(ViewGroup host, ViewGroup target) {
        for (ViewParent v = host; v != null; v = v.getParent()) {
            if (v == target) throw new IllegalArgumentException("A glass cannot sample a view that contains it");
        }
        this.host = host;
        source = GlassSource.acquire(target);
        host.getViewTreeObserver().addOnDrawListener(this);
        synchronized (Shaders.class) {
            averages.setRenderEffect(RenderEffect.createRuntimeShaderEffect(Shaders.average(), "content"));
        }
    }

    /** Must be called while the host is still attached. */
    void release() {
        host.getViewTreeObserver().removeOnDrawListener(this);
        node.discardDisplayList();
        averages.discardDisplayList();
        blurred.discardDisplayList();
        source.release();
    }

    void invalidateSource() {
        source.invalidate();
    }

    void draw(Canvas canvas) {
        canvas.drawRenderNode(node);
    }

    /** Runs right before the window draws, once everything in it is in its final state. */
    @Override
    public final void onDraw() {
        source.poll(host);
        // A view that fades out is hidden but still drawn. The system drops the recording after that.
        if (host.getWidth() > 0 && host.getHeight() > 0 && (host.isShown() || node.hasDisplayList())) update();
    }

    /** Describes the current state with {@link #sample} and sets the effect of the node if it changed. */
    abstract void update();

    /**
     * Brings the backdrop up to date.
     *
     * @param areas parts of the host, with four values each, to get the average colours of
     * @return whether anything changed
     */
    boolean sample(int margin, float blurRadius, int[] areas, boolean areasChanged) {
        int width = host.getWidth() + 2 * margin, height = host.getHeight() + 2 * margin;
        boolean resized = width != this.width || height != this.height || margin != this.margin;
        this.width = width;
        this.height = height;
        node.setPosition(-margin, -margin, width - margin, height - margin);
        this.margin = margin;
        if (blurRadius != blur) {
            blur = blurRadius;
            // As coarse as the blur makes it anyway. Up to 4 pixels the system blurs without any detours.
            // Its radius is not quite proportional to the deviation.
            float deviation = blur > 0.01f ? blur * 0.57735f + 0.5f : 0;
            int coarse = deviation <= 4 ? 1 : deviation <= 8 ? 2 : 4;
            resized |= coarse != this.coarse;
            this.coarse = coarse;
            float radius = (deviation / coarse - 0.5f) / 0.57735f;
            blurred.setRenderEffect(deviation > 0 ? RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP) : null);
        }

        int current = source.record();
        source.locate(host, location);
        boolean changed = resized || current != version || location[0] != x || location[1] != y || !blurred.hasDisplayList();
        if (changed) {
            version = current;
            x = location[0];
            y = location[1];
            // Only what is on the source, so that the blur continues the colours at its edges. The
            // pixels stay where they are on the source when the glass moves, or they would flicker.
            int targetWidth = source.target.getWidth(), targetHeight = source.target.getHeight();
            int columns = Math.min(coarse, targetWidth), rows = Math.min(coarse, targetHeight);
            int left = first(x - margin, targetWidth, columns), top = first(y - margin, targetHeight, rows);
            blurred.setPosition(0, 0, count(x - margin + width, targetWidth, columns, left), count(y - margin + height, targetHeight, rows, top));
            blurred.setPivotX(0);
            blurred.setPivotY(0);
            blurred.setScaleX(columns);
            blurred.setScaleY(rows);
            blurred.setTranslationX(margin - x + left * columns);
            blurred.setTranslationY(margin - y + top * rows);
            // Row 8 is the first one below the slots.
            bounds.left = Math.min(Math.max(margin - x, Shaders.SLOT) + 0.5f, width - 0.5f);
            bounds.top = Math.min(Math.max(margin - y, Shaders.SLOT) + 0.5f, height - 0.5f);
            bounds.right = Math.max(Math.min(margin - x + targetWidth / columns * columns, width) - 0.5f, bounds.left);
            bounds.bottom = Math.max(Math.min(margin - y + targetHeight / rows * rows, height) - 0.5f, bounds.top);
            Canvas canvas = blurred.beginRecording();
            canvas.translate(-left, -top);
            canvas.scale(1f / columns, 1f / rows);
            canvas.drawRenderNode(source.node);
            blurred.endRecording();
        }
        if (changed || areasChanged || !node.hasDisplayList() || !averages.hasDisplayList()) {
            changed = true;
            int slots = areas.length / 4, slot = Shaders.SLOT;
            averages.setPosition(0, 0, slots * slot, slot);
            Canvas canvas = averages.beginRecording();
            for (int i = 0; i < slots; i++) {
                int areaWidth = areas[4 * i + 2], areaHeight = areas[4 * i + 3];
                if (areaWidth <= 0 || areaHeight <= 0) continue;
                int save = canvas.save();
                canvas.translate(i * slot, 0);
                canvas.clipRect(0, 0, slot, slot);
                canvas.scale((float) slot / areaWidth, (float) slot / areaHeight);
                canvas.translate(-margin - areas[4 * i], -margin - areas[4 * i + 1]);
                canvas.drawRenderNode(blurred);
                canvas.restoreToCount(save);
            }
            averages.endRecording();

            canvas = node.beginRecording();
            canvas.save();
            canvas.clipOutRect(0, 0, slots * slot, slot);
            canvas.drawRenderNode(blurred);
            canvas.restore();
            canvas.drawRenderNode(averages);
            node.endRecording();
        }
        return changed;
    }

    /** The first pixel to draw of a source with the given size, if each covers that many of its pixels. */
    static int first(int start, int size, int coarse) {
        return Math.min(Math.max(Math.floorDiv(start, coarse), 0), Math.max(size / coarse - 1, 0));
    }

    /** How many to draw from there. None of them is only partly on the source. */
    static int count(int end, int size, int coarse, int first) {
        return Math.max(Math.min(-Math.floorDiv(-end, coarse), size / coarse) - first, 1);
    }

    /**
     * Lets glass spread beyond its view, for the shadow and for motion. Views can only stop clipping
     * all of their children, so the other ones that are there now get a clip of their own.
     */
    static void showOverflow(View view) {
        if (!(view.getParent() instanceof ViewGroup)) return;
        ViewGroup parent = (ViewGroup) view.getParent();
        if (!parent.getClipChildren()) return;
        parent.setClipChildren(false);
        for (int i = 0; i < parent.getChildCount(); i++) {
            View child = parent.getChildAt(i);
            if (child == view || child.getClipBounds() != null || child instanceof LiquidGlassView
                    || child instanceof LiquidGlassContainer || child instanceof LensControl) continue;
            child.setClipBounds(new Rect(0, 0, child.getWidth(), child.getHeight()));
            child.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) ->
                    v.setClipBounds(new Rect(0, 0, right - left, bottom - top)));
        }
    }
}
