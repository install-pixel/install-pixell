package com.blacklaunch.intrivo.intake.ui

import com.blacklaunch.intrivo.ui.*
import com.blacklaunch.intrivo.ui.theme.*

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blacklaunch.intrivo.intake.PaletaViewModel
import com.blacklaunch.intrivo.R
import com.blacklaunch.intrivo.intake.plan
import com.blacklaunch.intrivo.intake.longReach
import com.blacklaunch.intrivo.intake.data.ProductCard
import com.blacklaunch.intrivo.intake.pack.Num
import com.blacklaunch.intrivo.ui.theme.Oled

/** Яке вікно обмежень відкрите. */
enum class LimitDialog { Height, Weight, Overhang }

/**
 * Сторінка «Новий»: SKU (зі сканером), коробка, штука (необов'язково), обмеження, розкладка шару зверху, бланк і
 * «Зберегти». Усе рахується одразу, поки вписуєш, — окремої кнопки «Розрахувати» немає.
 */
@Composable
fun EditorPage(
    vm: PaletaViewModel,
    known: ProductCard?,
    similar: List<ProductCard>,
    onTake: (ProductCard) -> Unit,
    onScan: () -> Unit,
    onOpenKnown: (ProductCard) -> Unit,
    onLimit: (LimitDialog) -> Unit,
) {
    val comma = decimalComma()
    val scroll = rememberScrollState()
    val haptics = LocalHaptics.current
    var unitOpen by rememberSaveable { mutableStateOf(false) }
    // Розкладка: спершу перегляд (3D, нічого не зачепиш), «Змінити розкладку» — редагування зверху.
    var view3d by rememberSaveable { mutableStateOf(true) }
    // Поля очистили (збережено чи «Очистити») — на початок сторінки, до SKU.
    LaunchedEffect(vm.formEpoch) { if (vm.formEpoch > 0) { view3d = true; scroll.animateScrollTo(0) } }
    // Розміри стерли (новий товар) — знову спершу 3D: щойно все впишеш, бачиш повну палету.
    LaunchedEffect(vm.dims == null) { if (vm.dims == null) view3d = true }
    // Дрібнота (сотні в шарі) вручну не правиться — лише перегляд.
    LaunchedEffect(vm.tooManyToEdit) { if (vm.tooManyToEdit) view3d = true }
    // Камера збирання (джойстик): вид зверху — 90° / 0°; щоразу, як відкриваєш «Змінити розкладку», — знову зверху.
    var camYaw by remember { mutableFloatStateOf(0f) }
    var camPitch by remember { mutableFloatStateOf(90f) }
    val camScope = androidx.compose.runtime.rememberCoroutineScope()
    val table = remember { Turntable(camScope, { camYaw to camPitch }, { y, p -> camYaw = y; camPitch = p }, EDIT_PITCH_MIN, EDIT_PITCH_STOPS) }
    LaunchedEffect(view3d) { if (!view3d) { camYaw = 0f; camPitch = 90f } }
    var palletOpen by rememberSaveable { mutableStateOf(false) }
    var featuresOpen by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(vm.palletBox) { if (vm.palletBox) featuresOpen = true }
    val anyInput = listOf(vm.sku, vm.boxL, vm.boxW, vm.boxH, vm.boxKg, vm.units, vm.unitL, vm.unitW, vm.unitH, vm.unitKg).any { it.isNotBlank() }
    // Підказки в полях — нулі, а не «приклад»: ніяких випадкових цифр з самого початку.
    val zero = Num.metres(0, comma)
    val decimal = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next)
    val number = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next)

    Column(
        Modifier
            .fillMaxSize()
            .bouncyScroll(scroll)
            .padding(horizontal = 16.dp)
            .navigationBarsPadding()
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // --- SKU ---
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionTitle(stringResource(R.string.ik_section_product), Modifier.weight(1f))
            // «Очистити» — завжди на своєму місці; коли нічого не вписано — тьмяне.
            Text(
                stringResource(R.string.ik_clear_all),
                color = Oled.TextSecondary.copy(alpha = if (anyInput) 1f else 0.35f),
                fontSize = 15.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = anyInput) { haptics.tap(); unitOpen = false; vm.clearAll() }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
        // Редагуємо збережену картку — видно, яку, і що станеться при збереженні; «Скасувати» — чисті поля.
        val ed = vm.editing
        AnimatedVisibility(ed != null, enter = fadeIn(tween(OPEN_MS)) + expandVertically(tween(OPEN_MS)), exit = fadeOut(tween(CLOSE_MS)) + shrinkVertically(tween(CLOSE_MS))) {
            var lastEd by remember { mutableStateOf(ed) }
            if (ed != null) lastEd = ed
            val e = lastEd
            if (e != null) Row(
                Modifier.fillMaxWidth().pencilFrame(14.dp, seed = 33, alpha = 0.7f, ink = SelectedInk).padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(stringResource(R.string.ik_editing_title, e.sku.ifBlank { stringResource(R.string.ik_no_sku) }), color = Oled.TextPrimary, fontSize = 15.sp)
                    Text(
                        stringResource(if (vm.updatesEditing) R.string.ik_editing_same_sku else R.string.ik_editing_new_sku),
                        color = Oled.TextSecondary, fontSize = 13.sp,
                    )
                }
                Spacer(Modifier.width(10.dp))
                SheetButton(stringResource(R.string.ik_editing_cancel), { haptics.tap(); unitOpen = false; vm.clearAll() }, compact = true)
            }
        }
        SheetTextField(
            value = vm.sku,
            onValueChange = { vm.sku = it.take(PaletaViewModel.MAX_SKU) },
            placeholder = stringResource(R.string.ik_sku_hint),
            // SKU — цифри: одразу цифрова клавіатура.
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
            trailing = {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).clickable { haptics.tap(); onScan() },
                    contentAlignment = Alignment.Center,
                ) { GlyphIcon(Glyph.Barcode, stringResource(R.string.ik_scan), tint = Oled.TextSecondary) }
            },
        )
        // Відскановано EAN (номер виробника) — окремим рядком, іде в бланк; SKU вписуєш, як і раніше.
        // Програма помилилась і це насправді SKU — «Це SKU»; ✕ — прибрати.
        AnimatedVisibility(vm.ean.isNotBlank(), enter = fadeIn(tween(OPEN_MS)) + expandVertically(tween(OPEN_MS)), exit = fadeOut(tween(CLOSE_MS)) + shrinkVertically(tween(CLOSE_MS))) {
            var lastEan by remember { mutableStateOf(vm.ean) }
            if (vm.ean.isNotBlank()) lastEan = vm.ean
            Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.ik_ean_label, lastEan), color = Oled.TextPrimary, fontSize = 15.sp, modifier = Modifier.weight(1f))
                SheetButton(stringResource(R.string.ik_ean_is_sku), { haptics.tap(); vm.eanIsSku() }, compact = true)
                Spacer(Modifier.width(6.dp))
                Box(Modifier.size(40.dp).clip(CircleShape).clickable { haptics.tap(); vm.ean = "" }, contentAlignment = Alignment.Center) {
                    GlyphIcon(Glyph.Close, stringResource(R.string.clear), tint = Oled.TextSecondary, size = 18.dp)
                }
            }
        }
        // Цей SKU уже рахували — можна відкрити й здублювати.
        AnimatedVisibility(known != null, enter = fadeIn(tween(OPEN_MS)) + expandVertically(tween(OPEN_MS)), exit = fadeOut(tween(CLOSE_MS)) + shrinkVertically(tween(CLOSE_MS))) {
            val k = known
            if (k != null) {
                Text(
                    stringResource(R.string.ik_sku_known, listDate(k.createdAt)),
                    color = Oled.TextPrimary,
                    fontSize = 14.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { haptics.tap(); onOpenKnown(k) }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
        }

        // --- Коробка ---
        SectionTitle(stringResource(R.string.ik_section_box))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LabeledField(stringResource(R.string.ik_f_length), vm.boxL, { vm.boxL = it.take(8) }, zero, stringResource(R.string.ik_unit_m), decimal, Modifier.weight(1f), error = vm.badLength(vm.boxL))
            LabeledField(stringResource(R.string.ik_f_width), vm.boxW, { vm.boxW = it.take(8) }, zero, stringResource(R.string.ik_unit_m), decimal, Modifier.weight(1f), error = vm.badLength(vm.boxW))
            if (vm.palletBox) {
                // Коробка на всю палету: висота рахується сама (від ліміту висоти й ваги) — поле лише показує.
                LabeledField(stringResource(R.string.ik_f_height), vm.palletBoxFit?.heightMm?.let { Num.metres(it, comma) }.orEmpty(), {}, "—", stringResource(R.string.ik_unit_m), decimal, Modifier.weight(1f).alpha(0.6f))
            } else {
                LabeledField(stringResource(R.string.ik_f_height), vm.boxH, { vm.boxH = it.take(8) }, zero, stringResource(R.string.ik_unit_m), decimal, Modifier.weight(1f), error = vm.badLength(vm.boxH))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (vm.palletBox) {
                // Коробка на всю палету: вага й штуки — рахуються зі штуки (поля лише показують, тьмяніші).
                LabeledField(stringResource(R.string.ik_f_box_weight), vm.boxG?.let { Num.kilos(it, comma) }.orEmpty(), {}, "—", stringResource(R.string.unit_kg), decimal, Modifier.weight(1f).alpha(0.6f))
                LabeledField(stringResource(R.string.ik_f_units), vm.fitUnits?.toString().orEmpty(), {}, "—", stringResource(R.string.ik_unit_pcs), number, Modifier.weight(1f).alpha(0.6f))
            } else {
                LabeledField(stringResource(R.string.ik_f_box_weight), vm.boxKg, { vm.boxKg = it.take(9) }, zero, stringResource(R.string.unit_kg), decimal, Modifier.weight(1f), error = vm.badWeight(vm.boxKg))
                LabeledField(stringResource(R.string.ik_f_units), vm.units, { vm.units = it.filter(Char::isDigit).take(6) }, "1", stringResource(R.string.ik_unit_pcs), number, Modifier.weight(1f), error = vm.badCount(vm.units))
            }
        }
        // Сантиметри зрозуміли як сантиметри — показуємо, що вийшло.
        val cmHint = listOf(vm.boxL, vm.boxW, vm.boxH).filter { Num.isCentimetres(it) }.mapNotNull { Num.lengthMm(it) }
        FieldHint(
            if (cmHint.isNotEmpty()) stringResource(R.string.ik_hint_cm_read, cmHint.joinToString(" · ") { Num.metres(it, comma) })
            else stringResource(R.string.ik_hint_metres),
        )

        // Така сама коробка вже є в історії — готова розкладка: узяти все, крім SKU.
        AnimatedVisibility(similar.isNotEmpty(), enter = fadeIn(tween(OPEN_MS)) + expandVertically(tween(OPEN_MS)), exit = fadeOut(tween(CLOSE_MS)) + shrinkVertically(tween(CLOSE_MS))) {
            var lastSimilar by remember { mutableStateOf(similar) }
            if (similar.isNotEmpty()) lastSimilar = similar
            // Кілька таких самих — гортаєш свайпом і вибираєш, з якого SKU взяти (у кожного може бути своя розкладка).
            val pager = androidx.compose.foundation.pager.rememberPagerState { lastSimilar.size }
            val pick = pager.currentPage.coerceIn(0, (lastSimilar.size - 1).coerceAtLeast(0))
            val first = lastSimilar.getOrNull(pick)
            if (first != null) Column(
                Modifier.fillMaxWidth().pencilFrame(14.dp, seed = 34, alpha = 0.6f).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val names = lastSimilar.take(SIMILAR_SHOWN).joinToString(", ") { it.sku.ifBlank { "—" } } + if (lastSimilar.size > SIMILAR_SHOWN) " …" else ""
                Text(stringResource(R.string.ik_similar_found, names), color = Oled.TextPrimary, fontSize = 15.sp)
                Text(stringResource(R.string.ik_similar_sub), color = Oled.TextSecondary, fontSize = 13.sp)
                if (lastSimilar.size > 1) {
                    // Який саме: номер, скільки в шарі й на палеті, і розкладка зверху — щоб відрізнити; свайп — наступний.
                    androidx.compose.foundation.pager.HorizontalPager(pager, Modifier.fillMaxWidth(), pageSpacing = 12.dp) { page ->
                        val item = lastSimilar[page]
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                stringResource(
                                    R.string.ik_similar_pick_info, page + 1, lastSimilar.size, item.perLayer,
                                    androidx.compose.ui.res.pluralStringResource(R.plurals.ik_tally_boxes, item.boxes, item.boxes),
                                ),
                                color = Oled.TextSecondary, fontSize = 13.sp, modifier = Modifier.fillMaxWidth(),
                            )
                            val topView = remember(item.id) { com.blacklaunch.intrivo.intake.pack.Layout.decode(item.layout) }
                            Box(Modifier.fillMaxWidth(0.45f)) { PalletView(topView, item.plan, item.overhang, check = null, reachX = item.longReach) }
                        }
                    }
                    // Крапки: котрий із кількох (гортати — свайпом по розкладці).
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        repeat(lastSimilar.size.coerceAtMost(SIMILAR_DOTS)) { i ->
                            Box(
                                Modifier.padding(horizontal = 3.dp).size(6.dp)
                                    .background(if (i == pick) Oled.TextPrimary else Oled.TextSecondary.copy(alpha = 0.35f), androidx.compose.foundation.shape.CircleShape),
                            )
                        }
                    }
                }
                SheetButton(
                    stringResource(R.string.ik_similar_take, first.sku.ifBlank { stringResource(R.string.ik_no_sku) }),
                    { haptics.tap(); onTake(first) }, tone = Tone.Confirm, modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // --- Палета: один рядок (вид і ліміти); дотик — розгорнути й змінити. Запамʼятовується. ---
        val palletName = stringResource(if (vm.palletType == com.blacklaunch.intrivo.intake.PalletType.Euro) R.string.ik_pallet_euro else R.string.ik_pallet_oneway)
        val weightText = (vm.weightLimitG / 1000.0).let { if (it % 1.0 == 0.0) it.toLong().toString() else Num.kilos(vm.weightLimitG, comma) }
        FoldRow(
            title = stringResource(R.string.ik_pallet_row_title),
            summary = stringResource(R.string.ik_pallet_row_summary, palletName, Num.metres(vm.effectiveHeight, comma), weightText) +
                (if (vm.overhang > 0) " · " + stringResource(R.string.ik_pallet_row_overhang, Num.cm(vm.overhang, comma)) else ""),
            open = palletOpen,
            onToggle = { palletOpen = !palletOpen },
        ) {
            EqualRow(gap = 10.dp) {
                ChoiceChip(stringResource(R.string.ik_pallet_oneway), selected = vm.palletType == com.blacklaunch.intrivo.intake.PalletType.OneWay) { vm.choosePallet(com.blacklaunch.intrivo.intake.PalletType.OneWay) }
                ChoiceChip(stringResource(R.string.ik_pallet_euro), selected = vm.palletType == com.blacklaunch.intrivo.intake.PalletType.Euro) { vm.choosePallet(com.blacklaunch.intrivo.intake.PalletType.Euro) }
            }
            FieldHint(stringResource(R.string.ik_pallet_type_hint))
            EqualRow(gap = 10.dp) {
                LimitTile(
                    stringResource(R.string.ik_limit_height),
                    "${Num.metres(vm.effectiveHeight, comma)} ${stringResource(R.string.ik_unit_m)}",
                    if (vm.adr) stringResource(R.string.ik_limit_adr_short) else stringResource(R.string.ik_limit_with_pallet),
                    bright = vm.adr || vm.heightLimit != STD_HEIGHT_MM,
                ) { onLimit(LimitDialog.Height) }
                LimitTile(
                    stringResource(R.string.ik_limit_weight),
                    "${(vm.weightLimitG / 1000.0).let { if (it % 1.0 == 0.0) it.toLong().toString() else Num.kilos(vm.weightLimitG, comma) }} ${stringResource(R.string.unit_kg)}",
                    if (vm.palletOn) stringResource(R.string.ik_limit_pallet_added, Num.kilos(vm.palletG, comma)) else stringResource(R.string.ik_limit_pallet_not),
                    bright = vm.palletOn || vm.weightLimitG != STD_WEIGHT_G,
                ) { onLimit(LimitDialog.Weight) }
                LimitTile(
                    stringResource(R.string.ik_limit_overhang),
                    if (vm.overhang == 0) stringResource(R.string.ik_overhang_none_short) else "${Num.cm(vm.overhang, comma)} ${stringResource(R.string.ik_unit_cm)}",
                    if (vm.overhang == 0) stringResource(R.string.ik_overhang_flush) else stringResource(R.string.ik_overhang_per_side),
                    bright = vm.overhang > 0,
                ) { onLimit(LimitDialog.Overhang) }
            }
        }

        // --- Особливості товару: усе рідкісне — згорнуто; у рядку видно, що зараз діє. ---
        val twoLayers = vm.canTwoLayers
        LaunchedEffect(twoLayers) { if (!twoLayers) vm.selectLayer(0) }
        val featureSummary = buildList {
            add(stringResource(if (vm.sameMode) R.string.ik_same_layers_choice_same else R.string.ik_same_layers_choice_interlock))
            add(stringResource(if (vm.uniform) R.string.ik_uniform_choice_one else R.string.ik_uniform_choice_mixed))
            if (vm.arrows) add(stringResource(R.string.ik_feature_arrows))
            if (vm.longItem) add(stringResource(R.string.ik_feature_long))
            if (vm.palletBox) add(stringResource(R.string.ik_pallet_box_title))
            if (vm.adr) add("ADR")
            if (vm.inner) add("Inner box")
            if (listOf(vm.unitL, vm.unitW, vm.unitH, vm.unitKg).any { it.isNotBlank() }) add(stringResource(R.string.ik_feature_unit))
        }.joinToString(" · ")
        FoldRow(
            title = stringResource(R.string.ik_features_title),
            summary = featureSummary,
            open = featuresOpen,
            onToggle = { featuresOpen = !featuresOpen },
        ) {
            SwitchRow(
                stringResource(R.string.ik_adr_title),
                vm.adr,
                Modifier.padding(horizontal = 6.dp),
                subtitle = stringResource(R.string.ik_adr_desc),
            ) { vm.adr = it }
            SwitchRow(
                stringResource(R.string.ik_inner_title),
                vm.inner,
                Modifier.padding(horizontal = 6.dp),
                subtitle = stringResource(R.string.ik_inner_desc),
            ) { vm.inner = it }
            SwitchRow(
                stringResource(R.string.ik_arrows_title),
                vm.arrows,
                Modifier.padding(horizontal = 6.dp),
                subtitle = stringResource(if (vm.arrows) R.string.ik_arrows_on else R.string.ik_arrows_off),
            ) { vm.arrows = it }
            SwitchRow(
                stringResource(R.string.ik_long_title),
                vm.longItem,
                Modifier.padding(horizontal = 6.dp),
                subtitle = stringResource(R.string.ik_long_desc),
            ) { vm.longItem = it }
            // Як класти коробки в шарі — два варіанти поруч (а не перемикач: видно, що буде в кожному).
            TwoWay(
                title = stringResource(R.string.ik_uniform_title),
                left = stringResource(R.string.ik_uniform_choice_mixed),
                right = stringResource(R.string.ik_uniform_choice_one),
                rightSelected = vm.uniform,
                subtitle = stringResource(if (vm.uniform) R.string.ik_uniform_on else R.string.ik_uniform_off),
            ) { vm.setUniformRows(it) }
            // Шари: усі однакові чи з перевʼязкою (шар 2 — дзеркало першого).
            TwoWay(
                title = stringResource(R.string.ik_same_layers_title),
                left = stringResource(R.string.ik_same_layers_choice_same),
                right = stringResource(R.string.ik_same_layers_choice_interlock),
                rightSelected = !vm.sameMode,
                subtitle = stringResource(if (!twoLayers) R.string.ik_same_layers_one else if (vm.sameMode) R.string.ik_same_layers_on else R.string.ik_same_layers_off),
                enabled = twoLayers,
            ) { interlock -> vm.setSameAll(!interlock) }

            SwitchRow(
                stringResource(R.string.ik_pallet_box_title),
                vm.palletBox,
                Modifier.padding(horizontal = 6.dp),
                subtitle = stringResource(if (vm.palletBox) R.string.ik_pallet_box_on else R.string.ik_pallet_box_off),
            ) { vm.choosePalletBox(it); if (it) unitOpen = true }
            // --- Одна штука (необов'язково) ---
            val unitFilled = listOf(vm.unitL, vm.unitW, vm.unitH, vm.unitKg).any { it.isNotBlank() }
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { haptics.tap(); unitOpen = !unitOpen }
                    .padding(vertical = 6.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.ik_section_unit), color = Oled.TextPrimary, fontSize = 17.sp)
                    Text(
                        if (unitFilled) unitSummary(vm, comma) else stringResource(R.string.ik_unit_optional),
                        color = Oled.TextSecondary, fontSize = 13.sp,
                    )
                    // Штука не сходиться з коробкою — кажу одразу (поле могли вписати з помилкою).
                    vm.unitProblem?.let { why ->
                        Text(
                            when (why) { 0 -> stringResource(R.string.ik_unit_too_big); 1 -> stringResource(R.string.ik_unit_too_heavy, Num.count(vm.units) ?: 1); else -> stringResource(R.string.ik_unit_too_many, Num.count(vm.units) ?: 1) },
                            color = Oled.Danger, fontSize = 13.sp,
                        )
                    }
                }
                Text(if (unitOpen) "↑" else "↓", color = Oled.TextSecondary, fontSize = 20.sp, modifier = Modifier.padding(horizontal = 8.dp))
            }
            AnimatedVisibility(unitOpen, enter = fadeIn(tween(OPEN_MS)) + expandVertically(tween(OPEN_MS)), exit = fadeOut(tween(CLOSE_MS)) + shrinkVertically(tween(CLOSE_MS))) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LabeledField(stringResource(R.string.ik_f_length), vm.unitL, { vm.unitL = it.take(8) }, zero, stringResource(R.string.ik_unit_m), decimal, Modifier.weight(1f), error = vm.badLength(vm.unitL))
                        LabeledField(stringResource(R.string.ik_f_width), vm.unitW, { vm.unitW = it.take(8) }, zero, stringResource(R.string.ik_unit_m), decimal, Modifier.weight(1f), error = vm.badLength(vm.unitW))
                        LabeledField(stringResource(R.string.ik_f_height), vm.unitH, { vm.unitH = it.take(8) }, zero, stringResource(R.string.ik_unit_m), decimal, Modifier.weight(1f), error = vm.badLength(vm.unitH))
                    }
                    LabeledField(stringResource(R.string.ik_f_unit_weight), vm.unitKg, { vm.unitKg = it.take(9) }, zero, stringResource(R.string.unit_kg), decimal.copy(imeAction = ImeAction.Done), Modifier.fillMaxWidth(0.5f), error = vm.badWeight(vm.unitKg))
                    FieldHint(
                        if (vm.palletBox) vm.fitUnits?.let { stringResource(R.string.ik_pallet_box_fit, it) } ?: stringResource(R.string.ik_pallet_box_need)
                        else stringResource(R.string.ik_unit_hint),
                    )
                }
            }

        }

        // --- Розкладка ---
        val check = vm.check
        val layersOn = !vm.sameAll && twoLayers
        val hasBox = vm.box != null
        val hasSel = vm.selected != null && vm.selected!! in vm.current.indices
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionTitle(stringResource(R.string.ik_section_layout), Modifier.weight(1f))
        }
        // Табло: скільки коробок стане на всю палету — завжди над палетою.
        // Підказка «Авто» поверне найкраще» — лише в збиранні (у перегляді кнопка сама каже «Повернути найкраще»).
        Tally(vm, comma, bestHint = !view3d)
        // Порада про виступ: з 1–2 см на бік влізе помітно більше — один дотик, щоб дозволити.
        val tip = vm.overhangTip
        AnimatedVisibility(tip != null && vm.overhang == 0, enter = fadeIn(tween(OPEN_MS)) + expandVertically(tween(OPEN_MS)), exit = fadeOut(tween(CLOSE_MS)) + shrinkVertically(tween(CLOSE_MS))) {
            var lastTip by remember { mutableStateOf(tip) }
            if (tip != null) lastTip = tip
            val t = lastTip
            if (t != null) Row(
                Modifier.fillMaxWidth().pencilFrame(14.dp, seed = 35, alpha = 0.6f).padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.ik_overhang_tip, Num.cm(t.first, comma), t.second, vm.stack?.boxes ?: 0),
                    color = Oled.TextPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(10.dp))
                SheetButton(stringResource(R.string.ik_overhang_tip_allow), { haptics.tap(); vm.setOverhangMm(t.first) }, compact = true)
            }
        }
        if (!view3d) {
            // Редагування: шар 1 / шар 2 і положення коробки — лише тут (у перегляді нічого не зачепиш).
            // Ряд шарів — завжди на місці (шари однакові — тьмяний і не натискається), щоб палета під ним не
            // підстрибувала, коли перев'язка з'являється чи зникає.
            val dimLayers = Modifier.graphicsLayer { alpha = if (layersOn) 1f else 0.35f }
            EqualRow(gap = 10.dp) {
                ChoiceChip(stringResource(R.string.ik_layer_1), selected = vm.editLayer == 0 && layersOn, modifier = dimLayers) { if (layersOn) vm.selectLayer(0) else vm.explainLayers() }
                ChoiceChip(stringResource(R.string.ik_layer_2), selected = vm.editLayer == 1 && layersOn, modifier = dimLayers) { if (layersOn) vm.selectLayer(1) else vm.explainLayers() }
            }
            // Положення коробки — одна кнопка «Перекинути»: як у тетрісі, коробки перекидаються на інший бік (усі
            // разом — у шарі всі лежать однаково), на кнопці — з якою висотою стоять зараз.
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
            if (view3d && !vm.allOk && vm.box != null) {
                // Неможливу розкладку (червоні коробки) у 3D не показуємо — спершу виправити.
                Box(Modifier.fillMaxWidth().aspectRatio(PALLET_EDIT_ASPECT), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(R.string.ik_view_3d_fix_first),
                        color = Oled.Danger,
                        fontSize = 15.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.padding(24.dp),
                    )
                }
            } else if (view3d) {
                // Перегляд: уся палета в 3D — крутиш пальцем, нічого не зсунеш.
                val st = vm.stack
                Pallet3D(vm.layout, vm.box, vm.boxHmm, layout2 = vm.layout2, highlight = null, aspect = PALLET_EDIT_ASPECT, heightLimit = vm.effectiveHeight, layers = if (st?.partial == true) 0 else st?.layers ?: if (vm.boxHmm != null) 1 else 0, extra = if (st?.partial == true) st.boxes else 0, sheets = vm.sheetLayers, reachX = vm.longReach)
            } else PalletView(
                layout = vm.current,
                box = vm.box,
                overhang = vm.overhang,
                check = check,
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
            if (vm.box == null || (view3d && vm.boxHmm == null)) {
                // Підказка — на чорній плашці в рамці (не по дошках палети).
                Text(
                    stringResource(R.string.ik_layout_empty),
                    color = Oled.TextSecondary,
                    fontSize = 14.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 28.dp)
                        .background(Oled.Black, RoundedCornerShape(14.dp))
                        .pencilFrame(14.dp, seed = 77, alpha = 0.6f)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }
        if (view3d && !hasBox) {
            // Порожньо — лише одна підказка (на палеті), без зайвих кнопок, рядків і повторів.
        } else if (view3d) {
            // Не подобається — «Змінити розкладку»: зʼявляються шари, коробки, які можна тягати, і дії.
            EqualRow(gap = 10.dp) {
                // Зараз менше, ніж найкраще, — кнопка так і каже: поверне найкраще (а не «інший варіант»).
                val belowBest = (vm.stack?.boxes ?: 0) < vm.bestTotal
                SheetButton(stringResource(if (belowBest) R.string.ik_act_best_back else R.string.ik_act_auto_next), { haptics.tap(); vm.auto(whole = true) }, enabled = hasBox, compact = true)
                SheetButton(stringResource(R.string.ik_layout_change), { haptics.tap(); view3d = false }, enabled = hasBox && !vm.tooManyToEdit, tone = Tone.Confirm, compact = true)
            }
        } else {
            // Дії з розкладкою — одразу під палетою; «Повернути» і «Прибрати» тьмяні, поки нічого не вибрано.
            // Два ряди по дві: в один ряд по чотири слова «Повернути», «Прибрати» не вміщаються й дрібнішають.
            // Праворуч — джойстик (правий великий палець крутить палету), ліворуч — дії; коробки тягаєш іншим пальцем.
            Row(verticalAlignment = Alignment.CenterVertically) {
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
            SheetButton(stringResource(R.string.ik_layout_done), { haptics.tap(); vm.selected = null; view3d = true }, tone = Tone.Confirm, modifier = Modifier.fillMaxWidth())
        }
        if (vm.box != null) LayoutStatus(vm, comma)
        // Помічник: під палетою — що робити далі, простими словами. Хто вміє — вимкнув у Налаштуваннях.
        // Поки розмірів немає — підказка вже є на самій палеті, тут не повторюємо.
        if (Helper.on && vm.box != null) {
            val tipText = when {
                check?.ok == false -> R.string.ik_tip_fix
                view3d -> if (vm.canSave) R.string.ik_tip_view_ready else R.string.ik_tip_view
                hasSel -> R.string.ik_tip_selected
                else -> R.string.ik_tip_idle
            }
            HelperTip(stringResource(tipText))
        }
        // --- Бланк --- (з'являється, щойно є що в нього писати; до того — жодних «впиши…» вдруге)
        val view = vm.currentView()
        if (view != null) {
            Spacer(Modifier.height(6.dp))
            SectionTitle(stringResource(R.string.ik_section_result))
            ResultCard(view, live = true)
        }
        Spacer(Modifier.height(4.dp))
        SheetButton(
            stringResource(if (vm.updatesEditing) R.string.ik_update_card else R.string.ik_save),
            { vm.save() },
            tone = Tone.Confirm,
            enabled = vm.canSave,
            modifier = Modifier.fillMaxWidth(),
        )
        if (!vm.canSave && view != null && check?.ok == false) FieldHint(stringResource(R.string.ik_save_blocked))
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, color = Oled.TextPrimary, fontSize = 18.sp, modifier = modifier.padding(top = 4.dp))
}

/** Поле з підписом над ним (як клітинка бланку). */
@Composable
private fun LabeledField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    suffix: String,
    keyboard: KeyboardOptions,
    modifier: Modifier = Modifier,
    error: Boolean = false,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        // Підпис — в один рядок (поля ряду стоять рівно), але повністю: довгий — трохи меншим шрифтом.
        FitText(label, Oled.TextSecondary, 13.sp, Modifier.padding(start = 4.dp), maxLines = 1, minFontSize = 9.sp, textAlign = TextAlign.Start)
        SheetTextField(
            value = value,
            onValueChange = { v -> onChange(v.filter { it.isDigit() || it == ',' || it == '.' }) },
            placeholder = placeholder,
            keyboardOptions = keyboard,
            suffix = suffix,
            error = error,
        )
    }
}

/** Плашка обмеження: назва, значення, пояснення; дотик — змінити. */
@Composable
private fun LimitTile(title: String, value: String, note: String, bright: Boolean = false, onClick: () -> Unit) {
    val haptics = LocalHaptics.current
    Column(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .pencilFrame(16.dp, seed = title.length + 40, alpha = if (bright) 0.9f else 0.6f, ink = if (bright) SelectedInk else SheetInk)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = androidx.compose.foundation.LocalIndication.current) { haptics.tap(); onClick() }
            .padding(horizontal = 10.dp, vertical = 10.dp),
    ) {
        // Нічого не обрізається: назва й пояснення переносяться, значення — в один рядок, за потреби трохи меншим.
        FitText(title, Oled.TextSecondary, 13.sp, maxLines = 2, minFontSize = 10.sp, textAlign = TextAlign.Start)
        FitText(value, Oled.TextPrimary, 19.sp, maxLines = 1, minFontSize = 12.sp, textAlign = TextAlign.Start)
        FitText(note, if (bright) Oled.TextPrimary.copy(alpha = 0.85f) else Oled.TextSecondary, 12.sp, maxLines = 3, minFontSize = 10.sp, textAlign = TextAlign.Start)
    }
}

/** Рядок під палетою: авто чи своя, скільки в шарі і що не так. Сталої висоти — нічого не смикається. */
@Composable
internal fun LayoutStatus(vm: PaletaViewModel, comma: Boolean) {
    val check = vm.check
    val n = vm.current.size
    val (text, danger) = when {
        vm.box == null -> stringResource(R.string.ik_status_no_box) to false
        n == 0 && !vm.custom && vm.variants.isNotEmpty() && vm.variants.first().isEmpty() -> stringResource(R.string.ik_status_too_big) to true
        n == 0 -> stringResource(R.string.ik_status_empty) to false
        check != null && check.overlapping.isNotEmpty() -> stringResource(R.string.ik_status_overlap, check.overlapping.size) to true
        vm.layersDiffer -> stringResource(R.string.ik_status_layers_differ, vm.layout2?.size ?: 0, vm.layout.size) to true
        vm.editLayer == 1 && vm.gapsUnderThird > 0 && (check == null || check.ok) -> stringResource(R.string.ik_status_gaps_third, vm.gapsUnderThird) to true
        check != null && check.unsupported.isNotEmpty() -> stringResource(R.string.ik_status_unsupported, check.unsupported.size) to true
        check != null && check.outside.isNotEmpty() -> stringResource(R.string.ik_status_outside, Num.cm(check.outside.values.max(), comma)) to true
        else -> {
            // Коли шари різні — спереду, який це шар; другий шар — дзеркало першого чи свій.
            val prefix = if (vm.sameAll || !vm.canTwoLayers) "" else stringResource(R.string.ik_status_layer_prefix, vm.editLayer + 1)
            // Кількість — на табло над палетою; тут лише як розкладено (без повтору чисел).
            val base = prefix + if (vm.editLayer == 1) {
                if (vm.layer2Mirror) stringResource(R.string.ik_status_mirror_short) else stringResource(R.string.ik_status_custom_short)
            } else if (vm.custom) stringResource(R.string.ik_status_custom_short)
            else if (vm.variants.size > 1) stringResource(R.string.ik_status_auto_variant_short, vm.variantIndex + 1, vm.variants.size)
            else stringResource(R.string.ik_status_auto_short)
            val over = check?.overhangUsed ?: 0
            val sheets = vm.lightSheets
            val noMirror = if (sheets.isEmpty()) R.string.ik_status_mirror_none else R.string.ik_status_mirror_none_plain
            val withMode0 = if (!vm.sameMode && vm.sameAll && vm.canTwoLayers) base + " · " + stringResource(noMirror) else base
            val withMode = if (sheets.isNotEmpty()) withMode0 + " · " + stringResource(R.string.ik_status_sheets_every, sheets.size) else withMode0
            val withOver = if (over > 0) withMode + " · " + stringResource(R.string.ik_status_overhang, Num.cm(over, comma)) else withMode
            // Як стоїть коробка — плиском, на боці чи стоячи (за самою коробкою).
            val h = vm.boxHmm
            val b = vm.box
            val orient = if (h != null && b != null && vm.dims?.let { it.first != it.second || it.second != it.third } == true) {
                stringResource(listOf(R.string.ik_orient_flat, R.string.ik_orient_side, R.string.ik_orient_up)[com.blacklaunch.intrivo.intake.pack.Orient.kind(b.l, b.w, h)])
            } else {
                null
            }
            // Висоту не повторюю — вона на кнопці «Перекинути коробки».
            val withOrient = if (orient != null) "$withOver · $orient" else withOver
            (if (vm.tooManyToEdit) withOrient + " · " + stringResource(R.string.ik_status_many_boxes, com.blacklaunch.intrivo.intake.pack.Packer.MANY_BOXES) else withOrient) to false
        }
    }
    Text(
        text.replaceFirstChar { it.uppercase() },
        color = if (danger) Oled.Danger else Oled.TextSecondary,
        fontSize = if (danger) 15.sp else 14.sp,
        modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(horizontal = 4.dp),
    )
}

@Composable
private fun unitSummary(vm: PaletaViewModel, comma: Boolean): String {
    val t = vm.unitTriple
    val g = Num.grams(vm.unitKg)
    val parts = buildList {
        if (t != null) add("${Num.metres(t.first, comma)} × ${Num.metres(t.second, comma)} × ${Num.metres(t.third, comma)} ${stringResource(R.string.ik_unit_m)}")
        if (g != null) add("${Num.kilos(g, comma)} ${stringResource(R.string.unit_kg)}")
    }
    return if (parts.isEmpty()) stringResource(R.string.ik_unit_incomplete) else parts.joinToString(" · ")
}

/**
 * Табло над палетою, два стовпчики. Ліворуч — з чого складається: скільки в шарі × шарів, яка вийде висота й вага.
 * Праворуч — «Зараз: 36 коробок» (на всю палету, з лімітами) і під ним «Найкраще: 40» або «✓ Найкращий варіант».
 * «Найкраще» — більше з двох: що знайшло «Авто» і що вже вдавалося покласти з цими розмірами. Після кожної зміни на
 * мить «▲ +4 / ▼ −4» — краще чи гірше за попередню. З помилками — без числа, «Спершу виправ розкладку».
 */
@Composable
internal fun Tally(vm: PaletaViewModel, comma: Boolean, bestHint: Boolean) {
    // Табло завжди одного розміру — під найдовший можливий текст (невидимий «зразок» задає висоту). Що б не
    // показувало (ще нічого, помилка, підсумок), палета під ним не підстрибує.
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .pencilFrame(16.dp, seed = 88, alpha = 0.5f)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        TallyProbe()
        Box(Modifier.matchParentSize(), contentAlignment = Alignment.CenterStart) {
            val st = vm.stack
            val tooLong = vm.tooLong
            if (st == null && tooLong != null) {
                // Довша за палету: не мовчу — кажу чому й що зробити.
                Text(
                    if (tooLong == 0) stringResource(R.string.ik_tally_too_long) else stringResource(R.string.ik_tally_too_long_max, Num.metres(com.blacklaunch.intrivo.intake.pack.LONG_MAX_MM, comma)),
                    color = Oled.Danger, fontSize = 15.sp,
                )
            } else if (st == null) {
                Text(stringResource(R.string.ik_tally_waiting), color = Oled.TextSecondary, fontSize = 15.sp)
            } else {
                TallyContent(vm, comma, st, bestHint)
            }
        }
    }
}

/** Невидимий зразок найдовшого вмісту табла — лише щоб зарезервувати висоту. */
@Composable
private fun TallyProbe() {
    val res = androidx.compose.ui.platform.LocalContext.current.resources
    val headlines = listOf(
        stringResource(R.string.ik_tally_partial),
        stringResource(R.string.ik_tally_per_layer, 88, androidx.compose.ui.res.pluralStringResource(R.plurals.ik_tally_layers, 88, 88)),
        stringResource(R.string.ik_tally_fix),
    )
    Column(Modifier.fillMaxWidth().graphicsLayer { alpha = 0f }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(headlines.maxBy { it.length }, fontSize = 17.sp)
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            Column(horizontalAlignment = Alignment.End) {
                Text(stringResource(R.string.ik_tally_now) + " " + res.getQuantityString(R.plurals.ik_tally_boxes, 888, 888), fontSize = 22.sp)
                Text("▲ +88 " + stringResource(R.string.ik_tally_best, 888), fontSize = 14.sp)
                Text(stringResource(R.string.ik_tally_best_hint), fontSize = 12.sp)
            }
        }
        Text(
            listOf(
                stringResource(R.string.ik_tally_height_weight, "1,888", "1888,88"),
                stringResource(R.string.ik_tally_fill, 100),
                stringResource(R.string.ik_tally_limit_weight, "1888,88"),
            ).joinToString(" · "),
            fontSize = 13.sp,
        )
    }
}

@Composable
private fun TallyContent(vm: PaletaViewModel, comma: Boolean, st: com.blacklaunch.intrivo.intake.pack.Stack, bestHint: Boolean) {
    val ok = vm.allOk && st.boxes > 0 && st.layersByHeight > 0
    val total = st.boxes
    var last by remember { mutableStateOf<Int?>(null) }
    var delta by remember { mutableStateOf(0) }
    var deltaShown by remember { mutableStateOf(false) }
    LaunchedEffect(total, ok) {
        if (!ok) return@LaunchedEffect
        val before = last
        last = total
        if (before != null && before != total) {
            delta = total - before
            deltaShown = true
            kotlinx.coroutines.delay(TALLY_DELTA_MS)
            deltaShown = false
        }
    }
    val shownTotal by androidx.compose.animation.core.animateIntAsState(total, tween(320), label = "tally")
    val density = androidx.compose.ui.platform.LocalDensity.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        when {
            st.layersByHeight == 0 -> Text(stringResource(R.string.ik_summary_too_tall, Num.metres(vm.effectiveHeight, comma)), color = Oled.Danger, fontSize = 15.sp, modifier = Modifier.weight(1f))
            st.boxes == 0 -> Text(stringResource(R.string.ik_summary_too_heavy), color = Oled.Danger, fontSize = 15.sp, modifier = Modifier.weight(1f))
            !vm.allOk -> Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.ik_tally_fix), color = Oled.Danger, fontSize = 17.sp)
                Text(stringResource(R.string.ik_tally_fix_sub), color = Oled.TextSecondary, fontSize = 13.sp)
            }
            else -> Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                // Угорі — з чого складається (ліворуч) і скільки зараз / найкраще (праворуч). Не вміщаються поруч
                // (польська, моноширинний шрифт) — назва зверху на всю ширину, підсумок під нею праворуч: слова не рвуться.
                val headline = if (st.partial) stringResource(R.string.ik_tally_partial)
                else stringResource(R.string.ik_tally_per_layer, st.perLayer, androidx.compose.ui.res.pluralStringResource(R.plurals.ik_tally_layers, st.layers, st.layers))
                val nowLabel = stringResource(R.string.ik_tally_now)
                val boxesText = androidx.compose.ui.res.pluralStringResource(R.plurals.ik_tally_boxes, total, total)
                val totals: @Composable () -> Unit = {
                    // Праворуч — скільки зараз і скільки найкраще (два окремі рядки).
                    Column(horizontalAlignment = Alignment.End) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(stringResource(R.string.ik_tally_now), color = Oled.TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(end = 6.dp, bottom = 3.dp))
                            Text(androidx.compose.ui.res.pluralStringResource(R.plurals.ik_tally_boxes, shownTotal, shownTotal), color = Oled.TextPrimary, fontSize = 22.sp)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            // Зміна — на мить, ліворуч від «Найкраще»; місце під неї завжди є (табло не смикається).
                            val deltaAlpha by androidx.compose.animation.core.animateFloatAsState(if (deltaShown) 1f else 0f, tween(if (deltaShown) OPEN_MS else CLOSE_MS), label = "delta")
                            Text(
                                if (delta > 0) "▲ +$delta" else "▼ −${-delta}",
                                color = if (delta > 0) Oled.Confirm else Oled.Danger,
                                fontSize = 14.sp,
                                modifier = Modifier.padding(end = 8.dp).graphicsLayer { alpha = deltaAlpha },
                            )
                            val best = vm.bestTotal
                            if (total >= best) {
                                Text("✓ " + stringResource(R.string.ik_tally_is_best), color = Oled.Confirm, fontSize = 14.sp)
                            } else {
                                Text(stringResource(R.string.ik_tally_best, best), color = Oled.TextSecondary, fontSize = 14.sp)
                            }
                        }
                        // Менше за найкраще — як до нього повернутись (місце під рядок зарезервоване, табло не смикається).
                        if (bestHint && total < vm.bestTotal) Text(stringResource(R.string.ik_tally_best_hint), color = Oled.TextSecondary, fontSize = 12.sp)
                    }
                }
                androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
                    val base = androidx.compose.material3.LocalTextStyle.current
                    val need = with(density) {
                        (measurer.measure(headline, base.copy(fontSize = 15.sp), softWrap = false).size.width +
                            measurer.measure(nowLabel, base.copy(fontSize = 13.sp), softWrap = false).size.width +
                            measurer.measure(boxesText, base.copy(fontSize = 22.sp), softWrap = false).size.width).toDp() + 30.dp
                    }
                    if (need <= maxWidth) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(headline, color = Oled.TextPrimary, fontSize = 15.sp, modifier = Modifier.weight(1f))
                            Spacer(Modifier.width(12.dp))
                            totals()
                        }
                    } else {
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(headline, color = Oled.TextPrimary, fontSize = 15.sp)
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) { totals() }
                        }
                    }
                }
                // Під ними на всю ширину — подробиці одним абзацом (переноситься між частинами, не всередині слів).
                val bx = vm.box
                val parts = buildList {
                    add(stringResource(R.string.ik_tally_height_weight, Num.metres(st.heightMm, comma), Num.kilos(st.weightG, comma)))
                    if (bx != null && st.perLayer > 0) {
                        val fill = (st.perLayer.toLong() * bx.l * bx.w * 100 / (com.blacklaunch.intrivo.intake.pack.PALLET_L.toLong() * com.blacklaunch.intrivo.intake.pack.PALLET_W)).toInt().coerceAtMost(100)
                        add(stringResource(R.string.ik_tally_fill, fill))
                    }
                    add(
                        if (st.limit == com.blacklaunch.intrivo.intake.pack.Limit.Weight) {
                            stringResource(R.string.ik_tally_limit_weight, (vm.weightLimitG / 1000.0).let { if (it % 1.0 == 0.0) it.toLong().toString() else Num.kilos(vm.weightLimitG, comma) })
                        } else {
                            stringResource(R.string.ik_tally_limit_height, Num.metres(vm.effectiveHeight, comma))
                        },
                    )
                }
                Text(parts.joinToString(" · "), color = Oled.TextSecondary, fontSize = 13.sp)
            }
        }
    }
}

private const val TALLY_DELTA_MS = 2200L

/** Найнижчий кут камери при збиранні: нижче — тягати коробки по шару вже незручно. */
internal const val EDIT_PITCH_MIN = 10f
/** Зручні нахили для збирання, до яких докручується камера (90 — зверху, як 2D). */
internal val EDIT_PITCH_STOPS = floatArrayOf(10f, 30f, 50f, 90f)

/**
 * Згорнутий рядок: назва й коротко, що зараз діє (одним рядком під назвою); дотик — розгорнути [content].
 */
@Composable
private fun FoldRow(title: String, summary: String, open: Boolean, onToggle: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val haptics = LocalHaptics.current
    Column(Modifier.fillMaxWidth().pencilFrame(16.dp, seed = title.length + 40, alpha = 0.45f)) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { haptics.tap(); onToggle() }.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, color = Oled.TextPrimary, fontSize = 16.sp)
                Text(summary, color = Oled.TextSecondary, fontSize = 13.sp)
            }
            Spacer(Modifier.width(10.dp))
            Text(if (open) "↑" else "↓", color = Oled.TextSecondary, fontSize = 20.sp)
        }
        AnimatedVisibility(open, enter = fadeIn(tween(OPEN_MS)) + expandVertically(tween(OPEN_MS)), exit = fadeOut(tween(CLOSE_MS)) + shrinkVertically(tween(CLOSE_MS))) {
            Column(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
        }
    }
}

/**
 * Вибір із двох варіантів (замість перемикача): назва, дві однакові кнопки поруч і що означає вибране. [enabled] —
 * коли вибір зараз нічого не міняє (наприклад, на палеті лише один шар), — тьмяний і не натискається.
 */
@Composable
private fun TwoWay(title: String, left: String, right: String, rightSelected: Boolean, subtitle: String, enabled: Boolean = true, onPick: (right: Boolean) -> Unit) {
    val haptics = LocalHaptics.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp).alpha(if (enabled) 1f else 0.4f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, color = Oled.TextPrimary, fontSize = 16.sp)
        EqualRow(gap = 10.dp) {
            ChoiceChip(left, selected = !rightSelected) { if (enabled && rightSelected) { haptics.tap(); onPick(false) } }
            ChoiceChip(right, selected = rightSelected) { if (enabled && !rightSelected) { haptics.tap(); onPick(true) } }
        }
        Text(subtitle, color = Oled.TextSecondary, fontSize = 13.sp)
    }
}

/** Підказка помічника: позначка «?» і одне-два речення, що робити далі. */
@Composable
private fun HelperTip(text: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.Top) {
        Text("?", color = Oled.TextPrimary, fontSize = 13.sp, modifier = Modifier.pencilFrame(9.dp, seed = 23, alpha = 0.6f).padding(horizontal = 6.dp))
        Spacer(Modifier.width(8.dp))
        androidx.compose.animation.AnimatedContent(text, transitionSpec = { fadeIn(tween(OPEN_MS)) togetherWith fadeOut(tween(CLOSE_MS)) }, label = "tip", modifier = Modifier.weight(1f)) { t ->
            Text(t, color = Oled.TextSecondary, fontSize = 13.sp)
        }
    }
}

/** Скільки SKU такої самої коробки назвати в підказці. */
private const val SIMILAR_DOTS = 12
private const val SIMILAR_SHOWN = 3
