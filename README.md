# XperiaCircleQS (v1.2.0)

适用于索尼 Xperia 5 V 原厂 Android 15 系统的轻量 LSPosed 快捷设置面板美化模块，内置自适应图标（含主题单色图标）与可视化设置界面，支持通过 `New XSharedPreferences` 与动态广播实时调参。

## 功能特性

- **自适应矢量应用图标**：定制亮度条 + 正圆磁贴视觉图标，并内置 Android 13+/15 主题单色图标（Monochrome）。
- **隐藏桌面启动器图标**：基于 `<activity-alias>` 动态隐藏桌面与应用抽屉入口，隐藏后仍可随时通过 LSPosed 管理器内的模块设置入口打开。
- **实时可视化调参**：内置深浅色自适应设置页，一键切换 3 套预设，支持独立调节圆角半径、磁贴高度、行列间距、亮度条上下留白以及磁贴文字显隐。
- **编辑界面兼容**：进入铅笔编辑界面（`CustomizeTileView`）自动恢复文字与 `90dp` 高度。

## 启用与使用

1. 安装 APK 并在 LSPosed 中启用 **XperiaCircleQS**，确保勾选 **系统界面 (`com.android.systemui`)**。
2. 首次启用后，执行一次 `su -c killall com.android.systemui`（或在模块设置页点击「重启 SystemUI」）。
3. 打开 **XperiaCircleQS** 调节参数；调整完毕后可在「模块设置」卡片中开启 **在启动器中隐藏图标** 保持桌面整洁。
