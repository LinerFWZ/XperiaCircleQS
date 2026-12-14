package io.github.linerfwz.xperiaqs

import android.content.Intent
import android.content.SharedPreferences

object PrefsContract {
    const val MODULE_PKG = "io.github.linerfwz.xperiaqs"
    const val SYSTEMUI_PKG = "com.android.systemui"
    const val PREFS_NAME = "xperia_qs_prefs"
    const val ACTION_UPDATE_PREFS = "io.github.linerfwz.xperiaqs.ACTION_UPDATE_PREFS"

    const val KEY_HIDE_LABELS = "hide_labels"
    const val KEY_TILE_CORNER_RADIUS = "tile_corner_radius"
    const val KEY_TILE_SIZE = "tile_size"
    const val KEY_TILE_MARGIN_H = "tile_margin_horizontal"
    const val KEY_TILE_MARGIN_V = "tile_margin_vertical"
    const val KEY_BRIGHTNESS_TOP = "brightness_margin_top"
    const val KEY_BRIGHTNESS_BOTTOM = "brightness_margin_bottom"

    const val DEFAULT_HIDE_LABELS = true
    const val DEFAULT_TILE_CORNER_RADIUS = 48
    const val DEFAULT_TILE_SIZE = 68
    const val DEFAULT_TILE_MARGIN_H = 22
    const val DEFAULT_TILE_MARGIN_V = 18
    const val DEFAULT_BRIGHTNESS_TOP = 12
    const val DEFAULT_BRIGHTNESS_BOTTOM = 24
    const val EDIT_TILE_HEIGHT_DP = 90f

    data class QsConfig(
        val hideLabels: Boolean = DEFAULT_HIDE_LABELS,
        val tileCornerRadiusDp: Int = DEFAULT_TILE_CORNER_RADIUS,
        val tileSizeDp: Int = DEFAULT_TILE_SIZE,
        val tileMarginHorizontalDp: Int = DEFAULT_TILE_MARGIN_H,
        val tileMarginVerticalDp: Int = DEFAULT_TILE_MARGIN_V,
        val brightnessMarginTopDp: Int = DEFAULT_BRIGHTNESS_TOP,
        val brightnessMarginBottomDp: Int = DEFAULT_BRIGHTNESS_BOTTOM
    ) {
        fun writeTo(editor: SharedPreferences.Editor) {
            editor
                .putBoolean(KEY_HIDE_LABELS, hideLabels)
                .putInt(KEY_TILE_CORNER_RADIUS, tileCornerRadiusDp)
                .putInt(KEY_TILE_SIZE, tileSizeDp)
                .putInt(KEY_TILE_MARGIN_H, tileMarginHorizontalDp)
                .putInt(KEY_TILE_MARGIN_V, tileMarginVerticalDp)
                .putInt(KEY_BRIGHTNESS_TOP, brightnessMarginTopDp)
                .putInt(KEY_BRIGHTNESS_BOTTOM, brightnessMarginBottomDp)
        }

        fun toBroadcastIntent(): Intent = Intent(ACTION_UPDATE_PREFS).apply {
            setPackage(SYSTEMUI_PKG)
            putExtra(KEY_HIDE_LABELS, hideLabels)
            putExtra(KEY_TILE_CORNER_RADIUS, tileCornerRadiusDp)
            putExtra(KEY_TILE_SIZE, tileSizeDp)
            putExtra(KEY_TILE_MARGIN_H, tileMarginHorizontalDp)
            putExtra(KEY_TILE_MARGIN_V, tileMarginVerticalDp)
            putExtra(KEY_BRIGHTNESS_TOP, brightnessMarginTopDp)
            putExtra(KEY_BRIGHTNESS_BOTTOM, brightnessMarginBottomDp)
        }

        companion object {
            fun fromPrefs(prefs: SharedPreferences): QsConfig = QsConfig(
                hideLabels = prefs.getBoolean(KEY_HIDE_LABELS, DEFAULT_HIDE_LABELS),
                tileCornerRadiusDp = prefs.getInt(KEY_TILE_CORNER_RADIUS, DEFAULT_TILE_CORNER_RADIUS),
                tileSizeDp = prefs.getInt(KEY_TILE_SIZE, DEFAULT_TILE_SIZE),
                tileMarginHorizontalDp = prefs.getInt(KEY_TILE_MARGIN_H, DEFAULT_TILE_MARGIN_H),
                tileMarginVerticalDp = prefs.getInt(KEY_TILE_MARGIN_V, DEFAULT_TILE_MARGIN_V),
                brightnessMarginTopDp = prefs.getInt(KEY_BRIGHTNESS_TOP, DEFAULT_BRIGHTNESS_TOP),
                brightnessMarginBottomDp = prefs.getInt(KEY_BRIGHTNESS_BOTTOM, DEFAULT_BRIGHTNESS_BOTTOM)
            )

            fun fromIntent(intent: Intent, fallback: QsConfig): QsConfig = QsConfig(
                hideLabels = intent.getBooleanExtra(KEY_HIDE_LABELS, fallback.hideLabels),
                tileCornerRadiusDp = intent.getIntExtra(KEY_TILE_CORNER_RADIUS, fallback.tileCornerRadiusDp),
                tileSizeDp = intent.getIntExtra(KEY_TILE_SIZE, fallback.tileSizeDp),
                tileMarginHorizontalDp = intent.getIntExtra(KEY_TILE_MARGIN_H, fallback.tileMarginHorizontalDp),
                tileMarginVerticalDp = intent.getIntExtra(KEY_TILE_MARGIN_V, fallback.tileMarginVerticalDp),
                brightnessMarginTopDp = intent.getIntExtra(KEY_BRIGHTNESS_TOP, fallback.brightnessMarginTopDp),
                brightnessMarginBottomDp = intent.getIntExtra(KEY_BRIGHTNESS_BOTTOM, fallback.brightnessMarginBottomDp)
            )
        }
    }
}
