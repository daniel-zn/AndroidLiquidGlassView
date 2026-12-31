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

import androidx.activity.EdgeToEdge;

import com.qmdeve.liquidglass.demo.util.Utils;
import com.qmdeve.liquidglass.widget.LiquidGlassSlider;
import com.qmdeve.liquidglass.widget.LiquidGlassTabs;
import com.qmdeve.liquidglass.widget.LiquidGlassView;

public class LiquidGlassViewActivity extends BackgroundActivity {

    private interface Setter {
        void set(float value);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_liquid_glass_view);
        Utils.transparentStatusBar(getWindow());
        Utils.transparentNavigationBar(getWindow());
        setUpBackgroundButton();

        View controls = findViewById(R.id.controls);
        ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) controls.getLayoutParams();
        params.bottomMargin = Utils.getNavigationBarHeight(findViewById(android.R.id.content));
        controls.setLayoutParams(params);

        LiquidGlassView glass = findViewById(R.id.liquidGlassView);
        glass.bind(findViewById(R.id.content_container));
        glass.setDraggableEnabled(true);

        glass.setTouchEffectEnabled(true);

        LiquidGlassTabs style = findViewById(R.id.style);
        style.addTab(getString(R.string.regular), null);
        style.addTab(getString(R.string.clear), null);
        style.bind(findViewById(R.id.images_container));
        style.setOnTabSelectedListener((tabs, index) -> glass.setStyle(index));

        // They start out where the glass is by default at this size.
        slider(R.id.setCorner, 0, 99, 40, v -> glass.setCornerRadius(Utils.dp2px(getResources(), v)));
        slider(R.id.setRefractionHeight, 12, 50, 20, v -> glass.setRefractionHeight(Utils.dp2px(getResources(), v)));
        slider(R.id.setRefractionOffset, 20, 120, 40, v -> glass.setRefractionOffset(Utils.dp2px(getResources(), v)));
        slider(R.id.setBlurRadius, 0, 50, 50, glass::setBlurRadius);
        slider(R.id.setDispersion, 0, 1, 0.35f, glass::setDispersion);
    }

    private void slider(int id, float from, float to, float value, Setter setter) {
        LiquidGlassSlider slider = findViewById(id);
        slider.setValue((value - from) / (to - from));
        slider.setOnValueChangeListener((s, v, fromUser) -> setter.set(from + v * (to - from)));
    }
}
