package com.blacklaunch.calories

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.blacklaunch.calories.data.Prefs
import com.blacklaunch.calories.ui.AppRoot
import com.blacklaunch.calories.ui.theme.CaloriesTheme
import java.util.Locale

class MainActivity : ComponentActivity() {

    override fun attachBaseContext(base: Context) {
        // Мова застосунку з налаштувань (uk / pl / en); порожньо — як у системі.
        val lang = Prefs.langOf(base)
        if (lang.isEmpty()) return super.attachBaseContext(base)
        val locale = Locale.forLanguageTag(lang)
        Locale.setDefault(locale)
        val cfg = Configuration(base.resources.configuration)
        cfg.setLocale(locale)
        super.attachBaseContext(base.createConfigurationContext(cfg))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        setContent {
            CaloriesTheme {
                AppRoot(onLanguageChanged = { recreate() })
            }
        }
    }
}
