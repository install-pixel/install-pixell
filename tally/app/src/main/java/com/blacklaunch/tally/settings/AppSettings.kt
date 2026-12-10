package com.blacklaunch.tally.settings

import android.content.Context
import android.content.res.Configuration
import com.blacklaunch.tally.ui.ThemeMode
import java.util.Locale

/** Мова інтерфейсу: як у телефоні або одна з трьох (правило для всіх наших програм). */
enum class AppLanguage(val tag: String?) {
    System(null),
    Ukrainian("uk"),
    Polish("pl"),
    English("en"),
}

/**
 * Налаштування програми: мова, тема, рядок стану, вібрація клавіш. Мова «як у телефоні»: українська → українська,
 * польська → польська, будь-яка інша → англійська (це роблять самі ресурси values / values-uk / values-pl).
 */
class AppSettings(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var language: AppLanguage
        get() = AppLanguage.entries.firstOrNull { it.name == prefs.getString(KEY_LANG, null) } ?: AppLanguage.System
        set(value) = prefs.edit().putString(KEY_LANG, value.name).apply()

    /** Тема — одна з чотирьох, як в EdgeGlyph. Перший запуск — за телефоном: темна → Midnight, світла → Northern. */
    var themeMode: ThemeMode
        get() {
            prefs.getString(KEY_THEME, null)?.let { name -> ThemeMode.entries.firstOrNull { it.name == name }?.let { return it } }
            val night = (appContext.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            return if (night) ThemeMode.MIDNIGHT else ThemeMode.NORTHERN
        }
        set(value) = prefs.edit().putString(KEY_THEME, value.name).apply()

    /** Ховати рядок стану (годинник, мережа, батарея) — лише свайпом згори. Перший запуск — не схований (THEMES.md 1). */
    var hideStatusBar: Boolean
        get() = prefs.getBoolean(KEY_HIDE_STATUS, false)
        set(value) = prefs.edit().putBoolean(KEY_HIDE_STATUS, value).apply()

    /** Вібрація на кожну клавішу калькулятора (кнопки меню вібрують завжди). Типово — так. */
    var keyHaptics: Boolean
        get() = prefs.getBoolean(KEY_KEY_HAPTICS, true)
        set(value) = prefs.edit().putBoolean(KEY_KEY_HAPTICS, value).apply()

    /** Складські функції (Палети, Доставка). Вимкнено — простий калькулятор, одна сторінка. Типово — так. */
    var warehouse: Boolean
        get() = prefs.getBoolean(KEY_WAREHOUSE, true)
        set(value) = prefs.edit().putBoolean(KEY_WAREHOUSE, value).apply()

    /** Ставка ПДВ, %; 0 — кнопок ПДВ немає. Типово 23 (Польща). */
    var vatRate: Int
        get() = prefs.getInt(KEY_VAT, 23)
        set(value) = prefs.edit().putInt(KEY_VAT, value).apply()

    /** Скільки днів пам'ятати закриті доставки. */
    var historyDays: Int
        get() = prefs.getInt(KEY_HISTORY_DAYS, 30)
        set(value) = prefs.edit().putInt(KEY_HISTORY_DAYS, value).apply()

    /** Через скільки днів видаляти фото закритих доставок (числа лишаються). */
    var photoDays: Int
        get() = prefs.getInt(KEY_PHOTO_DAYS, 30)
        set(value) = prefs.edit().putInt(KEY_PHOTO_DAYS, value).apply()

    companion object {
        private const val KEY_WAREHOUSE = "warehouse"
        private const val KEY_VAT = "vat_rate"
        private const val KEY_HISTORY_DAYS = "history_days"
        private const val KEY_PHOTO_DAYS = "photo_days"
        val HISTORY_CHOICES = listOf(30, 90, 365)
        val PHOTO_CHOICES = listOf(7, 30, 90)
        val VAT_CHOICES = listOf(23, 8, 5, 0)
        private const val KEY_LANG = "language"
        private const val KEY_THEME = "theme"
        private const val KEY_HIDE_STATUS = "hide_status"
        private const val KEY_KEY_HAPTICS = "key_haptics"

        /** Мова, вибрана вручну, — як «перекриття» налаштувань активності (null — як у телефоні). */
        fun languageOverride(base: Context): Configuration? {
            val tag = AppSettings(base).language.tag
            if (tag == null) {
                Locale.setDefault(base.resources.configuration.locales[0])
                return null
            }
            val locale = Locale.forLanguageTag(tag)
            Locale.setDefault(locale)
            return Configuration().apply { setLocale(locale) }
        }
    }
}
