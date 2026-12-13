# Progressive Pixel Reveal

Android 13+ · Jetpack Compose · AGSL

`:reveal` 提供图层效果和点阵进度条。`:app` 是直接使用公开接口的 Studio，可选择填充、扫描方向、色彩、网格密度和底色。轻触或横向拖动点阵条可以定位并暂停。完成后更换参数会从头播放。

- 点击「选图」通过系统照片选择器读取单张图片。后台解码时将长边限制在 1440 像素。切换图片后保留效果参数并从头播放，点「内置图」可切回。取消或读取失败时保留当前预览。应用不申请长期读取权限，恢复时若所选图片已不可读则回到内置图。
- 选择「生长 / 黑白到彩色 / 透明」，暂停并拖到约 30% 检查亮部是否露出棋盘格。棋盘格位于效果图层外，只用于观察透明度。切换到「保留原色」可检查彩色点的半透明边缘。

## 两条绘制路径

同工程依赖 `implementation(project(":reveal"))`。Gradle Daemon 按仓库配置使用 JDK 25，Java 源码和字节码目标为 17。工程采用 SDK 37.2、Gradle 9.6.0、AGP 9.4.1 内置 Kotlin、Compose 编译器插件 2.4.21 和 BOM 2026.12.00。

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

首个值直接显示，之后按实际帧间隔指数跟随，不外推未上报的进度。默认 `adaptive = true`，`timeConstant` 是正且有限的基础时间常数，默认 90 ms。

- 连续上报时，用帧时钟观察到的目标变化间隔估计节奏。把间隔除以 400 ms，限制在 0.6 到 2.1，再与上一倍率等权平均。默认跟随时间常数范围为 54 到 189 ms。间隔达到 1 秒或进度回退时重置倍率。每帧前的多次上报可能合并。
- 目标达到 100% 时，从当前显示值开始二次减速收尾。正常系统动画倍率下，计划时长为 150 ms 加上剩余比例乘 60 ms。剩余不足 10% 时按比例缩短。遇到新的回退值会退出收尾。实际完成延迟还受帧调度和收敛阈值影响。
- `rememberSmoothedProgress(reported, adaptive = false)` 使用固定时间常数，包含最后一段。两种模式在差距不超过 0.001 时精确停稳，不再主动请求动画帧。新目标低于显示值时，下一帧直接回到目标。系统动画倍率为 0 时直接跟随。业务完成、失败、重试和实际百分比仍以传输层为准。

手势和已有逐帧动画可直接传入渲染入口。未知总量不要构造假的百分比。这个 API 不发起网络请求，也不能从尚未解码的文件生成图片。

在 Studio「单图」选样式后进入「网络」，可对比波动、快速、弱网、中断和突增五组固定回调序列。默认使用自适应。切换场景、选择「关 / 固定 / 自适应」、点击重播或换图会重新开始。中断场景在 52% 停留 3 秒，突增场景从 12% 跳到 100%。

Debug 应用可通过 `adb logcat -v threadtime -s RevealProgress:D` 查看每轮的目标、显示值、停稳和完成事件。`t` 是本轮已过的毫秒数。`updates` 统计观察到的显示进度变化次数，不表示屏幕呈现帧数。`violations` 统计这五组单调输入下的越界、回退或非有限值。中途切换时会有 end 事件，不等于完成。

对比同一场景完整运行的 `event=complete` 行。`tailMs` 是观察到目标为 100% 到显示值到达 100% 的毫秒数。`idleMs` 累加非零中间目标停稳到下一次上报之间的毫秒数，包含模拟中断，不含首个回调前的等待与收尾。重点对比快速和突增的 tailMs、弱网的 idleMs，检查中断期间能否停在 52%，以及恢复后是否连续跟随。


## 构建与测量

```powershell
.\gradlew.bat :app:assembleBenchmark
```
