package com.blacklaunch.qrcodes.settings

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/** Мова інтерфейсу: як у телефоні або одна з трьох (правило для всіх наших програм). */
enum class AppLanguage(val tag: String?) {
    System(null),
    Ukrainian("uk"),
    Polish("pl"),
    English("en"),
}

/**
 * Налаштування програми: мова й стиль. Мова «як у телефоні»: українська → українська, польська → польська,
 * будь-яка інша → англійська (це роблять самі ресурси values / values-uk / values-pl).
 */
class AppSettings(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var language: AppLanguage
        get() = AppLanguage.entries.firstOrNull { it.name == prefs.getString(KEY_LANG, null) } ?: AppLanguage.System
        set(value) = prefs.edit().putString(KEY_LANG, value.name).apply()

    /** true — «Скло» (Black Glass), false — «Аркуш» (від руки). */
    var glass: Boolean
        // Типово — Black Glass (на новому телефоні); вибір у Налаштуваннях запам'ятовується.
        get() = prefs.getBoolean(KEY_GLASS, true)
        set(value) = prefs.edit().putBoolean(KEY_GLASS, value).apply()

    /** Світлий тон стилю (молочне скло / пергамент); типово — темний. */
    var light: Boolean
        get() = prefs.getBoolean(KEY_LIGHT, false)
        set(value) = prefs.edit().putBoolean(KEY_LIGHT, value).apply()

    /**
     * Тема (одна з шести). Ще не вибирали — за телефоном: темна тема телефону — Midnight, світла — Northern;
     * хто вибирав стиль у старій версії — його вибір зберігається.
     */
    var themeMode: com.blacklaunch.qrcodes.ui.ThemeMode
        get() = rawThemeMode()
        set(value) = prefs.edit().putString(KEY_THEME, value.name).apply()

    private fun rawThemeMode(): com.blacklaunch.qrcodes.ui.ThemeMode {
            prefs.getString(KEY_THEME, null)?.let { name ->
                com.blacklaunch.qrcodes.ui.ThemeMode.entries.firstOrNull { it.name == name }?.let { return it }
                // Аркушні теми прибрано: хто їх вибирав — отримує скло того ж тону.
                if (name == "GRAPHITE") return com.blacklaunch.qrcodes.ui.ThemeMode.MIDNIGHT
                if (name == "PARCHMENT") return com.blacklaunch.qrcodes.ui.ThemeMode.NORTHERN
            }
            if (prefs.contains(KEY_GLASS)) {
                val g = prefs.getBoolean(KEY_GLASS, true)
                val l = prefs.getBoolean(KEY_LIGHT, false)
                return when {
                    g && l -> com.blacklaunch.qrcodes.ui.ThemeMode.NORTHERN
                    g -> com.blacklaunch.qrcodes.ui.ThemeMode.MIDNIGHT
                    l -> com.blacklaunch.qrcodes.ui.ThemeMode.NORTHERN
                    else -> com.blacklaunch.qrcodes.ui.ThemeMode.MIDNIGHT
                }
            }
            val night = (appContext.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            return if (night) com.blacklaunch.qrcodes.ui.ThemeMode.MIDNIGHT else com.blacklaunch.qrcodes.ui.ThemeMode.NORTHERN
    }

    /** Останній вибір на «Створити»: QR чи штрихкод — так і відкривається наступного разу. */
    var lastFormat: com.blacklaunch.qrcodes.qr.CodeKind
        get() = com.blacklaunch.qrcodes.qr.CodeKind.of(prefs.getString(KEY_FORMAT, null))
        set(value) = prefs.edit().putString(KEY_FORMAT, value.storage).apply()

    /**
     * Код для сканування (на весь екран чи у формі): яскравість на максимум (решта екрана тоді приглушена — світиться
     * код). Одне налаштування на всю програму: вимкнув в одному місці — вимкнено скрізь.
     */
    /** Ховати рядок стану (годинник, мережа, батарея) — лише свайпом згори, як у лаунчері. Типово — видно (хто хоче, той сховає). */
    var hideStatusBar: Boolean
        get() = prefs.getBoolean(KEY_HIDE_STATUS, false)
        set(value) = prefs.edit().putBoolean(KEY_HIDE_STATUS, value).apply()

    /** Підказки помічниці (під кодом — що робити далі) і знайомство. Типово — увімкнено. */
    var helper: Boolean
        get() = prefs.getBoolean(KEY_HELPER, true)
        set(value) = prefs.edit().putBoolean(KEY_HELPER, value).apply()

    /** Знайомство «Як це працює» вже показано (один раз). */
    var tourShown: Boolean
        get() = prefs.getBoolean(KEY_TOUR, false)
        set(value) = prefs.edit().putBoolean(KEY_TOUR, value).apply()

    var qrBright: Boolean
        get() = prefs.getBoolean(KEY_FORM_BRIGHT, true)
        set(value) = prefs.edit().putBoolean(KEY_FORM_BRIGHT, value).apply()

    companion object {
        /** Ще більший шрифт ламав би рівні ряди кнопок і панелі сталої висоти. */
        const val MAX_FONT_SCALE = 1.5f

        private const val KEY_FORM_BRIGHT = "form_bright"
        private const val KEY_HIDE_STATUS = "hide_status"
        private const val KEY_HELPER = "helper"
        private const val KEY_TOUR = "tour_shown"
        private const val KEY_LIGHT = "light"
        private const val KEY_THEME = "theme"
        private const val KEY_FORMAT = "format"
        private const val KEY_LANG = "language"
        private const val KEY_GLASS = "glass"

        /** Контекст із вибраною мовою (для Activity.attachBaseContext). «Як у телефоні» — без змін. */
        /**
         * Мова, вибрана вручну, — як «перекриття» налаштувань активності (null — як у телефоні). Саму основу контексту не
         * підміняємо: інакше системні служби (друк) бачать не активність і відмовляють («друкувати можна лише з
         * активності»), і програма вилітає.
         */
        fun languageOverride(base: Context): Configuration? {
            val tag = AppSettings(base).language.tag
            // Дуже великий шрифт системи обмежуємо тут — тоді межа однакова і на екранах, і у вікнах (вони мають свою
            // щільність і раніше росли вдвічі).
            val scale = base.resources.configuration.fontScale.takeIf { it > MAX_FONT_SCALE }?.let { MAX_FONT_SCALE }
            if (tag == null) {
                // «Як у телефоні»: повертаємо системну мову (на випадок, якщо до цього була вибрана інша).
                Locale.setDefault(base.resources.configuration.locales[0])
                return scale?.let { Configuration().apply { fontScale = it } }
            }
            val locale = Locale.forLanguageTag(tag)
            Locale.setDefault(locale)
            return Configuration().apply {
                setLocale(locale)
                if (scale != null) fontScale = scale
            }
        }
    }
}
