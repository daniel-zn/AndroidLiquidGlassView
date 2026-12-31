<div align="center">

## AndroidLiquidGlassView
**Android 仿 iOS 26 液态玻璃效果，AndroidLiquidGlassView 库具有真实的折射和色散效果**

<br>

[![GitHub](https://img.shields.io/badge/GitHub-Repository-black?logo=github)](https://GitHub.com/QmDeve/AndroidLiquidGlassView/)

[![MIT](https://img.shields.io/badge/License-MIT-blue.svg)](https://github.com/QmDeve/AndroidLiquidGlassView/blob/master/LICENSE)
[![Android-13](https://img.shields.io/badge/Android-13.0%2B-brightgreen.svg)](https://github.com/QmDeve/AndroidLiquidGlassView)

[![Maven Central](https://img.shields.io/maven-central/v/com.qmdeve.liquidglass/core?label=Maven%20Central)](https://central.sonatype.com/artifact/com.qmdeve.liquidglass/core)
[![JitPack](https://jitpack.io/v/com.qmdeve/AndroidLiquidGlassView.svg)](https://jitpack.io/#com.qmdeve/AndroidLiquidGlassView)

<br>
<br>

[English](https://github.com/QmDeve/AndroidLiquidGlassView/blob/master/README.md) | 简体中文

</div>

---

## 特性
- **`液态玻璃`效果 - 真实的折射与色散效果**
- **通透玻璃如实心抛光玻璃 - 按斯涅尔定律分别折射每种颜色，映出周围景物，带有高光，在边缘和阴影中聚光，并略带色调以保证内容清晰可读**
- **自适应 - 明暗、模糊、厚度和阴影会根据玻璃后面的内容及其大小自动变化**
- **灵动 - 玻璃像水滴一样融合，通过弯曲光线显现，并在手指下发光和拉伸**
- **内置控件 - 滑块、开关和标签栏（滑块会浮起成为透镜），以及滚动边缘效果**
- **仅在内容变化时才重新绘制**
- **高度可定制 - 支持调整圆角半径、折射高度、折射偏移、色散参数、模糊半径、色调等**

<div class="warning" style="padding: 10px; border-left: 4px solid #f0ad4e; background-color: #fcf8e3; margin: 10px 0;">
光学效果需要 <strong>Android 13</strong>。旧版设备将显示普通的半透明形状
</div>

## 预览

<img src="https://github.com/QmDeve/AndroidLiquidGlassView/blob/master/image.jpg?raw=true" alt="Image"/>

## 集成

[![Maven Central](https://img.shields.io/maven-central/v/com.qmdeve.liquidglass/core?label=Maven%20Central)](https://central.sonatype.com/artifact/com.qmdeve.liquidglass/core)

在模块的 `build.gradle` 文件中添加依赖项：

```gradle
dependencies {
   implementation 'com.qmdeve.liquidglass:core:1.1.0'
}
```

## 使用

请查看文档，以了解如何使用该库

**[查看文档](./docs/guide/overview.md)**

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