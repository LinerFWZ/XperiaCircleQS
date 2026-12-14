package io.github.linerfwz.xperiaqs

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.WindowInsets
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import kotlin.math.roundToInt

class MainActivity : Activity() {

    private lateinit var prefs: SharedPreferences
    private var worldReadableActive = false
    private var isUpdatingUi = false

    private lateinit var hideLabelsSwitch: Switch
    private lateinit var hideLauncherIconSwitch: Switch
    private lateinit var cornerSlider: SliderBinding
    private lateinit var sizeSlider: SliderBinding
    private lateinit var marginHSlider: SliderBinding
    private lateinit var marginVSlider: SliderBinding
    private lateinit var brightnessTopSlider: SliderBinding
    private lateinit var brightnessBottomSlider: SliderBinding

    private data class SliderBinding(
        val seekBar: SeekBar,
        val valueText: TextView,
        val min: Int,
        val suffix: String = " dp"
    ) {
        var value: Int
            get() = seekBar.progress + min
            set(v) {
                val clamped = v.coerceIn(min, min + seekBar.max)
                seekBar.progress = clamped - min
                valueText.text = "$clamped$suffix"
            }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        initPrefs()

        val isDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

        val bgColor = if (isDark) Color.parseColor("#111214") else Color.parseColor("#F5F6F8")
        val cardColor = if (isDark) Color.parseColor("#1C1E22") else Color.WHITE
        val textPrimary = if (isDark) Color.parseColor("#F2F3F5") else Color.parseColor("#1A1C1E")
        val textSecondary = if (isDark) Color.parseColor("#9DA3AE") else Color.parseColor("#5E6572")
        val accentColor = if (isDark) Color.parseColor("#F2B8B5") else Color.parseColor("#8C4A52")
        val accentTextColor = if (isDark) Color.parseColor("#2B1113") else Color.WHITE

        val scrollView = ScrollView(this).apply {
            setBackgroundColor(bgColor)
            isFillViewport = true
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = dp(16)
            setPadding(p, p, p, p)
        }
        scrollView.addView(container)

        // 适配 Android 15 强制边到边（Edge-to-Edge）状态栏与导航栏内边距
        scrollView.setOnApplyWindowInsetsListener { _, insets ->
            val sysBars = insets.getInsets(WindowInsets.Type.systemBars())
            val p = dp(16)
            container.setPadding(
                p + sysBars.left,
                p + sysBars.top,
                p + sysBars.right,
                p + sysBars.bottom
            )
            insets
        }

        // 顶部标题
        container.addView(TextView(this).apply {
            text = "XperiaCircleQS"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(textPrimary)
        })

        container.addView(TextView(this).apply {
            text = "实时调节快捷面板圆角、间距与亮度条留白"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(textSecondary)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(4)
                bottomMargin = dp(12)
            }
        })

        // LSPosed XSharedPreferences 状态提示条
        val statusBg = if (worldReadableActive) {
            if (isDark) Color.parseColor("#1B3324") else Color.parseColor("#E6F4EA")
        } else {
            if (isDark) Color.parseColor("#3B2516") else Color.parseColor("#FEF3E6")
        }
        val statusFg = if (worldReadableActive) {
            if (isDark) Color.parseColor("#81C995") else Color.parseColor("#137333")
        } else {
            if (isDark) Color.parseColor("#F6AD55") else Color.parseColor("#B06000")
        }
        container.addView(TextView(this).apply {
            text = if (worldReadableActive) {
                "LSPosed 已就绪（New XSharedPreferences 已开启）\n拖动滑块松手后自动实时应用到系统界面"
            } else {
                "未检测到模块激活状态：请先在 LSPosed 启用 XperiaCircleQS（勾选系统界面）并重新打开本页面"
            }
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(statusFg)
            background = roundedRect(statusBg, 14f)
            val padH = dp(14)
            val padV = dp(10)
            setPadding(padH, padV, padH, padV)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(14) }
        })

        // 预设快捷栏卡片
        val presetCard = createCard(cardColor)
        presetCard.addView(sectionTitle("快捷预设", textPrimary))
        val presetRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }
        val chipBg = if (isDark) Color.parseColor("#2A2D34") else Color.parseColor("#ECEEF2")

        presetRow.addView(createChipButton("正圆纯图标", chipBg, textPrimary) {
            applyConfigToUiAndSave(
                PrefsContract.QsConfig(
                    hideLabels = true,
                    tileCornerRadiusDp = 48,
                    tileSizeDp = 68,
                    tileMarginHorizontalDp = 22,
                    tileMarginVerticalDp = 18,
                    brightnessMarginTopDp = 12,
                    brightnessMarginBottomDp = 24
                )
            )
            toast("已套用：正圆纯图标")
        })
        presetRow.addView(createChipButton("超椭圆图标", chipBg, textPrimary) {
            applyConfigToUiAndSave(
                PrefsContract.QsConfig(
                    hideLabels = true,
                    tileCornerRadiusDp = 22,
                    tileSizeDp = 68,
                    tileMarginHorizontalDp = 20,
                    tileMarginVerticalDp = 16,
                    brightnessMarginTopDp = 12,
                    brightnessMarginBottomDp = 24
                )
            )
            toast("已套用：超椭圆纯图标")
        })
        presetRow.addView(createChipButton("保留文字微调", chipBg, textPrimary) {
            applyConfigToUiAndSave(
                PrefsContract.QsConfig(
                    hideLabels = false,
                    tileCornerRadiusDp = 18,
                    tileSizeDp = 86,
                    tileMarginHorizontalDp = 14,
                    tileMarginVerticalDp = 14,
                    brightnessMarginTopDp = 12,
                    brightnessMarginBottomDp = 22
                )
            )
            toast("已套用：保留文字微调")
        })
        presetCard.addView(presetRow)
        container.addView(presetCard)

        // 磁贴样式与布局卡片
        val tileCard = createCard(cardColor)
        tileCard.addView(sectionTitle("磁贴样式与网格", textPrimary))

        hideLabelsSwitch = addSwitchRow(
            tileCard,
            title = "隐藏磁贴文字（纯图标模式）",
            subtitle = "开启后竖屏自动按列宽锁定 1:1 正方形/正圆",
            textPrimary = textPrimary,
            textSecondary = textSecondary
        ) {
            if (!isUpdatingUi) saveAndBroadcast()
        }

        cornerSlider = addSliderRow(
            tileCard, "磁贴圆角半径", "48 dp 为标准正圆，20~24 dp 呈超椭圆（原厂 8 dp）",
            min = 0, max = 48, textPrimary = textPrimary, textSecondary = textSecondary
        )
        sizeSlider = addSliderRow(
            tileCard, "磁贴基准高度", "纯图标模式仅横屏生效，保留文字模式直接生效（原厂 90 dp）",
            min = 48, max = 96, textPrimary = textPrimary, textSecondary = textSecondary
        )
        marginHSlider = addSliderRow(
            tileCard, "磁贴水平间距", "越大单格圆钮越精致小巧（原厂 13 dp）",
            min = 4, max = 36, textPrimary = textPrimary, textSecondary = textSecondary
        )
        marginVSlider = addSliderRow(
            tileCard, "磁贴垂直间距", "控制上下排磁贴之间的留白（原厂 13 dp）",
            min = 4, max = 36, textPrimary = textPrimary, textSecondary = textSecondary
        )
        container.addView(tileCard)

        // 亮度条留白卡片
        val brightnessCard = createCard(cardColor)
        brightnessCard.addView(sectionTitle("亮度条留白", textPrimary))
        brightnessTopSlider = addSliderRow(
            brightnessCard, "亮度条顶部间距", "亮度条与顶部状态栏图标的距离（原厂 8 dp）",
            min = 0, max = 36, textPrimary = textPrimary, textSecondary = textSecondary
        )
        brightnessBottomSlider = addSliderRow(
            brightnessCard, "亮度条底部间距", "亮度条与第一排磁贴的距离（原厂仅 4 dp）",
            min = 0, max = 48, textPrimary = textPrimary, textSecondary = textSecondary
        )
        container.addView(brightnessCard)

        // 应用与图标设置卡片
        val appCard = createCard(cardColor)
        appCard.addView(sectionTitle("模块设置", textPrimary))
        hideLauncherIconSwitch = addSwitchRow(
            appCard,
            title = "在启动器中隐藏图标",
            subtitle = "隐藏桌面与应用抽屉图标；隐藏后仍可在 LSPosed 管理器点击模块设置打开本界面",
            textPrimary = textPrimary,
            textSecondary = textSecondary
        ) { isChecked ->
            if (!isUpdatingUi) {
                setLauncherIconHidden(isChecked)
                toast(if (isChecked) "已隐藏桌面图标（可从 LSPosed 打开）" else "已恢复桌面图标")
            }
        }
        container.addView(appCard)

        // 底部操作按钮
        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(4)
                bottomMargin = dp(8)
            }
        }

        val applyBtn = Button(this).apply {
            text = "立即热应用"
            isAllCaps = false
            setTextColor(accentTextColor)
            background = roundedRect(accentColor, 14f)
            layoutParams = LinearLayout.LayoutParams(0, dp(46), 1f).apply {
                marginEnd = dp(8)
            }
            setOnClickListener {
                saveAndBroadcast()
                toast("已推送到 SystemUI，下拉通知栏即可预览")
            }
        }

        val restartBtn = Button(this).apply {
            text = "重启 SystemUI"
            isAllCaps = false
            setTextColor(textPrimary)
            background = roundedRect(chipBg, 14f)
            layoutParams = LinearLayout.LayoutParams(0, dp(46), 1f).apply {
                marginStart = dp(8)
            }
            setOnClickListener {
                saveAndBroadcast()
                restartSystemUi()
            }
        }

        actionRow.addView(applyBtn)
        actionRow.addView(restartBtn)
        container.addView(actionRow)

        container.addView(TextView(this).apply {
            text = "提示：若热应用后局部系统缓存尺寸未同步，点一次「重启 SystemUI」即可让所有资源级参数彻底重载。"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTextColor(textSecondary)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        })

        // 载入当前已保存配置与桌面图标状态
        loadConfigToUi(PrefsContract.QsConfig.fromPrefs(prefs))
        setContentView(scrollView)
    }

    @Suppress("DEPRECATION")
    private fun initPrefs() {
        prefs = try {
            val sp = getSharedPreferences(PrefsContract.PREFS_NAME, Context.MODE_WORLD_READABLE)
            worldReadableActive = true
            sp
        } catch (_: SecurityException) {
            worldReadableActive = false
            getSharedPreferences(PrefsContract.PREFS_NAME, Context.MODE_PRIVATE)
        }
    }

    private fun launcherAliasComponent(): ComponentName =
        ComponentName(this, "$packageName.MainActivityLauncher")

    private fun isLauncherIconHidden(): Boolean {
        val state = packageManager.getComponentEnabledSetting(launcherAliasComponent())
        return state == PackageManager.COMPONENT_ENABLED_STATE_DISABLED
    }

    private fun setLauncherIconHidden(hidden: Boolean) {
        val newState = if (hidden) {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        }
        packageManager.setComponentEnabledSetting(
            launcherAliasComponent(),
            newState,
            PackageManager.DONT_KILL_APP
        )
    }

    private fun readConfigFromUi(): PrefsContract.QsConfig = PrefsContract.QsConfig(
        hideLabels = hideLabelsSwitch.isChecked,
        tileCornerRadiusDp = cornerSlider.value,
        tileSizeDp = sizeSlider.value,
        tileMarginHorizontalDp = marginHSlider.value,
        tileMarginVerticalDp = marginVSlider.value,
        brightnessMarginTopDp = brightnessTopSlider.value,
        brightnessMarginBottomDp = brightnessBottomSlider.value
    )

    private fun loadConfigToUi(config: PrefsContract.QsConfig) {
        isUpdatingUi = true
        hideLabelsSwitch.isChecked = config.hideLabels
        hideLauncherIconSwitch.isChecked = isLauncherIconHidden()
        cornerSlider.value = config.tileCornerRadiusDp
        sizeSlider.value = config.tileSizeDp
        marginHSlider.value = config.tileMarginHorizontalDp
        marginVSlider.value = config.tileMarginVerticalDp
        brightnessTopSlider.value = config.brightnessMarginTopDp
        brightnessBottomSlider.value = config.brightnessMarginBottomDp
        isUpdatingUi = false
    }

    private fun applyConfigToUiAndSave(config: PrefsContract.QsConfig) {
        loadConfigToUi(config)
        saveAndBroadcast(config)
    }

    private fun saveAndBroadcast(config: PrefsContract.QsConfig = readConfigFromUi()) {
        val editor = prefs.edit()
        config.writeTo(editor)
        editor.commit()
        sendBroadcast(config.toBroadcastIntent())
    }

    private fun restartSystemUi() {
        Thread {
            val ok = runCatching {
                val proc = Runtime.getRuntime().exec(arrayOf("su", "-c", "killall com.android.systemui"))
                proc.waitFor() == 0
            }.getOrDefault(false)
            runOnUiThread {
                if (!ok) {
                    toast("Root 执行失败，请授权本应用 Root 或在 Termux 执行 su -c killall com.android.systemui")
                }
            }
        }.start()
    }

    private fun createCard(bgColor: Int): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = roundedRect(bgColor, 18f)
        val p = dp(16)
        setPadding(p, p, p, p)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(12) }
    }

    private fun sectionTitle(title: String, color: Int): TextView = TextView(this).apply {
        text = title
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(color)
    }

    private fun createChipButton(label: String, bgColor: Int, fgColor: Int, onClick: () -> Unit): Button =
        Button(this).apply {
            text = label
            isAllCaps = false
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(fgColor)
            background = roundedRect(bgColor, 12f)
            setPadding(dp(6), dp(8), dp(6), dp(8))
            layoutParams = LinearLayout.LayoutParams(0, dp(38), 1f).apply {
                marginStart = dp(3)
                marginEnd = dp(3)
            }
            setOnClickListener { onClick() }
        }

    private fun addSwitchRow(
        parent: LinearLayout,
        title: String,
        subtitle: String,
        textPrimary: Int,
        textSecondary: Int,
        onToggle: (Boolean) -> Unit
    ): Switch {
        val switchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(12)
                bottomMargin = dp(4)
            }
        }
        val labelBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(10)
            }
        }
        labelBox.addView(TextView(this).apply {
            text = title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTextColor(textPrimary)
        })
        labelBox.addView(TextView(this).apply {
            text = subtitle
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(textSecondary)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(2) }
        })
        val sw = Switch(this).apply {
            setOnCheckedChangeListener { _, checked -> onToggle(checked) }
        }
        switchRow.addView(labelBox)
        switchRow.addView(sw)
        parent.addView(switchRow)
        return sw
    }

    private fun addSliderRow(
        parent: LinearLayout,
        title: String,
        subtitle: String,
        min: Int,
        max: Int,
        textPrimary: Int,
        textSecondary: Int
    ): SliderBinding {
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
        }

        val titleTv = TextView(this).apply {
            text = title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            setTextColor(textPrimary)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val valueTv = TextView(this).apply {
            text = "$min dp"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(textPrimary)
        }

        header.addView(titleTv)
        header.addView(valueTv)
        parent.addView(header)

        parent.addView(TextView(this).apply {
            text = subtitle
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTextColor(textSecondary)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(2) }
        })

        val seekBar = SeekBar(this).apply {
            this.max = max - min
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(4) }
        }

        val binding = SliderBinding(seekBar, valueTv, min)
        seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                valueTv.text = "${progress + min} dp"
            }

            override fun onStartTrackingTouch(sb: SeekBar?) {}

            override fun onStopTrackingTouch(sb: SeekBar?) {
                if (!isUpdatingUi) {
                    saveAndBroadcast()
                }
            }
        })

        parent.addView(seekBar)
        return binding
    }

    private fun roundedRect(color: Int, radiusDp: Float): GradientDrawable = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dpF(radiusDp)
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    private fun dpF(dp: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, resources.displayMetrics)

    private fun dp(dp: Int): Int = dpF(dp.toFloat()).roundToInt()
}
