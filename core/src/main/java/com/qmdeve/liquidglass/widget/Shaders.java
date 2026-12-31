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
    /** Size of a pixel of the shadow. */
    static final int COARSE = 4;
    /** How far from the rim of clear glass its reflections reach, in dp. */
    static final int MIRROR = 10;

    private static final String COLOR = """
            const float3 LUMA = float3(0.2126, 0.7152, 0.0722);

            // Moves a colour away from grey, even beyond what can be shown.
            float3 intense(float3 c, float amount) {
                float l = dot(c, LUMA);
                return l + (c - l) * amount;
            }

            float3 vivid(float4 c, float amount) {
                return clamp(intense(c.rgb, amount), 0.0, c.a);
            }

            // What can be shown of a colour. The other channels make up for the brightness that one lacks.
            float3 shown(float3 c, float limit) {
                float3 d = clamp(c, 0.0, limit);
                return clamp(d + max(dot(c - d, LUMA), 0.0), 0.0, limit);
            }

            // As in the definition of contrast, if the exponent is 2 instead of 2.4 with a linear start.
            float luminance(float3 c) {
                return dot(c * c, LUMA);
            }

            // The colour of glass over the given one. Colours keep their strength below the veil, so they
            // must not be limited before. On dark glass, strong ones would be too bright for light text.
            // strength: how far that goes, 1 for frosted glass. Clear glass shows true colours, so there it is 0.
            float4 veiled(float4 c, float day, float amount, float strength) {
                float v = min(amount * mix(1.18, 1.0, day), 1.0);
                c.rgb = intense(c.rgb, 1.0 + strength * mix(1.4, 2.1, day) * v);
                c = mix(c, float4(mix(float3(0.105, 0.105, 0.115), float3(1.0), day), 1.0), v);
                return float4(shown(c.rgb, c.a), c.a);
            }

            // 1 where the glass is light and 0 where it is dark. Unknown backdrops count as the preference.
            float daylight(float4 around, float3 appearance) {
                float l = dot(around.rgb, LUMA) / max(around.a, 0.01);
                return mix(smoothstep(appearance.z - 0.06, appearance.z + 0.06, l), appearance.x, max(appearance.y, 1.0 - min(10.0 * around.a, 1.0)));
            }
            """;

    /** Up to N shapes that merge like drops. */
    private static final String SHAPES = COLOR + """
            uniform shader content;     // has the average colour of each shape in the top left corner
            uniform float4 shape[N];    // centre, half size
            uniform float3 corner[N];   // radius, exponent (2 = circular), radius of the normals (>= bevel)
            uniform float4 edge[N];     // width of the curved edge, how far it moves the light, presence, gloss
            uniform float4 tint[N];     // colour, amount
            uniform float neck;         // gap over which shapes begin to merge
            uniform float3 shadow;      // opacity, radius, offset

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
            """;

    /** Begins a main function with the outline and the material at p. */
    private static final String MERGE = """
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
            """;

    /** Both kinds of glass, over their backdrop. */
    private static final String LAYER = SHAPES + """
            uniform float4 bounds;      // where the backdrop is
            uniform float dispersion;
            uniform float veil;         // how much of the material covers the backdrop
            uniform float spill;        // how much surrounding colour reaches the surface
            uniform float3 appearance;  // 0 dark .. 1 light, whether to use that, or else the brightness that decides
            uniform float2 light;       // unit vector towards the light
            uniform float4 rim;         // highlight on dark and on light glass, its share from everywhere, px per dp
            uniform float2 hairline;    // width, opacity
            uniform float4 touch;       // position, radius, strength

            float4 tap(float2 p) {
                return content.eval(clamp(p, bounds.xy, bounds.zw));
            }
            """;

    /** Begins their main function. After this, c is the colour within the outline. */
    private static final String BEGIN = """
            half4 main(float2 p) {
            """ + MERGE + """
                float there = rimAt.z;
                if (there == 0.0 || sd > hairline.x + 1.0) return half4(0.0);

                float day = daylight(around, appearance);
                float cover = clamp(0.5 - sd, 0.0, 1.0);
                float depth = max(-sd, 0.0);
                float gloss = there * rimAt.w;
                float facing = dot(n, light);
                float lit = rim.z + (1.0 - rim.z) * facing * facing * (facing > 0.0 ? 1.0 : 0.75);
                float4 c = float4(0.0);
            """;

    /** A touch lights the glass up from within: every colour shines brighter. */
    private static final String TOUCHED = """
                    if (touch.w > 0.0) {
                        float2 away = p - touch.xy;
                        float glow = touch.w * there * exp(-dot(away, away) / (touch.z * touch.z));
                        c.a = max(c.a, 0.2 * glow);
                        c.rgb += (0.35 * c.rgb + mix(0.16, 0.06, day) * c.a) * glow;
                    }
            """;

    /** Ends it, with a fine line of contact around the glass. */
    private static final String END = """
                if (cover < 1.0) {
                    float a = hairline.y * gloss * (1.0 - 0.4 * lit) * clamp(0.5 + hairline.x - max(sd, 0.0), 0.0, 1.0);
                    c = c * cover + float4(vivid(around, 3.0) * 0.45 * a, a) * (1.0 - cover);
                }
                return half4(c);
            }
            """;

    /**
     * Frosted glass.
     * The dispersion is by Donny Yang and Ahmed Sbai (https://github.com/sbaiahmed1).
     */
    private static final String REGULAR = LAYER + """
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

            """ + BEGIN + """
                float inner = rimAt.x * (2.5 - 1.8 * veil);
                if (cover > 0.0) {
                    float x = max(1.0 - depth / rimAt.x, 0.0);
                    if (x > 0.0) {
                        // Stops short of vertical glass, which would only show noise.
                        c = refracted(p, -n * rimAt.y * there * (1.0 - sqrt(1.0 - 0.98 * x * x)));
                    } else {
                        c = tap(p);
                    }
                    float tone = dot(c.rgb, LUMA) - 0.5 * c.a;

                    // The material: a veil that is light or dark, and some light from the surroundings.
                    c = veiled(c, day, veil * there, 1.0);
                    c.rgb = mix(c.rgb, vivid(around, 1.6) * c.a, spill * there);

                    // Coloured glass is a little darker over dark content and lighter over light content.
                    float3 stained = clamp(paint.rgb * (1.0 + 0.24 * veil * min(tone, 0.0)) + 0.1 * veil * max(tone, 0.0), 0.0, 1.0);
                    c = mix(c, float4(stained, 1.0), paint.a * there);

                    // Light gathers at the inner edge that faces away from it.
                    float y = max(1.0 - depth / inner, 0.0);
                    c.rgb -= facing * y * y * 0.07 * gloss * (1.0 - veil) * c.a;
                    c.rgb = clamp(c.rgb, 0.0, c.a);

            """ + TOUCHED + """
                    if (depth < max(inner, 12.0 * rim.w)) {  // beyond that nothing of it is left
                        float shine = min(lit * gloss * mix(rim.x, rim.y, day) * (0.95 * exp(-depth * depth / (0.6 * rim.w * rim.w))
                                + 0.28 * veil * exp(-depth / (2.2 * rim.w))), 1.0);
                        float3 hue = (c.rgb + 0.15) / (max(c.r, max(c.g, c.b)) + 0.15);
                        c = mix(c, float4(mix(float3(1.0), hue, 0.4), 1.0), shine);
                        // On light glass it is more of a glow.
                        c.rgb += 0.09 * day * veil * lit * gloss * exp(-depth * depth / (5.0 * rim.w * rim.w)) * c.a;
                    }
                    c.rgb = clamp(c.rgb, 0.0, c.a);
                }
            """ + END;

    /**
     * Clear glass: what a ray from straight above does in a solid piece of it, with a surface that is
     * as round as a squircle at the edge and floats above the backdrop.
     */
    private static final String CLEAR = LAYER + """
            """ + "const float mirror = " + MIRROR + ".0;\n" + """

            float slopeAt(float x) {
                float x3 = x * x * x, root = sqrt(1.0 - x3 * x);
                return 0.62 * x3 / (root * sqrt(root));
            }

            // How far the ray ends up from where it came in, as a share of that at the rim. By Snell's law.
            // x: where it hits the curved edge, 0 at the inner end .. 1 at the rim. index: how much the glass refracts
            float shift(float x, float index) {
                float slope = slopeAt(x), cosine = 1.0 / sqrt(1.0 + slope * slope), sine = slope * cosine;
                float sine2 = sine / index, cosine2 = sqrt(1.0 - sine2 * sine2);
                float height = 1.0 + 0.83 * sqrt(sqrt(1.0 - x * x * x * x));
                return 0.836 * height * (sine * cosine2 - cosine * sine2) / (cosine * cosine2 + sine * sine2);
            }

            // How a light in that direction shines on the surface: a glossy core within a wide sheen.
            float shine(float cosine) {
                float a = max(cosine, 0.0), b = a * a, c = b * b, d = c * c, e = d * d;
                return d * (0.16 + e * (0.24 + e * e * e * e));
            }
            """ + BEGIN + """
                if (cover > 0.0) {
                    float x = clamp(1.0 - depth / rimAt.x, 0.0, 0.992);
                    if (x == 0.0) {
                        c = tap(p);
                    } else {
                        // Every colour takes its own way. Where neighbouring pixels look at places that are
                        // far apart, each of them shows the mean of all that lies in between.
                        float far = rimAt.y * there, spread = 0.22 * dispersion;
                        float red = far * shift(x, 1.5 - spread), split = far * shift(x, 1.5 + spread) - red;
                        float next = far * shift(max(x - 1.0 / rimAt.x, 0.0), 1.5);
                        float reach = max(abs(red + 0.5 * split - next - 1.0) - 1.0, 0.0);
                        // The rays are a pixel apart. In the middle, a single one is left.
                        float rays = clamp(ceil(split + reach + 0.99), 1.0, 12.0);
                        float3 widths = split * float3(0.36, 0.33, 0.36) + 0.5 * reach + 0.01;
                        float4 sum = float4(0.0), weight = float4(0.0);
                        for (int i = 0; i < 12; i++) {
                            if (float(i) >= rays) break;
                            float at = ((float(i) + 0.5) / rays - 0.5) * (split + reach);
                            float3 off = (at - split * float3(-0.33, 0.0, 0.33)) / widths;
                            float4 share = float4(max(1.0 - off * off, 0.0), 1.0);
                            sum += share * tap(p - n * (red + 0.5 * split + at));
                            weight += share;
                        }
                        c = sum / weight;
                    }
                    if (veil > 0.0) c = veiled(c, day, veil * there, 0.0);

                    // Up to the half, the colour only filters the light, or covers what it does not know.
                    // Beyond that it becomes opaque.
                    c.rgb *= mix(float3(1.0), paint.rgb, min(2.0 * paint.a, 1.0) * there);
                    c += (1.0 - c.a) * min(paint.a, 0.5) * there * float4(paint.rgb, 1.0);
                    c = mix(c, float4(paint.rgb, 1.0), clamp(2.0 * paint.a - 1.0, 0.0, 1.0) * there);
            """ + TOUCHED + """
                    if (x > 0.0 && gloss > 0.0) {
                        float slope = slopeAt(x), up = 1.0 / sqrt(1.0 + slope * slope), side = slope * up;
                        // The steeper the surface, the more it reflects: the light above where it is flat,
                        // then a dark horizon, and at the rim what is next to the glass.
                        float look = 2.0 * up * up - 1.0;
                        float3 seen = tap(p + n * (mirror * rim.w * x + depth)).rgb;
                        seen = mix(seen, float3(0.18), smoothstep(-0.75, -0.25, look));
                        seen = mix(seen, float3(0.8), smoothstep(-0.1, 0.9, look));
                        c.rgb = mix(c.rgb, seen, (1.0 - up) * (1.0 - up) * gloss);

                        // The edge that faces away from the light focuses it, each colour in another place.
                        float away = max(-facing, 0.0);
                        float3 focus = (x - float3(0.66, 0.74, 0.82)) / float3(0.11, 0.10, 0.09);
                        c.rgb += 0.22 * gloss * away * away * exp(-focus * focus) * (0.15 * c.a + 0.85 * dot(around.rgb, LUMA));

                        // Two lights above the glass, and the sharp edge that catches both of them.
                        float s = shine(0.42 * side * facing + 0.9075 * up) + 0.5 * shine(0.9075 * up - 0.42 * side * facing) - 1.5 * shine(0.9075);
                        c = mix(c, float4(1.0), min(0.85 * gloss * max(s, 0.0), 1.0));
                        float near = depth / (0.55 * rim.w), both = facing * facing * (facing > 0.0 ? facing : 0.55);
                        c = mix(c, float4(1.0), (0.11 + 0.84 * both) * gloss * exp(-near * near));
                    }
                    c.rgb = clamp(c.rgb, 0.0, c.a);
                }
            """ + END;

    /**
     * The shadow below the glass, which is too soft to need the full resolution. It carries some
     * colour of the light that comes through, and is stronger on plain white, which has to end somewhere.
     */
    private static final String SHADOW = SHAPES + """
            uniform float2 origin;      // of this, seen from the glass
            uniform float2 light;       // unit vector towards the light
            uniform float glint;        // how much of it clear glass focuses next to itself

            half4 main(float2 p) {
            """ + "p = " + COARSE + ".0 * p + origin;\n" + MERGE + """
                float l = dot(around.rgb, LUMA) / max(around.a, 0.01);
                float soft = max(1.0 - max(sd - n.y * shadow.z, 0.0) / shadow.y, 0.0);
                float inside = clamp(1.5 + sd / 8.0, 0.0, 1.0);  // clear glass would show it
                float a = shadow.x * rimAt.z * mix(0.75, 1.0, smoothstep(0.75, 1.0, l)) * soft * soft * inside;
                float4 c = float4(vivid(around, 3.0) * 0.45 * a, a);
                float away = max(-dot(n, light), 0.0);
                if (glint * away > 0.0) {
                    // It makes what is there brighter, so there is none on black and none on white. Each
                    // colour ends up in another place, like within the glass.
                    float3 focus = (max(sd, 0.0) / shadow.z - float3(1.0, 0.85, 0.7)) / float3(1.1, 1.0, 0.9);
                    float3 bright = glint * 4.0 * l * (1.0 - l) * rimAt.z * rimAt.w * away * away * inside * exp(-focus * focus) * (0.5 + 0.5 * vivid(around, 1.6));
                    float covers = max(bright.r, max(bright.g, bright.b));
                    c = float4(bright, covers) + c * (1.0 - covers);
                }
                return half4(c);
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
            uniform float3 appearance;
            uniform float veil;
            uniform float halo;     // how strong it is, or 0 for the content itself

            half4 main(float2 p) {
                if (p.x < 8.0 && p.y < 8.0) return half4(0.0);
                float4 c = content.eval(p), around = content.eval(float2(4.0));
                // Changes over quickly, since halfway it would be as grey as the glass. On clear glass it does so
                // sooner, because that gets bright along with what is behind it.
                float day = daylight(around, appearance), frosted = step(0.5, veil), middle = mix(0.2, 0.5, frosted);
                float dark = 1.0 - smoothstep(middle - 0.08, middle + 0.08, day);
                // Thin lines have little left once they are blurred. What is faint itself needs no help.
                if (halo > 0.0) return half4(float4(float3(1.0 - dark), 1.0) * halo * (1.0 - exp(-8.0 * max(c.a - 0.1, 0.0))));
                c.rgb = clamp(c.rgb + dark * (c.a - 2.0 * dot(c.rgb, LUMA)), 0.0, c.a);
                // Colours that come too close to that of the glass give way, up to a contrast of 3.
                float3 glass = veiled(float4(around.rgb / max(around.a, 0.01), 1.0), day, veil, frosted).rgb;
                float3 own = c.rgb / max(c.a, 0.001);
                float is = luminance(own), behind = luminance(glass) + 0.05;
                float darker = min(sqrt(max(behind / 3.0 - 0.05, 0.0) / max(is, 0.0001)), 1.0);
                // The share t of white for which the luminance of own + t * (1 - own) is just enough.
                float a = max(luminance(1.0 - own), 0.0001), b = dot(own * (1.0 - own), LUMA);
                float lighter = clamp((sqrt(b * b + a * max(3.0 * behind - 0.05 - is, 0.0)) - b) / a, 0.0, 1.0);
                own = mix(own, mix(own * darker, mix(own, float3(1.0), lighter), dark), min(10.0 * around.a, 1.0));
                return half4(half3(own * c.a), half(c.a));
            }
            """;

    /** Content dissolves towards the edge of a scrolling view. */
    private static final String SCROLL_EDGE = COLOR + """
            uniform shader content;     // the blurred backdrop, and its average colour in the top left corner
            uniform float4 area;        // position, size
            uniform float2 towards;     // unit vector towards the edge
            uniform float2 fade;        // where it begins and ends, as a share of the way to the edge
            uniform float veil;
            uniform float3 appearance;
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

    private static final RuntimeShader[] FROSTED = new RuntimeShader[5], CLEARS = new RuntimeShader[5], SHADOWS = new RuntimeShader[5];
    private static RuntimeShader average, ink, scrollEdge;

    private Shaders() {
    }

    static int capacity(int shapes) {
        return shapes <= 1 ? 1 : Integer.highestOneBit(shapes - 1) << 1;
    }

    /*
     * Compiling is the expensive part, and an effect copies the uniforms it is created with. So all
     * effects share these. They belong to the UI thread, whichever that is: use them synchronized.
     */

    static RuntimeShader glass(int capacity, boolean clear) {
        return clear ? forShapes(CLEARS, CLEAR, capacity) : forShapes(FROSTED, REGULAR, capacity);
    }

    static RuntimeShader shadow(int capacity) {
        return forShapes(SHADOWS, SHADOW, capacity);
    }

    private static RuntimeShader forShapes(RuntimeShader[] compiled, String source, int capacity) {
        int i = Integer.numberOfTrailingZeros(capacity);
        if (compiled[i] == null) compiled[i] = new RuntimeShader(source.replace("N]", capacity + "]").replace("< N", "< " + capacity));
        return compiled[i];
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
