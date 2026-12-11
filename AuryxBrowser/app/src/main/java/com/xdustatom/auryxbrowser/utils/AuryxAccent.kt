package com.xdustatom.auryxbrowser.utils

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.xdustatom.auryxbrowser.R

/**
 * Dreamer theme — single source of truth for theme mode and accent colour.
 *
 * Theme mode lives in "auryx_prefs" under "theme_mode":
 *  - "neon"   dark, neon green accent
 *  - "blue"   dark, ocean blue accent
 *  - "violet" dark, purple accent
 *  - "light"  light theme (ThemeOverlay.Light) with the chosen accent
 *  - "custom" dark, accent picked from the six swatches
 * The accent name lives under "theme_accent" (unchanged key, so existing
 * preferences keep working; retired gradient names map to solid colours).
 *
 * [applyTheme] must run before super.onCreate() in the activity.
 * [applyNightMode] keeps AppCompatDelegate in sync (light = MODE_NIGHT_NO,
 * everything else = MODE_NIGHT_YES) and is also called from Application.
 */
object AuryxAccent {

    data class AccentColor(
        /** Name stored in preferences (stable, never shown translated). */
        val name: String,
        val color: Int,
        val dark: Int,
        /** ThemeOverlay style applied by [applyTheme]. */
        val overlayRes: Int
    )

    val NEON_GREEN = AccentColor(
        "Neon Green", Color.parseColor("#00E65C"), Color.parseColor("#00B84A"),
        R.style.ThemeOverlay_Accent_NeonGreen
    )
    val OCEAN_BLUE = AccentColor(
        "Ocean Blue", Color.parseColor("#33B5FF"), Color.parseColor("#1E8FD6"),
        R.style.ThemeOverlay_Accent_OceanBlue
    )
    val SUNSET_ORANGE = AccentColor(
        "Sunset Orange", Color.parseColor("#FF7A1A"), Color.parseColor("#D95F00"),
        R.style.ThemeOverlay_Accent_SunsetOrange
    )
    val PURPLE = AccentColor(
        "Purple", Color.parseColor("#A855F7"), Color.parseColor("#7E22CE"),
        R.style.ThemeOverlay_Accent_Purple
    )
    val PINK = AccentColor(
        "Pink", Color.parseColor("#FF4D8D"), Color.parseColor("#DB2777"),
        R.style.ThemeOverlay_Accent_Pink
    )
    val CYAN = AccentColor(
        "Cyan", Color.parseColor("#22D3EE"), Color.parseColor("#0891B2"),
        R.style.ThemeOverlay_Accent_Cyan
    )

    /** The six colours offered in the theme screen, in display order. */
    val ALL: List<AccentColor> = listOf(
        NEON_GREEN, OCEAN_BLUE, SUNSET_ORANGE, PURPLE, PINK, CYAN
    )

    val DEFAULT: AccentColor = NEON_GREEN

    const val MODE_NEON = "neon"
    const val MODE_BLUE = "blue"
    const val MODE_VIOLET = "violet"
    const val MODE_LIGHT = "light"
    const val MODE_CUSTOM = "custom"

    private const val PREFS_NAME = "auryx_prefs"
    private const val KEY_THEME_ACCENT = "theme_accent"
    const val KEY_THEME_MODE = "theme_mode"

    fun accentFor(name: String?): AccentColor = when (name) {
        NEON_GREEN.name -> NEON_GREEN
        OCEAN_BLUE.name -> OCEAN_BLUE
        SUNSET_ORANGE.name -> SUNSET_ORANGE
        PURPLE.name -> PURPLE
        PINK.name -> PINK
        CYAN.name -> CYAN
        "Gradient Aurora" -> CYAN
        "Gradient Magma" -> SUNSET_ORANGE
        else -> DEFAULT
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun current(context: Context): AccentColor =
        accentFor(prefs(context).getString(KEY_THEME_ACCENT, DEFAULT.name))

    fun currentColor(context: Context): Int =
        if (AuryxChristmas.isEnabled(context)) CHRISTMAS_RED else current(context).color

    /** Saved theme mode; derived from the accent for pre-Dreamer installs. */
    fun themeMode(context: Context): String {
        val saved = prefs(context).getString(KEY_THEME_MODE, null)
        if (saved != null) return saved
        return when (current(context).name) {
            NEON_GREEN.name -> MODE_NEON
            OCEAN_BLUE.name -> MODE_BLUE
            PURPLE.name -> MODE_VIOLET
            else -> MODE_CUSTOM
        }
    }

    fun isLight(context: Context): Boolean =
        themeMode(context) == MODE_LIGHT && !AuryxChristmas.isEnabled(context)

    /** Human label for the settings row. */
    fun themeModeLabel(context: Context): String = when {
        AuryxChristmas.isEnabled(context) -> "Natale"
        themeMode(context) == MODE_NEON -> "Scuro (Neon Green)"
        themeMode(context) == MODE_BLUE -> "Scuro Blu"
        themeMode(context) == MODE_VIOLET -> "Scuro Viola"
        themeMode(context) == MODE_LIGHT -> "Chiaro"
        else -> "Personalizzato"
    }

    /** Persist mode + accent together (theme screen "Applica"). */
    fun saveTheme(context: Context, mode: String, accent: AccentColor) {
        prefs(context).edit()
            .putString(KEY_THEME_MODE, mode)
            .putString(KEY_THEME_ACCENT, accent.name)
            .apply()
    }

    /** Accent implied by a preset mode, or null for light/custom. */
    fun accentForMode(mode: String): AccentColor? = when (mode) {
        MODE_NEON -> NEON_GREEN
        MODE_BLUE -> OCEAN_BLUE
        MODE_VIOLET -> PURPLE
        else -> null
    }

    val CHRISTMAS_RED: Int = Color.parseColor("#E5484D")
    val CHRISTMAS_GOLD: Int = Color.parseColor("#D4AF37")

    /** Keep AppCompatDelegate night mode in sync with the saved theme. */
    fun applyNightMode(context: Context) {
        runCatching {
            val desired = if (isLight(context)) {
                AppCompatDelegate.MODE_NIGHT_NO
            } else {
                AppCompatDelegate.MODE_NIGHT_YES
            }
            if (AppCompatDelegate.getDefaultNightMode() != desired) {
                AppCompatDelegate.setDefaultNightMode(desired)
            }
        }
    }

    /**
     * Apply the saved theme as an overlay. Christmas wins over everything
     * (without overwriting the saved choice). Light mode applies
     * ThemeOverlay.Light first, then the accent overlay on top so
     * colorPrimary still follows the picked accent.
     */
    fun applyTheme(activity: Activity) {
        runCatching {
            applyNightMode(activity)
            // Base theme first, then overlays on top: the overlay
            // styles only carry colour items, not a full theme.
            activity.setTheme(R.style.Theme_AuryxBrowser)
            when {
                AuryxChristmas.isEnabled(activity) ->
                    activity.theme.applyStyle(R.style.ThemeOverlay_Christmas, true)
                themeMode(activity) == MODE_LIGHT -> {
                    activity.theme.applyStyle(current(activity).overlayRes, true)
                    activity.theme.applyStyle(R.style.ThemeOverlay_Light, true)
                }
                else -> activity.theme.applyStyle(current(activity).overlayRes, true)
            }
        }
    }

    fun withAlpha(color: Int, alpha: Int): Int = Color.argb(
        alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color)
    )

    fun darker(color: Int, factor: Float = 0.75f): Int = Color.rgb(
        (Color.red(color) * factor).toInt(),
        (Color.green(color) * factor).toInt(),
        (Color.blue(color) * factor).toInt()
    )

    /**
     * Tint chrome elements whose colour is set in code. The bottom-nav
     * background is left to the layout (pill design / light theme).
     */
    fun applyAccent(
        activity: Activity,
        progressBar: android.widget.ProgressBar?,
        tabsCount: android.widget.TextView?,
        bottomNav: BottomNavigationView?,
        accentTarget: android.view.View? = null
    ) {
        val color = currentColor(activity)
        try {
            progressBar?.progressTintList = ColorStateList.valueOf(color)
            tabsCount?.backgroundTintList = ColorStateList.valueOf(color)
            if (bottomNav != null) {
                val itemColors = ColorStateList(
                    arrayOf(
                        intArrayOf(android.R.attr.state_checked),
                        intArrayOf()
                    ),
                    intArrayOf(
                        color,
                        ContextCompat.getColor(activity, R.color.text_hint)
                    )
                )
                bottomNav.itemIconTintList = itemColors
                bottomNav.itemTextColor = itemColors
            }
            accentTarget?.backgroundTintList = ColorStateList.valueOf(color)
        } catch (_: Exception) {
            // The accent must never break the UI.
        }
    }

    /** Filled circle for one colour swatch, white ring when selected. */
    fun swatchBackground(accent: AccentColor, selected: Boolean): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(accent.color)
            if (selected) setStroke(4, Color.WHITE) else setStroke(2, Color.TRANSPARENT)
        }
}
