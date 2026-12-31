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
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.os.Build;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;

import androidx.annotation.RequiresApi;

/** Renders the content behind a {@link LiquidGlassView}, redoing only what changed. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
final class GlassRenderer implements ViewTreeObserver.OnDrawListener {

    /** AGSL. Contributors: Donny Yang, Ahmed Sbai (https://github.com/sbaiahmed1) */
    static final String SHADER = """
            uniform shader content;
            uniform float2 halfSize;
            uniform float radius;      // <= min(halfSize)
            uniform float gradRadius;  // <= min(halfSize), softens the normals around the corners
            uniform float rimHeight;   // > 0
            uniform float rimOffset;   // < 0 samples towards the centre
            uniform float dispersion;
            uniform half4 tint;        // rgb, amount

            half4 tap(float2 p) {
                return content.eval(clamp(p, float2(0.5), 2.0 * halfSize - 0.5));
            }

            half4 refracted(float2 coord, float2 p, float sd) {
                float x = 1.0 + min(sd, 0.0) / rimHeight;
                float d = rimOffset * (1.0 - sqrt(1.0 - x * x));

                // Work in the positive quadrant and restore the side last. sign() is 0 on the centre
                // lines, which used to leave a seam there.
                float2 a = abs(p);
                float2 corner = a - (halfSize - gradRadius);
                float2 outside = max(corner, 0.0);
                float len = length(outside);
                float2 axis = corner.x >= corner.y ? float2(1.0, 0.0) : float2(0.0, 1.0);
                float2 normal = len > 0.001 ? outside / len : axis;
                float depth = length(a);
                normal = normalize(normal + 0.3 * (depth > 0.001 ? a / depth : normal));
                normal *= float2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);

                float2 r = coord + d * normal;
                float spread = dispersion * (p.x * p.y) / (halfSize.x * halfSize.y);
                if (spread == 0.0) return tap(r);

                float2 s = d * normal * spread / 3.0;
                return (tap(r + 3.0 * s) * half4(2.0, 0.0, 0.0, 1.0)
                      + tap(r + 2.0 * s) * half4(2.0, 1.0, 0.0, 1.0)
                      + tap(r + s)       * half4(2.0, 2.0, 0.0, 1.0)
                      + tap(r)           * half4(0.0, 2.0, 0.0, 1.0)
                      + tap(r - s)       * half4(0.0, 2.0, 7.0 / 3.0, 1.0)
                      + tap(r - 2.0 * s) * half4(0.0, 0.0, 7.0 / 3.0, 1.0)
                      + tap(r - 3.0 * s) * half4(1.0, 0.0, 7.0 / 3.0, 1.0)) / 7.0;
            }

            half4 main(float2 coord) {
                float2 p = coord - halfSize;
                float2 corner = abs(p) - (halfSize - radius);
                float sd = length(max(corner, 0.0)) + min(max(corner.x, corner.y), 0.0) - radius;
                if (sd > 2.0) return half4(0.0);  // cut off by the rounded clip

                half4 color = -sd >= rimHeight ? content.eval(coord) : refracted(coord, p, sd);
                return mix(color, half4(tint.rgb, 1.0), tint.a);
            }
            """;

    /** Compiling is the expensive part, and an effect copies the uniforms it is created with. */
    private static RuntimeShader shader;

    private final LiquidGlassView host;
    private final GlassSource source;
    private final RenderNode node = new RenderNode("LiquidGlass");
    private final int[] location = new int[2];
    private int x, y, version;
    private boolean effectStale = true;

    GlassRenderer(LiquidGlassView host, ViewGroup target) {
        for (ViewParent v = host; v != null; v = v.getParent()) {
            if (v == target) {
                throw new IllegalArgumentException("A LiquidGlassView cannot sample a view that contains it");
            }
        }
        this.host = host;
        source = GlassSource.acquire(target);
        host.getViewTreeObserver().addOnDrawListener(this);
    }

    /** Must be called while the host is still attached. */
    void release() {
        host.getViewTreeObserver().removeOnDrawListener(this);
        node.discardDisplayList();
        source.release();
    }

    void invalidateEffect() {
        effectStale = true;
    }

    void invalidateSource() {
        source.invalidate();
    }

    void draw(Canvas canvas) {
        if (canvas.isHardwareAccelerated()) canvas.drawRenderNode(node);
    }

    /** Runs right before the window draws, once everything in it is in its final state. */
    @Override
    public void onDraw() {
        source.poll(host);
        int width = host.getWidth(), height = host.getHeight();
        // A view that fades out is hidden but still drawn. The system drops the recording after that.
        if (width == 0 || height == 0 || !host.isShown() && !node.hasDisplayList()) return;

        boolean resized = node.setPosition(0, 0, width, height);
        if (resized || effectStale) {
            effectStale = false;
            node.setRenderEffect(createEffect(width / 2f, height / 2f));
        }

        int current = source.record();
        source.locate(host, location);
        if (resized || current != version || location[0] != x || location[1] != y || !node.hasDisplayList()) {
            version = current;
            x = location[0];
            y = location[1];
            Canvas canvas = node.beginRecording();
            canvas.translate(-x, -y);
            canvas.drawRenderNode(source.node);
            node.endRecording();
        }
    }

    private RenderEffect createEffect(float halfWidth, float halfHeight) {
        float radius = host.effectiveCornerRadius();
        RenderEffect glass;
        synchronized (GlassRenderer.class) {
            if (shader == null) shader = new RuntimeShader(SHADER);
            shader.setFloatUniform("halfSize", halfWidth, halfHeight);
            shader.setFloatUniform("radius", radius);
            shader.setFloatUniform("gradRadius",
                    Math.min(Math.max(radius * 1.5f, 30f), Math.min(halfWidth, halfHeight)));
            shader.setFloatUniform("rimHeight", host.refractionHeight);
            shader.setFloatUniform("rimOffset", -host.refractionOffset);
            shader.setFloatUniform("dispersion", host.dispersion);
            shader.setFloatUniform("tint", host.tintRed, host.tintGreen, host.tintBlue, host.tintAlpha);
            glass = RenderEffect.createRuntimeShaderEffect(shader, "content");
        }
        float blur = host.blurRadius;
        return blur > 0.01f
                ? RenderEffect.createChainEffect(glass, RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.CLAMP))
                : glass;
    }
}
