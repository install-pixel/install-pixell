package com.blacklaunch.intrivo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import kotlinx.coroutines.flow.map
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blacklaunch.intrivo.DeliveryState
import com.blacklaunch.intrivo.Overview
import com.blacklaunch.intrivo.R
import com.blacklaunch.intrivo.calc.Deliveries
import com.blacklaunch.intrivo.calc.Display
import com.blacklaunch.intrivo.calc.DocIssue
import com.blacklaunch.intrivo.calc.Docs
import com.blacklaunch.intrivo.calc.Pallets
import com.blacklaunch.intrivo.calc.ShiftFact
import com.blacklaunch.intrivo.calc.DeliverySummary
import com.blacklaunch.intrivo.calc.Shifts
import com.blacklaunch.intrivo.calc.WorkTime
import com.blacklaunch.intrivo.calc.pallets
import com.blacklaunch.intrivo.data.Advice
import com.blacklaunch.intrivo.data.AdviceLine
import com.blacklaunch.intrivo.data.Delivery
import com.blacklaunch.intrivo.ui.theme.Oled
import kotlinx.coroutines.delay
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Вага для людей: «1 089,7». */
fun kgText(kg: Double, comma: Boolean): String {
    val scale = if (kg >= 100) 0 else 1
    return Display.number(BigDecimal(kg).setScale(scale, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString(), comma)
}

/** Вага коротко: до тонни — «540 кг», далі — «1,09 т». */
@Composable
fun massText(kg: Double, comma: Boolean): String =
    if (kg < 1000) stringResource(R.string.kg_approx, kgText(kg, comma))
    else stringResource(R.string.tons_approx, Display.number(BigDecimal(kg / 1000).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString(), comma))

internal fun n(v: Long, comma: Boolean) = Display.number(v.toString(), comma)

internal fun clock(time: Long): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(time))

internal fun dayText(time: Long): String = SimpleDateFormat("dd.MM", Locale.getDefault()).format(Date(time))

@Composable
internal fun durationText(ms: Long): String {
    val (h, m) = Shifts.hoursMinutes(ms)
    return if (h > 0) stringResource(R.string.duration_hm, h, m) else stringResource(R.string.duration_m, m)
}

/** Поточний час, що оновлюється (для «триває»). */
@Composable
internal fun ticking(): Long {
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(15_000)
            value = System.currentTimeMillis()
        }
    }
    return now
}

/** «За зміну»: зміна, у яку зараз [now], і що в ній прийнято (за фактом — прийоми в її межах); null — поза змінами. */
internal fun shiftNow(overview: Overview?, now: Long): ShiftFact? {
    val o = overview ?: return null
    val shift = Shifts.of(now) ?: return null
    return Deliveries.shiftFact(shift.number, Shifts.bounds(shift, now), o.receipts)
}

/**
 * Доставка (контейнер). Немає — «Нова доставка» посередині внизу. Є — пошук унизу (4 останні цифри SKU чи PA,
 * штрихкод або цифри з фото), підсумок з часом, «Цікаво» (доставка й зміна) і картки преадвайсів. Дотик до SKU —
 * екран SKU. Унизу: «⋯» і посередині синя «Додати преадвайс».
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun DeliveryPage(
    state: DeliveryState?,
    overview: Overview?,
    query: String,
    onQuery: (String) -> Unit,
    onCamera: () -> Unit,
    onNew: () -> Unit,
    onAddPhotos: () -> Unit,
    onAdvice: (Advice) -> Unit,
    onLine: (AdviceLine) -> Unit,
    onOthers: (List<com.blacklaunch.intrivo.data.AdvicePhoto>) -> Unit,
    onFromDocs: (String) -> Unit,
    onAddLine: ((Advice, String) -> Unit)? = null,
    onProtocol: ((String?) -> Unit)? = null,
    onAddAdvice: (() -> Unit)? = null,
    onBack: () -> Unit = {},
    onAdviceMenu: ((Advice) -> Unit)? = null,
    onDeleteAdvice: ((Advice) -> Unit)? = null,
    onDeleteLine: ((AdviceLine) -> Unit)? = null,
    /** PA без преадвайсу (з 0.9.9.7): виправити номер у документах / прибрати з «На перевірку». */
    onFixDocs: ((List<Long>, String) -> Unit)? = null,
    onDismissDocs: ((List<Long>, String) -> Unit)? = null,
    /** Непрочитані фото з «На перевірку» — свайпом (з 0.9.9.8). */
    onDeletePhotos: ((List<com.blacklaunch.intrivo.data.AdvicePhoto>) -> Unit)? = null,
    /** Скільки фото цієї доставки ще читається. */
    reading: Int = 0,
) {
    val comma = decimalComma()
    val now = ticking()
    var searching by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    androidx.activity.compose.BackHandler(enabled = searching && query.isEmpty()) { searching = false }
    Column(Modifier.fillMaxSize()) {
        if (state != null) {
            val list = rememberLazyListState()
            // PA згорнуті (з 0.9.6): розгорнуті — пам'ятаємо для кожної доставки окремо.
            var expanded by androidx.compose.runtime.saveable.rememberSaveable(state.delivery.id) { androidx.compose.runtime.mutableStateOf(listOf<Long>()) }
            LazyColumn(
                state = list,
                modifier = Modifier.weight(1f).fadingEdges(list).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                deliveryItems(
                    state, overview, now, query, comma, onAdvice, onLine, onOthers, onFromDocs, onAddLine, onProtocol,
                    expanded = expanded.toSet(), onToggle = { id -> expanded = if (id in expanded) expanded - id else expanded + id },
                    onAddAdvice = onAddAdvice.takeIf { state.delivery.closedAt == null },
                    onAdviceMenu = onAdviceMenu,
                    onDeleteAdvice = onDeleteAdvice.takeIf { state.delivery.closedAt == null },
                    onDeleteLine = onDeleteLine.takeIf { state.delivery.closedAt == null },
                    onFixDocs = onFixDocs, onDismissDocs = onDismissDocs, reading = reading,
                    onDeletePhotos = onDeletePhotos.takeIf { state.delivery.closedAt == null },
                )
                item(key = "end") { Spacer(Modifier.height(12.dp)) }
            }
        }
        // Пошук — лупою (з 0.9.4.2): розгортається на місці нижньої смужки; кнопки — на тих самих місцях, що скрізь.
        if (searching || query.isNotEmpty()) SearchBar(
            query, { onQuery(it.filter { c -> c.isLetterOrDigit() }.take(20)) }, stringResource(R.string.search_hint),
            { searching = false; onQuery("") }, onCamera = onCamera,
        )
        else ActionBar(
            stringResource(R.string.delivery_add_advice), onAction = onAddPhotos, onBack = onBack,
            onSearch = if (state != null) ({ searching = true }) else null,
        )
    }
}

/**
 * Вміст доставки для списку (і для перегляду з історії): підсумок, «Цікаво», картки. З пошуком — лише збіги:
 * спершу за кінцем номера, далі — будь-де; знайдене підсвічене.
 */
internal fun LazyListScope.deliveryItems(
    state: DeliveryState,
    overview: Overview?,
    now: Long,
    query: String,
    comma: Boolean,
    onAdvice: (Advice) -> Unit,
    onLine: (AdviceLine) -> Unit,
    onOthers: (List<com.blacklaunch.intrivo.data.AdvicePhoto>) -> Unit = {},
    onFromDocs: ((String) -> Unit)? = null,
    onAddLine: ((Advice, String) -> Unit)? = null,
    onProtocol: ((String?) -> Unit)? = null,
    /** Розгорнуті PA (з 0.9.6); null — усі розгорнуті (без стрілок). */
    expanded: Set<Long>? = null,
    onToggle: (Long) -> Unit = {},
    onAddAdvice: (() -> Unit)? = null,
    /** Довге утримання шапки PA — меню PA (з 0.9.8; раніше «⋯» на екрані PA). */
    onAdviceMenu: ((Advice) -> Unit)? = null,
    /** Довгий свайп уліво — видалити PA / SKU з «Повернути» (з 0.9.9.4); null — без свайпу (історія). */
    onDeleteAdvice: ((Advice) -> Unit)? = null,
    onDeleteLine: ((AdviceLine) -> Unit)? = null,
    onFixDocs: ((List<Long>, String) -> Unit)? = null,
    onDismissDocs: ((List<Long>, String) -> Unit)? = null,
    reading: Int = 0,
    onDeletePhotos: ((List<com.blacklaunch.intrivo.data.AdvicePhoto>) -> Unit)? = null,
) {
    val byAdvice = state.lines.groupBy { it.adviceId }
    val byLine = state.receipts.groupBy { it.lineId }
    // Звірка з наклейками й деліверкою (з 0.5) — для позначок у рядках і «подивись N» у шапці PA.
    val checks = state.advices.flatMap { a -> com.blacklaunch.intrivo.calc.Docs.check(a, byAdvice[a.id].orEmpty(), state.docs) }.associateBy { it.line.id }
    fun look(a: Advice) = byAdvice[a.id].orEmpty().count { checks[it.id]?.needsLook == true }
    fun row(l: AdviceLine, a: Advice, lines: List<AdviceLine>, highlight: Boolean, modifier: Modifier = Modifier, onTap: () -> Unit): @Composable () -> Unit = {
        LineRow(l, Deliveries.layout(l, state.delivery), byLine[l.id].orEmpty(), comma, highlight, onTap, checks[l.id], sources = query.isNotEmpty(), discrepancies = state.discrepancies, modifier = modifier)
    }
    if (query.isEmpty()) {
        val summary = Deliveries.summary(state.delivery, state.advices, state.lines, state.receipts)
        item(key = "summary") { Summary(state.delivery, summary, now, comma, state.lines.filter { it.newProduct }, state.receipts.map { it.at }) }
        // Фото ще читаються (з 0.9.9.7) — тихим рядком; можна вийти, вони однаково дочитаються.
        if (reading > 0) item(key = "reading") {
            Text(stringResource(R.string.reading_left, reading), color = Oled.TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
        }
        // «Цікаво» і «За зміну» в доставці не показуємо (з 0.9.9.3 — лише на головному).
        // «На перевірку» (з 0.9.6): усе нерозпізнане й сумнівне з фото — угорі, дотик веде туди, де виправити.
        if (reviewNeeded(state, checks.values)) item(key = "review") { ReviewCard(state, checks.values.toList(), comma, onAdvice, onFromDocs, onOthers, onFixDocs, onDismissDocs, onDeletePhotos) }
        // Протоколи невідповідності — блоком, за PA (з 0.9.6); дотик — бланк цього PA.
        val onSheet = state.discrepancies.filter { com.blacklaunch.intrivo.data.Discrepancy.onProtocol(it.kind) }
        if (onSheet.isNotEmpty() && onProtocol != null) item(key = "protocol") { ProtocolsCard(onSheet, comma, onProtocol) }
        if (state.others.isNotEmpty()) item(key = "others") { OthersCard(state, onPhotos = onOthers) { onOthers(state.others) } }
        // Ще не прийняті PA — угорі, прийняті — нижче (з 0.9.9.3): робота завжди перед очима.
        state.advices.asReversed().sortedBy { a -> byAdvice[a.id].orEmpty().let { it.isNotEmpty() && it.all { l -> l.done } } }.forEach { a ->
            val lines = byAdvice[a.id].orEmpty()
            val open = expanded?.let { a.id in it }
            item(key = "a${a.id}") {
                SwipeRow(a.id, onDeleteAdvice != null, { onDeleteAdvice?.invoke(a) }, Modifier.animateItem()) {
                    AdviceHeader(
                        a, lines, state.photos.count { it.adviceId == a.id }, comma, highlight = false, look = look(a), all = state.advices, docs = state.docs,
                        open = open, onToggle = { onToggle(a.id) },
                        onLongClick = onAdviceMenu?.let { m -> { m(a) } },
                    ) { onAdvice(a) }
                }
            }
            // Згортання (з 0.9.9.4): рядки зникають одразу, без згасання — інакше шапки нижче наїжджали на них.
            if (open != false) items(lines, key = { "l${it.id}" }) { l ->
                SwipeRow(l.id, onDeleteLine != null, { onDeleteLine?.invoke(l) }, Modifier.animateItem(fadeOutSpec = null).padding(start = if (open == null) 0.dp else 18.dp)) {
                    row(l, a, lines, false) { onLine(l) }()
                }
            }
        }
        // PA, якого камера не знайшла, — вручну (з 0.9.6); SKU додаються вже в самому PA.
        if (onAddAdvice != null) item(key = "add_pa") {
            SheetButton(stringResource(R.string.add_pa_manual), onAddAdvice, modifier = Modifier.fillMaxWidth().padding(top = 14.dp))
        }
        // Помічниця: що робити далі (вимикається в Налаштуваннях).
        if (Helper.on && state.delivery.closedAt == null) item(key = "tip") {
            HelperTip(
                stringResource(
                    when {
                        state.advices.isEmpty() -> R.string.tip_delivery_empty
                        checks.values.any { it.needsLook } -> R.string.tip_delivery_look
                        else -> R.string.tip_delivery
                    },
                ),
                Modifier.padding(top = 16.dp, bottom = 8.dp),
            )
        }
    } else {
        // Пошук: PA за номером — з усіма рядками; інакше — лише SKU, що підходять.
        val found = state.advices.mapNotNull { a ->
            val lines = byAdvice[a.id].orEmpty()
            val am = Deliveries.match(a.number, query)
            val lm = lines.map { it to Deliveries.match(it.sku, query) }.filter { it.second > 0 }
            val best = maxOf(am, lm.maxOfOrNull { it.second } ?: 0)
            if (best == 0) null else Triple(a, if (am > 0) lines.map { it to 0 } else lm.sortedByDescending { it.second }, Pair(best, am > 0))
        }.sortedByDescending { it.third.first }
        if (found.isEmpty()) item(key = "none") {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.search_none, query), color = Oled.TextSecondary, fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(24.dp))
                // Камера не знайшла цього SKU — додати вручну в потрібний PA (повний номер — одразу вписаний).
                if (onAddLine != null) state.advices.filter { it.kind == 0 }.take(6).forEach { a ->
                    SheetButton(
                        stringResource(R.string.add_sku_to, if (a.number.isEmpty()) "—" else a.number),
                        { onAddLine(a, if (query.length >= 8 && query.all(Char::isDigit)) query else "") },
                    )
                }
            }
        }
        found.forEach { (a, lines, m) ->
            val all = byAdvice[a.id].orEmpty()
            item(key = "a${a.id}") { AdviceHeader(a, all, state.photos.count { it.adviceId == a.id }, comma, highlight = m.second, look = look(a), all = state.advices, docs = state.docs) { onAdvice(a) } }
            items(lines, key = { "l${it.first.id}" }) { (l, lm) -> row(l, a, all, lm > 0) { onLine(l) }() }
        }
    }
}

/**
 * Головне: назва й час; великим — SKU прийнято з усіх; нижче — PA готові, палети ONEWAY і вузики CRTN (з прийомів),
 * вага за преадвайсами; прогноз палет — лише для SKU, які розкладаємо з контейнера.
 */
@Composable
private fun Summary(d: Delivery, s: DeliverySummary, now: Long, comma: Boolean, newLines: List<AdviceLine> = emptyList(), events: List<Long> = emptyList()) {
    // Нові продукти (з 0.9.7): скільки NEW PRODUCT у преадвайсах і на скількі вже є картка в INTAKE.
    val context = androidx.compose.ui.platform.LocalContext.current
    val cardSkus by androidx.compose.runtime.remember {
        com.blacklaunch.intrivo.intake.data.CardDatabase.get(context).cards().all()
            .map { list -> list.map { it.sku.trim() }.filter { it.isNotEmpty() }.toSet() }
    }.collectAsState(emptySet())
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .pencilFrame(20.dp, seed = 71, alpha = 0.7f, frost = Oled.palette.frost)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(d.title(), color = Oled.TextPrimary, fontSize = 18.sp, maxLines = 1, modifier = Modifier.marquee())
        TimeLines(d, now, events)
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 6.dp)) {
            Text(stringResource(R.string.summary_skus), color = Oled.TextPrimary, fontSize = 18.sp, modifier = Modifier.weight(1f).padding(bottom = 8.dp))
            Text(s.skusDone.toString(), color = Oled.TextPrimary, fontSize = 44.sp)
            Text(" / " + s.skus, color = Oled.TextSecondary, fontSize = 22.sp, modifier = Modifier.padding(bottom = 6.dp))
        }
        Text(stringResource(R.string.summary_advices, s.advicesDone, s.advices), color = Oled.TextSecondary, fontSize = 14.sp)
        if (newLines.isNotEmpty()) {
            val made = newLines.count { it.sku.isNotEmpty() && it.sku.trim() in cardSkus }
            Text(stringResource(R.string.summary_new_products, made, newLines.size), color = if (made < newLines.size) Oled.Accent else Oled.TextSecondary, fontSize = 14.sp)
        }
        Text(stringResource(R.string.summary_received, n(s.pallets.toLong(), comma), n(s.carts.toLong(), comma)), color = Oled.TextSecondary, fontSize = 14.sp)
        s.layoutLeft?.let { Text(stringResource(R.string.summary_layout_left, n(it, comma)), color = Oled.TextSecondary, fontSize = 14.sp) }
        s.weightKg?.let { Text(stringResource(R.string.summary_weight, kgText(it, comma)), color = Oled.TextSecondary, fontSize = 14.sp) }
        if (s.layoutUnknown > 0) Text(pluralStringResource(R.plurals.delivery_unknown, s.layoutUnknown, s.layoutUnknown), color = Oled.Accent, fontSize = 13.sp)
    }
}

/** Фото, що не преадвайси (етикетки палет, накладні, TAG): скільки, види — дотик гортає лише цей вид. */
@Composable
private fun OthersCard(state: DeliveryState, onPhotos: (List<com.blacklaunch.intrivo.data.AdvicePhoto>) -> Unit = {}, onClick: () -> Unit) {
    val count = state.others.size
    val docs = state.docs
    val haptics = com.blacklaunch.intrivo.ui.LocalHaptics.current
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 14.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.others_title), color = Oled.TextPrimary, fontSize = 18.sp, modifier = Modifier.weight(1f))
            Text(pluralStringResource(R.plurals.photos_n, count, count) + "  ›", color = Oled.TextSecondary, fontSize = 15.sp)
        }
        if (docs.isNotEmpty()) {
            val pallets = Docs.pallets(docs).size
            val notes = docs.filter { it.kind == Docs.NOTE }.map { it.dn to it.page }.distinct().size
            val tags = docs.filter { it.kind == Docs.TAG }.map { it.hu }.distinct().size
            Text(stringResource(R.string.docs_summary, pallets, notes, tags), color = Oled.TextSecondary, fontSize = 14.sp)
        }
        // Фото за видами по всій доставці (з 0.5): дотик — гортати лише цей вид.
        fun ofKind(k: Int) = state.others.filter { p -> docs.any { it.photoId == p.id && it.kind == k } }
        val kinds = listOf(
            R.string.adv_cat_advice to state.photos.filter { it.path.isNotEmpty() },
            R.string.adv_cat_labels to ofKind(Docs.LABEL),
            R.string.adv_cat_notes to ofKind(Docs.NOTE),
            R.string.cat_tags to ofKind(Docs.TAG),
            R.string.cat_unread to state.others.filter { p -> docs.none { it.photoId == p.id } },
        ).filter { it.second.isNotEmpty() }
        if (kinds.isNotEmpty()) Row(
            Modifier.padding(top = 6.dp).horizontalScroll(androidx.compose.foundation.rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            kinds.forEach { (title, list) -> ChoiceChip(stringResource(title, list.size), selected = false) { haptics.tap(); onPhotos(list) } }
        }
    }
}

/**
 * PA прийнятий увесь — виправляти в ньому вже нічого (з 0.9.9.4): з «На перевірку» зникає, навіть якщо помилку
 * виправили не тут, а на екрані SKU під час прийому.
 */
private fun adviceFinished(a: Advice, lines: List<com.blacklaunch.intrivo.data.AdviceLine>): Boolean =
    lines.any { it.adviceId == a.id } && lines.all { it.adviceId != a.id || it.done }

/** Чи є що показати в «На перевірку». */
private fun reviewNeeded(state: DeliveryState, checks: Collection<com.blacklaunch.intrivo.calc.LineCheck>): Boolean {
    val finished = state.advices.filter { adviceFinished(it, state.lines) }
    return checks.any { it.needsLook } ||
        state.advices.any { it !in finished && (com.blacklaunch.intrivo.calc.AdviceCheck.needsLook(it, state.advices, state.lines, state.docs) || (it.kind == 0 && state.lines.none { l -> l.adviceId == it.id })) } ||
        state.others.any { p -> state.docs.none { it.photoId == p.id } } ||
        Docs.issues(state.advices, state.lines, state.docs).any { it !is DocIssue.NoteDiffers && !(it is DocIssue.NotInAdvice && finished.any { a -> a.number == it.pa }) }
}

/**
 * «На перевірку» (з 0.9.6; з 0.9.9.3 — згорнуте): капсула «На перевірку · PA 2 · без преадвайсу 1 · фото 3», дотик
 * розгортає. Усередині — короткий рядок на кожну проблему: дотик по рядку — подробиці тут же, кругла «›» — туди, де
 * виправити (PA, фото).
 */
private class ReviewGroup(val key: String, val title: String, val details: List<String>, val onOpen: (() -> Unit)?, val fromDocs: String? = null, val onSwipe: (() -> Unit)? = null)

@Composable
private fun ReviewCard(
    state: DeliveryState, checks: List<com.blacklaunch.intrivo.calc.LineCheck>, comma: Boolean,
    onAdvice: (Advice) -> Unit, onFromDocs: ((String) -> Unit)?, onPhotos: (List<com.blacklaunch.intrivo.data.AdvicePhoto>) -> Unit,
    onFixDocs: ((List<Long>, String) -> Unit)? = null, onDismissDocs: ((List<Long>, String) -> Unit)? = null,
    onDeletePhotos: ((List<com.blacklaunch.intrivo.data.AdvicePhoto>) -> Unit)? = null,
) {
    val haptics = LocalHaptics.current
    val issues = remember(state.advices, state.lines, state.docs) { Docs.issues(state.advices, state.lines, state.docs) }
    var open by androidx.compose.runtime.saveable.rememberSaveable(state.delivery.id) { mutableStateOf(false) }
    var shown by androidx.compose.runtime.saveable.rememberSaveable(state.delivery.id) { mutableStateOf(listOf<String>()) }
    val notIn = issues.filterIsInstance<DocIssue.NotInAdvice>().groupBy { it.pa }
    val groups = buildList {
        state.advices.asReversed().forEach { a ->
            if (adviceFinished(a, state.lines)) return@forEach
            val details = buildList {
                addAll(adviceIssues(a, state.advices, state.lines, state.docs))
                val look = checks.count { it.line.adviceId == a.id && it.needsLook }
                if (look > 0) add(stringResource(R.string.advice_look, look))
                if (a.kind == 0 && state.lines.none { it.adviceId == a.id }) add(stringResource(R.string.advice_unread))
                notIn[a.number]?.let { list ->
                    if (a.number.isNotEmpty()) {
                        add(stringResource(R.string.issue_not_in_advice_short, list.map { it.sku }.distinct().joinToString(", ")))
                        list.filter { it.like != null }.distinctBy { it.sku }.forEach { add(stringResource(R.string.issue_one_digit, it.sku, it.like!!)) }
                    }
                }
            }
            if (details.isNotEmpty()) add(ReviewGroup("a${a.id}", if (a.number.isEmpty()) stringResource(R.string.advice_no_number) else stringResource(R.string.advice_title, a.number), details, { onAdvice(a) }))
        }
        issues.filterIsInstance<DocIssue.NoAdvice>().forEach { issue ->
            val where = listOfNotNull(
                issue.pallets.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.doc_pallets, it.joinToString(", ")) },
                issue.notes.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.doc_note, it.joinToString(", ")) },
            )
            add(ReviewGroup("n${issue.pa}", stringResource(R.string.issue_no_advice_plain, issue.pa), where, null, fromDocs = issue.pa.takeIf { onFromDocs != null },
                onSwipe = onDismissDocs?.takeIf { state.delivery.closedAt == null }?.let { dismiss -> { dismiss(state.docs.filter { it.pa == issue.pa }.map { it.id }, issue.pa) } }))
        }
        val unread = state.others.filter { p -> state.docs.none { it.photoId == p.id } }
        if (unread.isNotEmpty()) add(ReviewGroup("photos", stringResource(R.string.review_unread_photos, unread.size), listOf(stringResource(R.string.review_unread_hint)), { onPhotos(unread) }, onSwipe = onDeletePhotos?.let { del -> { del(unread) } }))
    }
    val pas = groups.count { it.key.startsWith("a") }
    val noPa = groups.count { it.key.startsWith("n") }
    val photos = state.others.count { p -> state.docs.none { it.photoId == p.id } }
    val summary = listOfNotNull(
        pas.takeIf { it > 0 }?.let { stringResource(R.string.review_sum_pa, it) },
        noPa.takeIf { it > 0 }?.let { stringResource(R.string.review_sum_no_pa, it) },
        photos.takeIf { it > 0 }?.let { stringResource(R.string.review_sum_photos, it) },
    ).joinToString(" · ")
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).pencilFrame(18.dp, seed = 53, alpha = 0.6f),
    ) {
        Row(
            Modifier.fillMaxWidth().clickable { haptics.tap(); open = !open }.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val turn by androidx.compose.animation.core.animateFloatAsState(if (open) 90f else 0f, label = "reviewArrow")
            Text("›", color = Oled.TextSecondary, fontSize = 24.sp, modifier = Modifier.width(18.dp).graphicsLayer { rotationZ = turn }, textAlign = TextAlign.Center)
            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                Text(stringResource(R.string.review_title), color = Oled.TextPrimary, fontSize = 17.sp)
                Text(summary, color = Oled.Danger, fontSize = 14.sp)
            }
        }
        androidx.compose.animation.AnimatedVisibility(open) {
            Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 8.dp, bottom = 8.dp)) {
                groups.forEach { g -> androidx.compose.runtime.key(g.key) {
                    val expanded = g.key in shown
                    // Свайп уліво (з 0.9.9.8) — лише там, де запис справді можна прибрати; з «Повернути».
                    SwipeRow(g.key.hashCode().toLong(), g.onSwipe != null, { g.onSwipe?.invoke() }) { Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = g.details.isNotEmpty() || g.fromDocs != null) { haptics.tap(); shown = if (expanded) shown - g.key else shown + g.key }
                            .heightIn(min = 52.dp).padding(start = 26.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(g.title, color = Oled.Danger, fontSize = 15.sp)
                            if (!expanded && g.details.size > 1) Text(pluralStringResource(R.plurals.review_problems, g.details.size, g.details.size), color = Oled.TextSecondary, fontSize = 13.sp)
                            else if (!expanded && g.details.size == 1) Text(g.details[0], color = Oled.TextSecondary, fontSize = 13.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        }
                        // Відкрити, де виправити, — та сама кругла «›», що в шапці PA.
                        if (g.onOpen != null) Box(Modifier.padding(start = 4.dp).graphicsLayer { rotationZ = 180f }) {
                            RoundButton(Glyph.Back, stringResource(R.string.advice_open), { haptics.tap(); g.onOpen.invoke() }, size = 48.dp)
                        }
                    } }
                    androidx.compose.animation.AnimatedVisibility(expanded) {
                        Column(Modifier.fillMaxWidth().padding(start = 38.dp, bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            g.details.forEach { Text(it, color = Oled.Danger, fontSize = 13.sp) }
                            if (g.fromDocs != null && onFromDocs != null) {
                                ChoiceChip(stringResource(R.string.docs_create_pa), selected = false) { haptics.confirm(); onFromDocs(g.fromDocs) }
                                // Не тупик (з 0.9.9.7): подивитись фото, виправити номер, прибрати.
                                val rows = state.docs.filter { it.pa == g.fromDocs }
                                val shots = state.others.filter { p -> rows.any { it.photoId == p.id } }
                                if (shots.isNotEmpty()) ChoiceChip(pluralStringResource(R.plurals.photos_n, shots.size, shots.size), selected = false) { haptics.tap(); onPhotos(shots) }
                                if (onFixDocs != null) ChoiceChip(stringResource(R.string.advice_change_number), selected = false) { haptics.tap(); onFixDocs(rows.map { it.id }, g.fromDocs) }
                                if (onDismissDocs != null) ChoiceChip(stringResource(R.string.docs_dismiss), selected = false) { haptics.tap(); onDismissDocs(rows.map { it.id }, g.fromDocs) }
                            }
                        }
                    }
                } }
            }
        }
    }
}

/** Протоколи невідповідності за накладною: «Накладна 900105368 · брак 1 · надлишок 25»; дотик — бланк цієї накладної. */
@Composable
private fun ProtocolsCard(items: List<com.blacklaunch.intrivo.data.Discrepancy>, comma: Boolean, onOpen: (String?) -> Unit) {
    val haptics = LocalHaptics.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).pencilFrame(18.dp, seed = 41, alpha = 0.6f).padding(horizontal = 14.dp, vertical = 10.dp)) {
        Text(stringResource(R.string.protocols_title), color = Oled.TextPrimary, fontSize = 17.sp, modifier = Modifier.padding(bottom = 4.dp))
        // Бланк — на накладну (з 0.9.9.3): «Накладна 900105368 · брак 4»; дотик — бланк(и) цієї накладної.
        items.groupBy { noteOf(it) }.forEach { (pa, list) ->
            val short = list.filter { it.kind == com.blacklaunch.intrivo.data.Discrepancy.SHORT }.sumOf { it.qty }
            val over = list.filter { it.kind == com.blacklaunch.intrivo.data.Discrepancy.OVER }.sumOf { it.qty }
            val parts = listOfNotNull(
                if (pa.isEmpty()) stringResource(R.string.protocol_no_note) else stringResource(R.string.protocol_note, pa),
                if (short > 0) stringResource(R.string.protocol_short_n, n(short, comma)) else null,
                if (over > 0) stringResource(R.string.protocol_over_n, n(over, comma)) else null,
            )
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { haptics.tap(); onOpen(pa) }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(parts.joinToString(" · "), color = Oled.TextPrimary, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Text("›", color = Oled.TextSecondary, fontSize = 18.sp)
            }
        }
    }
}

/**
 * Час доставки (з 0.9.9.5): коли почали й закінчили, робочий час (лише роботи: без перерв і без пауз між змінами —
 * [WorkTime]) і, якщо на кількох днях, — скільки кожного дня. [events] — час прийомів доставки.
 */
@Composable
internal fun TimeLines(d: Delivery, now: Long, events: List<Long>) {
    val start = d.startedAt
    if (start == null) {
        Text(stringResource(R.string.delivery_not_started), color = Oled.TextSecondary, fontSize = 14.sp)
        return
    }
    val end = d.closedAt ?: now
    // «Продовжити» й остання дія — теж дії (інакше після паузи час стояв би до першого прийому).
    val w = remember(start, end / 60_000L, events, d.lastActiveAt) { WorkTime.of(start, end, events + listOfNotNull(d.lastActiveAt)) }
    val oneDay = dayText(start) == dayText(end)
    Text(
        when {
            d.closedAt == null -> stringResource(R.string.delivery_running, (if (oneDay) "" else dayText(start) + " ") + clock(start), durationText(w.totalMs))
            oneDay -> stringResource(R.string.delivery_ran, dayText(start), clock(start), clock(end), durationText(w.totalMs))
            else -> stringResource(R.string.delivery_ran_days, dayText(start), clock(start), dayText(end), clock(end), durationText(w.totalMs))
        },
        color = Oled.TextSecondary, fontSize = 14.sp,
    )
    WorkDays(w)
}

/** «18.12 — 3 год · 19.12 — 2 год» — лише коли робота була на кількох днях. */
@Composable
internal fun WorkDays(w: WorkTime.Result) {
    if (w.days.size < 2) return
    val parts = w.days.map { stringResource(R.string.work_day, "%02d.%02d".format(it.date.dayOfMonth, it.date.monthValue), durationText(it.ms)) }
    Text(
        parts.joinToString(" · "),
        color = Oled.TextSecondary, fontSize = 14.sp,
    )
}

/** «За зміну» — за фактом: що прийнято в межах зміни в усіх доставках. */
@Composable
internal fun ShiftBlock(t: ShiftFact, comma: Boolean) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(stringResource(if (t.shift == 1) R.string.shift_first else R.string.shift_second), color = Oled.TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(bottom = 2.dp))
        CuriousLine(stringResource(R.string.shift_deliveries), t.deliveries.toString())
        CuriousLine(stringResource(R.string.shift_pallets), n(t.pallets.toLong(), comma))
        CuriousLine(stringResource(R.string.shift_carts), n(t.carts.toLong(), comma))
        CuriousLine(stringResource(R.string.curious_by_hand), stringResource(R.string.units_value, n(t.units, comma)))
    }
}

@Composable
internal fun CuriousLine(title: String, value: String) {
    Row {
        Text(title, color = Oled.TextSecondary, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text(value, color = Oled.TextPrimary.copy(alpha = 0.8f), fontSize = 13.sp)
    }
}

/** Шапка картки преадвайсу: номер, скільки рядків готово, вага, сторінки; дотик — меню преадвайсу. */
@Composable
private fun AdviceHeader(
    a: Advice, lines: List<AdviceLine>, photos: Int, comma: Boolean, highlight: Boolean, look: Int = 0, all: List<Advice> = emptyList(), docs: List<com.blacklaunch.intrivo.data.DocLine> = emptyList(),
    open: Boolean? = null, onToggle: () -> Unit = {}, modifier: Modifier = Modifier, onLongClick: (() -> Unit)? = null, onClick: () -> Unit,
) {
    val done = lines.count { it.done }
    val haptics = LocalHaptics.current
    // Згорнутий PA (з 0.9.6): дотик по шапці — розгорнути / згорнути SKU; «›» праворуч — екран PA.
    Row(
        modifier
            .fillMaxWidth()
            .padding(top = 14.dp)
            .clip(RoundedCornerShape(14.dp))
            .then(if (highlight) Modifier.background(SelectedInk.copy(alpha = 0.12f)).border(1.5.dp, SelectedInk.copy(alpha = 0.7f), RoundedCornerShape(14.dp)) else Modifier)
            .combinedClickable(
                onClick = { haptics.tap(); if (open != null) onToggle() else onClick() },
                onLongClick = onLongClick?.let { m -> { haptics.longPress(); m() } },
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
    if (open != null) {
        val turn by androidx.compose.animation.core.animateFloatAsState(if (open) 90f else 0f, label = "paArrow")
        Text("›", color = Oled.TextSecondary, fontSize = 24.sp, modifier = Modifier.padding(start = 8.dp).width(18.dp).graphicsLayer { rotationZ = turn }, textAlign = TextAlign.Center)
    }
    Column(Modifier.weight(1f).padding(horizontal = 8.dp, vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (a.number.isEmpty()) stringResource(R.string.advice_no_number) else stringResource(R.string.advice_title, a.number),
                color = if (com.blacklaunch.intrivo.calc.AdviceCheck.badNumber(a, all, lines)) Oled.Danger else Oled.TextPrimary, fontSize = 18.sp, modifier = Modifier.weight(1f),
            )
            // Прийнято весь PA (з 0.9.9.3) — напис замість «13 / 13»; шапка не сіра: зайти й змінити можна.
            if (lines.isNotEmpty() && done == lines.size) {
                GlyphIcon(Glyph.Save, null, tint = SelectedInk, size = 18.dp)
                Text(" " + stringResource(R.string.advice_done), color = SelectedInk, fontSize = 15.sp)
            } else Text("  $done / ${lines.size}", color = Oled.TextSecondary, fontSize = 15.sp)
            if (open == null) Text("  ›", color = Oled.TextSecondary, fontSize = 20.sp)
        }
        val parts = buildList {
            add(stringResource(R.string.advice_skus, lines.size))
            a.weightKg?.let { add(stringResource(R.string.kg_value, kgText(it, comma))) }
            if (a.pages > 1) add(pagesText(a))
            if (photos > 0) add(pluralStringResource(R.plurals.photos_n, photos, photos))
            if (a.fromDocs) add(stringResource(R.string.advice_from_docs))
        }
        Text(parts.joinToString(" · "), color = Oled.TextSecondary, fontSize = 13.sp)
        if (look > 0) Text(stringResource(R.string.advice_look, look), color = Oled.Danger, fontSize = 13.sp)
        adviceIssues(a, all, lines, docs).forEach { Text(it, color = Oled.Danger, fontSize = 13.sp) }
        advicePagesCovered(a, lines, docs)?.let { Text(it, color = Oled.TextSecondary, fontSize = 13.sp) }
        if (lines.isEmpty()) Text(stringResource(R.string.advice_unread), color = Oled.Danger, fontSize = 13.sp)
    }
    // Відкрити PA (усі SKU, фото, звірка) — помітна кругла «›», як лупа (з 0.9.9); решта шапки — розгорнути SKU.
    if (open != null) Box(Modifier.padding(start = 4.dp, end = 4.dp).graphicsLayer { rotationZ = 180f }) {
        RoundButton(Glyph.Back, stringResource(R.string.advice_open), { haptics.tap(); onClick() }, size = 48.dp)
    }
    }
}

/**
 * Рядок SKU: галочка ліворуч (прийнято все), SKU, кількість, опис, упаковка, прийнято частину. Праворуч: «Розкласти» —
 * скільки палет вийде; «Уже на палетах» — скільки лишилось прийняти (готове — скільки палет і вузиків пішло).
 */
@Composable
private fun LineRow(
    l: AdviceLine, layout: Boolean, got: List<com.blacklaunch.intrivo.data.Receipt>, comma: Boolean, highlight: Boolean, onTap: () -> Unit,
    check: com.blacklaunch.intrivo.calc.LineCheck? = null, sources: Boolean = false,
    discrepancies: List<com.blacklaunch.intrivo.data.Discrepancy> = emptyList(),
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHaptics.current
    val r = if (layout) Pallets.calc(com.blacklaunch.intrivo.calc.PalletInput((l.qty - l.received).coerceAtLeast(0), l.unitsPerBox, l.boxesPerPallet)) else null
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (highlight) SelectedInk.copy(alpha = 0.12f) else Oled.RowFill)
            .then(if (highlight) Modifier.border(1.5.dp, SelectedInk.copy(alpha = 0.7f), shape) else Modifier)
            .clickable { haptics.tap(); onTap() }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { CheckCircle(l.done) }
        Spacer(Modifier.width(6.dp))
        Column(Modifier.weight(1f)) {
            Text(
                listOf(l.sku.ifEmpty { "—" }, stringResource(R.string.pcs_value, n(l.qty, comma))).joinToString("  ·  "),
                color = if (l.done) Oled.TextSecondary else Oled.TextPrimary, fontSize = 16.sp, maxLines = 2, // SKU не біжить (з 0.9.9)
            )
            if (l.description.isNotEmpty()) Text(l.description, color = Oled.TextSecondary, fontSize = 13.sp, maxLines = 1, modifier = Modifier.marquee())
            val info = buildList {
                if (l.unitsPerBox > 0 && l.boxesPerPallet > 0) add(
                    if (l.perRow > 0 && l.rows > 0) stringResource(R.string.line_rows_config, n(l.perRow, comma), n(l.rows, comma), n(l.unitsPerBox, comma))
                    else Pallets.PackConfig(l.boxesPerPallet, l.unitsPerBox).text(),
                )
            }
            if (info.isNotEmpty()) Text(info.joinToString(" · "), color = Oled.TextSecondary, fontSize = 13.sp)
            // Прийнято частину (чи не стільки, скільки чекали) — видно одразу в списку.
            if (l.received > l.qty) Text(stringResource(R.string.line_received_over, n(l.received, comma), n(l.qty, comma)), color = Oled.Accent, fontSize = 13.sp)
            // Як прийнято (палети · коробки · шт, куди), що лишилось, брак / надлишок (з 0.6).
            LineFacts(l, got, discrepancies)
            if (l.flagged && !l.done && check?.needsLook != true) Text(stringResource(R.string.line_check), color = Oled.Accent, fontSize = 13.sp)
            // Звірка: прочитано 0 / документи кажуть інакше / нема в деліверці / «Не приїхало».
            when (check?.status) {
                com.blacklaunch.intrivo.calc.CheckStatus.ZERO -> R.string.line_look_zero
                com.blacklaunch.intrivo.calc.CheckStatus.DIFF -> R.string.line_look_diff
                com.blacklaunch.intrivo.calc.CheckStatus.NOT_IN_NOTE -> R.string.line_look_not_in_note
                com.blacklaunch.intrivo.calc.CheckStatus.SKIPPED -> R.string.line_skipped
                else -> null
            }?.let { Text(stringResource(it), color = if (check?.needsLook == true) Oled.Danger else Oled.TextSecondary, fontSize = 13.sp) }
            // У пошуку — що кажуть усі джерела, щоб звірити, не відкриваючи.
            if (sources && check != null && (check.labels != null || check.note != null)) Text(checkSources(check, comma), color = Oled.TextSecondary, fontSize = 13.sp)
        }
        Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = 8.dp, end = 8.dp)) {
            val pallets = got.filter { !it.cart }.sumOf { it.pallets }
            val carts = got.filter { it.cart }.sumOf { it.pallets }
            val left = (l.qty - l.received).coerceAtLeast(0)
            val (big, small) = when {
                l.skipped -> "—" to ""
                l.done || (left == 0L && got.isNotEmpty()) -> (if (carts > 0 && pallets == 0) carts else pallets).toString() to
                    if (carts > 0 && pallets == 0) pluralStringResource(R.plurals.carts_word, carts) else pluralStringResource(R.plurals.pallets_word, pallets)
                layout -> (r?.let { n(it.totalPallets, comma) } ?: "—") to
                    (r?.let { if (it.hasPartial && it.fullPallets > 0) "${n(it.fullPallets, comma)} + 1" else pluralStringResource(R.plurals.pallets_word, it.totalPallets.toInt()) } ?: "")
                l.qty <= 0 -> "—" to stringResource(R.string.line_left_short)
                else -> n(left, comma) to stringResource(R.string.line_left_short)
            }
            Text(big, color = if (l.done) Oled.TextSecondary else Oled.TextPrimary, fontSize = 22.sp)
            Text(small, color = Oled.TextSecondary, fontSize = 12.sp)
        }
    }
}

