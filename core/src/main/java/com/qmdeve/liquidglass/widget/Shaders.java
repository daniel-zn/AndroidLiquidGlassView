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

import android.graphics.RuntimeShader;
import android.os.Build;

import androidx.annotation.RequiresApi;

/** The AGSL of all effects. Colours are premultiplied and lengths are in px throughout. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
final class Shaders {
    /** Size of the area that holds the average colour of one shape. */
    static final int SLOT = 8;

    private static final String COLOR = """
            const float3 LUMA = float3(0.2126, 0.7152, 0.0722);

            // Moves a colour away from grey.
            float3 vivid(float4 c, float amount) {
                float l = dot(c.rgb, LUMA);
                return clamp(l + (c.rgb - l) * amount, 0.0, c.a);
            }

            // 1 where the glass is light and 0 where it is dark. Unknown backdrops count as the preference.
            float daylight(float4 around, float2 appearance) {
                float l = dot(around.rgb, LUMA) / max(around.a, 0.01);
                return mix(smoothstep(0.38, 0.5, l), appearance.x, max(appearance.y, 1.0 - min(10.0 * around.a, 1.0)));
            }
            """;

    /**
     * The glass itself: up to N shapes that merge like drops, over their blurred backdrop.
     * The dispersion is by Donny Yang and Ahmed Sbai (https://github.com/sbaiahmed1).
     */
    private static final String GLASS = COLOR + """
            uniform shader content;     // the backdrop, and the average colour of each shape in the top left corner
            uniform float4 shape[N];    // centre, half size
            uniform float3 corner[N];   // radius, exponent (2 = circular), radius of the normals (>= bevel)
            uniform float4 edge[N];     // width of the curved edge, how far it moves the light, presence, gloss
            uniform float4 tint[N];     // colour, amount
            uniform float4 bounds;      // where the backdrop is
            uniform float neck;         // gap over which shapes begin to merge
            uniform float dispersion;
            uniform float veil;         // how much of the material covers the backdrop, 0 = clear
            uniform float spill;        // how much surrounding colour reaches the surface
            uniform float2 appearance;  // 0 dark .. 1 light, and whether to use that instead of the backdrop
            uniform float2 light;       // unit vector towards the light
            uniform float3 rim;         // strength of the highlight, its share from everywhere, px per dp
            uniform float2 hairline;    // width, opacity
            uniform float3 shadow;      // opacity, radius, offset
            uniform float4 touch;       // position, radius, strength

            // Signed distance to a rectangle with corners that are quarters of a superellipse.
            float distanceTo(float2 p, float2 halfSize, float r, float e) {
                float2 a = abs(p) - halfSize + r;
                if (min(a.x, a.y) <= 0.0) return max(a.x, a.y) - r;
                float2 u = a / r;
                float2 v = pow(u, float2(e - 1.0));
                float f = dot(u, v);
                float root = pow(f, 1.0 / e);
                return (root - 1.0) * r * f / (root * length(v));
            }

            float2 normalAt(float2 p, float2 halfSize, float r) {
                float2 a = abs(p) - halfSize + r;
                float2 o = max(a, 0.0);
                float len = length(o);
                float2 n = len > 0.001 ? o / len : (a.x >= a.y ? float2(1.0, 0.0) : float2(0.0, 1.0));
                return n * float2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);
            }

            float4 tap(float2 p) {
                return content.eval(clamp(p, bounds.xy, bounds.zw));
            }

            float4 refracted(float2 p, float2 d) {
                if (dispersion == 0.0) return tap(p + d);
                float2 s = d * dispersion * 0.12;
                p += d;
                return (tap(p - 3.0 * s) * float4(2.0, 0.0, 0.0, 1.0)
                      + tap(p - 2.0 * s) * float4(2.0, 1.0, 0.0, 1.0)
                      + tap(p - s)       * float4(2.0, 2.0, 0.0, 1.0)
                      + tap(p)           * float4(0.0, 2.0, 0.0, 1.0)
                      + tap(p + s)       * float4(0.0, 2.0, 7.0 / 3.0, 1.0)
                      + tap(p + 2.0 * s) * float4(0.0, 0.0, 7.0 / 3.0, 1.0)
                      + tap(p + 3.0 * s) * float4(1.0, 0.0, 7.0 / 3.0, 1.0)) / 7.0;
            }

            half4 main(float2 p) {
                // Edges that face each other flow together, all others just overlap.
                float2 q = p - shape[0].xy;
                float sd = distanceTo(q, shape[0].zw, corner[0].x, corner[0].y);
                float2 n = normalAt(q, shape[0].zw, corner[0].z);
                float4 rimAt = edge[0];
                float4 paint = tint[0];
                float4 around = content.eval(float2(4.0));
                for (int i = 1; i < N; i++) {
                    q = p - shape[i].xy;
                    float sd2 = distanceTo(q, shape[i].zw, corner[i].x, corner[i].y);
                    float2 n2 = normalAt(q, shape[i].zw, corner[i].z);
                    float k = max(neck * (1.0 - dot(n, n2)), 0.001);
                    float h = max(k - abs(sd - sd2), 0.0) / k;
                    float t = sd2 < sd ? 1.0 - 0.5 * h : 0.5 * h;
                    // The material changes gradually everywhere, yet stays the same where nothing merges.
                    float blend = smoothstep(-1.0, 1.0, (sd - sd2) / max(neck, 4.0));
                    sd = min(sd, sd2) - 0.25 * h * h * k;
                    n = mix(n, n2, t);
                    float len = length(n);
                    n = len > 0.001 ? n / len : n2;
                    rimAt = mix(rimAt, edge[i], blend);
                    paint = mix(paint, tint[i], blend);
                    around = mix(around, content.eval(float2(8.0 * float(i) + 4.0, 4.0)), blend);
                }
                float there = rimAt.z;
                float day = daylight(around, appearance);
                float gloss = rim.x * there * rimAt.w * (1.0 - 0.5 * veil * (1.0 - day));
                if (there == 0.0 || sd > max(shadow.y + shadow.z, hairline.x) + 1.0) return half4(0.0);

                float cover = clamp(0.5 - sd, 0.0, 1.0);
                float facing = dot(n, light);
                float lit = rim.y + (1.0 - rim.y) * facing * facing * (facing > 0.0 ? 1.0 : 0.75);

                float4 c = float4(0.0);
                if (cover > 0.0) {
                    float depth = max(-sd, 0.0);
                    float x = max(1.0 - depth / rimAt.x, 0.0);
                    // Stops short of vertical glass, which would only show noise.
                    float bent = rimAt.y * there * (1.0 - sqrt(1.0 - 0.98 * x * x));
                    c = x > 0.0 ? refracted(p, -n * bent) : tap(p);
                    float tone = dot(c.rgb, LUMA) - 0.5 * c.a;

                    // The material: a veil that is light or dark, and some light from the surroundings.
                    float v = min(veil * mix(1.18, 1.0, day), 1.0) * there;
                    c.rgb = vivid(c, 1.0 + 1.4 * v);
                    c = mix(c, float4(mix(float3(0.105, 0.105, 0.115), float3(1.0), day), 1.0), v);
                    c.rgb = mix(c.rgb, vivid(around, 1.6) * c.a, spill * there);

                    // Coloured glass is a little darker over dark content and lighter over light content.
                    float3 stained = clamp(paint.rgb * (1.0 + 0.24 * veil * min(tone, 0.0)) + 0.1 * veil * max(tone, 0.0), 0.0, 1.0);
                    c = mix(c, float4(stained, 1.0), paint.a * there);

                    // Light gathers at the inner edge that faces away from it.
                    float y = max(1.0 - depth / (2.5 * rimAt.x), 0.0);
                    c.rgb -= facing * y * y * 0.09 * gloss * (1.0 - veil) * c.a;

                    // A touch lights the glass up from within.
                    float2 away = p - touch.xy;
                    float glow = touch.w * there * exp(-dot(away, away) / (touch.z * touch.z));
                    c.a = max(c.a, 0.2 * glow);
                    c.rgb += (0.12 * c.rgb + 0.28 * (c.a - c.rgb)) * glow;

                    float shine = min(lit * gloss * (0.95 * exp(-depth * depth / (0.6 * rim.z * rim.z))
                            + 0.28 * veil * exp(-depth / (2.2 * rim.z))), 1.0);
                    float3 hue = (c.rgb + 0.15) / (max(c.r, max(c.g, c.b)) + 0.15);
                    c = mix(c, float4(mix(float3(1.0), hue, 0.4), 1.0), shine);
                    c.rgb = clamp(c.rgb, 0.0, c.a);
                }
                if (cover >= 1.0) return half4(c);

                // Around it a fine line of contact and a soft shadow. The shadow is weakest on plain white,
                // where it stands out the most, and carries some colour of the light that comes through.
                float l = dot(around.rgb, LUMA) / max(around.a, 0.01);
                float soft = max(1.0 - max(sd - n.y * shadow.z, 0.0) / shadow.y, 0.0);
                float a = shadow.x * there * mix(1.5, 1.0, smoothstep(0.75, 1.0, l)) * soft * soft;
                a = max(a, hairline.y * gloss * (1.0 - 0.4 * lit) * clamp(0.5 + hairline.x - max(sd, 0.0), 0.0, 1.0));
                return half4(c * cover + float4(vivid(around, 3.0) * 0.45 * a, a) * (1.0 - cover));
            }
            """;

    /** Replaces each slot by its average. */
    private static final String AVERAGE = """
            uniform shader content;

            half4 main(float2 p) {
                float x = floor(p.x / 8.0) * 8.0 + 0.5;
                half4 sum = half4(0.0);
                for (int i = 0; i < 8; i++) {
                    for (int j = 0; j < 8; j++) sum += content.eval(float2(x + float(i), 0.5 + float(j)));
                }
                return sum / 64.0;
            }
            """;

    /** Turns dark content into light content, keeping its hue, where the glass below is dark. */
    private static final String INK = COLOR + """
            uniform shader content;  // the average colour of the shape is in the top left corner
            uniform float2 appearance;

            half4 main(float2 p) {
                if (p.x < 8.0 && p.y < 8.0) return half4(0.0);
                float4 c = content.eval(p);
                // Changes over quickly, since halfway it would be as grey as the glass.
                float dark = 1.0 - smoothstep(0.42, 0.58, daylight(content.eval(float2(4.0)), appearance));
                return half4(half3(clamp(c.rgb + dark * (c.a - 2.0 * dot(c.rgb, LUMA)), 0.0, c.a)), c.a);
            }
            """;

    /** Content dissolves towards the edge of a scrolling view. */
    private static final String SCROLL_EDGE = COLOR + """
            uniform shader content;     // the blurred backdrop, and its average colour in the top left corner
            uniform float4 area;        // position, size
            uniform float2 towards;     // unit vector towards the edge
            uniform float2 fade;        // where it begins and ends, as a share of the way to the edge
            uniform float veil;
            uniform float2 appearance;
            uniform float line;         // width of the line that ends it

            half4 main(float2 p) {
                float2 q = p - area.xy;
                if (min(q.x, q.y) < 0.0 || q.x > area.z || q.y > area.w) return half4(0.0);
                float along = dot(q - 0.5 * area.zw, towards);
                float reach = 0.5 * abs(dot(area.zw, towards));
                float amount = smoothstep(fade.x, fade.y, 0.5 + 0.5 * along / reach);
                float4 c = content.eval(p);
                float day = daylight(content.eval(float2(4.0)), appearance);
                float v = veil * amount * mix(0.8, 1.0, day);
                c = mix(c, float4(mix(float3(0.05), float3(1.0), day), 1.0), v);
                if (along + reach < line) c = mix(c, float4(float3(1.0 - day), 1.0), 0.12);
                return half4(c * amount);
            }
            """;

    private static final RuntimeShader[] GLASSES = new RuntimeShader[5];
    private static RuntimeShader average, ink, scrollEdge;

    private Shaders() {
    }

    /** The largest number of shapes in one glass. */
    static final int MAX_SHAPES = 16;

    static int capacity(int shapes) {
        return shapes <= 1 ? 1 : Integer.highestOneBit(shapes - 1) << 1;
    }

    /*
     * Compiling is the expensive part, and an effect copies the uniforms it is created with. So all
     * effects share these. They belong to the UI thread, whichever that is: use them synchronized.
     */

    static RuntimeShader glass(int capacity) {
        int i = Integer.numberOfTrailingZeros(capacity);
        if (GLASSES[i] == null) GLASSES[i] = new RuntimeShader(GLASS.replace("N]", capacity + "]").replace("< N", "< " + capacity));
        return GLASSES[i];
    }

    static RuntimeShader average() {
        if (average == null) average = new RuntimeShader(AVERAGE);
        return average;
    }

    static RuntimeShader ink() {
        if (ink == null) ink = new RuntimeShader(INK);
        return ink;
    }

    static RuntimeShader scrollEdge() {
        if (scrollEdge == null) scrollEdge = new RuntimeShader(SCROLL_EDGE);
        return scrollEdge;
    }
}
