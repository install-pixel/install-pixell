package com.blacklaunch.intrivo.settings

import android.content.Context
import android.content.res.Configuration
import com.blacklaunch.intrivo.ui.ThemeMode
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

    /** Код версії, для якої вже показано «Що нового» (з 0.9.9.8). */
    var newsSeen: Long
        get() = prefs.getLong("news_seen", 0L)
        set(value) = prefs.edit().putLong("news_seen", value).apply()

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

    /** Стрілка вниз для термінала: false — «ESC [ B» (спосіб 1), true — «ESC O B» (спосіб 2). */
    var arrowO: Boolean
        get() = prefs.getBoolean(KEY_ARROW_O, false)
        set(value) = prefs.edit().putBoolean(KEY_ARROW_O, value).apply()

    /** Enter у кінці форми (термінал сам збереже палету). Типово — ні: Enter тисне людина. */
    /** Яким символом натискати Enter у кодах (Terminal.ENTER_*). */
    var enterMode: Int
        get() = prefs.getInt(KEY_ENTER, com.blacklaunch.intrivo.codes.Terminal.ENTER_CR)
        set(value) = prefs.edit().putInt(KEY_ENTER, value).apply()

    /** Підказки помічниці «що далі» (HELPER.md). */
    var helper: Boolean
        get() = prefs.getBoolean(KEY_HELPER, true)
        set(value) = prefs.edit().putBoolean(KEY_HELPER, value).apply()

    var endEnter: Boolean
        get() = prefs.getBoolean(KEY_END_ENTER, false)
        set(value) = prefs.edit().putBoolean(KEY_END_ENTER, value).apply()

    /** Яскравість на максимум, поки на екрані коди. Типово — так. */
    var brightCodes: Boolean
        get() = prefs.getBoolean(KEY_BRIGHT, true)
        set(value) = prefs.edit().putBoolean(KEY_BRIGHT, value).apply()

    /** Код «2112» першим кроком перед PA. */
    var login: Boolean
        get() = prefs.getBoolean(KEY_LOGIN, false)
        set(value) = prefs.edit().putBoolean(KEY_LOGIN, value).apply()

    /** Код входу — лише на першому прийомі доставки (false) чи на кожному SKU (true) (з 0.9.7). */
    var loginAlways: Boolean
        get() = prefs.getBoolean(KEY_LOGIN_ALWAYS, false)
        set(value) = prefs.edit().putBoolean(KEY_LOGIN_ALWAYS, value).apply()

    /** Сам код входу (типово «2112»; з 0.9.7 можна змінити). */
    var loginCode: String
        get() = prefs.getString(KEY_LOGIN_CODE, null)?.takeIf { it.isNotBlank() } ?: com.blacklaunch.intrivo.codes.Terminal.LOGIN
        set(value) = prefs.edit().putString(KEY_LOGIN_CODE, value.trim()).apply()

    /** Через скільки днів видаляти фото закритих доставок (числа лишаються). */
    var photoDays: Int
        get() = prefs.getInt(KEY_PHOTO_DAYS, 30)
        set(value) = prefs.edit().putInt(KEY_PHOTO_DAYS, value).apply()

    companion object {
        private const val KEY_ARROW_O = "arrow_o"
        private const val KEY_END_ENTER = "end_enter"
        private const val KEY_ENTER = "enter_mode"
        private const val KEY_HELPER = "helper"
        private const val KEY_LOGIN = "login_2112"
        private const val KEY_LOGIN_ALWAYS = "login_always"
        private const val KEY_LOGIN_CODE = "login_code"
        private const val KEY_BRIGHT = "bright_codes"
        private const val KEY_PHOTO_DAYS = "photo_days"
        val PHOTO_CHOICES = listOf(7, 30, 90)
        private const val KEY_LANG = "language"
        private const val KEY_THEME = "theme"
        private const val KEY_HIDE_STATUS = "hide_status"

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
