package com.blacklaunch.intrivo.intake

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.blacklaunch.intrivo.intake.settings.AppSettings
import com.blacklaunch.intrivo.intake.ui.AppRoot
import com.blacklaunch.intrivo.intake.ui.FormContext

/**
 * INTAKE усередині Intrivo (з 0.9): «Новий продукт» з екрана SKU. Уся програма INTAKE (розрахунок, 3D, бланк, історія
 * карток) — як окрема, лише SKU, PA, опис і REC доставки вже вписані. «Назад» — у приймання.
 */
@Composable
fun IntakeHost(sku: String, pa: String, description: String, rec: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val vm: PaletaViewModel = viewModel()
    LaunchedEffect(sku) {
        val s = AppSettings(context)
        com.blacklaunch.intrivo.intake.ui.FormSigner.name = s.signer
        com.blacklaunch.intrivo.intake.ui.Helper.on = s.helper
        com.blacklaunch.intrivo.intake.ui.Helper.tourShown = s.tourShown
        com.blacklaunch.intrivo.intake.ui.Turn.joystick = s.joystick
        FormContext.set(sku, pa, description, rec)
        // Почали інший товар — чисті поля з його SKU; той самий — що вже вписали лишається.
        if (vm.sku.trim() != sku && vm.editing == null) {
            vm.clearAll()
            vm.sku = sku
        }
    }
    AppRoot(vm, onLanguageChanged = { (context as? android.app.Activity)?.recreate() }, onClose = onClose)
}
