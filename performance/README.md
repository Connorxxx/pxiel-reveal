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

## 解读

在 [Perfetto](https://ui.perfetto.dev/) 打开本地 trace，执行 [reveal.sql](reveal.sql)。按播放区间关联应用帧与 SurfaceFlinger 的 display frame token，统计区间内该应用参与的不同呈现时刻。完整重播约 5 秒，理想情况下约 600 帧。窗口边界可能包含启动或末帧延迟，结合时间线审查。

- 核对完整播放的 presented_fps、worst_gap_ms、gaps_over_12_5ms。12.5 ms 是 120 Hz 周期的 1.5 倍，用于筛查跳帧。结合 FrameTimeline 的实际呈现、掉帧和 jank 分类判断，单独报告冷启动和预热结果。
- 无区间或帧数为空时检查 atrace、应用签名、profileable 和设备 FrameTimeline 数据源，不能判为达标。应用窗口帧也可能包含其他 UI 刷新。
- 逐一覆盖散点、扩散、生长、扫描和两种色彩，至少测默认密度和 2×。记录最慢组合。首播检查 Shader 编译开销，持续播放检查 GPU 和 RenderThread。
- 正确性另查 0、阶段交界、1、逆向拖动、旋转、透明图、多实例隔离、四个扫描方向。确认完成后显示原图且暂停时不持续请求刷新。

参考 [Perfetto FrameTimeline](https://perfetto.dev/docs/data-sources/frametimeline) 和 [Android 窗口刷新率](https://developer.android.com/reference/android/view/WindowManager.LayoutParams#preferredRefreshRate)。
