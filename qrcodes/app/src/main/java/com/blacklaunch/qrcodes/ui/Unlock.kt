package com.blacklaunch.qrcodes.ui

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.DialogWindowProvider
import com.blacklaunch.qrcodes.R

/**
 * Замок приватного: відкривається блокуванням самого телефону (відбиток, обличчя, PIN) — свого пароля програма не має.
 * Правило одне: приватне відкрите, лише поки воно на екрані. Закрив, вийшов із програми, погас екран чи [IDLE_MS] без
 * дотику — замкнено, наступного разу знову відбиток. Прихованого «ще хвилину не питає» немає навмисно: його не видно.
 */
object PrivateLock {
    /** Скільки приватний код лишається на екрані без дотику. */
    const val IDLE_MS = 120_000L

    /** Що прибрати з екрана, коли програму згорнули (ставить `AppRoot`). */
    var onClose: (() -> Unit)? = null

    /**
     * Програму згорнули. Прибираємо одразу, а не з наступним кадром: інакше після повернення код блимнув би, а на
     * Android 10 і старіших закрилося б щойно відкрите (там запит PIN — окремий екран, і програма на цей час згортається).
     */
    fun close() {
        onClose?.invoke()
    }

    /** Чи є в телефона блокування екрана (без нього питати нема чим). */
    fun available(context: Context): Boolean = (context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager)?.isDeviceSecure == true
}

/** Повертає «спитай і зроби»: дія виконується одразу, лише якщо в телефона немає блокування. */
@Composable
fun rememberUnlock(onRefused: () -> Unit): (() -> Unit) -> Unit {
    val context = LocalContext.current
    val title = stringResource(R.string.private_unlock)
    var waiting by remember { mutableStateOf<(() -> Unit)?>(null) }
    fun done(ok: Boolean) {
        val action = waiting
        waiting = null
        if (ok) action?.invoke() else onRefused()
    }
    val oldWay = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { done(it.resultCode == Activity.RESULT_OK) }
    return { action ->
        when {
            !PrivateLock.available(context) -> action()
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                waiting = action
                BiometricPrompt.Builder(context)
                    .setTitle(title)
                    .setAllowedAuthenticators(Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL)
                    .build()
                    .authenticate(
                        CancellationSignal(), context.mainExecutor,
                        object : BiometricPrompt.AuthenticationCallback() {
                            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = done(true)
                            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) = done(false)
                        },
                    )
            }
            else -> {
                waiting = action
                @Suppress("DEPRECATION")
                val ask = (context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).createConfirmDeviceCredentialIntent(title, null)
                if (ask != null) oldWay.launch(ask) else done(true)
            }
        }
    }
}

/** Поки на екрані приватне — його немає ні на знімках екрана, ні в списку недавніх програм. */
@Composable
fun KeepOffScreenshots(on: Boolean = true) {
    val view = LocalView.current
    val window = (view.parent as? DialogWindowProvider)?.window ?: androidx.activity.compose.LocalActivity.current?.window
    DisposableEffect(window, on) {
        if (on) window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { if (on) window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
}
