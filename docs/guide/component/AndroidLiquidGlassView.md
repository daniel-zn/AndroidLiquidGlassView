# AndroidLiquidGlassView

<div class="warning" style="padding: 10px; border-left: 4px solid #f0ad4e; background-color: #fcf8e3; margin: 10px 0;">
The optics need <strong>Android 13</strong>. Older devices, and software canvases, show a plain translucent shape instead, so that content on it stays legible
</div>

![Buttons that merge with the menu they open, a tab bar with a lens, scroll edges and controls](../../showcase.jpg)

This describes the current source. Release 1.1.0 only has `LiquidGlassView`, without styles, shadow and transitions.

| Component | What it is for |
|-----------|----------------|
| [`LiquidGlassView`](#binding-the-sampling-source) | A piece of glass. It is a `FrameLayout`, so content goes right into it |
| [`LiquidGlassContainer`](#merging-glasses) | Glasses that merge when they come close to each other |
| [`LiquidGlassSlider`, `LiquidGlassSwitch`, `LiquidGlassTabs`](#controls) | Controls whose knob lifts off as a lens |
| [`LiquidGlassScrollEdge`](#scroll-edge) | Lets scrolling content dissolve below floating glass |

### XML Layout
```xml
<RelativeLayout
    android:id="@+id/root"
    android:layout_width="match_parent"
    android:layout_height="match_parent">

    <!-- Content Container -->
    <FrameLayout
        android:id="@+id/content_container"
        android:layout_width="match_parent"
        android:layout_height="match_parent">

        <RelativeLayout
            android:layout_width="match_parent"
            android:layout_height="match_parent">

            <ImageView
                android:id="@+id/images"
                android:layout_width="match_parent"
                android:layout_height="match_parent"
                android:scaleType="centerCrop"
                android:src="@drawable/image" />

        </RelativeLayout>
    </FrameLayout>

    <!-- Liquid Glass View -->
    <com.qmdeve.liquidglass.widget.LiquidGlassView
        android:id="@+id/liquidGlassView"
        android:layout_width="200dp"
        android:layout_height="200dp"
        android:layout_centerInParent="true" />
</RelativeLayout>
```

### Binding the Sampling Source
```java
ViewGroup content = findViewById(R.id.content_container);
LiquidGlassView liquidGlassView = findViewById(R.id.liquidGlassView);

// Bind the sampling source
liquidGlassView.bind(content);
```

### API Reference
| Method                                | Description                           | Default |
|-----------------------------------|------------------------------|--------|
| `bind(ViewGroup source)`          | **Bind the sampling source.** It must not contain the glass. `null` unbinds | `-`    |
| `setStyle(int style)`             | `STYLE_REGULAR` **blurs and adapts to what is behind it.** `STYLE_CLEAR` **is solid, polished glass**: it shows every detail behind it, only a third darker (or lighter over white) so that content on it is legible, with an edge that refracts, splits colors, mirrors its surroundings and gathers the light. For bold content over photos and videos | `STYLE_REGULAR` |
| `setAppearance(int appearance)`   | `APPEARANCE_AUTO`, `APPEARANCE_LIGHT` **or** `APPEARANCE_DARK`. Automatic glass up to 96dp follows the content behind it, larger glass follows the system. Clear glass follows the content at any size. For white content on clear glass, use `APPEARANCE_DARK` | `APPEARANCE_AUTO` |
| `setAdaptiveContentEnabled(boolean enable)` | **Turn black content of the glass white** where the glass is dark. Colors keep their hue, and get lighter or darker only where they would vanish on glass of a similar color. On clear glass, a soft halo also sets content apart from what is behind it | `false` |
| `setTintColor(int color)`         | **Set tint color.** The alpha is how much it covers. Up to the half, it makes clear glass colored glass that only filters the light | none |
| `setCornerRadius(float px)`       | **Set corner radius (px).** At most half of the shorter side is used | `40dp` |
| `setRefractionHeight(float px)`   | **Set refraction height (px) (12dp-50dp)**  | by size |
| `setRefractionOffset(float px)`   | **Set refraction offset (px) (20dp-120dp)** | by size |
| `setBlurRadius(float radius)`     | **Set blur radius (px) (0f-50f)**     | by size, or none if clear |
| `setDispersion(float dispersion)` | **Set how far colors are split where light is bent (0f-1f)** | `0.35f`, or `0.7f` if clear |
| `setShadowEnabled(boolean enable)` | **Enable/Disable the shadow**        | `true` |
| `setLightAngle(float degrees)`    | **Set where the light comes from**, clockwise from the top | top, or top left if clear |
| `setLightFollowsDevice(boolean enable)` | **Keep the light in place while the device is turned.** Uses the gravity sensor | `false` |
| `setTouchEffectEnabled(boolean enable)`    | **Swell and glow under the finger**     | `false` |
| `setElasticEnabled(boolean enable)`    | **Stretch like gel along with the finger**         | `false` |
| `setDraggableEnabled(boolean enable)`    | **Enable/Disable dragging**           | `false` |
| `materialize()`, `dematerialize()` | **Show or hide the view** by letting the glass gradually bend the light, or cease to | `-` |
| `setTintColorRed/Green/Blue(float)`, `setTintAlpha(float)` | **Set the parts of the tint (0f-1f)** | `1f`, `0f` |
| `invalidate()`                    | **Record the sampling source again.** Only needed after drawing a parent of it by hand to a hardware canvas | `-` |

In XML: `liquidGlassStyle`, `liquidGlassAppearance`, `liquidGlassTint`, `liquidGlassCornerRadius`, `liquidGlassShadow`, `liquidGlassTouchEffect`, `liquidGlassElastic`, `liquidGlassAdaptiveContent`.

Good to know:
- With system animations switched off, all changes happen at once. With higher system contrast (Android 14), the glass is less transparent and has a stronger outline.
- The shadow and the motion reach beyond the view. For that the parent of the glass stops clipping its children. The others that are there when the glass is attached get a clip of their own (`setClipBounds`). Views added to the same parent later are not clipped.

### Merging glasses
Glass cannot show other glass. Put pieces that are close together into a container and bind that instead:
```xml
<com.qmdeve.liquidglass.widget.LiquidGlassContainer
    android:id="@+id/bar"
    android:layout_width="match_parent"
    android:layout_height="300dp"
    app:liquidGlassSpacing="20dp">

    <com.qmdeve.liquidglass.widget.LiquidGlassView ... />
    <com.qmdeve.liquidglass.widget.LiquidGlassView ... />
</com.qmdeve.liquidglass.widget.LiquidGlassContainer>
```
Glasses merge when the gap between them is at most the spacing. One that materializes emerges from the closest other one, which suits a menu that opens from a button. Up to 16 direct children are drawn, and they should stay within the container. Style, appearance, blur, dispersion, light and shadow are those of the first one, and unless it is set, the blur follows the size of the largest one.

### Controls
```java
LiquidGlassSlider slider = findViewById(R.id.slider);
slider.setValue(0.5f);
slider.setOnValueChangeListener((view, value, fromUser) -> { });

LiquidGlassSwitch toggle = findViewById(R.id.toggle);
toggle.setOnCheckedChangeListener((view, checked) -> { });

LiquidGlassTabs tabs = findViewById(R.id.tabs);
tabs.addTab("Home", getDrawable(R.drawable.ic_home));
tabs.addTab("Search", getDrawable(R.drawable.ic_search));
tabs.bind(content);  // a floating bar of glass, without it a plain segmented control
tabs.setStyle(LiquidGlassView.STYLE_CLEAR);
tabs.setOnTabSelectedListener((view, index) -> { });
```
The value of the slider is between 0 and 1. All of them have `setAccentColor(int color)`, or `liquidGlassAccentColor` in XML. The lens spreads a little beyond the control, so leave some padding around it.

### Scroll edge
```xml
<com.qmdeve.liquidglass.widget.LiquidGlassScrollEdge
    android:id="@+id/edge"
    android:layout_width="match_parent"
    android:layout_height="120dp"
    app:liquidGlassEdge="top"
    app:liquidGlassEdgeStyle="soft" />
```
Bind it to the scrolling view and place it between that and the glass. `soft` fades out, `hard` ends with a line, for example below a pinned header.

---
