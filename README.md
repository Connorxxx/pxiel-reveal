# Progressive Pixel Reveal

Android 13+ · Jetpack Compose · AGSL

`:reveal` 提供图层效果和点阵进度条。`:app` 是直接使用公开接口的 Studio，可选择填充、扫描方向、色彩和网格密度。轻触或横向拖动点阵条可以定位并暂停。完成后更换参数会从头播放。

## 接入

同工程依赖 `implementation(project(":reveal"))`。使用 JDK 17、SDK 37.2、Gradle 9.6.0、AGP 9.4.1 内置 Kotlin、Compose 编译器插件 2.4.21 和 BOM 2026.12.00。

```kotlin
@Composable
fun RevealImage(image: ImageBitmap, progress: () -> Float) {
    Column {
        Image(
            bitmap = image,
            contentDescription = null,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(20.dp))
                .progressivePixelReveal(
                    progress = progress,
                    fill = PixelFill.Scan(ScanDirection.Right, lineOpacity = 0.5f),
                    colorStyle = PixelColorStyle.FullSpectrum,
                    palette = PixelPalette.Studio,
                ),
            contentScale = ContentScale.Crop,
        )
        DitherProgressBar(progress, filled = Color.White)
    }
}
```

向两个组件传递同一份进度，例如 `RevealImage(image) { animation.value }`。把可观察状态的读取留在 lambda 内。效果可直接用于普通 Compose 图层，输入内容需已绘制。独立 Surface、网络获取和渐进式文件解码不在组件范围内。

- `progress` 可以前进、暂停或回退，越界截断，NaN 按 0 处理。达到 0.9999 后移除图层特效。点阵条在 1 填满。
- `PixelFill.Scattered` 和 `Radial` 从背景开始，按格子切换阶段。`Scan` 从粗像素开始，支持四个方向，扫描线透明度取 0 到 1。`Bloom` 连续细分，最后 16% 混入原始预乘像素，保留透明边缘。
- `FullSpectrum` 经过二值、灰度、有限色、RGB 抖动阶段。`ColorOnly` 全程保留色相。默认水平网格为 32、64、128 列，Bloom 为 32 到 156 列。`densityScale` 必须有限且至少 0.25，单格最小为一个输出像素。
- 调色板默认 `Paper`。调用方可以指定 `Studio`、`Transparent` 或自定义墨色和底色。调色板按 sRGB 输入。跨 GPU 的浮点哈希可能产生不同的局部顺序。
- 每个 Modifier 节点独立持有可变 RuntimeShader，首次需要效果时创建。尺寸和配置变化时更新对应参数。每次进度变化更新 uniform 并重新创建 RenderEffect 快照。此路径仍有对象和离屏渲染成本。

## 构建与测量

```powershell
.\gradlew.bat :app:assembleBenchmark
```

`benchmark` 继承 Release 的 R8 和资源收缩，仅在本地使用调试签名并启用 shell 性能采集。详见 [120 Hz 验收流程](performance/README.md)。AGSL 由 Android 运行时编译，APK 构建成功也需在设备上验证。
