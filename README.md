<div align="center">
  
## AndroidLiquidGlassView
**Android imitation of iOS 26 liquid glass effect, AndroidLiquidGlassView library has real refraction and dispersion effect**

<br>

[![GitHub](https://img.shields.io/badge/GitHub-Repository-black?logo=github)](https://GitHub.com/QmDeve/AndroidLiquidGlassView/)

[![MIT](https://img.shields.io/badge/License-MIT-blue.svg)](https://github.com/QmDeve/AndroidLiquidGlassView/blob/master/LICENSE)
[![Android-13](https://img.shields.io/badge/Android-13%2B-brightgreen.svg)](https://github.com/QmDeve/AndroidLiquidGlassView)

[![Maven Central](https://img.shields.io/maven-central/v/com.qmdeve.liquidglass/core?label=Maven%20Central)](https://central.sonatype.com/artifact/com.qmdeve.liquidglass/core)
[![JitPack](https://jitpack.io/v/com.qmdeve/AndroidLiquidGlassView.svg)](https://jitpack.io/#com.qmdeve/AndroidLiquidGlassView)

</div>

## Characteristic
- **Realistic `liquid glass` effect - Physically-based `refraction` and `dispersion` effects**
- **Clear glass like solid, polished glass - bends every color on its own by Snell's law, mirrors its surroundings, shines, gathers light in its edge and its shadow, and carries just enough tint for content to be legible**
- **Adapts like the original - light or dark, blur, thickness and shadow follow from what is behind the glass and from its size**
- **Moves like the original - glasses merge like drops, form by bending light, glow and stretch under the finger**
- **Controls included - slider, switch and tabs with a knob that lifts off as a lens, and a scroll edge**
- **Highly customizable - rounded corner radius, refraction height, refraction offset, dispersion parameters, blur radius, tone, etc**
- **Works only when something changed**

<div class="warning" style="padding: 10px; border-left: 4px solid #f0ad4e; background-color: #fcf8e3; margin: 10px 0;">
The optics need <strong>Android 13</strong>. Older devices show a plain translucent shape instead
</div>

## Preview

<img src="https://github.com/QmDeve/AndroidLiquidGlassView/blob/master/image.jpg?raw=true" alt="Image"/>

## Integration

[![Maven Central](https://img.shields.io/maven-central/v/com.qmdeve.liquidglass/core?label=Maven%20Central)](https://central.sonatype.com/artifact/com.qmdeve.liquidglass/core)

Add the dependencies to your module's `build.gradle` file:

```gradle
dependencies {
   implementation 'com.qmdeve.liquidglass:core:1.1.0'
}
```

## Quick use

Please refer to the documentation to learn how to use the library

**[Documentation](./docs/guide/overview.md)**

---

## License
```
Copyright ©️ 2025-2026 Donny Yang

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```