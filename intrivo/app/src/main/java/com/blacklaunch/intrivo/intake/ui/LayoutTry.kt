package com.blacklaunch.intrivo.intake.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.blacklaunch.intrivo.R
import com.blacklaunch.intrivo.intake.PaletaViewModel
import com.blacklaunch.intrivo.intake.data.ProductCard
import com.blacklaunch.intrivo.intake.pack.Num
import com.blacklaunch.intrivo.ui.*
import com.blacklaunch.intrivo.ui.theme.Oled
import com.blacklaunch.intrivo.ui.theme.pageBackground

/**
 * «Подивитися розкладку» з екрана SKU (з 0.9.9.4): картка нового продукту з бази — палета на весь екран у 3D
 * (джойстик), «Шар 1» / «Шар 2» — як укладений шар (зверху), «Змінити розкладку» — те саме збирання, що в новому
 * продукті (тягати, повертати, додати, прибрати, кошик, авто). Обмеження картки лишаються: ADR — та сама висота,
 * стрілки ↑↑ — коробку не перекидаємо; без стрілок можна й перекинути. Унизу — підрахунок. Нічого не зберігається
 * ([PaletaViewModel.trial]).
 */
@Composable
fun LayoutTryScreen(card: ProductCard, onClose: () -> Unit) {
    val comma = decimalComma()
    val haptics = LocalHaptics.current
    // Своя копія розрахунку (не та, що в «Новому продукті»): там почате лишається як було.
    val vm: PaletaViewModel = viewModel(key = "layout_try_${card.id}_${card.createdAt}")
    LaunchedEffect(card.id) { vm.tryLayout(card, comma) }
    var editing by remember { mutableStateOf(false) }
    // Шар, який показуємо зверху (0 — перший, 1 — другий); null — уся палета в 3D.
    var row by remember { mutableStateOf<Int?>(null) }
    var camYaw by remember { mutableFloatStateOf(0f) }
    var camPitch by remember { mutableFloatStateOf(90f) }
    val camScope = androidx.compose.runtime.rememberCoroutineScope()
    val table = remember { Turntable(camScope, { camYaw to camPitch }, { y, p -> camYaw = y; camPitch = p }, EDIT_PITCH_MIN, EDIT_PITCH_STOPS) }
    LaunchedEffect(editing) { if (editing) { camYaw = 0f; camPitch = 90f } }
    fun back() {
        if (editing) { vm.selected = null; editing = false } else onClose()
    }
    BackHandler { back() }

    val twoLayers = vm.canTwoLayers
    val layersOn = !vm.sameAll && twoLayers
    val hasBox = vm.box != null
    val hasSel = vm.selected != null && vm.selected!! in vm.current.indices
    Column(Modifier.fillMaxSize().blockTouches().pageBackground().screenTop()) {
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = CALC_TOP, bottom = 8.dp)) {
            Text(stringResource(R.string.layout_try_title, card.sku), color = Oled.TextPrimary, fontSize = 22.sp, maxLines = 2)
            Text(
                "${Num.metres(card.boxL, comma)} × ${Num.metres(card.boxW, comma)} × ${Num.metres(card.boxH, comma)} ${stringResource(R.string.ik_unit_m)}" +
                    (if (card.adr) " · ADR" else "") + (if (card.arrows) " · ↑↑" else ""),
                color = Oled.TextSecondary, fontSize = 14.sp,
            )
        }
        Column(
            Modifier.weight(1f).padding(horizontal = 16.dp).bouncyScroll(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (editing) {
                // Шари й «Перекинути» — як у новому продукті; шари однакові — ряд тьмяний (палета не підстрибує).
                val dim = Modifier.graphicsLayer { alpha = if (layersOn) 1f else 0.35f }
                EqualRow(gap = 10.dp) {
                    ChoiceChip(stringResource(R.string.ik_layer_1), selected = vm.editLayer == 0 && layersOn, modifier = dim) { if (layersOn) vm.selectLayer(0) else vm.explainLayers() }
                    ChoiceChip(stringResource(R.string.ik_layer_2), selected = vm.editLayer == 1 && layersOn, modifier = dim) { if (layersOn) vm.selectLayer(1) else vm.explainLayers() }
                }
                val d = vm.dims
                if (d != null && !vm.arrows && !vm.palletBox && vm.orientations.size >= 2) {
                    val options = vm.orientations.map { it to com.blacklaunch.intrivo.intake.pack.Orient.of(d.first, d.second, d.third, it).height }.sortedBy { it.second }
                    val now = options.indexOfFirst { it.first == vm.orientation }.coerceAtLeast(0)
                    SheetButton(
                        stringResource(R.string.ik_flip_boxes, Num.metres(options[now].second, comma)),
                        { haptics.tap(); vm.chooseOrientation(options[(now + 1) % options.size].first) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            Box(Modifier.fillMaxWidth().pencilFrame(18.dp, seed = 51, alpha = 0.5f).padding(6.dp)) {
                val st = vm.stack
                when {
                    editing -> PalletView(
                        layout = vm.current,
                        box = vm.box,
                        overhang = vm.overhang,
                        check = vm.check,
                        selected = vm.selected,
                        editable = true,
                        onSelect = { vm.selected = it },
                        onMove = { i, x, y -> vm.move(i, x, y) },
                        onDragEnd = { i, from -> vm.dragEnded(i, from) },
                        onRotate = { vm.selected = it; vm.rotateSelected() },
                        onTwist = { vm.selected = it; vm.twist(it) },
                        tray = vm.parked,
                        trayLabel = if (vm.parked > 0) stringResource(R.string.ik_tray_n, vm.parked) else stringResource(R.string.ik_tray_empty),
                        onPark = { vm.park(it) },
                        onUnpark = { vm.unpark() },
                        clearLabel = stringResource(R.string.ik_tray_all),
                        onClearAll = { vm.allToTray() },
                        ghost = if (vm.editLayer == 1) vm.layout else null,
                        boxH = vm.boxHmm,
                        yaw = camYaw,
                        pitch = camPitch,
                        reachX = vm.longReach,
                    )
                    row != null -> PalletView(
                        layout = if (row == 1) vm.layout2 ?: vm.layout else vm.layout,
                        box = vm.box,
                        overhang = vm.overhang,
                        check = null,
                        reachX = vm.longReach,
                    )
                    // Уся палета — велика, з джойстиком у куті.
                    else -> Pallet3D(
                        vm.layout, vm.box, vm.boxHmm, layout2 = vm.layout2, aspect = TRY_ASPECT, heightLimit = vm.effectiveHeight,
                        layers = if (st?.partial == true) 0 else st?.layers ?: if (vm.boxHmm != null) 1 else 0,
                        extra = if (st?.partial == true) st.boxes else 0, sheets = vm.sheetLayers, joystick = true, reachX = vm.longReach,
                    )
                }
            }
            if (editing) {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        EqualRow(gap = 10.dp) {
                            SheetButton(stringResource(R.string.ik_act_auto), { vm.auto() }, enabled = hasBox, compact = true)
                            SheetButton(stringResource(R.string.ik_act_add), { vm.addBox() }, enabled = hasBox, compact = true)
                        }
                        EqualRow(gap = 10.dp) {
                            SheetButton(stringResource(R.string.ik_act_rotate), { vm.rotateSelected() }, enabled = hasSel, compact = true)
                            SheetButton(stringResource(R.string.ik_act_remove), { vm.removeSelected() }, enabled = hasSel, compact = true)
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Joystick(
                        stringResource(R.string.ik_joystick_desc),
                        onTurn = { dYaw, dPitch -> table.turn(dYaw, dPitch) },
                        onTap = { table.home(0f, 90f) },
                        onRelease = { vy, vp -> table.release(vy, vp) },
                    )
                }
                SheetButton(stringResource(R.string.ik_layout_done), { haptics.tap(); vm.selected = null; editing = false }, tone = Tone.Confirm, modifier = Modifier.fillMaxWidth())
            } else {
                // Три кнопки: шар 1, шар 2 (дотик ще раз — знову вся палета) і «Змінити розкладку».
                EqualRow(gap = 10.dp) {
                    ChoiceChip(stringResource(R.string.ik_layer_1), selected = row == 0) { haptics.tap(); row = if (row == 0) null else 0 }
                    ChoiceChip(stringResource(R.string.ik_layer_2), selected = row == 1) { haptics.tap(); row = if (row == 1) null else 1 }
                }
                SheetButton(
                    stringResource(R.string.ik_layout_change), { haptics.tap(); row = null; editing = true },
                    enabled = hasBox && !vm.tooManyToEdit, modifier = Modifier.fillMaxWidth(),
                )
            }
            // Підрахунок — те саме табло, що в новому продукті (з даних картки: ліміти, вага, ADR).
            Tally(vm, comma, bestHint = editing)
            if (hasBox) LayoutStatus(vm, comma)
            Text(stringResource(R.string.layout_try_note), color = Oled.TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 4.dp))
            Spacer(Modifier.height(8.dp))
        }
        ActionBar(onBack = { back() }, modifier = Modifier.screenBottom())
    }
}

/** Пропорції 3D на весь екран — вища за звичайну (палета стоїть, видно всю висоту). */
private const val TRY_ASPECT = 0.82f
