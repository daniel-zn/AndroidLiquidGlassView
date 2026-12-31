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
import android.content.res.Configuration;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.RenderEffect;
import android.graphics.RuntimeShader;
import android.os.Build;
import android.util.AttributeSet;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;

import com.qmdeve.liquidglass.R;

import java.util.Arrays;

/**
 * Lets scrolling content dissolve towards an edge, so that glass floating there stays legible.
 * Place it over the content and below the glass, or put a header right into it.
 */
public class LiquidGlassScrollEdge extends FrameLayout {
    /** The content fades out gradually. */
    public static final int STYLE_SOFT = 0;
    /** The content is covered evenly and ends at a fine line. For pinned headers without glass. */
    public static final int STYLE_HARD = 1;

    public static final int EDGE_TOP = 0;
    public static final int EDGE_BOTTOM = 1;

    private final Binding binding = new Binding(this, this::createRenderer);
    private int style, edge;

    public LiquidGlassScrollEdge(@NonNull Context context) {
        this(context, null);
    }

    public LiquidGlassScrollEdge(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public LiquidGlassScrollEdge(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        try (LiquidGlassView.Attributes a = new LiquidGlassView.Attributes(
                context.obtainStyledAttributes(attrs, R.styleable.LiquidGlassScrollEdge, defStyleAttr, 0))) {
            TypedArray values = a.values;
            style = values.getInt(R.styleable.LiquidGlassScrollEdge_liquidGlassEdgeStyle, STYLE_SOFT);
            edge = values.getInt(R.styleable.LiquidGlassScrollEdge_liquidGlassEdge, EDGE_TOP);
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private Backdrop createRenderer(ViewGroup source) {
        return new Renderer(this, source);
    }

    /**
     * Bind sampling source
     *
     * @param source the scrolling view. It must not contain this view. Null unbinds.
     */
    public void bind(@Nullable ViewGroup source) {
        binding.bind(source);
    }

    /**
     * Set the style
     *
     * @param style {@link #STYLE_SOFT} or {@link #STYLE_HARD}
     */
    public void setStyle(int style) {
        this.style = style;
        super.invalidate();
    }

    /**
     * Set the edge that the content disappears at
     *
     * @param edge {@link #EDGE_TOP} or {@link #EDGE_BOTTOM}
     */
    public void setEdge(int edge) {
        this.edge = edge;
        super.invalidate();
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

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private static final class Renderer extends Backdrop {
        private static final int MARGIN = Shaders.SLOT + 1;
        private final LiquidGlassScrollEdge view;
        private int[] area = {};
        private float[] uploaded = {};

        Renderer(LiquidGlassScrollEdge view, ViewGroup source) {
            super(view, source);
            this.view = view;
        }

        @Override
        void update() {
            float density = view.getResources().getDisplayMetrics().density;
            boolean hard = view.style == STYLE_HARD;
            boolean night = (view.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                    == Configuration.UI_MODE_NIGHT_YES;
            int[] area = {0, 0, view.getWidth(), view.getHeight()};
            boolean changed = sample(MARGIN, 14 * density, area, !Arrays.equals(area, this.area));
            this.area = area;
            float[] uniforms = {MARGIN, MARGIN, view.getWidth(), view.getHeight(), 0, view.edge == EDGE_TOP ? -1 : 1,
                    hard ? -2 : 0, hard ? -1 : 0.9f, hard ? 0.8f : 0.7f, night ? 0 : 1, 0, hard ? Math.max(density / 2, 1) : 0};
            if (!Arrays.equals(uniforms, uploaded)) {
                uploaded = uniforms;
                changed = true;
                synchronized (Shaders.class) {
                    RuntimeShader shader = Shaders.scrollEdge();
                    shader.setFloatUniform("area", uniforms[0], uniforms[1], uniforms[2], uniforms[3]);
                    shader.setFloatUniform("towards", uniforms[4], uniforms[5]);
                    shader.setFloatUniform("fade", uniforms[6], uniforms[7]);
                    shader.setFloatUniform("veil", uniforms[8]);
                    shader.setFloatUniform("appearance", uniforms[9], uniforms[10]);
                    shader.setFloatUniform("line", uniforms[11]);
                    node.setRenderEffect(RenderEffect.createRuntimeShaderEffect(shader, "content"));
                }
            }
            if (changed) GlassSource.contentChanged(host);
        }
    }
}
