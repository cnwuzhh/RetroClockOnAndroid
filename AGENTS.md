# 刻度悬浮钟 · Agent 维护指南

适用于整个仓库。实现基线：`v1.8`（`versionCode 15`）。开始前看 `git status -sb` 和当前分支；版本以 [app/build.gradle](app/build.gradle) 为准。本文讲设计约束、代码分工和验证方法；安装、授权及厂商设置见 [README](README.md)。

**先分清两条使用路径：** 用户可以只打开静心、敲一次器物，不授权悬浮窗或使用情况访问；也可以单独开启悬浮钟，长期查看当前应用用时。两条路径共用音色选择和播放状态，但有各自的前台服务。不要为了播放而启动计时，也不要在服务恢复时重播声音。

## 1. 从哪里开始改

这是一个 Gradle 模块 `:app`，下表是职责划分，不是多个 Gradle 模块。包名 `dev.retro.clock`，原生 Java、程序化 Android View 和 Canvas。界面不依赖 WebView、Compose 或 XML 布局。入口与组件权限见 [AndroidManifest.xml](app/src/main/AndroidManifest.xml)。以下类均在 `app/src/main/java/dev/retro/clock/`。

| 任务 | 先读 | 分工与边界 |
| --- | --- | --- |
| 启动、导航、权限、设置 | [MainActivity](app/src/main/java/dev/retro/clock/MainActivity.java)、[Ui](app/src/main/java/dev/retro/clock/Ui.java) | 单 Activity。`render()` 重建当前页和导航，`tick()` 约每秒检查界面数据；`Ui` 提供 dp、主题色、卡片和公共控件。不要把计时或音频生命周期放进页面。 |
| 静心首页、器物与波纹 | [BellPage](app/src/main/java/dev/retro/clock/BellPage.java)、[Instrument](app/src/main/java/dev/retro/clock/Instrument.java) | `BellPage.SoundView` 绘制场景、底纹、主图、动态波纹并处理触摸。`Instrument` 定义持久 ID、图、音、时长、共鸣中心和半径。 |
| 播放、淡停、音频焦点 | [BellService](app/src/main/java/dev/retro/clock/BellService.java) | `mediaPlayback` 前台服务；管理一次播放、通知、焦点、耳机断开、音量和观察者，返回 `START_NOT_STICKY`。 |
| 字形、配色、书法时间线 | [Impression](app/src/main/java/dev/retro/clock/Impression.java)、[StillnessView](app/src/main/java/dev/retro/clock/StillnessView.java) | 前者为一次有效敲击确定不可变选择；后者只覆盖本 Activity，按播放经过时间画字，不创建系统悬浮窗。 |
| 悬浮表盘与前台识别 | [ClockService](app/src/main/java/dev/retro/clock/ClockService.java)、[Dial](app/src/main/java/dev/retro/clock/Dial.java) | `specialUse` 前台服务负责通知、窗口挂载、手势和采样；`Dial` 绘制七段数字及按钮，实际窗口和设置预览复用它。 |
| 统计口径与排行 | [Meter](app/src/main/java/dev/retro/clock/Meter.java)、[Dashboard](app/src/main/java/dev/retro/clock/Dashboard.java) | 纯 Java。前者累计当前段及当日数据；后者从快照生成统计、排序、占比和时长文案。页面不另算一套。 |
| 手动暂停、自动避让 | [OverlayPolicy](app/src/main/java/dev/retro/clock/OverlayPolicy.java)、[AvoidPicker](app/src/main/java/dev/retro/clock/AvoidPicker.java) | 策略与名单 UI 分开。后台加载系统可见的桌面应用、已观察包和已有选择；保存后生效。 |
| 恢复、运行保障 | [ClockRecovery](app/src/main/java/dev/retro/clock/ClockRecovery.java)、[RunDiagnostics](app/src/main/java/dev/retro/clock/RunDiagnostics.java) | 前者记录用户运行意愿、接收开机与本包更新广播；后者保存有界本地日志、读取退出原因并生成诊断摘要。 |
| 检查更新、下载、安装 | [Updater](app/src/main/java/dev/retro/clock/Updater.java)、[ReleaseVersion](app/src/main/java/dev/retro/clock/ReleaseVersion.java)、[UpdateProvider](app/src/main/java/dev/retro/clock/UpdateProvider.java) | 分别负责异步更新流程、纯数字版本比较、只读交付已校验 APK。 |

## 2. 页面和设计约定

- **导航顺序不等于内部编号。** 从左到右是静心 `BELL=3`、统计 `0`、悬浮钟 `1`、设置 `2`。不要直接把按钮下标当 `tab`。默认进静心；`bell=true` 进静心，`clock=true` 进悬浮钟管理。改入口时同时检查 `onCreate()`、`onNewIntent()`、保存状态与返回键。返回优先收起书法，再处理保障/避让子页、应用详情和非首页标签。
- **静心**：参考 [三景首页](preview/home-17.png)、[九器波纹](preview/nine-17.png)、[四字六款笔意](preview/words.png)。听钵为暗底暖金，水镜为浅底深墨，暮山保留落日远山。实物质感、低反光，避免过度做旧。主图可横滑或点两侧切换，底栏可横滚，选中项居中；切换不自动发声。点击主图或提示文字才敲响。
- **文案克制**：待机用「轻触敲响」，古琴用「轻拨琴弦」，副行是器物名与秒数。回响时提示再触淡停。不要把「静心中」「原有音色」「合成泛音」或原型 A/B 控件放进正式首页；图源放在静心右上角设置中。
- **统计、悬浮钟、设置**：沿用 `Ui` 浅/深配色和系统主题选项，静心场景独立。统计列表可切换时长/次数排序，不能因此重排分布条颜色。超过四项时合并为前三项及其他。
- **悬浮表盘**：约 212 × 126 dp；顶部应用名和次数，中间时间，下方本次/今日。背景透明度 10%–100%，默认 55%；`Dial.backgroundColor()` 已补偿 `WINDOW_ALPHA=.90`。调透明度不能一起淡掉数字，100% 透明也不等于移除窗口。右下角使用简约线稿，不把大图缩进表盘。

## 3. 静心：从点击到余音结束

```text
BellPage → strikeFromHome() ─┐
Dial 快捷键 → toggle() ──────┴→ BellService → MediaPlayer
                               ├→ changed() → 页面、表盘、预览刷新
                               └→ 仅首页有效播放 → Impression.next() → StillnessView
```

1. `pending` 防止服务尚未启动时重复敲击；已有播放时再次点击走约 820 ms 淡停，不叠音。尊重媒体静音、铃声模式、勿扰、通话、音频焦点和耳机断开。默认应用音量 38%，不改系统音量。停止、异常、切换器物都要清理播放器、焦点、广播与回调。观察者注册/注销必须成对。
2. **共用正圆，不拟合外形。** `SoundView.geometry()` 得到主图实际绘制方框 `target`。`cx/cy = target 左上角 + 边长 × Instrument.x/y`；忽略槌、绳、柄和透明留白。`drawStage()` 的底纹与 `waves()` 共用 `circle()`，三景都不压扁、不旋转。第一圈从有效半径 `target.width() × radius × 2/3` 起波，第二圈晚 1.05 秒，每圈按约 4.65 秒的缓动扩散；底纹退后。不要重新在背景图烘焙固定圆环。
3. **字与器物用不同坐标。** 约 1.85–4.45 秒器物退场，3.3–8.25 秒整字从柔焦到清晰，印章稍后显现，8.6–13 秒定格，18.85 秒恢复界面。字在屏幕中心，不逐笔书写。`StillnessView` 使用预制柔焦蒙版；定格时不持续刷帧，独立到期回调保证末帧未画也能移除触控层。
4. 「静心设置 → 选字」从靜、定、安、空中至少选一项，默认全选。`bell` 的 `calligraphyWords` 按 `Impression.Word` 的固定顺序存位掩码，不能重排。单选固定，多选每轮各一次；修改范围只清 `wordBag`，保留上一字及风格、配色进度。每字配六组清晰和柔焦蒙版及独立印章坐标。六款笔意全局轮换，每个场景各自轮换四套配色。`Impression.take()` 用剩余位掩码及上次选择防止跨轮连重。播放成功后才抽取；旋转或重绘不重抽。减少动效、关闭系统动画或关闭书法时不抽；悬浮快捷键不弹全屏字。
5. **声音结束和动画结束分开。** 古琴 9 秒等短音自然结束时立即释放音频资源；`BellService.tail` 只暂存选择，沿原时间线收尾，不持有 Activity。长音可在画面恢复后继续。用户淡停或失焦不应当成自然结束来补播。

### 新增或更换器物

- `bellTone` 存的是 **`Instrument.id`，不是 `ordinal()`**。读取链路是 `stored(id)` → `tone()` 返回列表下标 → `get(index)`。当前 ID：颂钵 0、寺钟 1、铜磬 2、水晶钵 4、手碟 5、对铃 6、古琴 7、引磬 8、教堂钟 9。旧铜锣 3 已停用，回退颂钵，不复用；风锣未入正式版。新增项分配新 ID，测试旧选择升级。
- 在 `app/src/main/res/` 同步准备 `drawable-nodpi/instrument_*.webp`、`mini_*.webp`、`drawable/` 线稿和 `raw/` 音频。维护[图片署名、来源、修改和许可](app/src/main/res/raw/photo_credits.txt)。引磬为合成示意，不宣传为整器实拍。
- 四款新音色用已确认的 B 版合成泛音，不混入参考实录；古琴 `nextSound()` 从三个音中随机选，进程内避免连续重复。现有 WAV 为 32 kHz 单声道 16 位 PCM，测试检查 `秒数 × 64000 + 44` 字节。必须保持 WAV 不压缩，供 `openRawResourceFd()` 使用。改格式时一并检查测试、播放超时、时长标签与包体上限。

## 4. 悬浮钟：显示、计时、运行是三件事

`MainActivity.startOrStop()` 检查悬浮窗权限与使用情况访问；Android 13+ 首次还请求通知权限。`ClockService.startClock()` 先建立前台通知，确认前台包后才挂窗。`gestures()` 中单击表盘切换计时/统计，长按直达静心，右上角避让 10 分钟，右下角敲击/淡停。表盘及两角均可拖动，拖动必须取消点击和长按。

| 情形 | 窗口 | 计时与服务 |
| --- | --- | --- |
| 正常使用其他应用 | 挂载 | 计入前台包 |
| 进入本应用 | 移除 | 不计自身，服务继续 |
| 手动暂停显示 | 移除 | 默认继续计时；叠加名单时仍尊重不统计选项 |
| 自动避让命中 | 移除 | `countDuringAvoidance` 决定是否计时，默认计时 |
| 息屏或锁屏 | 移除 | 结束当前段；息屏停轮询，亮屏锁定时约 3 秒复查 |
| 完全停止 | 移除 | 停计时及播放，取消暂停和恢复意愿 |

- `tick()` 正常约 500 ms 采样一次。`foreground()` 用系统墙钟查询 `UsageEvents`，保留 1.5 秒重叠窗口；旧 Activity 的后台事件不能抹掉已恢复的新 Activity。首次回看只用于识别，不补计历史。设置了自动避让名单且前台包暂时未知时避免闪窗。`detach()` 是 `removeViewImmediate()`，不能用透明或隐藏替代。
- `account()` 用 `elapsedRealtime()` 计算间隔，本地日期判断跨日。`Meter.update()` **先把间隔记给上一包，再切换**。跨午夜时保留连续的本次时长，但当日合计、次数与最长段按新日重算。没有完整历史数据库。`Dashboard` 读快照，不把服务运行时长当屏幕用时。
- `ClockService.running` 是进程内状态，`ClockRecovery.requested()` 是持久意愿，`attached` 是窗口状态。普通划走不等于停止；空 Intent 的 `START_STICKY` 重建与 `BOOT_COMPLETED` / `MY_PACKAGE_REPLACED` 恢复不同，后两者还需用户主动开启恢复。过期通知不能复活已停服务。保留 `stopped()` 同步提交与 `respectSystemStop()` 检查。不要承诺系统必定恢复。
- 诊断只存本机，最多 12 条服务事件。OriginOS 6 自启动、后台耗电和任务锁定是人工检查项。摘要由用户预览后复制，不含第三方使用明细，不自动上传。

## 5. 本地数据契约

使用 `SharedPreferences`。改键名、类型、枚举或默认值前先设计旧数据兼容路径。

| 文件名 | 内容与注意事项 |
| --- | --- |
| `ui` | 主题、表盘位置 `x/y`、`transparency`、`seconds`、`details`、名单与统计开关、`resumeAfterReboot`。 |
| `usage` | `day`、包名 → 毫秒、`count:<包名>`、`max:<包名>`。切包及计时中约每 15 秒清空后重写快照；不要把其他设置放在这里。 |
| `clock_state` | `clockStartedAt`、`overlayPause` 等。暂停值 0 为正常，-1 为手动恢复，-2 为下次解锁，正值为到期时间。同一次启动优先用单调时钟，重启后用墙钟。 |
| `bell` | 器物 ID、场景、音量、轻震、快捷键、减少动效、书法开关、字形和分场景颜色抽取状态。 |
| `service_log` / `updates` | 分别保存诊断信息，以及自动检查开关 `automatic`、上次成功检查 `checked`。首次通知询问标记 `asked` 另存在 Activity 私有偏好。 |

## 6. 构建与验证

仓库根目录执行。使用 JDK 17、Android SDK 35、Gradle Wrapper；最低 API 26，编译和目标 API 35。配置 `ANDROID_HOME` 或本机 `local.properties`，首次构建需要下载依赖。Windows 使用 `gradlew.bat`。

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

Robolectric 测试在 `app/src/test/java/dev/retro/clock/`：页面、主题、导航看 `MainActivityTest`；计时服务、手势、恢复及避让看 `ClockServiceTest`；播放、短音、字形、滑动、资源及迁移看 `BellTest`。仓库当前默认覆盖 API 34/35；不要把额外环境跑过的 API 36 或模拟渲染当作默认测试或真机验证。

纯 Java 业务测试在独立的 `tests/`，**不会随上面的 Gradle 任务自动运行**。以下命令无需 Android SDK：

```sh
mkdir -p build/test
src=app/src/main/java/dev/retro/clock
javac -encoding UTF-8 -d build/test "$src/Meter.java" "$src/ReleaseVersion.java" "$src/Dashboard.java" tests/*.java
java -ea -cp build/test dev.retro.clock.MeterTest
java -ea -cp build/test dev.retro.clock.DashboardTest
java -ea -cp build/test dev.retro.clock.ReleaseVersionTest
```

按改动补回归测试。视觉改动至少检查小屏、常规手机、横屏平板；静心检查九器三景、切换不误响、减少动效及旋转；计时检查跨日、息屏解锁、避让叠加、撤权、手动停止与旧通知。涉及厂商后台行为需真机验证，交付时列出实际执行项和未验证项。

## 7. 提交、更新和发布

- 默认只做任务要求的改动。不要覆盖用户未提交的文件，不把独立设计原型、机器路径、构建产物、签名文件、密码或令牌提交到仓库。涉及用户行为的修改同步更新 README；架构或约束变化时维护本文。**提交代码不等于授权发布**。仅文档改动不升版本、不建标签、不发 APK。
- 应用只在检查更新和下载时访问 GitHub。`Updater` 在 Activity 恢复时检查，成功后自动检查间隔 24 小时；手动检查不受该间隔限制。不要在 UI 线程联网，不上传应用列表、音频或使用统计。
- 获得发布授权后，同时递增 `versionCode` 和 `versionName`。`ReleaseVersion` 只接受 `X.Y` 或 `X.Y.Z`，按数字比较。使用与旧包相同的签名证书并验证；普通本地 debug 构建不保证能覆盖安装。缺少原签名时停止发布并说明原因。
- 发布至 `cnwuzhh/RetroClockOnAndroid`，标签 `vX.Y[.Z]`，资产名 `RetroClock-X.Y[.Z].apk`（方括号表示可选段），正式版不能是草稿或预发布。`Updater.latest()` 要求精确下载 URL、有效 SHA-256 和不超过 64 MiB 的包。安装前还核对实际长度、摘要、包名、版本名、递增版本号和签名；`UpdateProvider` 仅只读开放已验证的 `update.apk`，由系统安装器确认。不要跳过这些检查。
- 发布后确认远端分支和标签指向预期提交、`releases/latest` 返回新版本且资产元数据匹配，再从公开链接下载比对签名包。区分“已提交”“已推送”“已发布”“已验证”。
