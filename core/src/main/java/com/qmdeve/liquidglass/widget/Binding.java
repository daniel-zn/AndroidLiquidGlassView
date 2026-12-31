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

import android.os.Build;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;

/** Keeps a backdrop for exactly as long as its view is bound and attached, on Android 13 and up. */
final class Binding implements View.OnAttachStateChangeListener {
    interface Factory {
        Backdrop create(ViewGroup source);
    }

    ViewGroup source;
    Backdrop backdrop;
    private final ViewGroup host;
    private final Factory factory;

    Binding(ViewGroup host, Factory factory) {
        this.host = host;
        this.factory = factory;
        host.addOnAttachStateChangeListener(this);
    }

    void bind(ViewGroup source) {
        if (this.source == source) return;
        disconnect();
        this.source = source;
        connect();
    }

    private void connect() {
        // A container draws the glasses in it.
        if (source != null && host.isAttachedToWindow() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && !(host.getParent() instanceof LiquidGlassContainer)) {
            backdrop = factory.create(source);
        }
        host.invalidate();
    }

    private void disconnect() {
        if (backdrop != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) backdrop.release();
        backdrop = null;
    }

    void invalidateSource() {
        if (backdrop != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) backdrop.invalidateSource();
    }

    @Override
    public void onViewAttachedToWindow(@NonNull View v) {
        connect();
    }

    @Override
    public void onViewDetachedFromWindow(@NonNull View v) {
        disconnect();
    }
}
