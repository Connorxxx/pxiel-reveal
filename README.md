# Progressive Pixel Reveal

Android 13+ · Jetpack Compose · AGSL

### 已解码的 Android 位图

```kotlin
private val scan = PixelRevealStyle(
    fill = PixelFill.Scan(ScanDirection.Right, lineOpacity = 0.5f),
    palette = PixelPalette.Studio,
)

@Composable
fun RevealImage(image: ImageBitmap, progress: () -> Float) {
    Column {
        PixelRevealImage(
            bitmap = image,
            contentDescription = null,
            modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(20.dp)),
            style = scan,
            contentScale = ContentScale.Crop,
            progress = progress,
        )
        DitherProgressBar(progress, filled = Color.White)
    }
}
```

把状态读取留在 lambda 内，例如 `RevealImage(image) { animation.value }`。图片、样式和进度可以独立变化。显示期间请保留有效的位图，换图时传入新实例。列表中的播放时机、是否重播和可见性策略由宿主决定。

直绘节点将 `BitmapShader` 绑定到 AGSL，显式启用线性采样，按 Compose 的对齐和目标尺寸计算采样矩阵。绘制区域限制在图片和视口的交集内。完成后由普通 `Image` 绘制。此路径无需为效果创建 `RenderEffect`。父级裁剪、透明度等仍可能引入图层。

### 复合内容或已有 Painter

```kotlin
Box(Modifier.pixelReveal(style = scan) { animation.value }) {
    Image(painter = painter, contentDescription = null)
    Text("Preview")
}
```

`Modifier.pixelReveal` 处理内侧普通 Compose 绘制内容。更新时为图层创建新的 `RenderEffect` 快照。独立 Surface、网络获取和渐进式文件解码不在组件范围内。图层路径先绘制再采样，直绘路径直接采样源位图。缩放、透明留白和边缘的中间帧可能有细微差异。

### 间歇上报的传输进度

在调用方按传输任务隔离状态。下面的 `reported` 是已知总量时业务层提供的 0 到 1 进度，`image` 是本地原图或已取得的预览图。

```kotlin
@Composable
fun UploadPreview(transferId: String, reported: Float, image: ImageBitmap) {
    key(transferId) {
        val display = rememberSmoothedProgress(reported)
        Column {
            PixelRevealImage(image, contentDescription = null) { display.floatValue }
            DitherProgressBar(progress = { display.floatValue })
        }
    }
}
```

## 构建与测量

```powershell
.\gradlew.bat :app:assembleBenchmark
```
