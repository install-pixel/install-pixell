package com.blacklaunch.qrcodes

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import com.blacklaunch.qrcodes.ui.AppRoot
import com.blacklaunch.qrcodes.ui.Haptics
import com.blacklaunch.qrcodes.ui.LocalHaptics
import com.blacklaunch.qrcodes.ui.SheetTheme
import com.blacklaunch.qrcodes.ui.AppStyle
import com.blacklaunch.qrcodes.settings.AppSettings
import com.blacklaunch.qrcodes.ui.theme.QrTheme

class MainActivity : ComponentActivity() {
    private val vm: QrViewModel by viewModels()

    /** Текст, яким поділились («Поділитися» → QRaft). */
    private var shared by mutableStateOf<String?>(null)

    /** Файл Glyph, який відкрили чи яким поділились. */
    private var sharedFile by mutableStateOf<android.net.Uri?>(null)

    /** Картинки з QR, якими поділились із месенджера чи галереї. */
    private var sharedPictures by mutableStateOf<List<android.net.Uri>>(emptyList())

    /** Вибрана в Налаштуваннях мова — для всієї програми. */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        AppSettings.languageOverride(newBase)?.let { applyOverrideConfiguration(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        AppStyle.mode = AppSettings(this).themeMode
        com.blacklaunch.qrcodes.ui.StatusBar.hidden = AppSettings(this).hideStatusBar
        com.blacklaunch.qrcodes.ui.QrBrightness.init(AppSettings(this))
        enableEdgeToEdge(
            // Прозорі: під ними — тло теми (і світлої); колір значків задає StatusBar за темою.
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        // Плавний старт (поява першого екрана) — на високій частоті; далі — лише поки щось рухається.
        com.blacklaunch.qrcodes.ui.FrameRate.boost(window)
        if (savedInstanceState == null) {
            // Повернулись зі списку недавніх — це той самий старий намір, файл уже показували.
            if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) {
                shared = sharedText(intent)
                sharedFile = sharedFile(intent)
                sharedPictures = sharedPictures(intent)
            }
        }
        // Які коди «натискають Enter» після тексту — до першого кадру, щоб коди одразу малювались правильно.
        com.blacklaunch.qrcodes.ui.EnterAfter.load(this)
        com.blacklaunch.qrcodes.ui.EnterWay.load(this)
        com.blacklaunch.qrcodes.settings.AppSettings(this).let {
            com.blacklaunch.qrcodes.ui.Helper.on = it.helper
            com.blacklaunch.qrcodes.ui.Helper.tourShown = it.tourShown
        }
        setContent {
            // Палітра — за стилем і тоном (чотири теми); зміна лише перемальовує, екран лишається той самий.
            val palette = com.blacklaunch.qrcodes.ui.theme.Palettes.of(AppStyle.mode)
            if (com.blacklaunch.qrcodes.ui.theme.Oled.palette != palette) com.blacklaunch.qrcodes.ui.theme.Oled.palette = palette
            androidx.compose.runtime.LaunchedEffect(palette.light) { com.blacklaunch.qrcodes.ui.StatusBar.apply(window) }
            QrTheme {
                // Стиль — як у Black Glass: «Аркуш» (від руки) або «Скло»; перемикається в Налаштуваннях.
                SheetTheme {
                    val view = LocalView.current
                    // Рядок стану — за Налаштуваннями (міняється одразу).
                    androidx.compose.runtime.LaunchedEffect(com.blacklaunch.qrcodes.ui.StatusBar.hidden) { com.blacklaunch.qrcodes.ui.StatusBar.apply(window) }
                    // Дуже великий шрифт у системі ламав би рівні ряди кнопок і панелі сталої висоти — обмежуємо масштаб.
                    val density = androidx.compose.ui.platform.LocalDensity.current
                    val capped = androidx.compose.ui.unit.Density(density.density, density.fontScale.coerceAtMost(AppSettings.MAX_FONT_SCALE))
                    CompositionLocalProvider(LocalHaptics provides Haptics(view, enabled = true), androidx.compose.ui.platform.LocalDensity provides capped) {
                        AppRoot(vm, shared, onSharedConsumed = { shared = null }, onLanguageChanged = { recreate() }, sharedFile = sharedFile, onFileConsumed = { sharedFile = null }, sharedPictures = sharedPictures, onPicturesConsumed = { sharedPictures = emptyList() })
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // Пішов із програми — мелодія (якщо грає) м'яко стихає.
        com.blacklaunch.qrcodes.ui.Melody.stop()
        com.blacklaunch.qrcodes.ui.PrivateLock.close()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // Повернулись (зі шторки, з іншої програми) — рядок стану знову як задано.
        if (hasFocus) com.blacklaunch.qrcodes.ui.StatusBar.apply(window)
    }

    /** Дотик — висока частота екрана на час руху (у спокої програма її не тримає, див. FrameRate). */
    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        com.blacklaunch.qrcodes.ui.FrameRate.boost(window)
        return super.dispatchTouchEvent(ev)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        sharedText(intent)?.let { shared = it }
        sharedFile(intent)?.let { sharedFile = it }
        sharedPictures(intent).takeIf { it.isNotEmpty() }?.let { sharedPictures = it }
    }

    private fun sharedFile(intent: Intent?): android.net.Uri? = when (intent?.action) {
        Intent.ACTION_VIEW -> intent.data
        Intent.ACTION_SEND -> if (isPicture(intent)) null else androidx.core.content.IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, android.net.Uri::class.java)
        else -> null
    }?.takeIf { it.scheme == "content" }

    private fun isPicture(intent: Intent) = intent.type?.startsWith("image/") == true

    private fun sharedPictures(intent: Intent?): List<android.net.Uri> = when {
        intent == null || !isPicture(intent) -> emptyList()
        intent.action == Intent.ACTION_SEND -> listOfNotNull(androidx.core.content.IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, android.net.Uri::class.java))
        intent.action == Intent.ACTION_SEND_MULTIPLE -> androidx.core.content.IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, android.net.Uri::class.java).orEmpty()
        else -> emptyList()
    }.filter { it.scheme == "content" }

    /** Підпис до картинки з месенджера — не код, тож для картинок тексту немає. */
    private fun sharedText(intent: Intent?): String? =
        if (intent?.action == Intent.ACTION_SEND && !isPicture(intent)) intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()?.takeIf { it.isNotEmpty() } else null
}
