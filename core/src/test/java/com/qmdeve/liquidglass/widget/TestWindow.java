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

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.HardwareRenderer;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RenderNode;
import android.media.Image;
import android.media.ImageReader;
import android.os.Looper;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;

import com.qmdeve.liquidglass.R;

import org.robolectric.Robolectric;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowChoreographer;
import org.robolectric.util.ReflectionHelpers;
import org.robolectric.util.ReflectionHelpers.ClassParameter;

import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.Random;

/**
 * A window that draws when the test says so. Robolectric runs the real view system up to the draw
 * itself; this adds that last step with the framework's own code and one long-lived hardware
 * renderer, so damage tracking and layer caching behave as they do on a device.
 */
final class TestWindow implements AutoCloseable {
    static final int WIDTH = 160, HEIGHT = 200;
    private static final int FRAME_MS = 8;

    final Activity activity;
    final FrameLayout root;
    final Source outer;  // holds nothing but the source
    final Source source;
    final Pattern pattern;
    private final ImageReader reader = ImageReader.newInstance(WIDTH, HEIGHT, PixelFormat.RGBA_8888, 1);
    private final Image image;
    private final HardwareRenderer renderer = new HardwareRenderer();
    private final RenderNode frame = new RenderNode("frame");

    TestWindow() {
        // Without this, animations fast-forward the clock instead of running along with it.
        ShadowChoreographer.setPaused(true);
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(FRAME_MS));
        ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class);
        activity = controller.get();
        activity.setTheme(android.R.style.Theme_Material_NoActionBar);
        controller.setup();
        root = new FrameLayout(activity);
        outer = new Source(activity);
        source = new Source(activity);
        pattern = new Pattern(activity);
        source.addView(pattern);
        outer.addView(source);
        root.addView(outer, new FrameLayout.LayoutParams(WIDTH, HEIGHT));
        activity.setContentView(root, new FrameLayout.LayoutParams(WIDTH, HEIGHT));
        idle();
        renderer.setSurface(reader.getSurface());
        image = reader.acquireNextImage();  // every frame is rendered into this one
        renderer.setContentRoot(frame);
        renderer.setOpaque(false);
        frame.setPosition(0, 0, WIDTH, HEIGHT);
        renderer.start();
    }

    /** Adds a view of the given size at the given place. */
    <V extends View> V add(V view, int left, int top, int width, int height) {
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(width, height);
        params.leftMargin = left;
        params.topMargin = top;
        root.addView(view, params);
        return view;
    }

    static void idle() {
        idleFor(16);
    }

    /** Lets time pass one display frame after the other. Animations stall if it jumps past them. */
    static void idleFor(long ms) {
        for (; ms > 0; ms -= FRAME_MS) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(Math.min(ms, FRAME_MS)));
        }
    }

    /** Settles posted work and layout, then draws a frame and returns its pixels. */
    int[] frame() {
        idle();
        return draw();
    }

    /** Draws a frame as things stand now, without giving posted work a chance to run first. */
    int[] draw() {
        record();
        render();
        return pixels();
    }

    /** The share of a frame that runs on the UI thread. */
    void record() {
        ViewTreeObserver observer = root.getViewTreeObserver();
        observer.dispatchOnPreDraw();
        observer.dispatchOnDraw();
        View decor = root.getRootView();
        Object attachInfo = ReflectionHelpers.getField(decor, "mAttachInfo");
        Object threadedRenderer = ReflectionHelpers.getField(attachInfo, "mThreadedRenderer");
        ReflectionHelpers.callInstanceMethod(threadedRenderer, "updateViewTreeDisplayList",
                ClassParameter.from(View.class, decor));
        int[] at = new int[2];
        root.getLocationInWindow(at);
        Canvas canvas = frame.beginRecording();
        canvas.translate(-at[0], -at[1]);
        RenderNode content = ReflectionHelpers.callInstanceMethod(decor, "updateDisplayListIfDirty");
        canvas.drawRenderNode(content);
        frame.endRecording();
    }

    /** The share of a frame that runs on the render thread and the GPU. */
    void render() {
        renderer.createRenderRequest().setWaitForPresent(true).syncAndDraw();
    }

    private int[] pixels() {
        Image.Plane plane = image.getPlanes()[0];
        ByteBuffer bytes = plane.getBuffer();
        int[] pixels = new int[WIDTH * HEIGHT];
        for (int y = 0; y < HEIGHT; y++) {
            for (int x = 0; x < WIDTH; x++) {
                int i = y * plane.getRowStride() + x * 4;
                // The software surface is BGRA, whatever format the reader asks for.
                pixels[y * WIDTH + x] = (bytes.get(i + 3) & 255) << 24 | (bytes.get(i + 2) & 255) << 16
                        | (bytes.get(i + 1) & 255) << 8 | bytes.get(i) & 255;
            }
        }
        return pixels;
    }

    static Bitmap bitmap(int[] pixels) {
        return Bitmap.createBitmap(pixels, WIDTH, HEIGHT, Bitmap.Config.ARGB_8888);
    }

    @Override
    public void close() {
        renderer.destroy();
        image.close();
        reader.close();
        activity.finish();
        idle();
    }

    /** A sampled view that counts how often it is recorded for the glass. */
    static final class Source extends FrameLayout {
        int recordings;

        Source(Context context) {
            super(context);
        }

        @Override
        public void draw(Canvas canvas) {
            Object glass = getTag(R.id.liquid_glass_source);
            if (glass != null && ReflectionHelpers.<Boolean>getField(glass, "recording")) recordings++;
            super.draw(canvas);
        }
    }

    /** Opaque random tiles, different for every seed and detailed enough to show any displacement. */
    static final class Pattern extends View {
        int seed;

        Pattern(Context context) {
            super(context);
        }

        void change() {
            seed++;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            Random random = new Random(seed);
            Paint paint = new Paint();
            for (int y = 0; y < getHeight(); y += 8) {
                for (int x = 0; x < getWidth(); x += 8) {
                    paint.setColor(0xFF000000 | random.nextInt(0x1000000));
                    canvas.drawRect(x, y, x + 8, y + 8, paint);
                }
            }
        }
    }
}
