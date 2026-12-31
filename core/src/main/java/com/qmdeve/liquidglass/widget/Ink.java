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

import androidx.annotation.RequiresApi;

/** Content on a glass that changes along with it: dark content turns light where the glass is dark. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
final class Ink {
    private final RenderNode content = new RenderNode("LiquidGlassContent"), node = new RenderNode("LiquidGlassInk");
    private float blur = -1, appearance, decided;

    /** Records the content. Must be followed by {@link #endRecording}. */
    Canvas beginRecording(int width, int height) {
        content.setPosition(0, 0, width, height);
        return content.beginRecording();
    }

    void endRecording() {
        content.endRecording();
    }

    void draw(Canvas canvas) {
        canvas.drawRenderNode(node);
    }

    /**
     * Adapts the content to the glass.
     *
     * @param slot where to find the colour behind the content
     * @param adaptive whether it changes its colour, or only takes part in the transition of the glass
     */
    void update(GlassRenderer glass, int slot, LiquidGlassView view, boolean adaptive) {
        int margin = Shaders.SLOT;
        node.setPosition(-margin, -margin, content.getWidth() + margin, content.getHeight() + margin);
        node.setAlpha(Math.min(view.presence, 1));
        float blur = view.haze * 8 * view.getResources().getDisplayMetrics().density;
        float decided = adaptive ? glass.decided : 1, appearance = adaptive ? glass.appearance : 1;
        if (blur != this.blur || decided != this.decided || appearance != this.appearance) {
            this.blur = blur;
            this.decided = decided;
            this.appearance = appearance;
            RenderEffect effect;
            synchronized (Shaders.class) {
                RuntimeShader shader = Shaders.ink();
                shader.setFloatUniform("appearance", appearance, decided);
                effect = RenderEffect.createRuntimeShaderEffect(shader, "content");
            }
            node.setRenderEffect(blur <= 0.01f ? effect
                    : RenderEffect.createChainEffect(RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.DECAL), effect));
        }
        Canvas canvas = node.beginRecording();
        canvas.save();
        canvas.translate(margin, margin);
        canvas.drawRenderNode(content);
        canvas.restore();
        canvas.clipRect(0, 0, margin, margin);
        canvas.translate(-slot * margin, 0);
        canvas.drawRenderNode(glass.averages);
        node.endRecording();
    }
}
