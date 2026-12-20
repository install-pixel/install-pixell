package com.blacklaunch.intrivo.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.imePadding
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blacklaunch.intrivo.DeliveryState
import com.blacklaunch.intrivo.R
import com.blacklaunch.intrivo.calc.CheckStatus
import com.blacklaunch.intrivo.calc.Docs
import com.blacklaunch.intrivo.data.Advice
import com.blacklaunch.intrivo.data.AdviceLine
import com.blacklaunch.intrivo.data.AdvicePhoto
import com.blacklaunch.intrivo.ui.theme.Oled
import com.blacklaunch.intrivo.ui.theme.pageBackground

/** Фото одного PA за видами: сторінки преадвайсу, наклейки палет, деліверки. */
data class AdvicePhotos(val pages: List<AdvicePhoto>, val labels: List<AdvicePhoto>, val notes: List<AdvicePhoto>) {
    val all: List<AdvicePhoto> get() = (pages + labels + notes).distinctBy { it.id }
}

fun DeliveryState.photosOf(a: Advice): AdvicePhotos {
    fun docPhotos(kind: Int) = others.filter { p -> docs.any { it.photoId == p.id && it.kind == kind && it.pa == a.number && a.number.isNotEmpty() } }
    return AdvicePhotos(photos.filter { it.adviceId == a.id }, docPhotos(Docs.LABEL), docPhotos(Docs.NOTE))
}

/**
 * Екран одного PA (з 0.5): угорі — мініатюри всіх його фото (сторінки, наклейки, деліверки; можна лишити один вид),
 * під ними — звіт помічниці й звірка кожного SKU з усіх джерел. Ті, на які треба глянути, — угорі, червоним; поруч —
 * «Взяти 80», «Не приїхало», «Фото». Дотик по рядку — екран SKU. Синя дія — «Приймати» (перший неприйнятий SKU).
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun AdviceScreen(
    state: DeliveryState,
    advice: Advice,
    onLine: (AdviceLine) -> Unit,
    onPhotos: (List<AdvicePhoto>, AdviceLine?) -> Unit,
    onTake: (AdviceLine, Long) -> Unit,
    onSkip: (AdviceLine, Boolean) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    /** «Змінити номер» — на виду, не лише в «⋯» (з 0.9.1). */
    onEdit: () -> Unit = {},
    /** SKU, якого камера не знайшла, — вписати вручну (з 0.7, раніше лише в меню PA). */
    onAddLine: () -> Unit = {},
    /** Закрита доставка — лише перегляд (0.9.3). */
    readOnly: Boolean = false,
    /** Довге утримання рядка SKU — меню: скасувати прийом, видалити (з 0.9.7; раніше «⋯» на екрані SKU). */
    onLineMenu: (AdviceLine) -> Unit = {},
    /** Довгий свайп уліво по SKU — видалити (з «Повернути», з 0.9.9.4): для хибних рядків, яким нема що виправляти. */
    onDeleteLine: (AdviceLine) -> Unit = {},
    /** Камера пошуку (з 0.9.9): знайдене — у пошук цього PA. */
    onCamera: (((String) -> Unit) -> Unit)? = null,
) {
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    BackHandler { if (searching || query.isNotEmpty()) { searching = false; query = "" } else onClose() }
    val comma = decimalComma()
    val haptics = LocalHaptics.current
    val photos = state.photosOf(advice)
    var kind by remember { mutableIntStateOf(0) }
    val shown = when (kind) { 1 -> photos.pages; 2 -> photos.labels; 3 -> photos.notes; else -> photos.all }
    val checks = remember(state.lines, state.docs, advice) { Docs.check(advice, state.lines, state.docs).lookFirst() }
    val next = checks.map { it.line }.filter { !it.done }.minByOrNull { it.lineNo * 1000L + it.id }

    Column(Modifier.fillMaxSize().blockTouches().pageBackground().then(modifier).screenTop().imePadding()) {
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = CALC_TOP, bottom = 8.dp)) {
            // Номер червоний лише тоді, коли проблема в номері; бракує сторінок — червоним лише рядок про сторінки (з 0.9.6.1).
            val look = com.blacklaunch.intrivo.calc.AdviceCheck.badNumber(advice, state.advices, state.lines)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (advice.number.isEmpty()) stringResource(R.string.advice_no_number) else stringResource(R.string.advice_title, advice.number),
                    color = if (look) Oled.Danger else Oled.TextPrimary, fontSize = 22.sp, maxLines = 2,
                    // Номер PA не біжить (з 0.9.9) — за потреби переноситься.
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (advice.kind == 0 && !readOnly) Row(
                    Modifier.padding(start = 10.dp).clip(RoundedCornerShape(10.dp)).clickable { onEdit() }.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlyphIcon(Glyph.Edit, null, tint = SelectedInk, size = 18.dp)
                    Text(stringResource(R.string.advice_change_number), color = SelectedInk, fontSize = 14.sp, modifier = Modifier.padding(start = 4.dp))
                }
            }
            adviceIssues(advice, state.advices, state.lines, state.docs).forEach { Text(it, color = Oled.Danger, fontSize = 14.sp) }
            advicePagesCovered(advice, state.lines, state.docs)?.let { Text(it, color = Oled.TextSecondary, fontSize = 14.sp) }
            val done = checks.count { it.line.done }
            val sub = buildList {
                add(stringResource(R.string.adv_skus_done, done, checks.size))
                if (advice.fromDocs) add(stringResource(R.string.advice_from_docs))
            }
            Text(sub.joinToString(" · "), color = Oled.TextSecondary, fontSize = 14.sp)
        }
        Column(Modifier.weight(1f).bouncyScroll(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Види фото: «Усі» і ті, що є.
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChoiceChip(stringResource(R.string.adv_cat_all, photos.all.size), selected = kind == 0) { kind = 0 }
                if (photos.pages.isNotEmpty()) ChoiceChip(stringResource(R.string.adv_cat_advice, photos.pages.size), selected = kind == 1) { kind = 1 }
                if (photos.labels.isNotEmpty()) ChoiceChip(stringResource(R.string.adv_cat_labels, photos.labels.size), selected = kind == 2) { kind = 2 }
                if (photos.notes.isNotEmpty()) ChoiceChip(stringResource(R.string.adv_cat_notes, photos.notes.size), selected = kind == 3) { kind = 3 }
            }
            if (shown.isEmpty()) {
                FieldHint(stringResource(R.string.adv_no_photos), Modifier.padding(horizontal = 20.dp))
            } else {
                LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(shown, key = { it.id }) { p ->
                        Thumb(p, tag = when (p) { in photos.pages -> R.string.adv_tag_page; in photos.labels -> R.string.adv_tag_label; else -> R.string.adv_tag_note }, state = state) {
                            haptics.tap()
                            // Торкнутий — першим, далі решта в тому ж порядку.
                            onPhotos(listOf(p) + shown.filter { it.id != p.id }, null)
                        }
                    }
                }
            }
            // Прийнято не все, а SKU вже брали: знайди решту або запиши в брак — перед тим як закрити PA.
            val shortSkus = state.lines.filter { l ->
                l.adviceId == advice.id && !l.done && l.received > 0
            }.size
            if (shortSkus > 0) Text(
                stringResource(R.string.adv_short_left, shortSkus), color = Oled.Accent, fontSize = 15.sp,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            // Звіт помічниці — завжди (це не підказка «що далі», а що я побачила).
            HelperTip(report(state, advice, checks, photos), Modifier.padding(horizontal = 16.dp), ink = if (checks.any { it.needsLook }) Oled.Danger else Oled.TextSecondary)
            // Пошук у цьому PA (з 0.8): за кінцем SKU чи будь-де в ньому; з 0.9.4.3 — і за номером лінії («130»).
            val shownChecks = if (query.isEmpty()) checks else checks.filter {
                com.blacklaunch.intrivo.calc.Deliveries.match(it.line.sku, query) > 0 || (it.line.lineNo > 0 && it.line.lineNo.toString() == query.trim())
            }
            if (query.isNotEmpty() && shownChecks.isEmpty()) FieldHint(stringResource(R.string.search_none, query), Modifier.padding(horizontal = 20.dp))
            shownChecks.forEach { c ->
                val l = c.line
                SwipeRow(l.id, !readOnly, { onDeleteLine(l) }) { Column(
                    Modifier
                        .fillMaxWidth()
                        .combinedClickable(
                            onClick = { haptics.tap(); onLine(l) },
                            onLongClick = if (readOnly) null else ({ haptics.longPress(); onLineMenu(l) }),
                        )
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) { CheckCircle(l.done) }
                        val ink = when { c.needsLook -> Oled.Danger; l.done -> Oled.TextSecondary; else -> Oled.TextPrimary }
                        // SKU — головне, жирним; лінія — поруч звичайним (з 0.9.9.3); номери стоять, біжить лише назва,
                        // з відступом і туманом на краях.
                        Text(l.sku.ifEmpty { "—" }, color = ink, fontSize = 16.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 6.dp))
                        if (l.lineNo > 0) Text(" · " + stringResource(R.string.row_line, l.lineNo), color = if (c.needsLook) Oled.Danger else Oled.TextSecondary, fontSize = 15.sp, maxLines = 1, softWrap = false)
                        if (l.description.isNotEmpty()) Text(
                            l.description, color = if (c.needsLook) Oled.Danger else Oled.TextSecondary, fontSize = 15.sp, maxLines = 1,
                            modifier = Modifier.weight(1f).padding(start = 6.dp).fadedMarquee(),
                        )
                    }
                    Text(checkSources(c, comma), color = Oled.TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(start = 38.dp))
                    LineFacts(l, state.receipts, state.discrepancies, Modifier.padding(start = 38.dp))
                    if (!readOnly) CheckNote(
                        c, comma,
                        onTake = { haptics.confirm(); onTake(l, it) },
                        onSkip = { haptics.tap(); onSkip(l, it) },
                        onPhotos = { haptics.tap(); onPhotos(photosFor(state, photos, l), l) },
                        modifier = Modifier.padding(start = 38.dp),
                    )
                } }
            }
            if (!readOnly) SheetButton(stringResource(R.string.add_sku_manual), { onAddLine() }, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            if (Helper.on) HelperTip(stringResource(R.string.tip_advice), Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        }
        // Пошук у цьому PA — лупою (з 0.9.4.2), на місці нижньої смужки; над клавіатурою — `imePadding()` кореня (з 0.9.9).
        if (searching || query.isNotEmpty()) SearchBar(
            query, { query = it.filter { c -> c.isLetterOrDigit() }.take(20) }, stringResource(R.string.search_hint), { searching = false; query = "" },
            Modifier.screenBottom(),
            onCamera = onCamera?.let { cam -> { cam { found -> query = found; searching = true } } },
        )
        else if (readOnly) ActionBar(onBack = onClose, onSearch = { searching = true }, modifier = Modifier.screenBottom())
        else ActionBar(
            onSearch = { searching = true },
            action = stringResource(R.string.adv_receive),
            onAction = { next?.let(onLine) },
            onBack = onClose,
            enabled = next != null,
            modifier = Modifier.screenBottom(),
        )
    }
}

/** «є стор. 2 з 3» — які сторінки є; усі — «3 стор.». */
@Composable
fun pagesText(a: Advice): String {
    val seen = a.seen.filter { it in 1..a.pages }.distinct().sorted()
    return if (seen.size >= a.pages) stringResource(R.string.advice_pages_all, a.pages)
    else stringResource(R.string.advice_pages, seen.joinToString(", ").ifEmpty { "—" }, a.pages)
}

/** Що з PA не так — рядками для екрана (номер; сторінки). */
@Composable
fun adviceIssues(a: Advice, all: List<Advice>, lines: List<AdviceLine>, docs: List<com.blacklaunch.intrivo.data.DocLine>): List<String> = buildList {
    if (a.kind != 0) return@buildList
    if (a.number.isEmpty()) add(stringResource(R.string.advice_number_missing))
    else if (com.blacklaunch.intrivo.calc.AdviceCheck.suspicious(a, all, lines)) add(stringResource(R.string.advice_odd_number, a.number.length))
    // Бракує сторінок — червоним, доки їх не знято чи не замінила повна деліверка (з 1.0).
    val missing = com.blacklaunch.intrivo.calc.AdviceCheck.pagesMissing(a, lines, docs)
    if (missing.isNotEmpty()) add(stringResource(R.string.advice_missing_pages, missing.joinToString(", ")))
}

/** Сірим (з 1.0): сторінок бракує, але все є в повній деліверці — нагадування, не помилка. */
@Composable
fun advicePagesCovered(a: Advice, lines: List<AdviceLine>, docs: List<com.blacklaunch.intrivo.data.DocLine>): String? =
    if (a.kind == 0 && com.blacklaunch.intrivo.calc.AdviceCheck.missingPages(a).isNotEmpty() && com.blacklaunch.intrivo.calc.AdviceCheck.pagesCovered(a, lines, docs))
        stringResource(R.string.advice_pages_covered) else null

/** Фото, де є цей SKU: сторінка преадвайсу з рядком, наклейки й деліверки з ним. Фото рядка — першим. */
fun photosFor(state: DeliveryState, photos: AdvicePhotos, l: AdviceLine): List<AdvicePhoto> {
    val withSku = photos.all.filter { p -> p.id == l.photoId || (l.sku.isNotEmpty() && state.docs.any { it.photoId == p.id && it.sku == l.sku }) }
    return (withSku + photos.pages).distinctBy { it.id }
}

@Composable
private fun report(state: DeliveryState, advice: Advice, checks: List<com.blacklaunch.intrivo.calc.LineCheck>, photos: AdvicePhotos): String {
    val parts = mutableListOf<String>()
    state.paFixes.filter { it.to == advice.number }.forEach { parts += stringResource(R.string.rep_fix, it.read, it.to) }
    val look = checks.count { it.needsLook }
    val compared = checks.count { it.status != CheckStatus.NO_DOCS }
    parts += when {
        // PA, складений з цих самих документів, — звіряти його з ними нема сенсу (це те саме джерело).
        advice.fromDocs && !hasOther(state, advice) -> if (look > 0) stringResource(R.string.rep_from_docs_look, look) else stringResource(R.string.rep_from_docs)
        photos.labels.isEmpty() && photos.notes.isEmpty() -> stringResource(R.string.rep_none)
        look > 0 -> stringResource(R.string.rep_look, compared, look)
        else -> stringResource(R.string.rep_ok, compared)
    }
    if (photos.notes.isNotEmpty() && !Docs.noteComplete(advice.number, state.docs)) parts += stringResource(R.string.rep_note_partial)
    // Таблиці не прочитала (розмите, далеко, тінь) — не тупик: що зробити далі (з 0.9.4.3).
    if (checks.isEmpty()) parts += stringResource(R.string.rep_no_lines)
    val skipped = checks.count { it.status == CheckStatus.SKIPPED }
    if (skipped > 0) parts += stringResource(R.string.rep_skipped, skipped)
    return parts.joinToString(" ")
}

/** Чи є до PA з документів ще одне джерело (і наклейки, і деліверка) — тоді звірка має сенс. */
private fun hasOther(state: DeliveryState, a: Advice): Boolean {
    val kinds = state.docs.filter { it.pa == a.number }.map { it.kind }.toSet()
    return Docs.LABEL in kinds && Docs.NOTE in kinds
}

/** Мініатюра фото з підписом виду внизу. */
@Composable
private fun Thumb(p: AdvicePhoto, tag: Int, state: DeliveryState? = null, onClick: () -> Unit) {
    val pic = photoBitmap(p.path, THUMB_PX)
    val bitmap = pic.bitmap
    val pallet = palletOf(state, p)
    Column(Modifier.width(THUMB_DP.dp).clickable { if (pic.failed) pic.retry() else onClick() }, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(THUMB_DP.dp).clip(RoundedCornerShape(10.dp)).background(Oled.TextSecondary.copy(alpha = 0.15f))) {
            if (bitmap != null) {
                val image = remember(bitmap) { bitmap.asImageBitmap() }
                Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else if (pic.failed) {
                // Не відкрилось — значок «ще раз» замість вічного очікування (з 0.9.1).
                GlyphIcon(Glyph.Undo, stringResource(R.string.photo_failed), tint = Oled.TextSecondary, size = 22.dp, modifier = Modifier.align(Alignment.Center))
            }
            // Номер палети — великим, як маркером на палеті (з 0.8).
            pallet?.let { PalletBadge(it, Modifier.align(Alignment.TopStart).padding(4.dp), size = 32.dp) }
        }
        Text(
            pallet?.let { stringResource(R.string.photo_pallet, it) } ?: stringResource(tag),
            color = if (pallet != null) Oled.TextPrimary else Oled.TextSecondary, fontSize = 12.sp, maxLines = 1, modifier = Modifier.height(18.dp),
        )
    }
}

private const val THUMB_DP = 84
private const val THUMB_PX = 360
