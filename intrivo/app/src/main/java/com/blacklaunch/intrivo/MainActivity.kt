package com.blacklaunch.intrivo

import android.content.Context
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import com.blacklaunch.intrivo.settings.AppSettings
import com.blacklaunch.intrivo.ui.AppRoot
import com.blacklaunch.intrivo.ui.AppStyle
import com.blacklaunch.intrivo.ui.FrameRate
import com.blacklaunch.intrivo.ui.Haptics
import com.blacklaunch.intrivo.ui.LocalHaptics
import com.blacklaunch.intrivo.ui.SheetTheme
import com.blacklaunch.intrivo.ui.StatusBar
import com.blacklaunch.intrivo.ui.theme.Oled
import com.blacklaunch.intrivo.ui.theme.Palettes
import com.blacklaunch.intrivo.ui.theme.QrTheme

private const val MAX_FONT_SCALE = 1.15f

class MainActivity : ComponentActivity() {
    private val dvm: DeliveryViewModel by viewModels()

    /** Вибрана в Налаштуваннях мова — для всієї програми (типово — як у телефоні). */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        AppSettings.languageOverride(newBase)?.let { applyOverrideConfiguration(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val settings = AppSettings(this)
        AppStyle.mode = settings.themeMode
        StatusBar.hidden = settings.hideStatusBar
        com.blacklaunch.intrivo.ui.Helper.on = settings.helper
        // Чи система справді розмиває тло під вікнами (на частині прошивок і в режимі економії — ні): від цього залежить,
        // скляне вікно чи суцільне (Oled.dialogFrost).
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            com.blacklaunch.intrivo.ui.theme.Oled.crossWindowBlur = windowManager.isCrossWindowBlurEnabled
            windowManager.addCrossWindowBlurEnabledListener(mainExecutor) { com.blacklaunch.intrivo.ui.theme.Oled.crossWindowBlur = it }
        }
        enableEdgeToEdge(
            // Прозорі: під ними — тло теми (і світлої); колір значків задає StatusBar за темою.
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        // Плавний старт — на високій частоті; далі — лише поки щось рухається.
        FrameRate.boost(window)
        setContent {
            // Палітра — за темою (чотири теми, як в EdgeGlyph); зміна лише перемальовує, екран лишається той самий.
            val palette = Palettes.of(AppStyle.mode)
            if (Oled.palette != palette) Oled.palette = palette
            LaunchedEffect(palette.light) { StatusBar.apply(window) }
            QrTheme {
                SheetTheme {
                    val view = LocalView.current
                    // Рядок стану — за Налаштуваннями (з'являється свайпом від верхнього краю).
                    LaunchedEffect(StatusBar.hidden) { StatusBar.apply(window) }
                    // Дуже великий шрифт у системі ламав би рівні ряди кнопок — обмежуємо масштаб.
                    val density = LocalDensity.current
                    val capped = Density(density.density, density.fontScale.coerceAtMost(MAX_FONT_SCALE))
                    CompositionLocalProvider(LocalHaptics provides Haptics(view, enabled = true), LocalDensity provides capped) {
                        AppRoot(dvm, onLanguageChanged = { recreate() })
                    }
                }
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // Повернулись (зі шторки, з іншої програми) — рядок стану знову як задано.
        if (hasFocus) StatusBar.apply(window)
    }

    /** Клавіші гучності на екрані кодів — наступна / попередня палета. */
    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent): Boolean {
        val up = when (keyCode) {
            android.view.KeyEvent.KEYCODE_VOLUME_UP -> true
            android.view.KeyEvent.KEYCODE_VOLUME_DOWN -> false
            else -> return super.onKeyDown(keyCode, event)
        }
        val handler = com.blacklaunch.intrivo.ui.VolumeKeys.handler ?: return super.onKeyDown(keyCode, event)
        // Притримана клавіша повторюється сама — рахуємо лише перше натискання (з 0.9.9.7: гортало кілька кодів).
        if (event.repeatCount > 0) return true
        return handler(up) || super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: android.view.KeyEvent): Boolean {
        // Відпускання теж забираємо, інакше система показала б повзунок гучності.
        if ((keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP || keyCode == android.view.KeyEvent.KEYCODE_VOLUME_DOWN) && com.blacklaunch.intrivo.ui.VolumeKeys.handler != null) return true
        return super.onKeyUp(keyCode, event)
    }

    /** Дотик — висока частота екрана на час руху (у спокої програма її не тримає). */
    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        FrameRate.boost(window)
        return super.dispatchTouchEvent(ev)
    }
}
