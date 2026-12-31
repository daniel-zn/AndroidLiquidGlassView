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

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.Configuration;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.os.Build;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.FrameLayout;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;

import com.qmdeve.liquidglass.R;

/**
 * A piece of glass that bends the light of what is behind it. Its thickness, and with it the blur,
 * the refraction and the shadow, follows from its size unless set otherwise.
 */
public class LiquidGlassView extends FrameLayout {
    /** Blurs what is behind it and adapts to it, so that content on the glass stays legible. */
    public static final int STYLE_REGULAR = 0;
    /**
     * Shows what is behind it as it is. For use over photos and videos, and with bold content only.
     * Bright backgrounds need to be dimmed.
     */
    public static final int STYLE_CLEAR = 1;

    /** Light over light content and dark over dark content. Large glasses follow the system instead. */
    public static final int APPEARANCE_AUTO = 0;
    public static final int APPEARANCE_LIGHT = 1;
    public static final int APPEARANCE_DARK = 2;

    private final float density = getResources().getDisplayMetrics().density;
    private final Binding binding = new Binding(this, this::createRenderer);

    // What it looks like. NaN follows from the size or the style.
    int style = STYLE_REGULAR, appearance = APPEARANCE_AUTO;
    float cornerRadius = 40 * density;
    float refractionHeight = Float.NaN, refractionOffset = Float.NaN, blurRadius = Float.NaN;
    float dispersion = 0.35f;
    float tintRed = 1f, tintGreen = 1f, tintBlue = 1f, tintAlpha;
    boolean shadowEnabled = true;
    private float lightAngle = Float.NaN;
    private DeviceLight deviceLight;  // present if the light follows the device

    // How it is at the moment: its size as a share of the view's, position, glow, and how much of it is there.
    float flexX = 1f, flexY = 1f, shiftX, shiftY;
    float glowX, glowY, glowRadius, glow;
    float presence = 1f, gloss = 1f;
    /** Set by the renderer while the glass separates from another one. */
    float budX, budY, budScale = 1f;

    boolean draggableEnabled, elasticEnabled, touchEffectEnabled;
    private float downX, downY, startTx, startTy;
    private GlassMotion motion;  // created by the first touch or transition

    /** Called when the glass looks different, for whoever draws a copy of it. */
    Runnable changed;

    private final Path outline = new Path();
    private Paint fallback;

    // The content of the glass goes through these if it has to change along with the glass.
    private boolean adaptiveContentEnabled;
    private RenderNode content, ink;
    private int slot;
    private float inkBlur = -1, inkAppearance, inkDecided;

    public LiquidGlassView(@NonNull Context context) {
        this(context, null);
    }

    public LiquidGlassView(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public LiquidGlassView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setClipToPadding(false);
        setClipChildren(false);
        setWillNotDraw(true);
        try (Attributes a = new Attributes(context.obtainStyledAttributes(attrs, R.styleable.LiquidGlassView, defStyleAttr, 0))) {
            TypedArray values = a.values;
            style = values.getInt(R.styleable.LiquidGlassView_liquidGlassStyle, style);
            appearance = values.getInt(R.styleable.LiquidGlassView_liquidGlassAppearance, appearance);
            cornerRadius = values.getDimension(R.styleable.LiquidGlassView_liquidGlassCornerRadius, cornerRadius);
            shadowEnabled = values.getBoolean(R.styleable.LiquidGlassView_liquidGlassShadow, true);
            touchEffectEnabled = values.getBoolean(R.styleable.LiquidGlassView_liquidGlassTouchEffect, false);
            elasticEnabled = values.getBoolean(R.styleable.LiquidGlassView_liquidGlassElastic, false);
            adaptiveContentEnabled = values.getBoolean(R.styleable.LiquidGlassView_liquidGlassAdaptiveContent, false);
            if (values.hasValue(R.styleable.LiquidGlassView_liquidGlassTint)) {
                setTintColor(values.getColor(R.styleable.LiquidGlassView_liquidGlassTint, 0));
            }
        }
    }

    /** TypedArray itself is closeable only since Android 12. */
    static final class Attributes implements AutoCloseable {
        final TypedArray values;

        Attributes(TypedArray values) {
            this.values = values;
        }

        @Override
        public void close() {
            values.recycle();
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private Backdrop createRenderer(ViewGroup source) {
        return new GlassRenderer(this, source);
    }

    /**
     * Bind sampling source. Within a {@link LiquidGlassContainer}, that one is bound instead.
     *
     * @param source the view to show through the glass. It must not contain this view. Null unbinds.
     */
    public void bind(@Nullable ViewGroup source) {
        binding.bind(source);
    }

    boolean isBound() {
        return drawnBy().source != null;
    }

    void rebind() {
        ViewGroup source = binding.source;
        binding.bind(null);
        binding.bind(source);
    }

    void invalidateSource() {
        binding.invalidateSource();
    }

    /** Draws only the glass itself, without its content. */
    void drawGlass(Canvas canvas) {
        if (hasEffects(canvas) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) binding.backdrop.draw(canvas);
        else drawFallback(canvas);
    }

    /** Whether there is more than the fallback on the canvas. */
    boolean hasEffects(Canvas canvas) {
        return canvas.isHardwareAccelerated() && drawnBy().backdrop != null;
    }

    /** The binding that draws this glass. */
    private Binding drawnBy() {
        return getParent() instanceof LiquidGlassContainer ? ((LiquidGlassContainer) getParent()).binding : binding;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Backdrop.showOverflow(this);
        if (deviceLight != null) deviceLight.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (motion != null) motion.reset();
        if (deviceLight != null) deviceLight.stop();
        super.onDetachedFromWindow();
    }

    /**
     * Set the style
     *
     * @param style {@link #STYLE_REGULAR} or {@link #STYLE_CLEAR}. Do not mix them on one screen.
     */
    public void setStyle(int style) {
        this.style = style;
        redraw();
    }

    /**
     * Set whether the glass is light or dark
     *
     * @param appearance {@link #APPEARANCE_AUTO}, {@link #APPEARANCE_LIGHT} or {@link #APPEARANCE_DARK}
     */
    public void setAppearance(int appearance) {
        this.appearance = appearance;
        redraw();
    }

    /**
     * Set the corner radius px. The glass uses at most half of its shorter side.
     *
     * @param px float
     */
    public void setCornerRadius(float px) {
        cornerRadius = clamp(px, 0f, Float.MAX_VALUE);
        updateOutline();
        redraw();
    }

    /**
     * Set the refraction height px, which is how wide the curved edge is. By default it depends on the size.
     *
     * @param px float (12dp-50dp)
     */
    public void setRefractionHeight(float px) {
        refractionHeight = clamp(px, 12 * density, 50 * density);
        redraw();
    }

    /**
     * Set the refraction offset px, which is how far the edge bends the light. By default it depends on the size.
     *
     * @param px float (20dp-120dp)
     */
    public void setRefractionOffset(float px) {
        refractionOffset = clamp(px, 20 * density, 120 * density);
        redraw();
    }

    /**
     * Set the tint color
     *
     * @param color the alpha is how much it covers the glass. The glass varies the tone with the content behind it.
     */
    public void setTintColor(@ColorInt int color) {
        tintRed = Color.red(color) / 255f;
        tintGreen = Color.green(color) / 255f;
        tintBlue = Color.blue(color) / 255f;
        tintAlpha = Color.alpha(color) / 255f;
        redraw();
    }

    /**
     * Set the tint color (R)
     *
     * @param red float (0f-1f)
     */
    public void setTintColorRed(float red) {
        tintRed = clamp(red, 0f, 1f);
        redraw();
    }

    /**
     * Set the tint color (G)
     *
     * @param green float (0f-1f)
     */
    public void setTintColorGreen(float green) {
        tintGreen = clamp(green, 0f, 1f);
        redraw();
    }

    /**
     * Set the tint color (B)
     *
     * @param blue float (0f-1f)
     */
    public void setTintColorBlue(float blue) {
        tintBlue = clamp(blue, 0f, 1f);
        redraw();
    }

    /**
     * Set the tint Alpha
     *
     * @param alpha float (0f-1f)
     */
    public void setTintAlpha(float alpha) {
        tintAlpha = clamp(alpha, 0f, 1f);
        redraw();
    }

    /**
     * Set dispersion
     *
     * @param dispersion float (0f-1f)
     */
    public void setDispersion(float dispersion) {
        this.dispersion = clamp(dispersion, 0f, 1f);
        redraw();
    }

    /**
     * Set the blur radius. By default it depends on the style and the size.
     *
     * @param radius float (0f-50f)
     */
    public void setBlurRadius(float radius) {
        blurRadius = clamp(radius, 0f, 50f);
        redraw();
    }

    /**
     * Set whether the glass casts a shadow. For it to show, the parent view stops clipping its children.
     *
     * @param enabled boolean
     */
    public void setShadowEnabled(boolean enabled) {
        shadowEnabled = enabled;
        redraw();
    }

    /**
     * Set where the light on the edge comes from
     *
     * @param degrees clockwise from the top. By default the top, or the top left for {@link #STYLE_CLEAR}.
     */
    public void setLightAngle(float degrees) {
        lightAngle = degrees;
        redraw();
    }

    /**
     * Set whether the light stays in place while the device is turned. This uses the gravity sensor.
     *
     * @param enabled boolean
     */
    public void setLightFollowsDevice(boolean enabled) {
        if (enabled == (deviceLight != null)) return;
        if (deviceLight != null) deviceLight.stop();
        deviceLight = enabled ? new DeviceLight(this) : null;
        if (enabled && isAttachedToWindow()) deviceLight.start();
        redraw();
    }

    /**
     * Set whether the content of the glass is made for light glass and turns light over dark glass.
     *
     * @param enabled boolean
     */
    public void setAdaptiveContentEnabled(boolean enabled) {
        adaptiveContentEnabled = enabled;
        redraw();
    }

    /**
     * Set whether the View is draggable or not
     *
     * @param enabled boolean
     */
    public void setDraggableEnabled(boolean enabled) {
        draggableEnabled = enabled;
        if (motion != null) motion.release();
    }

    /**
     * Set whether elastic effect is needed or not. Touches and drags then stretch the glass.
     *
     * @param enabled boolean
     */
    public void setElasticEnabled(boolean enabled) {
        elasticEnabled = enabled;
        if (motion != null) motion.release();
    }

    /**
     * Set whether the touch effect (iOS style press animation) is enabled
     *
     * @param enabled boolean
     */
    public void setTouchEffectEnabled(boolean enabled) {
        touchEffectEnabled = enabled;
        if (motion != null) motion.release();
    }

    /** Makes the view visible by letting the glass gradually begin to bend the light. */
    public void materialize() {
        boolean shown = getVisibility() == VISIBLE;
        float from = shown ? presence : 0f;
        super.setVisibility(VISIBLE);
        motion().setPresence(from, 1f);
    }

    /** The reverse of {@link #materialize()}. Ends up as {@link #INVISIBLE}. */
    public void dematerialize() {
        if (getVisibility() == VISIBLE) motion().setPresence(presence, 0f);
    }

    void onDissolved() {
        super.setVisibility(INVISIBLE);
    }

    @Override
    public void setVisibility(int visibility) {
        if (motion != null) motion.setPresence(1f, 1f);  // ends any transition
        super.setVisibility(visibility);
    }

    /** Draws the glass again, but not what is behind it. */
    void redraw() {
        super.invalidate();
    }

    /**
     * Draws the glass again and also what is behind it. Changes behind the glass are noticed by
     * themselves, unless a parent of the bound view was drawn by hand to a hardware canvas since.
     */
    @Override
    public void invalidate() {
        super.invalidate();
        if (binding != null) drawnBy().invalidateSource();  // null while the constructor of View runs
    }

    /** How much space the glass needs around it to move, in dp. */
    float room() {
        return touchEffectEnabled || elasticEnabled ? GlassMotion.SWELL + GlassMotion.STRETCH + GlassMotion.LEAN : 0f;
    }

    float lightAngle() {
        float angle = !Float.isNaN(lightAngle) ? lightAngle : style == STYLE_CLEAR ? -45f : 0f;
        return deviceLight == null ? angle : angle + deviceLight.angle;
    }

    private void updateOutline() {
        outline(outline, getWidth(), getHeight(), cornerRadius);
    }

    /** The same outline that the shader draws. */
    static void outline(Path path, float width, float height, float cornerRadius) {
        path.rewind();
        float radius = Math.min(cornerRadius, Math.min(width, height) / 2);
        if (radius < 0.01f) {
            path.addRect(0, 0, width, height, Path.Direction.CW);
            return;
        }
        float reach = cornerReach(radius, Math.min(width, height) / 2);
        double power = 2 / cornerExponent(radius, reach);
        int steps = 16;
        for (int i = 0; i < 4 * (steps + 1); i++) {
            int corner = i / (steps + 1);  // clockwise from the bottom right one
            double angle = Math.PI / 2 * (i % (steps + 1)) / steps;
            boolean swap = corner % 2 == 1;
            float x = reach * (1 - (float) Math.pow(swap ? Math.sin(angle) : Math.cos(angle), power));
            float y = reach * (1 - (float) Math.pow(swap ? Math.cos(angle) : Math.sin(angle), power));
            if (corner == 0 || corner == 3) x = width - x;
            if (corner < 2) y = height - y;
            if (i == 0) path.moveTo(x, y);
            else path.lineTo(x, y);
        }
        path.close();
    }

    /**
     * Where a corner begins, as distance from the tip. It bends gently from further away than its
     * radius if there is room for it. Capsules and circles have none and stay round.
     */
    static float cornerReach(float radius, float half) {
        return Math.min(radius * 1.528f, half);
    }

    /** Of the superellipse that cuts off as much of the tip as a circle of the given radius. */
    static float cornerExponent(float radius, float reach) {
        return (float) (-Math.log(2) / Math.log(1 - (1 - Math.sqrt(0.5)) * radius / reach));
    }

    /** Unlike Math.min and Math.max, never lets a NaN through. */
    static float clamp(float value, float min, float max) {
        return value > min ? Math.min(value, max) : min;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        updateOutline();
    }

    @Override
    protected void dispatchDraw(@NonNull Canvas canvas) {
        if (presence <= 0) return;
        boolean effects = hasEffects(canvas) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU;
        if (effects && drawnBy() == binding) binding.backdrop.draw(canvas);

        int save = canvas.save();
        float width = getWidth(), height = getHeight();
        canvas.translate(width / 2 + shiftX + budX, height / 2 + shiftY + budY);
        canvas.scale(flexX * budScale, flexY * budScale);
        canvas.translate(-width / 2, -height / 2);
        if (!effects && isBound()) drawFallback(canvas);
        if (getChildCount() > 0) {
            canvas.clipPath(outline);
            if (effects && (adaptiveContentEnabled || presence < 1)) drawContent(canvas);
            else super.dispatchDraw(canvas);
        }
        canvas.restoreToCount(save);
    }

    /** What software and Android 12 can draw: the glass without any optics. */
    private void drawFallback(Canvas canvas) {
        if (fallback == null) fallback = new Paint(Paint.ANTI_ALIAS_FLAG);
        boolean night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        float material = appearance == APPEARANCE_DARK || appearance == APPEARANCE_AUTO && night ? 0.11f : 1f;
        float veil = (style == STYLE_CLEAR ? 0.2f : 0.75f) * gloss * (1 - tintAlpha), alpha = veil + tintAlpha;
        if (alpha == 0) return;
        fallback.setColor(Color.rgb(Math.round(255 * (material * veil + tintRed * tintAlpha) / alpha),
                Math.round(255 * (material * veil + tintGreen * tintAlpha) / alpha),
                Math.round(255 * (material * veil + tintBlue * tintAlpha) / alpha)));
        fallback.setAlpha(Math.round(255 * alpha * Math.min(presence, 1)));
        canvas.drawPath(outline, fallback);
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private void drawContent(Canvas canvas) {
        if (content == null) {
            content = new RenderNode("LiquidGlassContent");
            ink = new RenderNode("LiquidGlassInk");
        }
        content.setPosition(0, 0, getWidth(), getHeight());
        super.dispatchDraw(content.beginRecording());
        content.endRecording();
        updateInk((GlassRenderer) drawnBy().backdrop, slot);
        canvas.drawRenderNode(ink);
    }

    /** Called whenever the glass changed. The slot tells where to find the colour behind this view. */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    void updateInk(GlassRenderer glass, int slot) {
        this.slot = slot;
        if (ink == null) return;
        int margin = Shaders.SLOT;
        ink.setPosition(-margin, -margin, getWidth() + margin, getHeight() + margin);
        ink.setAlpha(Math.min(presence, 1));
        float blur = Math.max(1 - presence, 0) * 8 * density;
        float decided = adaptiveContentEnabled ? glass.decided : 1, appearance = adaptiveContentEnabled ? glass.appearance : 1;
        if (blur != inkBlur || decided != inkDecided || appearance != inkAppearance) {
            inkBlur = blur;
            inkDecided = decided;
            inkAppearance = appearance;
            RenderEffect effect;
            synchronized (Shaders.class) {
                RuntimeShader shader = Shaders.ink();
                shader.setFloatUniform("appearance", appearance, decided);
                effect = RenderEffect.createRuntimeShaderEffect(shader, "content");
            }
            ink.setRenderEffect(blur <= 0.01f ? effect
                    : RenderEffect.createChainEffect(RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.DECAL), effect));
        }
        Canvas canvas = ink.beginRecording();
        canvas.save();
        canvas.translate(margin, margin);
        canvas.drawRenderNode(content);
        canvas.restore();
        canvas.clipRect(0, 0, margin, margin);
        canvas.translate(-slot * margin, 0);
        canvas.drawRenderNode(glass.averages);
        ink.endRecording();
    }

    private GlassMotion motion() {
        if (motion == null) motion = new GlassMotion(this);
        return motion;
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (!draggableEnabled && !touchEffectEnabled) return super.onTouchEvent(e);
        if (elasticEnabled || touchEffectEnabled) motion().onTouch(e);

        if (draggableEnabled) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                downX = e.getRawX();
                downY = e.getRawY();
                startTx = getTranslationX();
                startTy = getTranslationY();
            } else if (e.getActionMasked() == MotionEvent.ACTION_MOVE) {
                dragTo(startTx + e.getRawX() - downX, startTy + e.getRawY() - downY);
            }
        } else {
            super.onTouchEvent(e);
        }
        return true;
    }

    /** Keeps the view inside its parent or, if it is the larger one, keeps the parent covered. */
    private void dragTo(float tx, float ty) {
        ViewParent parent = getParent();
        if (parent instanceof View && ((View) parent).getWidth() > 0 && ((View) parent).getHeight() > 0) {
            tx = clampToParent(tx, getLeft(), getWidth(), ((View) parent).getWidth());
            ty = clampToParent(ty, getTop(), getHeight(), ((View) parent).getHeight());
        }
        setTranslationX(tx);
        setTranslationY(ty);
    }

    static float clampToParent(float translation, int start, int size, int parentSize) {
        float atStart = -start, atEnd = parentSize - start - size;
        return clamp(translation, Math.min(atStart, atEnd), Math.max(atStart, atEnd));
    }
}
