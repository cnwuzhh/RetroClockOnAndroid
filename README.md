# 刻度悬浮钟 · TICK / 02

Android 8.0 及以上，原生 Java 和 Canvas 绘制。半透明表盘顶部显示应用和次数，中间是系统时间，下方同时显示本次与今日累计。背景透明度可调（10% 至 100%），升级到 1.2 后默认 55%。向右拖动滑杆可增加透明度，100% 时隐藏底色，保留数字和标签。预览的渐变背景用于观察透明效果，不会显示在悬浮窗上。

[下载最新正式版 APK](https://github.com/cnwuzhh/RetroClockOnAndroid/releases/latest)

## v1.4 使用统计

<img src="preview/day.png" alt="日间统计首页" width="300"> <img src="preview/dark.png" alt="夜间统计首页" width="300">

图为 Android 原生控件测试渲染，使用示例数据。实际优先显示系统应用图标。

- **统计**：查看当日累计、使用分布、应用数量、次数和单次最长。超过四个应用时占比条显示前三名和其他，完整列表可切换时长或次数排序。点应用查看详情。
- **悬浮钟**：设置透明度、计时或统计模式、时钟秒数显示；可从这里开启或停止悬浮钟。
- **设置**：主题默认跟随系统，也可固定浅色或深色。首页右上角可快速切换。权限与版本更新统一移到这里。

## 自动更新

v1.3 起，打开应用或返回设置页时自动检查 GitHub 最新正式版，成功检查后 24 小时内不重复自动检查。可在「版本更新」关闭自动检查，或点「检查更新」随时手动检查。v1.2 及更早版本请先手动覆盖安装最新版本。

发现新版本后，确认下载即可。应用检查文件大小、GitHub SHA-256 摘要、包名、版本和签名，检查通过后交给 Android 系统安装。首次升级可能需要允许此来源安装应用。安装完成后请重新开启悬浮钟。

仅检查更新和下载时访问 GitHub，不上传应用列表、使用时长或其他统计数据。离线不影响计时功能。

## 使用

1. 安装 APK，进入「设置」。依次开启「在其他应用上层显示」和「使用情况访问」。如果系统打开权限列表，请选择「刻度悬浮钟」。
2. 进入「悬浮钟」页，点「开启悬浮钟」。建议允许通知，方便从通知栏停止。设置页会自动退到后台；再次打开时，悬浮窗会让位给设置页。
3. 拖动表盘调整位置，轻点切换计时页和统计页，长按返回设置。可在应用内或通知栏停止。
4. 如系统后台清理导致计时中断，可检查手机的电池优化和后台运行设置。银行、支付和部分系统界面可禁止悬浮窗，这是正常现象。

## 计时口径

- 只在服务开启、亮屏且解锁时统计，不回填启动之前的用时。切换应用、锁屏、停止后重置本次计时，跨午夜重新统计当天数据。今日次数指前台使用段数，跨日持续使用算新一天的第一段。最长指当天最长一段，用时占比分母是所有应用今日记录时长之和。旧版升级可保留当天用时，次数及最长从升级后开始统计。
- 每约半秒读取系统使用事件，按最后恢复的前台应用估算。桌面也可能计时；分屏、画中画、系统延迟上报可能导致偏差，不等同于系统数字健康。设置页自身不计时。
- 只保存最近统计日的包名、时长、次数、最长时长及表盘偏好，另保存更新选项和检查时间。切换应用和每约 15 秒写入一次，强制终止可能丢失最近几秒。清除应用数据可删除全部记录。

## 构建

Android Studio 打开本目录，使用 JDK 17、Android SDK 35、Gradle 8.9、AGP 8.7.3。配置 ANDROID_HOME 或 local.properties 后运行 `./gradlew :app:assembleDebug`，Windows 使用 `gradlew.bat :app:assembleDebug`。首次构建需要下载依赖。随附 APK 用本地调试证书签名，自行构建的证书不同可能需要先卸载旧版。

后续发布须同时提高 `versionCode` 与 `versionName`，使用同一签名证书。正式版标签为 `vX.Y` 或 `vX.Y.Z`，上传同版本 `RetroClock-X.Y.apk` 或 `RetroClock-X.Y.Z.apk`。不要将签名密钥提交到仓库。

界面回归测试：`./gradlew :app:testDebugUnitTest`。以下命令单独测试计时、首页统计与版本判断：

```sh
javac -d build/test app/src/main/java/dev/retro/clock/Meter.java app/src/main/java/dev/retro/clock/ReleaseVersion.java app/src/main/java/dev/retro/clock/Dashboard.java tests/*.java
java -ea -cp build/test dev.retro.clock.MeterTest
java -ea -cp build/test dev.retro.clock.ReleaseVersionTest
java -ea -cp build/test dev.retro.clock.DashboardTest
```
