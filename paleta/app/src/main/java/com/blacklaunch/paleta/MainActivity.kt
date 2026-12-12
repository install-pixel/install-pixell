package com.blacklaunch.paleta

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
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import com.blacklaunch.paleta.settings.AppSettings
import com.blacklaunch.paleta.ui.AppRoot
import com.blacklaunch.paleta.ui.AppStyle
import com.blacklaunch.paleta.ui.FrameRate
import com.blacklaunch.paleta.ui.Haptics
import com.blacklaunch.paleta.ui.LocalHaptics
import com.blacklaunch.paleta.ui.SheetTheme
import com.blacklaunch.paleta.ui.StatusBar
import com.blacklaunch.paleta.ui.theme.Oled
import com.blacklaunch.paleta.ui.theme.Palettes
import com.blacklaunch.paleta.ui.theme.QrTheme

private const val MAX_FONT_SCALE = 1.15f

class MainActivity : ComponentActivity() {
    private val vm: PaletaViewModel by viewModels()

    /** Файл картки INTAKE, відкритий з іншої програми (месенджер, файли) — іде в історію. */
    private var incoming by androidx.compose.runtime.mutableStateOf<android.net.Uri?>(null)

    /** Вибрана в Налаштуваннях мова — для всієї програми (типово — як у телефоні). */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        AppSettings.languageOverride(newBase)?.let { applyOverrideConfiguration(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val settings = AppSettings(this)
        AppStyle.mode = settings.themeMode
        StatusBar.hidden = settings.hideStatusBar
        com.blacklaunch.paleta.ui.FormSigner.name = settings.signer
        com.blacklaunch.paleta.ui.Helper.on = settings.helper
        com.blacklaunch.paleta.ui.Helper.tourShown = settings.tourShown
        com.blacklaunch.paleta.ui.Turn.joystick = settings.joystick
        enableEdgeToEdge(
            // Прозорі: під ними — тло теми (і світлої); колір значків задає StatusBar за темою.
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) incoming = cardUri(intent)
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
                    // Рядок стану — за Налаштуваннями (типово сховано; з'являється свайпом від верхнього краю).
                    LaunchedEffect(StatusBar.hidden) { StatusBar.apply(window) }
                    // Дуже великий шрифт у системі ламав би рівні ряди кнопок — обмежуємо масштаб.
                    val density = LocalDensity.current
                    val capped = Density(density.density, density.fontScale.coerceAtMost(MAX_FONT_SCALE))
                    CompositionLocalProvider(LocalHaptics provides Haptics(view, enabled = true), LocalDensity provides capped) {
                        AppRoot(vm, incoming = incoming, onIncomingConsumed = { incoming = null }, onLanguageChanged = { recreate() })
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

    /** Дотик — висока частота екрана на час руху (у спокої програма її не тримає). */
    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        FrameRate.boost(window)
        return super.dispatchTouchEvent(ev)
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        cardUri(intent)?.let { incoming = it }
    }

    private fun cardUri(intent: android.content.Intent?): android.net.Uri? = when (intent?.action) {
        android.content.Intent.ACTION_VIEW -> intent.data
        android.content.Intent.ACTION_SEND -> if (android.os.Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(android.content.Intent.EXTRA_STREAM, android.net.Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(android.content.Intent.EXTRA_STREAM)
        }
        else -> null
    }
}
