package io.github.linerfwz.xperiaqs

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.content.res.XResources
import android.graphics.drawable.Drawable
import android.graphics.drawable.DrawableWrapper
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewParent
import android.widget.LinearLayout
import de.robv.android.xposed.IXposedHookInitPackageResources
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XSharedPreferences
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_InitPackageResources
import de.robv.android.xposed.callbacks.XC_LoadPackage
import java.lang.reflect.Modifier
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

class HookEntry : IXposedHookLoadPackage, IXposedHookInitPackageResources {

    companion object {
        private const val TAG = "XperiaCircleQS"
        private const val RELOAD_THROTTLE_MS = 350L
    }

    private val xPrefs: XSharedPreferences by lazy {
        XSharedPreferences(PrefsContract.MODULE_PKG, PrefsContract.PREFS_NAME).apply {
            makeWorldReadable()
        }
    }

    @Volatile
    private var currentConfig: PrefsContract.QsConfig = PrefsContract.QsConfig()

    @Volatile
    private var lastReloadUptime = 0L

    private val receiverRegistered = AtomicBoolean(false)

    private val trackedPanels = Collections.newSetFromMap(WeakHashMap<View, Boolean>())
    private val trackedTileLayouts = Collections.newSetFromMap(WeakHashMap<ViewGroup, Boolean>())
    private val trackedTileViews = Collections.newSetFromMap(WeakHashMap<LinearLayout, Boolean>())

    // 记录被模块隐藏过的子视图与原始内边距，方便切换回“保留文字”模式时无损还原
    private val hiddenChildrenMap = WeakHashMap<View, MutableSet<View>>()
    private val originalPaddingMap = WeakHashMap<View, IntArray>()

    private fun getConfig(forceReload: Boolean = false): PrefsContract.QsConfig {
        val now = SystemClock.uptimeMillis()
        if (forceReload || now - lastReloadUptime >= RELOAD_THROTTLE_MS) {
            lastReloadUptime = now
            runCatching {
                if (forceReload || xPrefs.hasFileChanged()) {
                    xPrefs.reload()
                }
                currentConfig = PrefsContract.QsConfig.fromPrefs(xPrefs)
            }
        }
        return currentConfig
    }

    override fun handleInitPackageResources(resparam: XC_InitPackageResources.InitPackageResourcesParam?) {
        if (resparam == null || resparam.packageName != PrefsContract.SYSTEMUI_PKG) return
        val res = resparam.res ?: return
        val cfg = getConfig(forceReload = true)

        val replacements = mapOf(
            "qs_brightness_margin_top" to cfg.brightnessMarginTopDp.toFloat(),
            "qs_brightness_margin_bottom" to cfg.brightnessMarginBottomDp.toFloat(),
            "qs_corner_radius" to cfg.tileCornerRadiusDp.toFloat(),
            "qs_tile_height" to cfg.tileSizeDp.toFloat(),
            "qs_quick_tile_size" to cfg.tileSizeDp.toFloat(),
            "qs_tile_margin_horizontal" to cfg.tileMarginHorizontalDp.toFloat(),
            "qs_tile_margin_vertical" to cfg.tileMarginVerticalDp.toFloat()
        )

        for ((name, valueDp) in replacements) {
            runCatching {
                res.setReplacement(
                    PrefsContract.SYSTEMUI_PKG,
                    "dimen",
                    name,
                    XResources.DimensionReplacement(valueDp, TypedValue.COMPLEX_UNIT_DIP)
                )
            }
        }
    }

    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam?) {
        if (lpparam == null || lpparam.packageName != PrefsContract.SYSTEMUI_PKG) return
        val cl = lpparam.classLoader ?: return

        getConfig(forceReload = true)
        XposedBridge.log("$TAG: handleLoadPackage start in ${PrefsContract.SYSTEMUI_PKG}")

        runCatching { hookQSTileViewCircleIcon(cl) }
            .onFailure { XposedBridge.log("$TAG: hookQSTileViewCircleIcon error: $it") }

        runCatching { hookQSPanelBrightnessSpacing(cl) }
            .onFailure { XposedBridge.log("$TAG: hookQSPanelBrightnessSpacing error: $it") }

        runCatching { hookTileLayoutSquareGrid(cl) }
            .onFailure { XposedBridge.log("$TAG: hookTileLayoutSquareGrid error: $it") }
    }

    /**
     * 在 SystemUI 进程内注册动态广播，收到设置页推送后立即热刷新全部已创建视图
     */
    private fun ensureReceiverRegistered(context: Context?) {
        val appCtx = context?.applicationContext ?: return
        if (!receiverRegistered.compareAndSet(false, true)) return

        runCatching {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context?, intent: Intent?) {
                    if (intent?.action != PrefsContract.ACTION_UPDATE_PREFS) return
                    val updated = PrefsContract.QsConfig.fromIntent(intent, currentConfig)
                    currentConfig = updated
                    lastReloadUptime = SystemClock.uptimeMillis()
                    runCatching { xPrefs.reload() }
                    refreshAllTrackedViews(updated)
                }
            }
            appCtx.registerReceiver(
                receiver,
                IntentFilter(PrefsContract.ACTION_UPDATE_PREFS),
                Context.RECEIVER_EXPORTED
            )
            XposedBridge.log("$TAG: live-reload receiver registered")
        }.onFailure {
            receiverRegistered.set(false)
            XposedBridge.log("$TAG: registerReceiver failed: $it")
        }
    }

    private fun refreshAllTrackedViews(cfg: PrefsContract.QsConfig) {
        val panels = synchronized(trackedPanels) { trackedPanels.toList() }
        for (panel in panels) {
            runCatching {
                applyBrightnessMargin(panel, cfg)
                panel.requestLayout()
            }
        }

        val layouts = synchronized(trackedTileLayouts) { trackedTileLayouts.toList() }
        for (tl in layouts) {
            runCatching {
                syncTileLayoutFields(tl, tl.measuredWidth, cfg)
                tl.requestLayout()
            }
        }

        val tiles = synchronized(trackedTileViews) { trackedTileViews.toList() }
        for (tile in tiles) {
            runCatching {
                applyCircleIconStyle(tile, cfg)
                tile.requestLayout()
                tile.invalidate()
            }
        }
    }

    /**
     * 1. 控制磁贴文字显隐、居中对齐与动态圆角
     */
    private fun hookQSTileViewCircleIcon(cl: ClassLoader) {
        val qsTileViewClass = XposedHelpers.findClassIfExists(
            "com.android.systemui.qs.tileimpl.QSTileViewImpl",
            cl
        )
        if (qsTileViewClass == null) {
            XposedBridge.log("$TAG: QSTileViewImpl not found")
            return
        }

        val styleHook = object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                val tileView = param.thisObject as? LinearLayout ?: return
                ensureReceiverRegistered(tileView.context)
                synchronized(trackedTileViews) { trackedTileViews.add(tileView) }
                runCatching { applyCircleIconStyle(tileView, getConfig()) }
            }
        }

        runCatching { XposedBridge.hookAllConstructors(qsTileViewClass, styleHook) }
            .onFailure { XposedBridge.log("$TAG: hookAllConstructors failed: $it") }

        hookDeclaredMethodSafe(qsTileViewClass, "handleStateChanged", styleHook)
        hookDeclaredMethodSafe(qsTileViewClass, "updateResources", styleHook)
        hookDeclaredMethodSafe(qsTileViewClass, "onConfigurationChanged", styleHook)
        hookDeclaredMethodSafe(qsTileViewClass, "onAttachedToWindow", styleHook)

        // 纯图标竖屏模式下，防止展开/收起过渡动画通过 heightOverride 把正圆临时拉长
        hookDeclaredMethodSafe(qsTileViewClass, "updateHeight", object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                val tileView = param.thisObject as? View ?: return
                if (tileView.javaClass.name.contains("CustomizeTileView")) return
                if (!getConfig().hideLabels) return
                if (tileView.context.resources.configuration.orientation != Configuration.ORIENTATION_PORTRAIT) return

                val w = tileView.measuredWidth
                if (w > 0) {
                    val overrideH = getIntFieldSafe(tileView, "heightOverride") ?: -1
                    if (overrideH > w) {
                        setIntFieldSafe(tileView, "heightOverride", w)
                    }
                }
            }
        })

        XposedBridge.log("$TAG: QSTileViewImpl hooked successfully")
    }

    /**
     * 2. 动态调整亮度条上下外边距
     */
    private fun hookQSPanelBrightnessSpacing(cl: ClassLoader) {
        val qsPanelClass = XposedHelpers.findClassIfExists(
            "com.android.systemui.qs.QSPanel",
            cl
        ) ?: return

        val spacingHook = object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                val panel = param.thisObject as? View ?: return
                ensureReceiverRegistered(panel.context)
                synchronized(trackedPanels) { trackedPanels.add(panel) }
                applyBrightnessMargin(panel, getConfig())
            }
        }

        hookDeclaredMethodSafe(qsPanelClass, "setBrightnessView", spacingHook)
        hookDeclaredMethodSafe(qsPanelClass, "updateResources", spacingHook)
        hookDeclaredMethodSafe(qsPanelClass, "updateViewPositions", spacingHook)
    }

    private fun applyBrightnessMargin(panel: View, cfg: PrefsContract.QsConfig) {
        val brightnessView = runCatching {
            XposedHelpers.getObjectField(panel, "mBrightnessView") as? View
        }.getOrNull() ?: return

        val lp = brightnessView.layoutParams as? ViewGroup.MarginLayoutParams ?: return
        val targetTop = dp(panel.context, cfg.brightnessMarginTopDp.toFloat())
        val targetBottom = dp(panel.context, cfg.brightnessMarginBottomDp.toFloat())

        if (lp.topMargin != targetTop || lp.bottomMargin != targetBottom) {
            lp.topMargin = targetTop
            lp.bottomMargin = targetBottom
            brightnessView.layoutParams = lp
        }
    }

    /**
     * 3. 锁定 TileLayout 网格间距与高度（不干涉竖屏 onLayout 下拉挤压动画）
     */
    private fun hookTileLayoutSquareGrid(cl: ClassLoader) {
        val tileLayoutClass = XposedHelpers.findClassIfExists(
            "com.android.systemui.qs.TileLayout",
            cl
        ) ?: return

        val updateResHook = object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                val tl = param.thisObject as? ViewGroup ?: return
                ensureReceiverRegistered(tl.context)
                synchronized(trackedTileLayouts) { trackedTileLayouts.add(tl) }
                syncTileLayoutFields(tl, tl.measuredWidth, getConfig())
            }
        }

        hookDeclaredMethodSafe(tileLayoutClass, "updateResources", updateResHook)

        XposedHelpers.findClassIfExists("com.android.systemui.qs.SideLabelTileLayout", cl)
            ?.let { hookDeclaredMethodSafe(it, "updateResources", updateResHook) }

        XposedHelpers.findClassIfExists("com.android.systemui.qs.QuickQSPanel\$QQSSideLabelTileLayout", cl)
            ?.let { hookDeclaredMethodSafe(it, "updateResources", updateResHook) }

        hookDeclaredMethodSafe(tileLayoutClass, "onMeasure", object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                val tl = param.thisObject as? ViewGroup ?: return
                synchronized(trackedTileLayouts) { trackedTileLayouts.add(tl) }
                val widthSpec = param.args?.getOrNull(0) as? Int ?: 0
                val totalWidth = View.MeasureSpec.getSize(widthSpec)
                syncTileLayoutFields(tl, totalWidth, getConfig())
            }
        })

        // 仅在横屏且开启纯图标模式时水平居中为 1:1 宽度，绝不修改竖屏的 top/bottom
        hookDeclaredMethodSafe(tileLayoutClass, "onLayout", object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                val tl = param.thisObject as? ViewGroup ?: return
                val cfg = getConfig()
                if (!cfg.hideLabels) return
                val ctx = tl.context
                if (ctx.resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE) return

                val targetSize = getIntFieldSafe(tl, "mCellHeight") ?: dp(ctx, cfg.tileSizeDp.toFloat())
                if (targetSize <= 0) return

                for (i in 0 until tl.childCount) {
                    val child = tl.getChildAt(i) ?: continue
                    if (child.visibility == View.GONE) continue
                    val clsName = child.javaClass.name
                    if (!clsName.contains("QSTileView") || clsName.contains("CustomizeTileView")) continue

                    if (child.width > targetSize) {
                        val cx = (child.left + child.right) / 2
                        val newLeft = cx - targetSize / 2
                        child.left = newLeft
                        child.right = newLeft + targetSize
                    }
                }
            }
        })
    }

    private fun syncTileLayoutFields(tl: ViewGroup, totalWidth: Int, cfg: PrefsContract.QsConfig) {
        val ctx = tl.context
        val marginH = dp(ctx, cfg.tileMarginHorizontalDp.toFloat())
        val marginV = dp(ctx, cfg.tileMarginVerticalDp.toFloat())

        setIntFieldSafe(tl, "mCellMarginHorizontal", marginH)
        setIntFieldSafe(tl, "mCellMarginVertical", marginV)

        var targetHeight = dp(ctx, cfg.tileSizeDp.toFloat())
        if (cfg.hideLabels &&
            ctx.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT &&
            totalWidth > 0
        ) {
            val columns = getIntFieldSafe(tl, "mColumns") ?: 4
            val sidePadding = getIntFieldSafe(tl, "mSidePadding") ?: 0
            if (columns > 0) {
                val horizontalPadding = maxOf(tl.paddingLeft + tl.paddingRight, sidePadding * 2)
                val calcCellWidth = (totalWidth - horizontalPadding - marginH * (columns - 1)) / columns
                if (calcCellWidth in dp(ctx, 40f)..dp(ctx, 96f)) {
                    targetHeight = calcCellWidth
                }
            }
        }

        setIntFieldSafe(tl, "mCellHeight", targetHeight)
        setIntFieldSafe(tl, "mMaxCellHeight", targetHeight)
        setIntFieldSafe(tl, "mResourceCellHeight", targetHeight)
        setIntFieldSafe(tl, "mEstimatedCellHeight", targetHeight)
    }

    private fun applyCircleIconStyle(tileView: LinearLayout, cfg: PrefsContract.QsConfig) {
        val ctx = tileView.context

        // 编辑界面（CustomizeTileView）始终保留完整文字与 90dp 高度
        if (tileView.javaClass.name.contains("CustomizeTileView")) {
            val editH = dp(ctx, PrefsContract.EDIT_TILE_HEIGHT_DP)
            if (tileView.minimumHeight != editH) tileView.minimumHeight = editH
            enforceCornerRadius(tileView.background, dpF(ctx, 16f))
            return
        }

        if (!originalPaddingMap.containsKey(tileView)) {
            originalPaddingMap[tileView] = intArrayOf(
                tileView.paddingLeft,
                tileView.paddingTop,
                tileView.paddingRight,
                tileView.paddingBottom
            )
        }

        if (cfg.hideLabels) {
            if (tileView.minimumHeight != 0) tileView.minimumHeight = 0
            if (tileView.gravity != Gravity.CENTER) tileView.gravity = Gravity.CENTER
            if (tileView.paddingLeft != 0 || tileView.paddingTop != 0 ||
                tileView.paddingRight != 0 || tileView.paddingBottom != 0
            ) {
                tileView.setPadding(0, 0, 0, 0)
            }

            val iconView = runCatching {
                XposedHelpers.getObjectField(tileView, "icon") as? View
            }.getOrNull() ?: findIconViewFallback(tileView)

            if (iconView != null) {
                val hiddenSet = hiddenChildrenMap.getOrPut(tileView) {
                    Collections.newSetFromMap(WeakHashMap())
                }
                for (i in 0 until tileView.childCount) {
                    val child = tileView.getChildAt(i) ?: continue
                    if (child === iconView || (child is ViewGroup && containsView(child, iconView))) {
                        if (child.visibility != View.VISIBLE) child.visibility = View.VISIBLE
                        zeroMarginsAndCenter(child)
                        if (child is ViewGroup && child !== iconView) {
                            if (child.paddingLeft != 0 || child.paddingTop != 0 ||
                                child.paddingRight != 0 || child.paddingBottom != 0
                            ) {
                                child.setPadding(0, 0, 0, 0)
                            }
                            for (j in 0 until child.childCount) {
                                val sub = child.getChildAt(j) ?: continue
                                if (sub !== iconView && !(sub is ViewGroup && containsView(sub, iconView))) {
                                    if (sub.visibility != View.GONE) {
                                        sub.visibility = View.GONE
                                        hiddenSet.add(sub)
                                    }
                                }
                            }
                        }
                    } else {
                        if (child.visibility != View.GONE) {
                            child.visibility = View.GONE
                            hiddenSet.add(child)
                        }
                    }
                }
                zeroMarginsAndCenter(iconView)
            }
        } else {
            // 保留文字模式：恢复被隐藏的子视图与原内边距
            originalPaddingMap[tileView]?.let { orig ->
                if (tileView.paddingLeft != orig[0] || tileView.paddingTop != orig[1] ||
                    tileView.paddingRight != orig[2] || tileView.paddingBottom != orig[3]
                ) {
                    tileView.setPadding(orig[0], orig[1], orig[2], orig[3])
                }
            }
            hiddenChildrenMap.remove(tileView)?.forEach { hiddenView ->
                if (hiddenView.visibility == View.GONE) {
                    hiddenView.visibility = View.VISIBLE
                }
            }
        }

        val radiusPx = dpF(ctx, cfg.tileCornerRadiusDp.toFloat())
        enforceCornerRadius(tileView.background, radiusPx)
        val drawableFields = arrayOf(
            "colorBackgroundDrawable",
            "backgroundDrawable",
            "backgroundBaseDrawable",
            "backgroundOverlayDrawable"
        )
        for (field in drawableFields) {
            runCatching {
                val d = XposedHelpers.getObjectField(tileView, field) as? Drawable
                enforceCornerRadius(d, radiusPx)
            }
        }
    }

    private fun findIconViewFallback(parent: ViewGroup): View? {
        for (i in 0 until parent.childCount) {
            val child = parent.getChildAt(i) ?: continue
            if (child.javaClass.name.contains("IconView", ignoreCase = true)) {
                return child
            }
            if (child is ViewGroup) {
                val found = findIconViewFallback(child)
                if (found != null) return found
            }
        }
        return null
    }

    private fun containsView(parent: ViewGroup, target: View): Boolean {
        var p: ViewParent? = target.parent
        while (p != null) {
            if (p === parent) return true
            p = p.parent
        }
        return false
    }

    private fun zeroMarginsAndCenter(view: View) {
        val lp = view.layoutParams ?: return
        var changed = false
        if (lp is ViewGroup.MarginLayoutParams) {
            if (lp.leftMargin != 0 || lp.topMargin != 0 || lp.rightMargin != 0 || lp.bottomMargin != 0) {
                lp.setMargins(0, 0, 0, 0)
                changed = true
            }
            if (lp.marginStart != 0) {
                lp.marginStart = 0
                changed = true
            }
            if (lp.marginEnd != 0) {
                lp.marginEnd = 0
                changed = true
            }
        }
        if (lp is LinearLayout.LayoutParams && lp.gravity != Gravity.CENTER) {
            lp.gravity = Gravity.CENTER
            changed = true
        }
        if (changed) {
            view.layoutParams = lp
        }
    }

    private fun enforceCornerRadius(drawable: Drawable?, radiusPx: Float) {
        when (drawable) {
            is GradientDrawable -> drawable.cornerRadius = radiusPx
            is LayerDrawable -> {
                for (i in 0 until drawable.numberOfLayers) {
                    enforceCornerRadius(drawable.getDrawable(i), radiusPx)
                }
            }
            is DrawableWrapper -> enforceCornerRadius(drawable.drawable, radiusPx)
        }
    }

    private fun getIntFieldSafe(obj: Any, fieldName: String): Int? =
        runCatching { XposedHelpers.getIntField(obj, fieldName) }.getOrNull()

    private fun setIntFieldSafe(obj: Any, fieldName: String, value: Int) {
        runCatching { XposedHelpers.setIntField(obj, fieldName, value) }
    }

    private fun hookDeclaredMethodSafe(clazz: Class<*>, methodName: String, hook: XC_MethodHook) {
        val methods = runCatching { clazz.declaredMethods }.getOrElse { err ->
            XposedBridge.log("$TAG: declaredMethods failed on ${clazz.name}: $err")
            return
        }
        for (method in methods) {
            if (method.name != methodName) continue
            val mod = method.modifiers
            if (Modifier.isAbstract(mod) || Modifier.isNative(mod) || method.isBridge || method.isSynthetic) {
                continue
            }
            runCatching { XposedBridge.hookMethod(method, hook) }
                .onFailure { XposedBridge.log("$TAG: hook ${clazz.simpleName}.$methodName failed: $it") }
        }
    }

    private fun dpF(context: Context, dp: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, context.resources.displayMetrics)

    private fun dp(context: Context, dp: Float): Int =
        dpF(context, dp).roundToInt()
}
