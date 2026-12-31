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

import static com.qmdeve.liquidglass.widget.LiquidGlassViewTest.forAll;
import static com.qmdeve.liquidglass.widget.LiquidGlassViewTest.glass;
import static com.qmdeve.liquidglass.widget.LiquidGlassViewTest.touchScreen;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.animation.ValueAnimator;
import android.graphics.Color;
import android.graphics.RenderNode;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.util.ReflectionHelpers;

import java.util.Arrays;
import java.util.Random;

/** Properties of the material, its motion, merging glasses, the scroll edge and the controls. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 36)
public class EffectsTest {

    private static final int W = TestWindow.WIDTH, H = TestWindow.HEIGHT;

    private static double luminance(int color) {
        double[] c = {Color.red(color) / 255.0, Color.green(color) / 255.0, Color.blue(color) / 255.0};
        for (int i = 0; i < 3; i++) c[i] = c[i] <= 0.04045 ? c[i] / 12.92 : Math.pow((c[i] + 0.055) / 1.055, 2.4);
        return 0.2126 * c[0] + 0.7152 * c[1] + 0.0722 * c[2];
    }

    private static double brightness(int color) {
        return (0.2126 * Color.red(color) + 0.7152 * Color.green(color) + 0.0722 * Color.blue(color)) / 255;
    }

    private static double contrast(int a, int b) {
        double x = luminance(a), y = luminance(b);
        return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05);
    }

    private static void plain(TestWindow window, int color) {
        window.source.removeAllViews();
        window.source.setBackgroundColor(color);
    }

    // ---- Clear glass ----

    /**
     * Behind the flat part, everything is where it is without the glass, and as sharp. It is a third darker or
     * lighter for the content on the glass, or without that the same down to the last bit.
     */
    @Test
    public void clearGlassIsClear() {
        forAll(0, 16, random -> {
            try (TestWindow window = new TestWindow()) {
                int[] plain = window.frame();
                int left = random.nextInt(20), top = random.nextInt(40), width = 60 + random.nextInt(80), height = 60 + random.nextInt(90);
                LiquidGlassView glass = glass(window, left, top, width, height);
                glass.setStyle(LiquidGlassView.STYLE_CLEAR);
                float radius = random.nextInt(60), flat = -0.8f * Math.min(width, height) / 2 - 1;
                glass.setCornerRadius(radius);
                glass.setLightAngle(random.nextInt(360));
                glass.veiled = random.nextInt(3) > 0;
                boolean light = random.nextBoolean();
                glass.setAppearance(light ? LiquidGlassView.APPEARANCE_LIGHT : LiquidGlassView.APPEARANCE_DARK);
                int[] seen = window.frame();
                int compared = 0;
                for (int y = 0; y < height; y++) {
                    for (int x = 0; x < width; x++) {
                        if (LiquidGlassViewTest.distanceToEdge(x, y, width, height, Math.min(radius, Math.min(width, height) / 2f)) > flat) continue;
                        int i = (top + y) * W + left + x;
                        String what = "at " + x + "," + y + ": " + Integer.toHexString(plain[i]) + " " + Integer.toHexString(seen[i]);
                        if (!glass.veiled) assertEquals(what, plain[i], seen[i]);
                        for (int shift = 0; glass.veiled && shift <= 16; shift += 8) {
                            int before = plain[i] >> shift & 0xFF, after = seen[i] >> shift & 0xFF;
                            assertEquals(what, light ? 0.7 * before + 0.3 * 255 : 0.646 * before + 0.354 * (shift == 0 ? 0.115 : 0.105) * 255, after, 1.6);
                        }
                        compared++;
                    }
                }
                assertTrue(compared > 20);
            }
        });
    }

    /** The colours are only moved apart, so together they are as they were. Not even odd sizes add or lose light. */
    @Test
    public void bentLightIsNotLost() {
        forAll(0, 40, random -> {
            try (TestWindow window = new TestWindow()) {
                int color = 0xFF000000 | random.nextInt(0x1000000);
                plain(window, color);
                int width = 2 + random.nextInt(150), height = 2 + random.nextInt(150);
                LiquidGlassView glass = LiquidGlassViewTest.optics(glass(window, 5, 10, width, height));
                glass.setCornerRadius(random.nextInt(80));
                if (random.nextBoolean()) glass.setRefractionHeight(random.nextInt(3) * random.nextInt(60));
                if (random.nextBoolean()) glass.setRefractionOffset(random.nextInt(3) * random.nextInt(150));
                glass.setDispersion(random.nextFloat());
                for (int seen : window.frame()) {
                    assertTrue(Integer.toHexString(color) + " " + Integer.toHexString(seen), distance(color, seen) <= 1);
                }
            }
        });
    }

    private static int distance(int a, int b) {
        return Math.max(LiquidGlassViewTest.distance(a, b), Math.abs(Color.blue(a) - Color.blue(b)));
    }

    /** As the bend goes to zero, clear glass leaves everything as it is. This is how it starts to form. */
    @Test
    public void refractionBeginsWithNothing() {
        forAll(0, 12, random -> {
            try (TestWindow window = new TestWindow()) {
                int[] plain = window.frame();
                LiquidGlassView glass = LiquidGlassViewTest.optics(glass(window, 10 + random.nextInt(30), 20 + random.nextInt(40), 40 + random.nextInt(70), 40 + random.nextInt(70)));
                glass.setCornerRadius(random.nextInt(50));
                glass.refractionOffset = 0;
                glass.setDispersion(random.nextFloat());
                int[] seen = window.frame();
                // Blending the outline may round differently.
                for (int i = 0; i < seen.length; i++) assertTrue("at " + i % W + "," + i / W, distance(plain[i], seen[i]) <= 1);
            }
        });
    }

    /** Violet light bends more than red light, at each of the four sides, and more so with more dispersion. */
    @Test
    public void colorsBendDifferently() {
        forAll(0, 24, random -> {
            try (TestWindow window = new TestWindow()) {
                plain(window, Color.BLACK);
                View bright = new View(window.activity);
                bright.setBackgroundColor(Color.WHITE);
                int side = random.nextInt(4), from = 14 + random.nextInt(8);  // in the glass, white begins there
                window.source.addView(bright, at(side == 0 ? 30 + from : 0, side == 1 ? 50 + from : 0,
                        side == 2 ? 130 - from : W, side == 3 ? 150 - from : H));
                LiquidGlassView glass = LiquidGlassViewTest.optics(glass(window, 30, 50, 100, 100));
                glass.setCornerRadius(20);
                float dispersion = 0.3f + 0.2f * random.nextFloat();
                double[] split = new double[3];
                for (int i = 0; i < 3; i++) {
                    glass.setDispersion(i == 0 ? 0 : i == 1 ? dispersion : 2 * dispersion);
                    int[] pixels = window.frame();
                    for (int depth = 1; depth < 40; depth++) {
                        int x = side == 0 ? 30 + depth : side == 2 ? 129 - depth : 80, y = side == 1 ? 50 + depth : side == 3 ? 149 - depth : 100;
                        int color = pixels[y * W + x];
                        if (i == 0) assertTrue("fringes without dispersion: " + Integer.toHexString(color), Color.red(color) == Color.green(color) && Color.green(color) == Color.blue(color));
                        // The more a colour bends, the further inside it comes from, where it is white.
                        split[i] += (Color.blue(color) - Color.red(color)) / 255.0;
                    }
                }
                assertTrue("side " + side + ": " + split[1] + " " + split[2], split[1] > 0.2 && split[2] > 1.1 * split[1]);
            }
        });
    }

    /** The rim squeezes a lot into a few pixels. They show the mean of it, and not whatever each one happens to hit. */
    @Test
    public void theRimDoesNotTurnDetailsIntoNoise() {
        forAll(0, 12, random -> {
            try (TestWindow window = new TestWindow()) {
                plain(window, Color.BLACK);
                int first = random.nextInt(2);
                for (int x = first; x < W; x += 2) {
                    View line = new View(window.activity);
                    line.setBackgroundColor(Color.WHITE);
                    window.source.addView(line, at(x, 0, 1, H));
                }
                LiquidGlassView glass = LiquidGlassViewTest.optics(glass(window, 10, 30, 140, 140));
                glass.setCornerRadius(0);
                glass.setDispersion(random.nextFloat());
                glass.setRefractionHeight(30 + random.nextInt(20));
                glass.setRefractionOffset(30 + random.nextInt(20));
                int[] pixels = window.frame();
                double noise = 0;
                for (int x = 10; x < 13; x++) noise += Math.abs(Color.green(pixels[100 * W + x]) - 127) / 3.0;
                assertTrue("off by " + noise, noise < 25);
            }
        });
    }

    /** It shines where it faces the light, and the light that it lets through gathers on the other side. */
    @Test
    public void theLightComesFromWhereItIs() {
        forAll(0, 16, random -> {
            try (TestWindow window = new TestWindow()) {
                int base = 0x20 + random.nextInt(0x60);
                plain(window, Color.rgb(base, base, base));
                LiquidGlassView glass = glass(window, 30, 50, 100, 100);
                glass.setStyle(LiquidGlassView.STYLE_CLEAR);
                double angle = random.nextInt(360), lightX = Math.sin(Math.toRadians(angle)), lightY = -Math.cos(Math.toRadians(angle));
                int[][] frames = new int[2][];
                for (int i = 0; i < 2; i++) {
                    glass.setLightAngle((float) angle + 180 * i);
                    frames[i] = window.frame();
                }
                double x = 0, y = 0, below = 0;
                for (int row = 0; row < H; row++) {
                    for (int column = 0; column < W; column++) {
                        double toX = column + 0.5 - 80, toY = row + 0.5 - 100, away = Math.hypot(toX, toY);
                        int i = row * W + column, green = Color.green(frames[0][i]);
                        if (away < 49) {
                            x += Math.max(green - base, 0) * toX;
                            y += Math.max(green - base, 0) * toY;
                        } else if (away > 52 && away < 58 && toX * lightX + toY * lightY < -0.8 * away) {
                            below += green - Color.green(frames[1][i]);
                        }
                    }
                }
                double towards = (x * lightX + y * lightY) / Math.hypot(x, y);
                assertTrue("off by " + Math.toDegrees(Math.acos(towards)), towards > 0.97);
                assertTrue("caustic " + below, below > 200);
            }
        });
    }

    /** The flat middle goes over into the curved edge without a visible line, whatever shines on it. */
    @Test
    public void theCurveBeginsWithoutAStep() {
        forAll(0, 24, random -> {
            try (TestWindow window = new TestWindow()) {
                plain(window, 0xFF000000 | random.nextInt(0x1000000));
                LiquidGlassView glass = glass(window, 10, 30, 140, 140);
                glass.setStyle(LiquidGlassView.STYLE_CLEAR);
                glass.setCornerRadius(random.nextInt(70));
                glass.setLightAngle(random.nextInt(360));
                int[] pixels = window.frame();
                for (int depth = 25; depth < 70; depth++) {  // it begins at 34
                    for (int[] way : new int[][]{{1, 0}, {0, 1}, {-1, 0}, {0, -1}}) {
                        int x = 80 + way[0] * (70 - depth), y = 100 + way[1] * (70 - depth);
                        int step = distance(pixels[y * W + x], pixels[(y - way[1]) * W + x - way[0]]);
                        assertTrue("step of " + step + " at a depth of " + depth, step <= 2);
                    }
                }
            }
        });
    }

    /** Tinted clear glass is coloured glass: it filters the light, and only a strong tint covers what is behind it. */
    @Test
    public void tintFiltersTheLight() {
        try (TestWindow window = new TestWindow()) {
            LiquidGlassView glass = LiquidGlassViewTest.optics(glass(window, 20, 40, 120, 90));
            forAll(0, 40, random -> {
                int color = 0xFF000000 | random.nextInt(0x1000000), tint = 0xFF000000 | random.nextInt(0x1000000);
                float alpha = random.nextFloat();
                plain(window, color);
                glass.setTintColor(tint);
                glass.setTintAlpha(alpha);
                int seen = window.frame()[85 * W + 80];
                for (int shift = 0; shift <= 16; shift += 8) {
                    double t = (tint >> shift & 0xFF) / 255.0, c = color >> shift & 0xFF;
                    double expected = alpha < 0.5 ? c * (1 - 2 * alpha + 2 * alpha * t) : c * t + (255 - c) * t * (2 * alpha - 1);
                    assertEquals(Integer.toHexString(color) + " " + Integer.toHexString(tint) + " " + alpha, expected, seen >> shift & 0xFF, 1.6);
                }
            });
        }
    }

    /** As everything behind clear glass stays visible, content gets some light or shade around it to stand out from. */
    @Test
    public void contentStandsOutFromClearGlass() {
        forAll(0, 16, random -> {
            try (TestWindow window = new TestWindow()) {
                int base = random.nextInt(256);
                if (Math.abs(base - 153) < 20) return;
                plain(window, Color.rgb(base, base, base));
                LiquidGlassContainer container = new LiquidGlassContainer(window.activity);
                container.bind(window.source);
                window.add(container, 0, 0, W, H);
                LiquidGlassView first = new LiquidGlassView(window.activity), glass = new LiquidGlassView(window.activity);
                glass.setAdaptiveContentEnabled(true);
                container.addView(first, at(0, 0, 10, 10));  // decides on the style
                container.addView(glass, at(20, 40, 120, 120));
                View ink = new View(window.activity);
                ink.setBackgroundColor(Color.BLACK);
                int[][] frames = new int[4][];
                for (int i = 0; i < 4; i++) {
                    if (i == 2) glass.removeView(ink);
                    if (i % 2 == 1) glass.addView(ink, new FrameLayout.LayoutParams(20, 20, 17));
                    first.setStyle(i < 2 ? LiquidGlassView.STYLE_REGULAR : LiquidGlassView.STYLE_CLEAR);
                    window.frame();
                    frames[i] = window.frame();
                }
                int beside = 100 * W + 80 + 12;
                assertEquals("frosted glass needs none", frames[0][beside], frames[1][beside]);
                int tinted = Color.green(frames[2][beside]), change = Color.green(frames[3][beside]) - tinted, room = base > 153 ? 255 - tinted : -tinted;
                assertTrue(base + " changes by " + change, room > 0 ? change > 0.1 * room - 1 : change < 0.1 * room + 1);
                ink.setBackgroundColor(0x19000000);
                window.frame();
                assertEquals("a faint surface is no content", Color.green(frames[2][beside]), Color.green(window.frame()[beside]), 2);
                ink.setBackgroundColor(Color.BLACK);
                // Also if it only becomes clear once the content is drawn, and just as long as it is.
                first.setStyle(LiquidGlassView.STYLE_REGULAR);
                window.frame();
                assertArrayEquals(frames[1], window.frame());
                glass.removeView(ink);
                glass.addView(ink, new FrameLayout.LayoutParams(20, 20, 17));
                window.frame();
                first.setStyle(LiquidGlassView.STYLE_CLEAR);
                window.frame();
                assertArrayEquals(frames[3], window.frame());
            }
        });
    }

    /** Between the tabs, a clear bar shows every detail of what is behind it, and a frosted one does not. */
    @Test
    public void theTabBarCanBeClear() {
        try (TestWindow window = new TestWindow()) {
            LiquidGlassTabs tabs = new LiquidGlassTabs(window.activity);
            tabs.addTab("A", null);
            tabs.addTab("B", null);
            tabs.bind(window.source);
            tabs.setSelectedTab(1);
            ReflectionHelpers.<LiquidGlassView>getField(tabs, "bar").veiled = false;
            int[] plain = window.frame();
            window.add(tabs, 10, 60, 140, 60);
            for (int style : new int[]{LiquidGlassView.STYLE_REGULAR, LiquidGlassView.STYLE_CLEAR}) {
                tabs.setStyle(style);
                TestWindow.idleFor(1500);
                window.frame();
                int[] seen = window.frame();
                int same = 0;
                for (int x = 64; x < 72; x++) if (plain[90 * W + x] == seen[90 * W + x]) same++;
                assertEquals(style == LiquidGlassView.STYLE_CLEAR ? 8 : 0, same);
            }
        }
    }

    // ---- Material ----

    /** The reason for the material to adapt: black content turns white where black could not be read. */
    @Test
    public void contentIsLegibleOverAnyColor() {
        for (int style : new int[]{LiquidGlassView.STYLE_REGULAR, LiquidGlassView.STYLE_CLEAR}) isLegibleOverAnyColor(style);
    }

    private static void isLegibleOverAnyColor(int style) {
        boolean clear = style == LiquidGlassView.STYLE_CLEAR;
        try (TestWindow window = new TestWindow()) {
            // Clear glass has to adapt at any size. The system is light here.
            LiquidGlassView glass = glass(window, 20, 40, 120, clear ? 110 : 90);
            glass.setStyle(style);
            glass.setAdaptiveContentEnabled(true);
            View ink = new View(window.activity);
            ink.setBackgroundColor(Color.BLACK);
            glass.addView(ink, new FrameLayout.LayoutParams(20, 20, 17));
            forAll(0, 150, random -> {
                int color = 0xFF000000 | random.nextInt(0x1000000);
                // Right where it changes over, both are grey for a moment.
                if (Math.abs(brightness(color) - (clear ? 0.575 : 0.44)) < 0.01) return;
                plain(window, color);
                int[] pixels = window.frame();
                double contrast = contrast(pixels[85 * W + 80], pixels[85 * W + 50]);
                assertTrue(Integer.toHexString(color) + " leads to a contrast of " + contrast, contrast >= 4);
            });
        }
    }

    /** An accent colour must not vanish on glass over the same colour, but stays as it is on any other. */
    @Test
    public void colouredContentStaysLegible() {
        try (TestWindow window = new TestWindow()) {
            LiquidGlassView glass = glass(window, 20, 40, 120, 90);
            glass.setAdaptiveContentEnabled(true);
            View ink = new View(window.activity);
            glass.addView(ink, new FrameLayout.LayoutParams(20, 20, 17));
            forAll(0, 150, random -> {
                int color = 0xFF000000 | random.nextInt(0x1000000), accent = random.nextInt(4) == 0 ? color : 0xFF000000 | random.nextInt(0x1000000);
                boolean clear = random.nextBoolean();
                if (Math.abs(brightness(color) - (clear ? 0.575 : 0.44)) < 0.03) return;
                glass.setStyle(clear ? LiquidGlassView.STYLE_CLEAR : LiquidGlassView.STYLE_REGULAR);
                plain(window, color);
                ink.setBackgroundColor(accent);
                // The software renderer here leaves out a layer in the frame in which one within it gets another
                // size, which it does with the blur. The one on phones does not.
                window.frame();
                int[] pixels = window.frame();
                double contrast = contrast(pixels[85 * W + 80], pixels[85 * W + 50]);
                String what = Integer.toHexString(accent) + " -> " + Integer.toHexString(pixels[85 * W + 80]) + " on " + Integer.toHexString(color) + " -> " + Integer.toHexString(pixels[85 * W + 50]) + (clear ? " clear" : "");
                assertTrue(what + " leads to a contrast of " + contrast, contrast >= 2.6);
                if (brightness(color) > (clear ? 0.61 : 0.5) && brightness(accent) < 0.5 && contrast(accent, pixels[85 * W + 50]) > 3.5) {
                    assertTrue(what + " changed to " + Integer.toHexString(pixels[85 * W + 80]), LiquidGlassViewTest.distance(accent, pixels[85 * W + 80]) <= 3);
                }
            });
        }
    }

    /** Adapting content is the same as having set the right colour, down to every pixel. */
    @Test
    public void adaptingOnlyChangesTheTone() {
        forAll(0, 12, random -> {
            try (TestWindow window = new TestWindow()) {
                boolean dark = random.nextBoolean();
                plain(window, dark ? 0xFF101010 : 0xFFF0F0F0);
                LiquidGlassView glass = glass(window, 30, 50, 90, 90);
                View ink = new View(window.activity);
                glass.addView(ink, at(random.nextInt(60), random.nextInt(60), 5 + random.nextInt(30), 5 + random.nextInt(30)));
                ink.setBackgroundColor(dark ? Color.WHITE : Color.BLACK);
                int[] expected = window.frame();
                ink.setBackgroundColor(Color.BLACK);
                glass.setAdaptiveContentEnabled(true);
                int[] actual = window.frame();
                for (int i = 0; i < W * H; i++) {
                    assertTrue("at " + i % W + "," + i / W, LiquidGlassViewTest.distance(expected[i], actual[i]) <= 2);
                }
            }
        });
    }

    /** While the content is out of focus, nothing but the content may show. */
    @Test
    public void nothingShowsWithoutContent() {
        forAll(0, 12, random -> {
            try (TestWindow window = new TestWindow()) {
                plain(window, 0xFF000000 | random.nextInt(0x1000000));
                LiquidGlassView glass = glass(window, 40, 60, 80, 60);
                glass.setAdaptiveContentEnabled(random.nextBoolean());
                glass.setCornerRadius(0);
                glass.addView(new View(window.activity));
                int[] expected = window.frame();
                glass.haze = 0.2f + 0.8f * random.nextFloat();
                glass.redraw();
                assertArrayEquals(expected, window.frame());
            }
        });
    }

    /** Glass gets lighter or darker than what is behind it, but not greyer, unlike a plain veil. */
    @Test
    public void coloursKeepTheirStrength() {
        try (TestWindow window = new TestWindow()) {
            LiquidGlassView glass = glass(window, 20, 40, 120, 90);
            glass.setAppearance(LiquidGlassView.APPEARANCE_LIGHT);
            forAll(0, 100, random -> {
                int color = 0xFF000000 | random.nextInt(0x1000000);
                for (int shift = 0; shift <= 16; shift += 8) {  // the strongest ones are the hardest
                    int extreme = random.nextInt(3);
                    if (extreme < 2) color = color & ~(0xFF << shift) | extreme * 0xFF << shift;
                }
                plain(window, color);
                int seen = window.frame()[85 * W + 80];
                double light = brightness(color), expected = 0.56 + 0.44 * light;
                // Green loses the most, 0.075. Just cutting off what cannot be shown would cost 0.105.
                assertEquals(Integer.toHexString(color) + " " + Integer.toHexString(seen), expected, brightness(seen), 0.085);
                for (int shift = 0; shift <= 16; shift += 8) {
                    double value = expected + 0.9 * ((color >> shift & 0xFF) / 255.0 - light);
                    double shown = (seen >> shift & 0xFF) / 255.0;
                    assertTrue(Integer.toHexString(color) + " " + Integer.toHexString(seen), shown > Math.min(value, 1) - 0.05 && shown < value + 0.12);
                }
            });
        }
    }

    /** What is blurred is drawn with fewer pixels. Nobody may notice where that begins. */
    @Test
    public void theResolutionOfTheBackdropDoesNotShow() {
        forAll(0, 20, random -> {
            try (TestWindow window = new TestWindow()) {
                LiquidGlassView glass = glass(window, random.nextInt(60), random.nextInt(100), 80, 80);
                double deviation = random.nextBoolean() ? 4 : 12;
                int[][] frames = new int[2][];
                for (int i = 0; i < 2; i++) {
                    glass.setBlurRadius((float) ((deviation + 0.02 * i - 0.01 - 0.5) * Math.sqrt(3)));
                    frames[i] = window.frame();
                }
                assertTrue("nothing to compare", ReflectionHelpers.<Integer>getField(ReflectionHelpers.<Binding>getField(glass, "binding").backdrop, "coarse") > 1);
                double sum = 0;
                for (int i = 0; i < W * H; i++) {
                    int difference = LiquidGlassViewTest.distance(frames[0][i], frames[1][i]);
                    assertTrue("at " + i % W + "," + i / W + ": " + difference, difference <= 40);
                    sum += difference;
                }
                assertTrue("on average " + sum / 6400, sum / 6400 < 6);
            }
        });
    }

    /** Only as much is blurred as the glass looks at. More of it, which another glass needs, looks the same. */
    @Test
    public void theBackdropReachesFarEnough() {
        forAll(0, 24, random -> {
            try (TestWindow window = new TestWindow()) {
                LiquidGlassContainer container = new LiquidGlassContainer(window.activity);
                container.bind(window.source);
                window.add(container, 30, 30, 100, 140);
                int size = 50 + random.nextInt(50);
                LiquidGlassView glass = new LiquidGlassView(window.activity), flat = new LiquidGlassView(window.activity);
                container.addView(glass, at(0, 0, size, size));
                if (random.nextBoolean()) glass.setStyle(LiquidGlassView.STYLE_CLEAR);
                container.addView(flat, at(88, 128, 12, 12));
                flat.lensRoom = 60;
                glass.setBlurRadius(random.nextInt(51));
                glass.setScaleX(0.4f + random.nextFloat() * 0.6f);
                glass.setScaleY(0.4f + random.nextFloat() * 0.6f);
                int[] expected = window.frame();
                flat.setVisibility(View.GONE);
                int[] actual = window.frame();
                for (int y = 30; y < 30 + size; y++) {
                    for (int x = 30; x < 30 + size; x++) {
                        int difference = LiquidGlassViewTest.distance(expected[y * W + x], actual[y * W + x]);
                        assertTrue("at " + x + "," + y + ": " + difference, difference <= 8);
                    }
                }
            }
        });
    }

    /** Small glass goes with the content and large glass with the system, unless told otherwise. */
    @Test
    public void theGlassIsLightOrDark() {
        forAll(0, 24, random -> {
            try (TestWindow window = new TestWindow()) {
                boolean light = random.nextBoolean(), large = random.nextBoolean();
                int appearance = random.nextInt(3);
                plain(window, light ? 0xFFE0E0E0 : 0xFF202020);
                LiquidGlassView glass = glass(window, 10, 10, 140, large ? 140 : 60);
                glass.setAppearance(appearance);
                double seen = brightness(window.frame()[40 * W + 80]);
                boolean expected = appearance == LiquidGlassView.APPEARANCE_AUTO ? large || light : appearance == LiquidGlassView.APPEARANCE_LIGHT;
                assertTrue(seen + " but expected light: " + expected, expected ? seen > 0.5 : seen < 0.5);
            }
        });
    }

    /** What is off the source must not count, or glass near the edge of the screen looks different. */
    @Test
    public void theEdgeOfTheSourceDoesNotShow() {
        forAll(0, 16, random -> {
            try (TestWindow window = new TestWindow()) {
                plain(window, random.nextBoolean() ? 0xFFD0E0F0 : 0xFF203040);
                LiquidGlassView middle = glass(window, 50, 70, 60, 60);
                middle.setShadowEnabled(false);
                int expected = window.frame()[100 * W + 80];
                int left = random.nextBoolean() ? 0 : W - 60, top = random.nextBoolean() ? 0 : H - 60;
                middle.setTranslationX(left - 50);
                middle.setTranslationY(top - 70);
                int actual = window.frame()[(top + 30) * W + left + 30];
                assertTrue(Integer.toHexString(expected) + " " + Integer.toHexString(actual), LiquidGlassViewTest.distance(expected, actual) <= 2);
            }
        });
    }

    /** Where the source ends its last colour goes on, instead of a gap that what is below shines through. */
    @Test
    public void glassIsWholeAtTheEdgeOfTheSource() {
        forAll(0, 24, random -> {
            try (TestWindow window = new TestWindow()) {
                plain(window, Color.WHITE);
                window.root.setBackgroundColor(Color.BLACK);
                window.source.setVisibility(View.INVISIBLE);  // only seen through the glass
                window.source.setLayoutParams(at(30, 40, 90, 110));
                LiquidGlassView glass = glass(window, 5 + random.nextInt(90), 15 + random.nextInt(110), 50, 50);
                glass.setCornerRadius(0);
                glass.setBlurRadius(random.nextInt(50));
                glass.setAppearance(LiquidGlassView.APPEARANCE_LIGHT);
                if (random.nextBoolean()) glass.setStyle(LiquidGlassView.STYLE_CLEAR);
                int[] pixels = window.frame();
                for (int y = 5; y < 45; y++) {
                    for (int x = 5; x < 45; x++) {
                        int color = pixels[(glass.getTop() + y) * W + glass.getLeft() + x];
                        assertTrue("at " + x + "," + y + ": " + Integer.toHexString(color), Color.green(color) > 235);
                    }
                }
            }
        });
    }

    /** With nothing behind it, the glass goes with the system, which is light here. */
    @Test
    public void glassOverNothingIsLight() {
        try (TestWindow window = new TestWindow()) {
            window.source.removeAllViews();
            window.root.setBackgroundColor(0xFF808080);
            glass(window, 20, 40, 60, 60);
            assertTrue(brightness(window.frame()[70 * W + 50]) > 0.6);
        }
    }

    /** The line around the glass fades out over its whole width, with and without a shadow. */
    @Test
    @Config(sdk = 36, qualifiers = "xxxhdpi")
    public void theOutlineIsNotCutOff() {
        try (TestWindow window = new TestWindow()) {
            plain(window, Color.WHITE);
            LiquidGlassView glass = glass(window, 40, 40, 80, 80);
            glass.setCornerRadius(0);
            glass.setShadowEnabled(false);
            int[] pixels = window.frame();
            int first = Color.red(pixels[80 * W + 120]), second = Color.red(pixels[80 * W + 121]), third = Color.red(pixels[80 * W + 122]);
            assertTrue(first + " " + second + " " + third, first < 230 && second < 230 && first <= second && second < third && third < 255);
        }
    }

    /** The shadow only ever darkens, reaches as far as promised, and can be switched off. */
    @Test
    public void theShadowStaysAroundTheGlass() {
        forAll(0, 16, random -> {
            try (TestWindow window = new TestWindow()) {
                plain(window, 0xFF808080 | random.nextInt(0x1000000));
                int[] before = window.frame();
                int size = 20 + random.nextInt(50);
                LiquidGlassView glass = glass(window, 80 - size / 2, 100 - size / 2, size, size);
                window.frame();
                boolean shadow = random.nextBoolean();
                glass.setShadowEnabled(shadow);
                int[] after = window.frame();
                boolean darker = false;
                for (int i = 0; i < W * H; i++) {
                    double dx = Math.max(Math.abs(i % W + 0.5 - 80) - size / 2.0, 0), dy = Math.max(Math.abs(i / W + 0.5 - 100) - size / 2.0, 0);
                    double away = Math.hypot(dx, dy);
                    if (away > (shadow ? Math.max(size * 0.6, 12) + 4 + Shaders.COARSE : 2.5)) assertEquals("at " + i % W + "," + i / W, before[i], after[i]);
                    else if (away > 2.5) {
                        assertTrue(brightness(after[i]) <= brightness(before[i]));
                        darker |= after[i] != before[i];
                    }
                }
                assertEquals(shadow, darker);
                RenderNode node = ReflectionHelpers.getField(ReflectionHelpers.<Binding>getField(glass, "binding").backdrop, "shadow");
                assertEquals("no work for nothing", shadow, node.hasDisplayList());
            }
        });
    }

    /** The glass needs its parent to stop clipping. That must not show in anything else. */
    @Test
    public void otherViewsStayClipped() {
        forAll(0, 8, random -> {
            try (TestWindow window = new TestWindow()) {
                View large = new View(window.activity) {
                    @Override
                    protected void onDraw(android.graphics.Canvas canvas) {
                        canvas.drawColor(Color.RED);
                    }
                };
                window.add(large, 10 + random.nextInt(20), 10, 30, 30);
                int[] before = window.frame();
                View glass = random.nextBoolean() ? glass(window, 100, 100, 40, 40) : control(window, random.nextInt(3));
                glass.setVisibility(View.INVISIBLE);
                assertArrayEquals(before, window.frame());
                window.root.removeView(glass);
                large.setLayoutParams(at(40 + random.nextInt(20), 20, 50, 20));
                int[] after = window.frame();
                for (int i = 0; i < W * H; i++) {
                    boolean inside = i % W >= large.getLeft() && i % W < large.getRight() && i / W >= 20 && i / W < 40;
                    assertEquals("at " + i % W + "," + i / W, inside, after[i] == Color.RED);
                }
            }
        });
    }

    // ---- Merging ----

    private static FrameLayout.LayoutParams at(int left, int top, int width, int height) {
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(width, height);
        params.leftMargin = left;
        params.topMargin = top;
        return params;
    }

    /** Glasses in a container look the same as on their own, as long as they are far enough apart. */
    @Test
    public void distantGlassesDoNotMerge() {
        forAll(0, 16, random -> {
            int count = 1 + random.nextInt(4), spacing = random.nextInt(8);
            float[] radius = new float[count];
            int[] tint = new int[count], left = new int[count], height = new int[count];
            for (int i = 0; i < count; i++) {
                radius[i] = random.nextInt(30);
                tint[i] = random.nextInt();
                left[i] = random.nextInt(40);
                height[i] = 28 - 2 * i;  // the first one decides for all, so it is the largest
            }
            int[][] frames = new int[2][];
            for (int alone = 0; alone < 2; alone++) {
                try (TestWindow window = new TestWindow()) {
                    LiquidGlassContainer container = new LiquidGlassContainer(window.activity);
                    container.setSpacing(spacing);
                    if (alone == 0) container.bind(window.source);
                    window.add(container, 0, 0, W, H);
                    for (int i = 0; i < count; i++) {
                        LiquidGlassView glass = new LiquidGlassView(window.activity);
                        glass.setCornerRadius(radius[i]);
                        glass.setTintColor(tint[i]);
                        glass.setShadowEnabled(false);
                        glass.setBlurRadius(3);
                        glass.setAppearance(LiquidGlassView.APPEARANCE_LIGHT);
                        FrameLayout.LayoutParams params = at(left[i], 4 + 49 * i, 100, height[i]);
                        if (alone == 0) {
                            container.addView(glass, params);
                        } else {
                            glass.bind(window.source);
                            window.root.addView(glass, params);
                        }
                    }
                    frames[alone] = window.frame();
                }
            }
            for (int i = 0; i < W * H; i++) {
                int a = frames[0][i], b = frames[1][i];
                assertTrue("at " + i % W + "," + i / W + ": " + Integer.toHexString(a) + " " + Integer.toHexString(b),
                        LiquidGlassViewTest.distance(a, b) <= 5 && Math.abs(Color.blue(a) - Color.blue(b)) <= 5);
            }
        });
    }

    /** Two glasses touch exactly if the gap between them is at most the spacing. */
    @Test
    public void glassesMergeAtTheSpacing() {
        forAll(0, 24, random -> {
            try (TestWindow window = new TestWindow()) {
                window.root.setBackgroundColor(Color.MAGENTA);
                plain(window, Color.GREEN);
                window.source.setVisibility(View.INVISIBLE);
                int spacing = 10 + random.nextInt(20), gap = 2 + 2 * random.nextInt(20);
                if (Math.abs(gap - spacing) < 4) return;  // only just touching
                LiquidGlassContainer container = new LiquidGlassContainer(window.activity);
                container.setSpacing(spacing);
                container.bind(window.source);
                window.add(container, 0, 0, W, H);
                for (int i = 0; i < 2; i++) {
                    LiquidGlassView glass = new LiquidGlassView(window.activity);
                    glass.setStyle(LiquidGlassView.STYLE_CLEAR);
                    glass.setShadowEnabled(false);
                    glass.gloss = 0;
                    container.addView(glass, at(i == 0 ? 80 - gap / 2 - 50 : 80 + gap / 2, 60, 50, 60));
                }
                int[] pixels = window.frame();
                int middle = pixels[90 * W + 80];
                assertEquals("gap " + gap + ", spacing " + spacing, gap < spacing, Color.green(middle) > 128);
            }
        });
    }

    /** Any history of moving, showing and removing glasses ends up the same as starting out like that. */
    @Test
    public void aContainerShowsItsCurrentState() {
        forAll(0, 12, random -> {
            try (TestWindow window = new TestWindow()) {
                LiquidGlassContainer container = new LiquidGlassContainer(window.activity);
                container.bind(window.source);
                window.add(container, 0, 0, W, H);
                for (int step = 0; step < 16; step++) {
                    int count = container.getChildCount();
                    LiquidGlassView any = count == 0 ? null : (LiquidGlassView) container.getChildAt(random.nextInt(count));
                    int action = any == null ? 0 : random.nextInt(7);
                    switch (action) {
                        case 0:
                            if (count >= 5) break;
                            LiquidGlassView added = new LiquidGlassView(window.activity);
                            container.addView(added, at(random.nextInt(90), random.nextInt(140), 20 + random.nextInt(50), 20 + random.nextInt(40)));
                            if (random.nextBoolean()) added.setVisibility(View.INVISIBLE);
                            break;
                        case 1: container.removeView(any); break;
                        case 2: any.setTranslationX(random.nextInt(40) - 20); break;
                        case 3: any.materialize(); break;
                        case 4: any.dematerialize(); break;
                        case 5: any.setTintColor(random.nextInt()); break;
                        case 6: window.pattern.change(); break;
                    }
                    if (random.nextBoolean()) window.frame();
                }
                TestWindow.idleFor(1500);
                int[] actual = window.frame();
                try (TestWindow fresh = new TestWindow()) {
                    fresh.pattern.seed = window.pattern.seed;
                    LiquidGlassContainer copy = new LiquidGlassContainer(fresh.activity);
                    copy.bind(fresh.source);
                    fresh.add(copy, 0, 0, W, H);
                    for (int i = 0; i < container.getChildCount(); i++) {
                        LiquidGlassView from = (LiquidGlassView) container.getChildAt(i), to = new LiquidGlassView(fresh.activity);
                        to.setTintColor(Color.argb(from.tintAlpha, from.tintRed, from.tintGreen, from.tintBlue));
                        to.setTranslationX(from.getTranslationX());
                        to.setVisibility(from.getVisibility());
                        copy.addView(to, at(from.getLeft(), from.getTop(), from.getWidth(), from.getHeight()));
                    }
                    assertArrayEquals(fresh.frame(), actual);
                }
            }
        });
    }

    /** Each glass knows what is behind it, even in a container that is smaller than the colours it collects. */
    @Test
    public void everyGlassInANarrowContainerAdapts() {
        forAll(0, 12, random -> {
            try (TestWindow window = new TestWindow()) {
                plain(window, 0xFF101010);
                LiquidGlassContainer container = new LiquidGlassContainer(window.activity);
                container.setSpacing(0);
                container.bind(window.source);
                int size = 8 + random.nextInt(8), count = 1 + random.nextInt(LiquidGlassContainer.MAX_SHAPES);
                window.add(container, 60, 10, size, H - 10);
                for (int i = 0; i < count; i++) {
                    LiquidGlassView glass = new LiquidGlassView(window.activity);
                    glass.setShadowEnabled(false);
                    container.addView(glass, at(0, i * 11, size, size));
                }
                int[] pixels = window.frame();
                for (int i = 0; i < count; i++) {
                    double seen = brightness(pixels[(10 + i * 11 + size / 2) * W + 60 + size / 2]);
                    assertTrue("glass " + i + " of " + count + " is light: " + seen, seen < 0.5);
                }
            }
        });
    }

    /** The content of every glass goes with what is behind that one, not with the others. */
    @Test
    public void contentAdaptsToItsOwnGlass() {
        forAll(0, 12, random -> {
            try (TestWindow window = new TestWindow()) {
                plain(window, 0xFFE8E8E8);
                View dark = new View(window.activity);
                dark.setBackgroundColor(0xFF101010);
                boolean top = random.nextBoolean();
                window.source.addView(dark, at(0, top ? 0 : 100, W, 100));
                LiquidGlassContainer container = new LiquidGlassContainer(window.activity);
                container.bind(window.source);
                window.add(container, 0, 0, W, H);
                int count = 2 + random.nextInt(5);
                for (int i = 0; i < count; i++) {
                    LiquidGlassView glass = new LiquidGlassView(window.activity);
                    glass.setAdaptiveContentEnabled(true);
                    glass.setShadowEnabled(false);
                    View ink = new View(window.activity);
                    ink.setBackgroundColor(Color.BLACK);
                    glass.addView(ink, new FrameLayout.LayoutParams(10, 10, 17));
                    container.addView(glass, at(5 + 51 * (i / 2), i % 2 == 0 ? 25 : 125, 40, 40));
                }
                int[] pixels = window.frame();
                for (int i = 0; i < count; i++) {
                    double seen = brightness(pixels[(i % 2 == 0 ? 45 : 145) * W + 25 + 51 * (i / 2)]);
                    boolean white = i % 2 == 0 == top;
                    assertTrue("content " + i + " is " + seen, white ? seen > 0.9 : seen < 0.1);
                }
            }
        });
    }

    // ---- Motion ----

    /** However the time is divided into frames, the spring gets to the same place, and comes to rest there. */
    @Test
    public void springsDoNotDependOnTheFrameRate() {
        forAll(0, 2000, random -> {
            float response = 0.1f + random.nextFloat(), damping = 0.1f + 0.89f * random.nextFloat();
            Spring[] springs = new Spring[2];
            for (int i = 0; i < 2; i++) springs[i] = new Spring(0, response, damping);
            springs[0].velocity = springs[1].velocity = random.nextFloat() * 20 - 10;
            springs[0].target = springs[1].target = random.nextFloat() * 20 - 10;
            float time = random.nextFloat() * response;
            int frames = 1 + random.nextInt(20);
            springs[0].advance(time);
            for (int i = 0; i < frames; i++) springs[1].advance(time / frames);
            assertEquals(springs[0].value, springs[1].value, 0.01);
            assertEquals(springs[0].velocity, springs[1].velocity, 0.01 * 6.3 / response);
            int steps = 0;
            while (springs[1].advance(0.016f)) assertTrue("never rests", ++steps < 20_000);
            assertEquals(springs[1].target, springs[1].value, 0);
            assertEquals(0, springs[1].velocity, 0);
        });
    }

    /** However wildly it is thrown around, the glass stays where it has room to be drawn. */
    @Test
    public void motionStaysWithinItsRoom() {
        forAll(0, 12, random -> {
            try (TestWindow window = new TestWindow()) {
                int width = 20 + random.nextInt(100), height = 20 + random.nextInt(100);
                LiquidGlassView glass = glass(window, 10, 10, width, height);
                glass.setTouchEffectEnabled(true);
                glass.setElasticEnabled(true);
                float density = window.activity.getResources().getDisplayMetrics().density, most = 0;
                long down = SystemClock.uptimeMillis();
                float x = 20, y = 20;
                touchScreen(window, glass, down, down, MotionEvent.ACTION_DOWN, x, y);
                for (int i = 0; i < 80; i++) {
                    if (random.nextInt(8) == 0) glass.setPressed(random.nextBoolean());
                    x += (i / 10 % 2 == 0 ? 1 : -1) * random.nextInt(200);
                    y += random.nextInt(21) - 10;
                    touchScreen(window, glass, down, SystemClock.uptimeMillis(), MotionEvent.ACTION_MOVE, x, y);
                    TestWindow.idleFor(8);
                    float room = glass.room() * density;
                    most = Math.max(most, Math.max((glass.flexX - 1) * width / 2 + Math.abs(glass.shiftX), (glass.flexY - 1) * height / 2 + Math.abs(glass.shiftY)));
                    assertTrue(most + " of " + room, most <= room);
                }
                assertTrue("hardly moved: " + most, most > 3 * density);
            }
        });
    }

    /** The glass appears and disappears completely, whatever interrupts it. */
    @Test
    public void transitionsEndWhereTheyShould() {
        forAll(0, 16, random -> {
            try (TestWindow window = new TestWindow()) {
                LiquidGlassView glass = glass(window, 20, 40, 120, 100);
                int[] with = window.frame();
                glass.setVisibility(View.INVISIBLE);
                int[] without = window.frame();
                boolean shown = false;
                for (int i = 0; i < 6; i++) {
                    shown = random.nextBoolean();
                    if (shown) glass.materialize();
                    else glass.dematerialize();
                    if (random.nextBoolean()) TestWindow.idleFor(random.nextInt(300));
                }
                TestWindow.idleFor(1500);
                assertEquals(shown ? View.VISIBLE : View.INVISIBLE, glass.getVisibility());
                assertArrayEquals(shown ? with : without, window.frame());
            }
        });
    }

    /** A finger lights the glass up in its own colour, and lifting it takes that back. */
    @Test
    public void aTouchLightsTheGlassUp() {
        try (TestWindow window = new TestWindow()) {
            LiquidGlassView glass = glass(window, 40, 80, 80, 40);
            glass.setTouchEffectEnabled(true);
            forAll(0, 12, random -> {
                int color = 0xFF000000 | random.nextInt(0x1000000);
                plain(window, color);
                int[] before = window.frame();
                long down = SystemClock.uptimeMillis();
                LiquidGlassViewTest.touch(glass, down, down, MotionEvent.ACTION_DOWN, 40, 20);
                TestWindow.idleFor(500);
                int rest = before[100 * W + 80], lit = window.frame()[100 * W + 80];
                for (int shift = 0; shift <= 16; shift += 8) {
                    int a = rest >> shift & 0xFF, b = lit >> shift & 0xFF;
                    assertTrue(Integer.toHexString(rest) + " " + Integer.toHexString(lit), b >= Math.min(1.3 * a, 254) && b <= 1.35 * a + 45);
                }
                LiquidGlassViewTest.touch(glass, down, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, 40, 20);
                TestWindow.idleFor(3000);
                assertArrayEquals(before, window.frame());
            });
        }
    }

    /** A new glass comes out of the closest one, which swells and gets out of focus until it has let go. */
    @Test
    public void theOldGlassGivesSomeOfItselfAway() {
        forAll(0, 10, random -> {
            try (TestWindow window = new TestWindow()) {
                LiquidGlassContainer container = new LiquidGlassContainer(window.activity);
                container.bind(window.source);
                window.add(container, 0, 0, W, H);
                LiquidGlassView[] glasses = new LiquidGlassView[3];
                int[] left = {10, 60, 115};
                for (int i = 0; i < 3; i++) container.addView(glasses[i] = new LiquidGlassView(window.activity), at(left[i], 60, 30, 30));
                int fresh = random.nextInt(2) * 2;
                LiquidGlassView closest = glasses[1], other = glasses[2 - fresh];
                int[] with = window.frame();
                glasses[fresh].setVisibility(View.INVISIBLE);
                int[] without = window.frame();
                for (int times = 0; times < 2; times++) {
                    boolean appears = times == 0;
                    if (appears) glasses[fresh].materialize();
                    else glasses[fresh].dematerialize();
                    float largest = 1, mostHaze = 0, furthest = 0;
                    for (int i = 0; i < 40; i++) {
                        window.draw();
                        TestWindow.idleFor(16);
                        largest = Math.max(largest, closest.flexX);
                        mostHaze = Math.max(mostHaze, closest.haze);
                        furthest = Math.max(furthest, glasses[fresh].presence);
                        assertEquals("the other one stays out of it", 1, other.flexX, 0);
                        assertTrue("less than nothing", glasses[fresh].presence >= 0);
                    }
                    assertTrue("grows to " + largest, largest > 1.1 && largest <= 1.25);
                    assertTrue("haze " + mostHaze, mostHaze > 0.7);
                    if (appears) assertTrue("goes too far: " + furthest, furthest > 1.05 && furthest < 1.3);
                    TestWindow.idleFor(3000);
                    assertArrayEquals(appears ? with : without, window.frame());
                }
            }
        });
    }

    /** It forms by bending light more and more, so it must start out as good as invisible. */
    @Test
    public void theGlassFormsGradually() {
        forms(LiquidGlassView.STYLE_REGULAR);
        forms(LiquidGlassView.STYLE_CLEAR);
    }

    private static void forms(int style) {
        try (TestWindow window = new TestWindow()) {
            LiquidGlassView glass = glass(window, 20, 40, 120, 100);
            glass.setStyle(style);
            glass.setVisibility(View.INVISIBLE);
            int[] before = window.frame();
            glass.materialize();
            double last = 0;
            for (int frame = 0; frame < 20; frame++) {
                TestWindow.idleFor(16);
                int[] now = window.draw();
                double difference = 0;
                for (int i = 0; i < before.length; i++) difference += LiquidGlassViewTest.distance(before[i], now[i]);
                difference /= 120 * 100;
                if (frame == 0) assertTrue("starts with " + difference, difference < 16);
                assertTrue("frame " + frame + " goes back from " + last + " to " + difference, difference > last - 2);
                last = difference;
            }
            assertTrue("ends with " + last, last > 30);
        }
    }

    /** Whatever was going on when a glass left the window, it comes back at rest. */
    @Test
    public void leavingTheWindowEndsAllMotion() {
        forAll(0, 24, random -> {
            try (TestWindow window = new TestWindow()) {
                LiquidGlassContainer container = new LiquidGlassContainer(window.activity);
                container.bind(window.source);
                window.add(container, 0, 0, W, H);
                LiquidGlassView[] glasses = new LiquidGlassView[2];
                for (int i = 0; i < 2; i++) {
                    container.addView(glasses[i] = new LiquidGlassView(window.activity), at(30 + 55 * i, 60, 40, 40));
                    glasses[i].setTouchEffectEnabled(true);
                    glasses[i].setElasticEnabled(true);
                }
                int[] expected = window.frame();
                glasses[1].setVisibility(View.INVISIBLE);
                window.frame();
                glasses[1].materialize();
                for (int i = random.nextInt(24); i >= 0; i--) {  // the other glass takes part once this one shows
                    window.draw();
                    TestWindow.idleFor(16);
                }
                if (random.nextBoolean()) {
                    long down = SystemClock.uptimeMillis();
                    for (int i = 0; i < 4; i++) {
                        LiquidGlassViewTest.touch(glasses[0], down, SystemClock.uptimeMillis(), i == 0 ? MotionEvent.ACTION_DOWN : MotionEvent.ACTION_MOVE, 20 + 9 * i, 20);
                        TestWindow.idleFor(16);
                    }
                }
                window.root.removeView(container);
                TestWindow.idleFor(random.nextInt(50));
                window.add(container, 0, 0, W, H);
                int[] actual = window.frame();
                for (LiquidGlassView glass : glasses) assertEquals("the content is out of focus", 0, glass.haze, 0);
                assertArrayEquals(expected, actual);
            }
        });
    }

    /** With animations switched off in the system, everything still ends up in the right state, only at once. */
    @Test
    public void reducedMotionSkipsTheMotion() {
        try (TestWindow window = new TestWindow()) {
            ReflectionHelpers.callStaticMethod(ValueAnimator.class, "setDurationScale", ReflectionHelpers.ClassParameter.from(float.class, 0f));
            LiquidGlassView glass = glass(window, 20, 40, 120, 100);
            glass.setTouchEffectEnabled(true);
            glass.setElasticEnabled(true);
            window.frame();
            glass.dematerialize();
            TestWindow.idleFor(24);
            assertEquals(View.INVISIBLE, glass.getVisibility());
            glass.materialize();
            TestWindow.idleFor(24);
            assertEquals(1, glass.presence, 0);
        } finally {
            ReflectionHelpers.callStaticMethod(ValueAnimator.class, "setDurationScale", ReflectionHelpers.ClassParameter.from(float.class, 1f));
        }
    }

    // ---- Scroll edge ----

    /** The soft edge begins without a visible border, and the content is gone at the other end. */
    @Test
    public void contentDissolvesTowardsTheEdge() {
        forAll(0, 8, random -> {
            try (TestWindow window = new TestWindow()) {
                int[] plain = window.frame();
                boolean top = random.nextBoolean();
                LiquidGlassScrollEdge edge = new LiquidGlassScrollEdge(window.activity);
                edge.setEdge(top ? LiquidGlassScrollEdge.EDGE_TOP : LiquidGlassScrollEdge.EDGE_BOTTOM);
                edge.bind(window.source);
                window.add(edge, 0, top ? 0 : 100, W, 100);
                int[] pixels = window.frame();
                double[] change = new double[100];  // from the inside to the edge
                for (int y = 0; y < H; y++) {
                    int along = top ? 99 - y : y - 100;
                    for (int x = 0; x < W; x++) {
                        int difference = LiquidGlassViewTest.distance(plain[y * W + x], pixels[y * W + x]);
                        if (along < 0) assertEquals("outside", 0, difference);
                        else change[along] += (double) difference / W;
                    }
                }
                assertTrue("a border of " + change[1], change[1] < 1);
                assertTrue("still there: " + change[98], change[98] > 60);
            }
        });
    }

    // ---- Controls ----

    private static void drag(TestWindow window, View view, float fromX, float toX, boolean release) {
        long down = SystemClock.uptimeMillis();
        int[] at = new int[2];
        view.getLocationOnScreen(at);
        float y = at[1] + view.getHeight() / 2f;
        touchScreen(window, view, down, down, MotionEvent.ACTION_DOWN, at[0] + fromX, y);
        for (int i = 1; i <= 10; i++) {
            TestWindow.idleFor(8);
            touchScreen(window, view, down, down + 8 * i, MotionEvent.ACTION_MOVE, at[0] + fromX + (toX - fromX) * i / 10, y);
        }
        if (release) touchScreen(window, view, down, down + 88, MotionEvent.ACTION_UP, at[0] + toX, y);
    }

    /** Whatever the user does, a control comes to rest and then looks as if it had been set to its value. */
    @Test
    public void controlsRestInTheirState() {
        forAll(0, 12, random -> {
            try (TestWindow window = new TestWindow(); TestWindow fresh = new TestWindow()) {
                int kind = random.nextInt(3);
                LensControl control = control(window, kind);
                for (int i = 0; i < 4; i++) {
                    float from = random.nextInt(control.getWidth()), to = random.nextInt(control.getWidth());
                    drag(window, control, from, random.nextBoolean() ? to : from, true);
                    if (random.nextBoolean()) window.frame();
                }
                TestWindow.idleFor(3000);
                LensControl copy = control(fresh, kind);
                if (kind == 0) ((LiquidGlassSlider) copy).setValue(((LiquidGlassSlider) control).getValue());
                if (kind == 1) ((LiquidGlassSwitch) copy).setChecked(((LiquidGlassSwitch) control).isChecked());
                if (kind == 2) ((LiquidGlassTabs) copy).setSelectedTab(((LiquidGlassTabs) control).getSelectedTab());
                TestWindow.idleFor(3000);
                assertArrayEquals("kind " + kind, fresh.frame(), window.frame());
            }
        });
    }

    private static LensControl control(TestWindow window, int kind) {
        LensControl control = kind == 0 ? new LiquidGlassSlider(window.activity) : kind == 1 ? new LiquidGlassSwitch(window.activity)
                : new LiquidGlassTabs(window.activity);
        window.add(control, 10, 80, 140, 44);
        if (kind == 2) {
            for (String title : new String[]{"a", "b", "c"}) ((LiquidGlassTabs) control).addTab(title, null);
            ((LiquidGlassTabs) control).bind(window.source);
        }
        window.frame();
        return control;
    }

    /** The knob stays under the finger, within the track, and the listener hears every change. */
    @Test
    public void theSliderFollowsTheFinger() {
        forAll(0, 24, random -> {
            try (TestWindow window = new TestWindow()) {
                LiquidGlassSlider slider = (LiquidGlassSlider) control(window, 0);
                float start = random.nextFloat();
                slider.setValue(start);
                float[] heard = {-1};
                slider.setOnValueChangeListener((s, value, fromUser) -> {
                    assertTrue(fromUser);
                    heard[0] = value;
                });
                int range = 140 - 38, to = random.nextInt(300) - 80;
                float from = 19 + start * range;  // on the knob
                if (Math.abs(to - from) < 10) return;
                drag(window, slider, from, to, random.nextBoolean());
                assertEquals(Math.min(Math.max((to - 19f) / range, 0), 1), slider.getValue(), 0.001);
                assertEquals(slider.getValue(), heard[0], 0);
            }
        });
    }

    /** Clear glass is only tinted for the content on it. A lens that lifts off carries none and shows the track as it is. */
    @Test
    public void lensesAreNotTinted() {
        try (TestWindow window = new TestWindow()) {
            plain(window, Color.WHITE);
            LiquidGlassSlider slider = (LiquidGlassSlider) control(window, 0);
            slider.setValue(1);
            int track = window.frame()[102 * W + 60];
            drag(window, slider, 121, 100, false);
            TestWindow.idleFor(1000);
            int seen = window.frame()[102 * W + 107];  // just within the filled part
            assertTrue(Integer.toHexString(track) + " " + Integer.toHexString(seen), distance(track, seen) <= 2);
        }
    }

    @Test
    public void switchesToggleByTapAndByDrag() {
        forAll(0, 16, random -> {
            try (TestWindow window = new TestWindow()) {
                LiquidGlassSwitch view = (LiquidGlassSwitch) control(window, 1);
                int[] calls = {0};
                view.setOnCheckedChangeListener((v, checked) -> calls[0]++);
                boolean expected = false;
                int changes = 0;
                for (int i = 0; i < 5; i++) {
                    boolean before = expected;
                    if (random.nextBoolean()) {
                        drag(window, view, 30, 30, true);
                        expected = !expected;
                    } else {
                        expected = random.nextBoolean();
                        drag(window, view, 30, expected ? 200 : -200, true);
                    }
                    if (expected != before) changes++;
                    assertEquals(expected, view.isChecked());
                }
                assertEquals(changes, calls[0]);
            }
        });
    }

    /** Everything works without touch as well. */
    @Test
    public void controlsAreAccessible() {
        try (TestWindow window = new TestWindow()) {
            LiquidGlassSlider slider = (LiquidGlassSlider) control(window, 0);
            Bundle half = new Bundle();
            half.putFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE, 0.5f);
            assertTrue(slider.performAccessibilityAction(android.R.id.accessibilityActionSetProgress, half));
            assertEquals(0.5f, slider.getValue(), 0);
            assertTrue(slider.performAccessibilityAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD, null));
            assertEquals(0.6f, slider.createAccessibilityNodeInfo().getRangeInfo().getCurrent(), 0.001);
            LiquidGlassSwitch view = (LiquidGlassSwitch) control(window, 1);
            assertTrue(view.performAccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK, null));
            assertTrue(view.createAccessibilityNodeInfo().isChecked());
            LiquidGlassTabs tabs = (LiquidGlassTabs) control(window, 2);
            java.util.ArrayList<View> found = new java.util.ArrayList<>();
            tabs.findViewsWithText(found, "c", View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
            assertEquals(1, found.size());
            assertTrue(found.get(0).performAccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK, null));
            assertEquals(2, tabs.getSelectedTab());
            assertTrue(found.get(0).isSelected());
        }
    }

    // ---- Cost ----

    /** Frames in which nothing about the glass changed leave all of its layers alone. */
    @Test
    public void nothingIsRedoneWithoutAChange() {
        try (TestWindow window = new TestWindow()) {
            View other = window.add(new View(window.activity), 0, 190, 10, 10);
            LiquidGlassContainer container = new LiquidGlassContainer(window.activity);
            container.bind(window.source);
            window.add(container, 0, 0, W, 100);
            for (int i = 0; i < 3; i++) container.addView(new LiquidGlassView(window.activity), at(50 * i, 10, 40, 40));
            LiquidGlassView single = glass(window, 0, 100, 100, 50);
            single.setAdaptiveContentEnabled(true);
            LensControl slider = control(window, 0), tabs = control(window, 2);
            window.frame();
            window.frame();
            Binding[] bindings = {container.binding, ReflectionHelpers.getField(single, "binding"),
                    ReflectionHelpers.getField(slider.lens, "binding"), ReflectionHelpers.getField(tabs.lens, "binding")};
            Object[] effects = new Object[bindings.length];
            int[] versions = new int[bindings.length];
            for (int round = 0; round < 5; round++) {
                for (int i = 0; i < bindings.length; i++) {
                    Object effect = ReflectionHelpers.getField(bindings[i].backdrop, "uploaded");
                    int version = ReflectionHelpers.getField(bindings[i].backdrop, "version");
                    if (round > 0) {
                        assertSame("effect " + i, effects[i], effect);
                        assertEquals("backdrop " + i, versions[i], version);
                    }
                    effects[i] = effect;
                    versions[i] = version;
                }
                other.setAlpha(0.1f * round);
                window.frame();
            }
        }
    }

    /** Pressing a glass only runs its last pass again, not the blur or the recording of the content. */
    @Test
    public void motionLeavesTheBackdropAlone() {
        try (TestWindow window = new TestWindow()) {
            LiquidGlassView glass = glass(window, 20, 40, 120, 100);
            glass.setTouchEffectEnabled(true);
            glass.setElasticEnabled(true);
            window.frame();
            window.frame();
            Backdrop backdrop = ReflectionHelpers.<Binding>getField(glass, "binding").backdrop;
            int version = ReflectionHelpers.getField(backdrop, "version"), recordings = window.source.recordings;
            float[] effect = ReflectionHelpers.getField(backdrop, "uploaded");
            drag(window, glass, 20, 90, false);
            for (int i = 0; i < 10; i++) {
                window.frame();
                float[] now = ReflectionHelpers.getField(backdrop, "uploaded");
                assertNotEquals(Arrays.toString(effect), Arrays.toString(now));
                assertEquals(version, ReflectionHelpers.<Integer>getField(backdrop, "version").intValue());
                assertEquals(recordings, window.source.recordings);
            }
        }
    }

    /** Glass within a sampled view changes along with what is behind it, although it never becomes dirty. */
    @Test
    public void glassBehindGlassIsUpToDate() {
        forAll(0, 6, random -> {
            try (TestWindow window = new TestWindow()) {
                TestWindow.Source middle = window.add(new TestWindow.Source(window.activity), 0, 0, W, H);
                LiquidGlassView inner = new LiquidGlassView(window.activity);
                inner.bind(window.source);
                middle.addView(inner, at(10, 10, 100, 100));
                LiquidGlassView outer = new LiquidGlassView(window.activity);
                outer.bind(middle);
                window.add(outer, 30, 30, 100, 100);
                window.frame();
                window.frame();
                int recorded = middle.recordings;
                window.frame();
                assertEquals("without a change", recorded, middle.recordings);
                window.pattern.change();
                window.frame();
                assertTrue("missed a change", middle.recordings > recorded);
            }
        });
    }
}
