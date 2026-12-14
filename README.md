# XperiaCircleQS (v1.1.0)

适用于索尼 Xperia 5 V 原厂 Android 15 系统的轻量 LSPosed 快捷设置面板美化模块，内置独立设置界面，支持通过 `New XSharedPreferences` 与动态广播实时调参。

## 功能特性

- **实时可视化调参**：内置深浅色自适应设置页，可从桌面或 LSPosed 模块设置图标进入，无需修改代码或重新编译。
- **一键切换 3 套预设**：正圆纯图标、超椭圆图标、保留文字微调。
- **全参数滑块控制**：支持独立调节圆角半径（`0~48dp`）、磁贴高度（`48~96dp`）、水平/垂直间距（`4~36dp`）、亮度条上下留白以及磁贴文字显隐开关。
- **双通道生效机制**：松手即通过广播热刷新 SystemUI 现有视图，同时持久化至 `XSharedPreferences`，重启手机或 SystemUI 后冷启动依然生效；底部另附一键重启 SystemUI 按钮。
- **编辑界面兼容**：进入铅笔编辑界面（`CustomizeTileView`）自动恢复文字与 `90dp` 高度。

## 启用与使用

1. 安装 APK 并在 LSPosed 中启用 **XperiaCircleQS**，确保勾选 **系统界面 (`com.android.systemui`)**。
2. 首次启用后，执行一次 `su -c killall com.android.systemui`（或在模块设置页点击「重启 SystemUI」）。
3. 打开 **XperiaCircleQS** 即可拖动滑块实时预览效果。
