# 120 Hz 验收流程

目标为 120 Hz 设备上单张 Studio 图片连续播放时每个刷新周期呈现一个新帧，周期约 8.33 ms。窗口只在播放期间申请 120 Hz。系统可能根据显示模式、温度和电量调整刷新率。先确认实际模式，记录设备、系统、分辨率、图层尺寸和温度。保持系统动画时长倍率 1×。

## 采集

在项目根目录运行。安装会更新相同包名且签名一致的本地应用。

```powershell
.\gradlew.bat :app:installBenchmark
New-Item -ItemType Directory -Force -Path ./captures
adb shell am start -n dev.connor.reveal.studio/.MainActivity
adb push performance/reveal.pbtxt /data/local/tmp/pixel-reveal.pbtxt
adb shell perfetto --txt -c /data/local/tmp/pixel-reveal.pbtxt -o /data/misc/perfetto-traces/pixel-reveal.perfetto-trace
adb pull /data/misc/perfetto-traces/pixel-reveal.perfetto-trace "./captures/$(Get-Date -Format yyyyMMdd-HHmmss).perfetto-trace"
```

每次采集 20 秒。先选好模式并预热一次，再开始采集，在采集期间点两次完整重播，每次等上一次结束。首播要单独测，从启动前开始采集。测量期间避免切换设置、触摸进度条、后台切换和弹窗。区间名称记录播放开始时的参数。

## Gallery 对照

在「单图」先选好图片和样式，再切到「网格」。两条路径都使用三列、1,000 个稳定编号的条目，共用一张已解码的图片。这里隔离了加载、网络与解码开销。只有可见及系统预取的条目会参与布局，不能把条目总量视为同时渲染的图片数量。

| 负载 | 5 秒内的行为 | 主要观察 |
|---|---|---|
| 原地 | 回到顶部，可见图片同步从 0 到 1 | 首次构造和稳态帧间隔 |
| 滚动 | 同步播放并匀速滚动 10 个视口高度 | 新节点、输入绑定和复用 |
| 混排 | 同样的滚动距离，切换四种样式、不同进度、宽高比、对齐及 Fit/Crop | 每五项穿插一张带透明梯度的非对称色卡，检查旧纹理或参数串用 |
| 完成 | 进度固定为 1，仅滚动 | 对照普通图片绘制和无效果图层的开销 |

分别选「直绘」和「图层」，点击「开始 5s」。单次运行自动回到顶部，运行中禁止手动滚动与更改负载。中途点击停止、退出网格或更换输入图会中断当前测量。区间名记录路径和负载，另记单图选定的样式与输入图。冷启动对照应分别重启进程，预热对照应在同一路径连续运行，交换顺序复测。此处图层路径是共用参数缓存后的对照组，不能代表重构前 APK 的实测数据。

## 解读

在 [Perfetto](https://ui.perfetto.dev/) 打开本地 trace，执行 [reveal.sql](reveal.sql)。按播放区间关联应用帧与 SurfaceFlinger 的 display frame token，统计区间内该应用参与的不同呈现时刻。120 Hz 下，单图完整重播约 3 秒，理想情况下约 360 帧。网格对照仍为 5 秒，约 600 帧。窗口边界可能包含启动或末帧延迟，结合时间线审查。

- 核对完整播放的 presented_fps、worst_gap_ms、gaps_over_12_5ms。12.5 ms 是 120 Hz 周期的 1.5 倍，用于筛查跳帧。结合 FrameTimeline 的实际呈现、掉帧和 jank 分类判断，单独报告冷启动和预热结果。
- shader_constructions 与 slowest_construction_ms 对应 RuntimeShader 构造次数与最慢一次耗时，不代表 GPU 驱动机器码编译次数。比较同一路径冷、热两轮。若热态滚动仍频繁构造且与丢帧相关，再评估有界空闲实例池。
- bitmap_binds 统计直绘路径采样矩阵及图片绑定，layer_effects 统计图层路径的效果创建。直绘应没有图层效果创建，完成态两者均应为零。采集自身有开销，尤其是高频图层事件。同时参考不带详细应用埋点的系统跟踪。
- 无区间或帧数为空时检查 atrace、应用签名、profileable 和设备 FrameTimeline 数据源，不能判为达标。应用窗口帧也可能包含其他 UI 刷新。
- 逐一覆盖散点、扩散、生长、扫描和两种色彩，至少测默认密度和 2×。记录最慢组合。首播检查 Shader 编译开销，持续播放检查 GPU 和 RenderThread。
- 正确性另查 0、阶段交界、1、逆向拖动、旋转、透明图、多实例隔离、四个扫描方向。确认完成后显示原图且暂停时不持续请求刷新。

参考 [Perfetto FrameTimeline](https://perfetto.dev/docs/data-sources/frametimeline) 和 [Android 窗口刷新率](https://developer.android.com/reference/android/view/WindowManager.LayoutParams#preferredRefreshRate)。
