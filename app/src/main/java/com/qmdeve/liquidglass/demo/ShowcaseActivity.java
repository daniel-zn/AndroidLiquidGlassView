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

package com.qmdeve.liquidglass.demo;

import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.activity.EdgeToEdge;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.textview.MaterialTextView;
import com.qmdeve.liquidglass.demo.util.Utils;
import com.qmdeve.liquidglass.widget.LiquidGlassContainer;
import com.qmdeve.liquidglass.widget.LiquidGlassScrollEdge;
import com.qmdeve.liquidglass.widget.LiquidGlassSlider;
import com.qmdeve.liquidglass.widget.LiquidGlassSwitch;
import com.qmdeve.liquidglass.widget.LiquidGlassTabs;
import com.qmdeve.liquidglass.widget.LiquidGlassView;

/** Everything together, the way an app would use it: glass controls that float over scrolling content. */
public class ShowcaseActivity extends BackgroundActivity {
    private static final int[] COLORS = {0xFFFF3B30, 0xFF34C759, 0xFF007AFF, 0xFFFF9500, 0xFFAF52DE, 0xFF1C1C1E};

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_showcase);
        Utils.transparentStatusBar(getWindow());
        Utils.transparentNavigationBar(getWindow());

        ViewGroup content = findViewById(R.id.content);
        LiquidGlassContainer bar = findViewById(R.id.bar);
        LiquidGlassTabs tabs = findViewById(R.id.tabs);
        LiquidGlassScrollEdge topEdge = findViewById(R.id.topEdge), bottomEdge = findViewById(R.id.bottomEdge);
        topEdge.bind(content);
        bottomEdge.bind(content);
        bar.bind(content);
        tabs.bind(content);
        tabs.addTab(getString(R.string.home), getDrawable(R.drawable.ic_home));
        tabs.addTab(getString(R.string.search), getDrawable(R.drawable.ic_search));
        tabs.addTab(getString(R.string.library), getDrawable(R.drawable.ic_library));
        tabs.addTab(getString(R.string.settings), getDrawable(R.drawable.ic_settings));

        LiquidGlassView back = findViewById(R.id.back), menu = findViewById(R.id.menu);
        back.setOnClickListener(v -> finish());
        findViewById(R.id.more).setOnClickListener(v -> {
            if (menu.getVisibility() == View.VISIBLE) menu.dematerialize();
            else menu.materialize();
        });
        ViewGroup items = (ViewGroup) menu.getChildAt(0);
        items.getChildAt(0).setOnClickListener(v -> pickBackground());
        for (int i = 1; i < items.getChildCount(); i++) items.getChildAt(i).setOnClickListener(v -> menu.dematerialize());

        LiquidGlassSwitch clear = findViewById(R.id.clear);
        clear.setOnCheckedChangeListener((view, checked) -> {
            int style = checked ? LiquidGlassView.STYLE_CLEAR : LiquidGlassView.STYLE_REGULAR;
            back.setStyle(style);  // the first one decides for the whole bar
            tabs.setStyle(style);
            // Nothing may blur what clear glass is about to show.
            topEdge.setVisibility(checked ? View.GONE : View.VISIBLE);
            bottomEdge.setVisibility(checked ? View.GONE : View.VISIBLE);
        });
        clear.setChecked(true);
        LiquidGlassSlider spacing = findViewById(R.id.spacing);
        spacing.setValue(0.5f);
        spacing.setOnValueChangeListener((slider, value, fromUser) -> bar.setSpacing(Utils.dp2px(getResources(), 40 * value)));
        LiquidGlassTabs segments = findViewById(R.id.segments);
        for (String title : new String[]{"A", "B", "C"}) segments.addTab(title, null);

        LinearLayout page = findViewById(R.id.page);
        for (int i = 0; i < 12; i++) page.addView(card(COLORS[i % COLORS.length], i + 1));

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root), (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            bar.setTranslationY(bars.top);
            tabs.setTranslationY(-bars.bottom);
            page.setPadding(0, 0, 0, bars.bottom + (int) Utils.dp2px(getResources(), 110));
            return insets;
        });
    }

    private View card(int color, int number) {
        MaterialTextView card = new MaterialTextView(this);
        card.setText(String.valueOf(number));
        card.setTextColor(0xFFFFFFFF);
        card.setTextSize(28);
        card.setBackgroundColor(color);
        int padding = (int) Utils.dp2px(getResources(), 24);
        card.setPadding(padding, 2 * padding, padding, 2 * padding);
        return card;
    }
}
