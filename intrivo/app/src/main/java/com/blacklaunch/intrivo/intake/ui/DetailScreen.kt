package com.blacklaunch.intrivo.intake.ui

import com.blacklaunch.intrivo.ui.*
import com.blacklaunch.intrivo.ui.theme.*

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blacklaunch.intrivo.R
import com.blacklaunch.intrivo.intake.data.ProductCard
import com.blacklaunch.intrivo.intake.pack.Layout
import com.blacklaunch.intrivo.intake.pack.Num
import com.blacklaunch.intrivo.intake.plan
import com.blacklaunch.intrivo.intake.longReach
import com.blacklaunch.intrivo.ui.theme.Oled
import com.blacklaunch.intrivo.ui.theme.pageBackground
import com.blacklaunch.intrivo.intake.view

/**
 * Збережена картка на весь екран — повністю, як її рахували: розкладка шару, бланк, обмеження. «Редагувати» —
 * виправити цю картку; «Нова за зразком» — усе, крім SKU, для іншого товару. «⋯» — поділитися, видалити.
 */
@Composable
fun DetailScreen(card: ProductCard, onBack: () -> Unit, onEdit: () -> Unit, onTemplate: () -> Unit, onShare: () -> Unit, onDelete: () -> Unit) {
    val comma = decimalComma()
    var menu by remember { mutableStateOf(false) }
    val backdrop = backdropAmount(menu)
    BackHandler { onBack() }
    Box(Modifier.fillMaxSize().pageBackground().clickable(interactionSource = null, indication = null) {}) {
        Column(Modifier.fillMaxSize().backdrop(backdrop).screenTop().screenBottom()) {
            // Угорі — лише читати (THEMES.md 15.3): назва картки. «Назад» і «⋯» — унизу, під пальцем.
            Text(
                card.sku.ifBlank { stringResource(R.string.ik_no_sku) },
                color = Oled.TextPrimary,
                fontSize = 20.sp,
                modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 8.dp),
            )
            Column(
                Modifier.weight(1f).bouncyScroll().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SectionTitle(stringResource(R.string.ik_section_layout))
                val layout = remember(card.layout) { Layout.decode(card.layout) }
                var view3d by remember { mutableStateOf(true) }
                val layout2 = remember(card.layout2) { card.layout2?.let { Layout.decode(it) } }
                var showSecond by remember { mutableStateOf(false) }
                EqualWidthRow(Modifier.fillMaxWidth()) {
                    ChoiceChip(stringResource(R.string.ik_view_top), selected = !view3d) { view3d = false }
                    ChoiceChip(stringResource(R.string.ik_view_3d), selected = view3d) { view3d = true }
                }
                Box(Modifier.fillMaxWidth().pencilFrame(18.dp, seed = 51, alpha = 0.5f).padding(6.dp)) {
                    if (view3d) {
                        Pallet3D(layout, card.plan, card.boxH, layers = if (card.partial) 0 else card.layers, extra = if (card.partial) card.boxes else 0, layout2 = layout2, heightLimit = card.heightLimit, reachX = card.longReach)
                    } else {
                        PalletView(if (showSecond && layout2 != null) layout2 else layout, card.plan, card.overhang, check = null, reachX = card.longReach)
                    }
                }
                // Другий шар розкладено інакше — можна подивитись кожен.
                if (layout2 != null && !view3d) {
                    EqualWidthRow(Modifier.fillMaxWidth()) {
                        ChoiceChip(stringResource(R.string.ik_layer_1), selected = !showSecond) { showSecond = false }
                        ChoiceChip(stringResource(R.string.ik_layer_2), selected = showSecond) { showSecond = true }
                    }
                }
                Text(
                    (
                        (if (card.customLayout) stringResource(R.string.ik_status_custom, card.perLayer) else stringResource(R.string.ik_status_auto, card.perLayer)) +
                            (if (card.overhang > 0) " · " + stringResource(R.string.ik_overhang_option, Num.cm(card.overhang, comma)) else "")
                        ).replaceFirstChar { it.uppercase() },
                    color = Oled.TextPrimary.copy(alpha = 0.9f),
                    fontSize = 15.sp,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                Spacer(Modifier.height(4.dp))
                SectionTitle(stringResource(R.string.ik_section_result))
                ResultCard(card.view())
                WindowHint(
                    stringResource(
                        R.string.ik_detail_limits,
                        Num.metres(card.heightLimit, comma),
                        if (card.weightLimitG % 1000 == 0L) (card.weightLimitG / 1000).toString() else Num.kilos(card.weightLimitG, comma),
                        if (card.overhang == 0) stringResource(R.string.ik_overhang_none_short) else Num.cm(card.overhang, comma) + " " + stringResource(R.string.ik_unit_cm),
                    ),
                )
                Spacer(Modifier.height(8.dp))
            }
            // Дві дії: виправити цю картку (синя — головна) або взяти її як зразок для іншого SKU.
            EqualRow(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp), gap = 10.dp) {
                SheetButton(stringResource(R.string.ik_template), onTemplate)
                SheetButton(stringResource(R.string.ik_edit), onEdit, tone = Tone.Confirm)
            }
            // «⋯» ліворуч і «Назад» праворуч — в одному ряду внизу, як на всіх екранах.
            BackBar(onBack, onMore = { menu = true })
        }
        if (menu) {
            // Меню дій — знизу, до пальця (THEMES.md 15.3).
            SheetDialog(onDismissRequest = { menu = false }, title = card.sku.ifBlank { stringResource(R.string.ik_no_sku) }, menu = true) {
                MenuRow(Glyph.Edit, stringResource(R.string.ik_edit), { menu = false; onEdit() })
                MenuRow(Glyph.Copy, stringResource(R.string.ik_template), { menu = false; onTemplate() })
                MenuRow(Glyph.Share, stringResource(R.string.ik_share), { menu = false; onShare() })
                MenuRow(Glyph.Delete, stringResource(R.string.delete), { menu = false; onDelete() }, tone = Tone.Danger)
            }
        }
    }
}
