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
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Tabs with a lens that can be dragged from one to the other. With a source they are a bar of
 * glass, made to float over content. Without one they are a plain segmented control.
 */
public class LiquidGlassTabs extends LensControl {
    public interface OnTabSelectedListener {
        void onTabSelected(@NonNull LiquidGlassTabs tabs, int index);
    }

    private static final class Tab {
        final CharSequence title;
        final Drawable icon;

        Tab(CharSequence title, Drawable icon) {
            this.title = title;
            this.icon = icon;
        }
    }

    private final List<Tab> tabs = new ArrayList<>();
    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    /** Takes no part in drawing, but lets every tab be found and activated without touch. */
    private LinearLayout buttons;
    private LiquidGlassView bar;
    private Ink ink;  // the tabs as seen through the lens
    private OnTabSelectedListener listener;
    private int selected;

    public LiquidGlassTabs(@NonNull Context context) {
        this(context, null);
    }

    public LiquidGlassTabs(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public LiquidGlassTabs(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr, 0xFF007AFF);
        text.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        text.setTextAlign(Paint.Align.CENTER);
        buttons = new LinearLayout(context);
        addView(buttons, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
    }

    @Override
    void addParts() {
        bar = new LiquidGlassView(getContext());
        bar.setCornerRadius(Float.MAX_VALUE);
        bar.addView(track, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        bar.changed = () -> lens.invalidateSource();
        addView(bar, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
    }

    /**
     * Bind sampling source
     *
     * @param source the view to show through the bar. It must not contain this view. Null for a plain bar.
     */
    public void bind(@Nullable ViewGroup source) {
        bar.setAdaptiveContentEnabled(source != null);
        bar.bind(source);
        lens.rebind();  // so that it comes after the bar in every frame
        redraw();
    }

    /**
     * Set the style of the bar
     *
     * @param style {@link LiquidGlassView#STYLE_REGULAR} or {@link LiquidGlassView#STYLE_CLEAR}
     */
    public void setStyle(int style) {
        bar.setStyle(style);
        redraw();
    }

    /**
     * Add a tab
     *
     * @param title shown below the icon, or alone
     * @param icon  drawn in the color of the text
     */
    public void addTab(@NonNull CharSequence title, @Nullable Drawable icon) {
        int index = tabs.size();
        tabs.add(new Tab(title, icon == null ? null : icon.mutate()));
        View button = new View(getContext());
        button.setContentDescription(title);
        button.setOnClickListener(v -> select(index, true));
        button.setSelected(index == selected);
        buttons.addView(button, new LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1));
        requestLayout();
        moveTo(positionOf(selected), false);
    }

    public int getSelectedTab() {
        return selected;
    }

    public void setSelectedTab(int index) {
        select(index, false);
    }

    public void setOnTabSelectedListener(@Nullable OnTabSelectedListener listener) {
        this.listener = listener;
    }

    private void select(int index, boolean fromUser) {
        index = Math.max(Math.min(index, tabs.size() - 1), 0);
        boolean changed = index != selected;
        selected = index;
        for (int i = 0; i < buttons.getChildCount(); i++) buttons.getChildAt(i).setSelected(i == index);
        moveTo(positionOf(index), true);
        if (changed && fromUser && listener != null) listener.onTabSelected(this, index);
    }

    private float positionOf(int index) {
        return tabs.size() < 2 ? 0 : (float) index / (tabs.size() - 1);
    }

    private float tabWidth() {
        return (getWidth() - 2 * inset()) / Math.max(tabs.size(), 1);
    }

    /** Gap between the outline and the selected tab. */
    private float inset() {
        return 3 * density;
    }

    @Override
    float lensWidth(boolean lifted) {
        return Math.max(tabWidth() + (lifted ? 16 * density : 0), 0);
    }

    @Override
    float lensHeight(boolean lifted) {
        return Math.max(getHeight() - 2 * inset() + (lifted ? 16 * density : 0), 0);
    }

    @Override
    float centre(float position) {
        float half = tabWidth() / 2 + inset();
        return half + position * (getWidth() - 2 * half);
    }

    @Override
    void onLift(float lift) {
        // There is nothing to see of it at rest. The track draws the selection then.
        lens.presence = lens.gloss = LiquidGlassView.clamp(lift, 0, 1);
    }

    @Override
    void drawTrack(Canvas canvas, boolean throughLens) {
        boolean glass = bar.isBound(), night = night();
        float width = getWidth(), height = getHeight(), inset = inset();
        if (!glass) {
            paint.setColor(0x1F787880);
            canvas.drawRoundRect(0, 0, width, height, height / 2, height / 2, paint);
        } else if (throughLens) {
            bar.drawGlass(canvas);
        }

        float rest = 1 - LiquidGlassView.clamp(lift.value, 0, 1);
        if (rest > 0 && !throughLens && !tabs.isEmpty()) {
            float centre = centre(position.value), half = tabWidth() / 2, round = height / 2 - inset;
            paint.setColor(glass ? 0x1A000000 : night ? 0xFF636366 : 0xFFFFFFFF);
            paint.setAlpha(Math.round(paint.getAlpha() * rest));
            canvas.drawRoundRect(centre - half, inset, centre + half, height - inset, round, round, paint);
        }

        if (throughLens && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && bar.hasEffects(canvas)) {
            if (ink == null) ink = new Ink();
            drawTabs(ink.beginRecording(getWidth(), getHeight()), true, rest);
            ink.endRecording();
            bar.drawInk(canvas, ink);
        } else {
            drawTabs(canvas, throughLens, rest);
        }
    }

    private void drawTabs(Canvas canvas, boolean throughLens, float rest) {
        boolean glass = bar.isBound();
        for (int i = 0; i < tabs.size(); i++) {
            // Black turns white on its own over dark glass. The accent goes wherever the lens goes.
            int color = glass || !night() ? 0xFF000000 : 0xFFFFFFFF;
            if (glass) color = blend(color, accent, throughLens ? 1 : i == selected ? rest : 0);
            drawTab(canvas, tabs.get(i), inset() + (i + 0.5f) * tabWidth(), getHeight() / 2f, color, throughLens ? 1.12f : 1);
        }
    }

    private static int blend(@ColorInt int from, @ColorInt int to, float share) {
        return Color.argb(mix(Color.alpha(from), Color.alpha(to), share), mix(Color.red(from), Color.red(to), share),
                mix(Color.green(from), Color.green(to), share), mix(Color.blue(from), Color.blue(to), share));
    }

    private static int mix(int from, int to, float share) {
        return Math.round(from + (to - from) * share);
    }

    private void drawTab(Canvas canvas, Tab tab, float x, float y, int color, float scale) {
        int save = canvas.save();
        canvas.translate(x, y);
        canvas.scale(scale, scale);
        text.setColor(color);
        text.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, tab.icon == null ? 14 : 10, getResources().getDisplayMetrics()));
        CharSequence title = TextUtils.ellipsize(tab.title, text, tabWidth() - 8 * density, TextUtils.TruncateAt.END);
        float baseline = -(text.ascent() + text.descent()) / 2;
        if (tab.icon != null) {
            int size = Math.round(24 * density);
            tab.icon.setTint(color);
            tab.icon.setBounds(-size / 2, Math.round(-19 * density), size - size / 2, Math.round(-19 * density) + size);
            tab.icon.draw(canvas);
            baseline += 13 * density;
        }
        canvas.drawText(title, 0, title.length(), 0, baseline, text);
        canvas.restoreToCount(save);
    }

    @Override
    void onMoved(float position, boolean released) {
        if (released) select(Math.round(position * (tabs.size() - 1)), true);
    }

    @Override
    void onTapped(float x) {
        select((int) ((x - inset()) / tabWidth()), true);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        boolean icons = false;
        for (Tab tab : tabs) icons |= tab.icon != null;
        super.onMeasure(MeasureSpec.makeMeasureSpec(getDefaultSize(Math.round(90 * density) * tabs.size(), widthMeasureSpec), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(resolveSize(Math.round((icons ? 60 : 36) * density), heightMeasureSpec), MeasureSpec.EXACTLY));
    }
}
