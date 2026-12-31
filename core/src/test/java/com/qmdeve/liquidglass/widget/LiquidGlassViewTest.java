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

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RenderNode;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.AlphaAnimation;
import android.widget.FrameLayout;
import android.widget.ScrollView;

import com.qmdeve.liquidglass.R;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.util.ReflectionHelpers;

import java.util.List;
import java.util.Random;

/**
 * Properties of the glass, checked on random inputs with real rendering. One dp is one px here.
 * A failure names the seed; pass it to {@link #forAll} as the first one to replay it.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 36)
public class LiquidGlassViewTest {

    private static final int W = TestWindow.WIDTH, H = TestWindow.HEIGHT;

    private interface Property {
        void check(Random random) throws Exception;
    }

    private static void forAll(int first, int count, Property property) {
        for (int seed = first; seed < first + count; seed++) {
            try {
                property.check(new Random(seed * 0x9E3779B97F4A7C15L));  // similar seeds start out alike
            } catch (Throwable t) {
                throw new AssertionError("Fails for seed " + seed + ": " + t.getMessage(), t);
            }
        }
    }

    // ---- Any history of changes leads to the same picture as starting out in the final state ----

    /** Everything that determines what a glass looks like. */
    private static final class State implements Cloneable {
        final float[] params = {40, 20, 70, 0.5f, 0, 1, 1, 1, 0};
        int left = 20, top = 40, width = 120, height = 100, pattern, extraChildX = -1;
        boolean bound, attached, shown = true;

        void setParam(LiquidGlassView glass, int i) {
            float v = params[i];
            switch (i) {
                case 0: glass.setCornerRadius(v); break;
                case 1: glass.setRefractionHeight(v); break;
                case 2: glass.setRefractionOffset(v); break;
                case 3: glass.setDispersion(v); break;
                case 4: glass.setBlurRadius(v); break;
                case 5: glass.setTintColorRed(v); break;
                case 6: glass.setTintColorGreen(v); break;
                case 7: glass.setTintColorBlue(v); break;
                case 8: glass.setTintAlpha(v); break;
            }
        }

        int[] renderFresh() {
            try (TestWindow window = new TestWindow()) {
                window.pattern.seed = pattern;
                if (extraChildX >= 0) window.source.addView(extraChild(window, extraChildX));
                if (attached) {
                    LiquidGlassView glass = new LiquidGlassView(window.activity);
                    for (int i = 0; i < params.length; i++) {
                        if (Float.isNaN(params[i])) params[i] = Float.NEGATIVE_INFINITY;  // counts as too small
                        setParam(glass, i);
                    }
                    if (bound) glass.bind(window.source);
                    if (!shown) glass.setVisibility(View.INVISIBLE);
                    window.add(glass, left, top, width, height);
                }
                return window.frame();
            }
        }
    }

    private static View extraChild(TestWindow window, int x) {
        View child = new View(window.activity);
        child.setBackgroundColor(Color.YELLOW);
        child.setLayoutParams(new FrameLayout.LayoutParams(30, H));
        child.setTranslationX(x);
        return child;
    }

    /** 58f2425 flicker while adjusting parameters, b6b2492 radius limit, and lost or stale updates in general. */
    @Test
    public void everyFrameShowsTheCurrentState() {
        forAll(0, 50, random -> {
            try (TestWindow window = new TestWindow()) {
                State state = new State();
                LiquidGlassView glass = glass(window, state.left, state.top, state.width, state.height);
                state.attached = state.bound = true;
                View child = null;
                // A device keeps showing the last recording, but the simulator redraws everything from
                // live views. A missed recording is invisible in the pixels here, so track it as well.
                int recorded = -1;
                StringBuilder history = new StringBuilder();
                for (int step = 0; step < 30; step++) {
                    int action = step == 29 ? 13 : random.nextInt(20);
                    history.append(action).append(' ');
                    switch (action) {
                        case 0: case 1: case 2:
                            int i = random.nextInt(state.params.length);
                            float[] odd = {Float.NaN, Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY, 0f, -1f};
                            state.params[i] = random.nextInt(8) == 0 ? odd[random.nextInt(odd.length)]
                                    : random.nextFloat() * new float[]{99, 60, 130, 1, 12, 1, 1, 1, 1}[i];
                            state.setParam(glass, i);
                            break;
                        case 3:
                            state.left = random.nextInt(60);
                            state.top = random.nextInt(60);
                            state.width = 10 + random.nextInt(90);
                            state.height = 10 + random.nextInt(130);
                            FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(state.width, state.height);
                            params.leftMargin = state.left;
                            params.topMargin = state.top;
                            if (state.attached) glass.setLayoutParams(params);
                            break;
                        case 4:
                            if (state.attached && random.nextBoolean()) break;
                            if (state.attached) window.root.removeView(glass);
                            else window.add(glass, state.left, state.top, state.width, state.height);
                            state.attached = !state.attached;
                            break;
                        case 5:
                            state.bound = random.nextInt(4) > 0;
                            glass.bind(state.bound ? window.source : null);
                            break;
                        case 6:
                            state.shown = !state.shown;
                            glass.setVisibility(state.shown ? View.VISIBLE : View.INVISIBLE);
                            break;
                        case 7:
                            recorded = Math.max(recorded, window.source.recordings);
                            state.pattern++;
                            window.pattern.change();
                            break;
                        case 8:
                            recorded = Math.max(recorded, window.source.recordings);
                            if (child != null) window.source.removeView(child);
                            state.extraChildX = child == null ? random.nextInt(W) : -1;
                            child = child == null ? extraChild(window, state.extraChildX) : null;
                            if (child != null) window.source.addView(child);
                            break;
                        case 9:
                            if (child == null) break;
                            recorded = Math.max(recorded, window.source.recordings);
                            child.setTranslationX(state.extraChildX = random.nextInt(W));
                            break;
                        case 10:  // a screenshot, or another blur library
                            // Android itself then stops updating views with a layer, glass or no glass.
                            if (window.source.getLayerType() != View.LAYER_TYPE_NONE) break;
                            window.root.draw(new Canvas(Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)));
                            break;
                        case 11:
                            window.source.setLayerType(random.nextBoolean() ? View.LAYER_TYPE_HARDWARE : View.LAYER_TYPE_NONE, null);
                            window.source.buildLayer();
                            break;
                        case 12:
                            TestWindow.idleFor(random.nextInt(150));
                            break;
                        default:
                            assertSame(history.toString(), state.renderFresh(), window.frame());
                            if (state.attached && state.bound && state.shown) {
                                assertTrue(history + "missed a change", window.source.recordings > recorded);
                            }
                    }
                }
            }
        });
    }

    /** The source clears its dirty flag when anything draws it, so a change can get lost in several ways. */
    @Test
    public void noChangeOfTheSourceIsMissed() {
        forAll(0, 24, random -> {
            try (TestWindow window = new TestWindow()) {
                LiquidGlassView glass = glass(window, 20, 40, 120, 100);
                boolean layer = random.nextBoolean();
                if (layer) window.source.setLayerType(View.LAYER_TYPE_HARDWARE, null);
                window.root.setClipChildren(random.nextBoolean());  // clipping parents skip empty views
                for (int i = 0; i < 6; i++) {
                    window.frame();
                    window.frame();
                    int recorded = window.source.recordings;
                    int way = random.nextInt(6);
                    if (way == 0 || way == 4) glass.setVisibility(View.INVISIBLE);
                    if (way == 4) glass.startAnimation(new AlphaAnimation(1, 0));
                    if (way == 5) resize(glass, 0);
                    window.pattern.change();
                    if (way == 0) {  // drawn by the window while the glass is hidden
                        window.frame();
                        window.frame();
                        glass.setVisibility(View.VISIBLE);
                    } else if (way == 1) {
                        if (layer) window.source.buildLayer();
                        else window.root.draw(new Canvas(Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)));
                    } else if (way == 2) {  // leaves no trace, so the app has to help
                        RenderNode copy = new RenderNode("copy");
                        window.root.draw(copy.beginRecording(W, H));
                        copy.endRecording();
                        glass.invalidate();
                    } else if (way == 5) {
                        window.frame();
                        resize(glass, 100);
                    }
                    window.frame();  // includes way 4, where the glass is still fading out
                    assertTrue("change " + i + ", way " + way + ", layer " + layer, window.source.recordings > recorded);
                    glass.clearAnimation();
                    glass.setVisibility(View.VISIBLE);
                }
            }
        });
    }

    private static void resize(View view, int height) {
        view.getLayoutParams().height = height;
        view.requestLayout();
    }

    /** Recording one source draws the other one inside it, which clears that one's dirty flag. */
    @Test
    public void nestedSourcesAreBothUpToDate() {
        forAll(0, 8, random -> {
            try (TestWindow window = new TestWindow()) {
                boolean outerFirst = random.nextBoolean();
                for (int i = 0; i < 2; i++) {
                    LiquidGlassView glass = new LiquidGlassView(window.activity);
                    glass.bind(outerFirst == (i == 0) ? window.outer : window.source);
                    window.add(glass, 10, 10 + 90 * i, 100, 80);
                }
                for (int i = 0; i < 4; i++) {
                    window.frame();
                    window.frame();
                    int outer = window.outer.recordings, inner = window.source.recordings;
                    window.pattern.change();
                    window.frame();
                    assertTrue("outer source", window.outer.recordings > outer);
                    assertTrue("inner source, outer first " + outerFirst, window.source.recordings > inner);
                }
            }
        });
    }

    private static void assertSame(String message, int[] expected, int[] actual) {
        for (int i = 0; i < expected.length; i++) {
            if (expected[i] != actual[i]) {
                assertEquals(message + "at " + i % W + "," + i / W,
                        Integer.toHexString(expected[i]), Integer.toHexString(actual[i]));
            }
        }
    }

    // ---- The bugs fixed so far ----

    private static LiquidGlassView glass(TestWindow window, int left, int top, int width, int height) {
        LiquidGlassView glass = new LiquidGlassView(window.activity);
        glass.bind(window.source);
        return window.add(glass, left, top, width, height);
    }

    /** 6e9d543: the blur radius could not be set back to 0. */
    @Test
    public void blurRadiusZeroMeansNoBlur() {
        forAll(0, 10, random -> {
            try (TestWindow window = new TestWindow()) {
                int[] plain = window.frame();
                LiquidGlassView glass = glass(window, 20, 40, 120, 100);
                glass.setBlurRadius(1 + random.nextInt(49));
                window.frame();
                glass.setBlurRadius(-random.nextInt(2));
                int[] pixels = window.frame();
                for (int y = 70; y < 110; y++) {
                    for (int x = 50; x < 110; x++) assertEquals(plain[y * W + x], pixels[y * W + x]);
                }
            }
        });
    }

    /** 34d2c51: glasses shared their parameters. */
    @Test
    public void glassesDoNotAffectEachOther() {
        forAll(0, 10, random -> {
            try (TestWindow window = new TestWindow()) {
                State one = new State();
                LiquidGlassView first = glass(window, 0, 0, W, 90);
                LiquidGlassView second = glass(window, 0, 100, W, 100);
                second.setBlurRadius(random.nextInt(10));
                int[] before = window.frame();
                for (int i = 0; i < one.params.length; i++) {
                    one.params[i] = random.nextFloat() * (i < 3 ? 100 : 1);
                    one.setParam(first, i);
                }
                second.setDispersion(0.5f);  // unchanged, but makes it apply its parameters again
                int[] after = window.frame();
                for (int i = 100 * W; i < W * H; i++) assertEquals(before[i], after[i]);
            }
        });
    }

    /** 00d9454: drawing into a software canvas crashed. */
    @Test
    public void softwareCanvasShowsOnlyTheChildren() {
        try (TestWindow window = new TestWindow()) {
            LiquidGlassView glass = glass(window, 0, 0, 100, 100);
            glass.setCornerRadius(0);
            View child = new View(window.activity);
            child.setBackgroundColor(Color.RED);
            glass.addView(child, new FrameLayout.LayoutParams(50, 100));
            window.frame();
            Bitmap bitmap = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888);
            glass.draw(new Canvas(bitmap));
            assertEquals(Color.RED, bitmap.getPixel(25, 50));
            assertEquals(0, bitmap.getPixel(75, 50));
        }
    }

    /** Red and green tell where a pixel was sampled. */
    private static final class Coordinates extends View {
        Coordinates(Context context) {
            super(context);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            Paint paint = new Paint();
            for (int y = 0; y < H; y++) {
                for (int x = 0; x < W; x++) {
                    paint.setColor(Color.rgb(x, y, 0));
                    canvas.drawRect(x, y, x + 1, y + 1, paint);
                }
            }
        }
    }

    private static int[] sampledCoordinates(int width, int height, float radius, float rim, float offset) {
        try (TestWindow window = new TestWindow()) {
            window.source.addView(new Coordinates(window.activity));
            LiquidGlassView glass = glass(window, 0, 0, width, height);
            glass.setCornerRadius(radius);
            glass.setRefractionHeight(rim);
            glass.setRefractionOffset(offset);
            glass.setDispersion(0);
            return window.frame();
        }
    }

    private static int distance(int a, int b) {
        return Math.max(Math.abs(Color.red(a) - Color.red(b)), Math.abs(Color.green(a) - Color.green(b)));
    }

    /** 719f810: small corner radii showed a line along the corner's diagonal. */
    @Test
    public void refractionIsContinuousAcrossTheCornerDiagonal() {
        forAll(0, 12, random -> {
            float radius = random.nextFloat() * 10;
            int[] p = sampledCoordinates(150, 150, radius, 20 + random.nextInt(11), 20 + random.nextInt(30));
            for (int i = 4; i < 28; i++) {
                int jump = distance(p[i * W + i + 1], p[(i + 1) * W + i]);
                assertTrue("jump of " + jump + " px at " + i, jump <= 4);
            }
        });
    }

    /** 95b8443: a line along the centre of long pills; it was still there with a small radius and a wide rim. */
    @Test
    public void refractionHasNoSeamOnTheCentreLines() {
        forAll(0, 20, random -> {
            boolean tall = random.nextBoolean();
            int narrow = 61 + 2 * random.nextInt(15), wide = 121 + 2 * random.nextInt(19);
            int width = tall ? narrow : wide, height = tall ? wide : narrow;
            int[] p = sampledCoordinates(width, height, random.nextFloat() * narrow / 2, 50, 100);
            for (int along = 40; along < wide - 40; along++) {
                int centre = tall ? along * W + narrow / 2 : narrow / 2 * W + along;
                int across = tall ? 1 : W;
                int seam = Math.min(distance(p[centre], p[centre - across]), distance(p[centre], p[centre + across]));
                assertTrue("seam of " + seam + " px at " + along, seam <= 2);
            }
        });
    }

    /** 0c3645b: children ignored the padding and the rounded corners, and could end up below the glass. */
    @Test
    public void childrenAreAboveTheGlassWithinPaddingAndCorners() {
        forAll(0, 12, random -> {
            try (TestWindow window = new TestWindow()) {
                int width = 20 + random.nextInt(140), height = 20 + random.nextInt(180);
                int[] pad = {random.nextInt(8), random.nextInt(8), random.nextInt(8), random.nextInt(8)};
                float radius = random.nextInt(100);
                LiquidGlassView glass = new LiquidGlassView(window.activity);
                View child = new View(window.activity);
                child.setBackgroundColor(Color.MAGENTA);
                if (random.nextBoolean()) glass.bind(window.source);
                window.add(glass, 0, 0, width, height);
                if (random.nextBoolean()) window.frame();
                glass.setPadding(pad[0], pad[1], pad[2], pad[3]);
                glass.setCornerRadius(radius);
                glass.addView(child, new FrameLayout.LayoutParams(-1, -1));
                glass.bind(window.source);
                int[] pixels = window.frame();
                assertEquals(1, glass.getChildCount());
                float r = Math.min(radius, Math.min(width, height) / 2f);
                for (int y = 0; y < H; y++) {
                    for (int x = 0; x < W; x++) {
                        boolean magenta = pixels[y * W + x] == Color.MAGENTA;
                        boolean padded = x < pad[0] || y < pad[1] || x >= width - pad[2] || y >= height - pad[3];
                        double edge = distanceToEdge(x, y, width, height, r);
                        if (padded || edge > 1) assertTrue("child outside at " + x + "," + y, !magenta);
                        else if (edge < -1) assertTrue("child covered at " + x + "," + y, magenta);
                    }
                }
            }
        });
    }

    /** Signed distance of a pixel to the outline of a rounded rectangle, negative inside. */
    private static double distanceToEdge(int x, int y, int width, int height, float r) {
        double qx = Math.abs(x + 0.5 - width / 2f) - (width / 2f - r), qy = Math.abs(y + 0.5 - height / 2f) - (height / 2f - r);
        return Math.hypot(Math.max(qx, 0), Math.max(qy, 0)) + Math.min(Math.max(qx, qy), 0) - r;
    }

    private static void touch(View view, long down, long at, int action, float x, float y) {
        MotionEvent event = MotionEvent.obtain(down, at, action, x, y, 0);
        view.dispatchTouchEvent(event);
        event.recycle();
    }

    /** 06ce7f0: the glass always stretched horizontally. afacb11: it must come to rest again. */
    @Test
    public void elasticStretchFollowsTheDirectionAndSettles() {
        forAll(0, 20, random -> {
            try (TestWindow window = new TestWindow()) {
                View view = window.add(new View(window.activity), 0, 0, 50, 50);
                ElasticMotion motion = new ElasticMotion(view);
                double angle = random.nextDouble() * 2 * Math.PI, speed = 0.1 + random.nextDouble() * 2;
                double vx = Math.cos(angle) * speed, vy = Math.sin(angle) * speed;
                if (Math.abs(Math.abs(vx) - Math.abs(vy)) < 0.05) return;
                window.frame();
                long down = SystemClock.uptimeMillis();
                for (int t = 0; t <= 160; t += 8) {
                    MotionEvent event = MotionEvent.obtain(down, down + t, t == 0 ? MotionEvent.ACTION_DOWN : MotionEvent.ACTION_MOVE,
                            (float) (vx * t), (float) (vy * t), 0);
                    motion.onTouch(event);
                    event.recycle();
                    TestWindow.idleFor(8);
                }
                float along = Math.abs(vx) > Math.abs(vy) ? view.getScaleX() : view.getScaleY();
                float across = Math.abs(vx) > Math.abs(vy) ? view.getScaleY() : view.getScaleX();
                assertTrue("along " + along + ", across " + across, along > 1 && across < 1);
                if (random.nextBoolean()) {
                    MotionEvent up = MotionEvent.obtain(down, down + 168, MotionEvent.ACTION_UP, 0, 0, 0);
                    motion.onTouch(up);
                    up.recycle();
                }
                TestWindow.idleFor(3000);
                assertEquals(1f, view.getScaleX(), 0f);
                assertEquals(1f, view.getScaleY(), 0f);
            }
        });
    }

    // ---- Violated invariants found by the proofs ----

    /** The posted update of 1.1.0 crashed if the view was detached before it ran. */
    @Test
    public void settersAreSafeAroundDetaching() {
        try (TestWindow window = new TestWindow()) {
            LiquidGlassView glass = glass(window, 20, 40, 120, 100);
            window.frame();
            glass.setBlurRadius(5);
            window.root.removeView(glass);
            glass.setBlurRadius(6);
            window.frame();
        }
    }

    /** View.draw() does not apply the view's own scroll offset, so scrolled sources showed the wrong part. */
    @Test
    public void scrolledSourcesLineUp() {
        forAll(0, 8, random -> {
            try (TestWindow window = new TestWindow()) {
                ScrollView scroller = window.add(new ScrollView(window.activity), 0, 0, W, H);
                TestWindow.Pattern pattern = new TestWindow.Pattern(window.activity);
                pattern.setMinimumHeight(700);
                scroller.addView(pattern);
                window.frame();
                LiquidGlassView glass = new LiquidGlassView(window.activity);
                glass.bind(scroller);
                window.add(glass, 20, 40, 120, 100);
                window.frame();
                scroller.scrollTo(0, random.nextInt(500));
                int[] with = window.frame();
                glass.setVisibility(View.INVISIBLE);
                int[] without = window.frame();
                for (int y = 70; y < 110; y++) {
                    for (int x = 50; x < 110; x++) assertEquals(without[y * W + x], with[y * W + x]);
                }
            }
        });
    }

    /** Glasses smaller than the refraction offset had holes, tall ones an outline that did not fit the clip. */
    @Test
    public void theGlassFillsItsRoundedOutline() {
        forAll(0, 25, random -> {
            try (TestWindow window = new TestWindow()) {
                // Only the glass shows the hidden source, so anything it leaves out stays magenta.
                window.root.setBackgroundColor(Color.MAGENTA);
                window.source.removeAllViews();
                window.source.setBackgroundColor(Color.GREEN);
                window.source.setVisibility(View.INVISIBLE);
                int width = 12 + random.nextInt(W - 12), height = 12 + random.nextInt(H - 12);
                float radius = random.nextInt(120);
                LiquidGlassView glass = glass(window, 0, 0, width, height);
                glass.setCornerRadius(radius);
                glass.setRefractionHeight(12 + random.nextInt(39));
                glass.setRefractionOffset(20 + random.nextInt(101));
                glass.setDispersion(random.nextFloat());
                int[] pixels = window.frame();
                float r = Math.min(radius, Math.min(width, height) / 2f);
                for (int y = 0; y < H; y++) {
                    for (int x = 0; x < W; x++) {
                        double edge = distanceToEdge(x, y, width, height, r);
                        if (Math.abs(edge) > 1) {
                            assertTrue("at " + x + "," + y, distance(edge < 0 ? Color.GREEN : Color.MAGENTA, pixels[y * W + x]) <= 1);
                        }
                    }
                }
            }
        });
    }

    /** Where the source is transparent, the tint used to add light instead of covering what is below. */
    @Test
    public void tintCoversTransparentSources() {
        forAll(0, 10, random -> {
            try (TestWindow window = new TestWindow()) {
                int below = 0xFF000000 | random.nextInt(0x1000000);
                float[] tint = {random.nextFloat(), random.nextFloat(), random.nextFloat(), random.nextFloat()};
                window.root.setBackgroundColor(below);
                window.source.removeAllViews();
                LiquidGlassView glass = glass(window, 20, 40, 120, 100);
                glass.setTintColorRed(tint[0]);
                glass.setTintColorGreen(tint[1]);
                glass.setTintColorBlue(tint[2]);
                glass.setTintAlpha(tint[3]);
                int expected = Color.rgb(blend(Color.red(below), tint[0], tint[3]), blend(Color.green(below), tint[1], tint[3]),
                        blend(Color.blue(below), tint[2], tint[3]));
                int actual = window.frame()[90 * W + 80];
                assertTrue(Integer.toHexString(expected) + " " + Integer.toHexString(actual), distance(expected, actual) <= 2);
            }
        });
    }

    private static int blend(int below, float tint, float alpha) {
        return Math.round(below * (1 - alpha) + 255 * tint * alpha);
    }

    /** Dragging a view larger than its parent made it jump. */
    @Test
    public void draggingKeepsTheGlassInsideItsParent() {
        forAll(0, 40, random -> {
            try (TestWindow window = new TestWindow()) {
                int width = 10 + random.nextInt(2 * W), left = random.nextInt(40) - 20;
                LiquidGlassView glass = window.add(new LiquidGlassView(window.activity), left, 0, width, 50);
                glass.setDraggableEnabled(true);
                window.frame();
                boolean fits = width <= W;
                long down = SystemClock.uptimeMillis();
                touch(glass, down, down, MotionEvent.ACTION_DOWN, 5, 5);
                for (int i = 1; i < 6; i++) {
                    int moved = random.nextInt(600) - 300;
                    touch(glass, down, down + i * 8L, MotionEvent.ACTION_MOVE, 5 + moved, 5);
                    float start = left + glass.getTranslationX(), end = start + width;
                    assertTrue(start + ".." + end, fits ? start >= 0 && end <= W : start <= 0 && end >= W);
                    int wanted = left + moved;
                    boolean free = fits ? wanted >= 0 && wanted + width <= W : wanted <= 0 && wanted + width >= W;
                    if (free) assertEquals("follows the finger", wanted, start, 0f);
                }
            }
        });
    }

    /** The glass stayed enlarged if the touch effect was switched off during a touch. */
    @Test
    public void switchingTheTouchEffectOffReleasesTheGlass() {
        try (TestWindow window = new TestWindow()) {
            LiquidGlassView glass = glass(window, 20, 40, 120, 100);
            glass.setTouchEffectEnabled(true);
            int[] before = window.frame();
            long down = SystemClock.uptimeMillis();
            touch(glass, down, down, MotionEvent.ACTION_DOWN, 50, 50);
            TestWindow.idleFor(1000);
            assertEquals(1.02f, glass.getScaleX(), 0.001f);
            glass.setTouchEffectEnabled(false);
            TestWindow.idleFor(3000);
            assertArrayEquals(before, window.frame());
        }
    }

    /** As the root of a window the parent is not a view, which crashed. */
    @Test
    public void theGlassCanBeAWindowOfItsOwn() {
        try (TestWindow window = new TestWindow()) {
            LiquidGlassView glass = new LiquidGlassView(window.activity);
            glass.setDraggableEnabled(true);
            WindowManager manager = window.activity.getWindowManager();
            manager.addView(glass, new WindowManager.LayoutParams(100, 100));
            window.frame();
            long down = SystemClock.uptimeMillis();
            touch(glass, down, down, MotionEvent.ACTION_DOWN, 5, 5);
            touch(glass, down, down + 8, MotionEvent.ACTION_MOVE, 9, 5);
            manager.removeViewImmediate(glass);
        }
    }

    /** Would recurse until the native stack overflows. */
    @Test
    public void aSourceAroundTheGlassIsRejected() {
        try (TestWindow window = new TestWindow()) {
            LiquidGlassView glass = window.add(new LiquidGlassView(window.activity), 0, 0, 50, 50);
            TestWindow.idle();
            assertThrows(IllegalArgumentException.class, () -> glass.bind(window.root));
        }
    }

    // ---- Cost ----

    /** However many glasses there are: one recording for each frame in which the source changed, none otherwise. */
    @Test
    public void theSourceIsRecordedOnlyWhenItChanged() {
        forAll(0, 10, random -> {
            try (TestWindow window = new TestWindow()) {
                View other = window.add(new View(window.activity), 0, 190, 10, 10);
                List<?> listeners = drawListeners(window);
                int listenersBefore = listeners == null ? 0 : listeners.size();
                ThreadLocal<List<?>> active = ReflectionHelpers.getStaticField(GlassSource.class, "ACTIVE");
                int activeBefore = active.get().size();
                LiquidGlassView[] glasses = new LiquidGlassView[1 + random.nextInt(4)];
                for (int i = 0; i < glasses.length; i++) glasses[i] = glass(window, 10, i * 40, 100, 40);
                window.frame();
                window.pattern.change();
                window.frame();
                window.frame();
                int expected = window.source.recordings;
                for (int i = 0; i < 40; i++) {
                    switch (random.nextInt(5)) {
                        case 0: other.setAlpha(random.nextFloat()); break;
                        case 1: glasses[random.nextInt(glasses.length)].setTranslationX(random.nextInt(50)); break;
                        case 2: glasses[random.nextInt(glasses.length)].setCornerRadius(random.nextInt(20)); break;
                        case 3: break;
                        case 4:
                            window.pattern.change();
                            expected++;
                    }
                    window.frame();
                    assertEquals(expected, window.source.recordings);
                }
                for (LiquidGlassView glass : glasses) window.root.removeView(glass);
                window.pattern.change();
                window.frame();
                assertEquals("still recording without a glass", expected, window.source.recordings);
                assertNull(window.source.getTag(R.id.liquid_glass_source));
                assertEquals("leaked listeners", listenersBefore, drawListeners(window).size());
                assertEquals("leaked sources", activeBefore, active.get().size());
            }
        });
    }

    private static List<?> drawListeners(TestWindow window) {
        return ReflectionHelpers.getField(window.root.getViewTreeObserver(), "mOnDrawListeners");
    }

    /** The system may discard the recording of anything that is not drawn for a while. */
    @Test
    public void discardedRecordingsAreRestored() {
        try (TestWindow window = new TestWindow()) {
            LiquidGlassView glass = glass(window, 20, 40, 120, 100);
            GlassRenderer renderer = ReflectionHelpers.getField(glass, "glass");
            GlassSource source = ReflectionHelpers.getField(renderer, "source");
            RenderNode node = ReflectionHelpers.getField(renderer, "node");
            window.frame();
            window.pattern.change();
            window.frame();
            int[] before = window.frame();
            for (RenderNode discarded : new RenderNode[]{node, source.node}) {
                discarded.discardDisplayList();
                assertArrayEquals(before, window.frame());
            }
        }
    }

    /** Before Android 13 there is no effect, only the children. */
    @Test
    @Config(sdk = 32)
    public void olderVersionsDrawOnlyTheChildren() {
        try (TestWindow window = new TestWindow()) {
            LiquidGlassView glass = glass(window, 20, 40, 120, 100);
            for (int i = 0; i < 9; i++) new State().setParam(glass, i);
            glass.setVisibility(View.INVISIBLE);
            int[] without = window.frame();
            glass.setVisibility(View.VISIBLE);
            assertArrayEquals(without, window.frame());
            assertNull(window.source.getTag(R.id.liquid_glass_source));
        }
    }
}
