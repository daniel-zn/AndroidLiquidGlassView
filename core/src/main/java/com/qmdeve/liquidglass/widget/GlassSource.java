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
import android.graphics.ColorFilter;
import android.graphics.PixelFormat;
import android.graphics.RenderNode;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;

import com.qmdeve.liquidglass.R;

import java.util.ArrayList;
import java.util.List;

/**
 * The recorded content of one sampled view. Every glass over that view shares it, and it is
 * recorded again only after the view changed.
 *
 * <p>The change signal is {@link View#isDirty()} at draw time. Anyone else who draws the view
 * clears that flag, so this sits in the view's overlay as an invisible drawable to notice. Only one
 * case leaves no trace: a view around it being drawn by hand to another hardware canvas.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
final class GlassSource extends Drawable implements View.OnAttachStateChangeListener {

    /** All sources in use on this UI thread. */
    private static final ThreadLocal<List<GlassSource>> ACTIVE = ThreadLocal.withInitial(ArrayList::new);

    final RenderNode node = new RenderNode("LiquidGlassSource");
    final ViewGroup target;
    private final int[] location = new int[2];
    private int users;
    private int version;
    boolean recording;
    private boolean stale = true;

    private GlassSource(ViewGroup target) {
        this.target = target;
        node.setClipToBounds(false);
        target.setTag(R.id.liquid_glass_source, this);
        target.getOverlay().add(this);
        // Otherwise a layout without background skips its overlay when it is drawn in software.
        target.setWillNotDraw(false);
        target.addOnAttachStateChangeListener(this);
        ACTIVE.get().add(this);
    }

    static GlassSource acquire(ViewGroup target) {
        GlassSource source = (GlassSource) target.getTag(R.id.liquid_glass_source);
        if (source == null) source = new GlassSource(target);
        source.users++;
        return source;
    }

    void release() {
        if (--users > 0) return;
        target.setTag(R.id.liquid_glass_source, null);
        target.getOverlay().remove(this);
        target.removeOnAttachStateChangeListener(this);
        ACTIVE.get().remove(this);
        node.discardDisplayList();
    }

    void invalidate() {
        stale = true;
    }

    /** Glass that changes does not make the views around it dirty, but they may be sampled as well. */
    static void contentChanged(View glass) {
        for (GlassSource source : ACTIVE.get()) {
            for (Object v = glass; v instanceof View && !source.stale; v = ((View) v).getParent()) {
                if (v == source.target) source.stale = true;
            }
        }
    }

    /** Must run for every frame of the host's window, even if the host itself is hidden. */
    void poll(View host) {
        stale |= target.isDirty() || target.getRootView() != host.getRootView() || inLayer();
    }

    /** View.buildLayer() clears the dirty flags without drawing, but only acts on layers. */
    private boolean inLayer() {
        for (ViewParent v = target; v instanceof View; v = v.getParent()) {
            if (((View) v).getLayerType() != View.LAYER_TYPE_NONE) return true;
        }
        return false;
    }

    /** Brings {@link #node} up to date and returns the version of its content. */
    int record() {
        int width = target.getWidth(), height = target.getHeight();
        if (width > 0 && height > 0 && (stale || !node.hasDisplayList())) {
            // This also draws the sources inside this one, which clears their flags.
            for (GlassSource source : ACTIVE.get()) source.stale |= source.target.isDirty();
            stale = false;
            version++;
            node.setPosition(0, 0, width, height);
            recording = true;
            Canvas canvas = node.beginRecording();
            try {
                // View.draw() leaves it to the caller to apply the view's own scroll offset.
                canvas.translate(-target.getScrollX(), -target.getScrollY());
                target.draw(canvas);
            } finally {
                node.endRecording();
                recording = false;
            }
        }
        return version;
    }

    /** Writes the position of the host relative to the sampled view. */
    void locate(View host, int[] out) {
        target.getLocationInWindow(location);
        host.getLocationInWindow(out);
        out[0] -= location[0];
        out[1] -= location[1];
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        if (!recording) stale = true;
    }

    @Override
    public void onViewAttachedToWindow(@NonNull View v) {
        stale = true;
    }

    @Override
    public void onViewDetachedFromWindow(@NonNull View v) {
        stale = true;
    }

    @Override
    public void setAlpha(int alpha) {
    }

    @Override
    public void setColorFilter(@Nullable ColorFilter filter) {
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSPARENT;
    }
}
