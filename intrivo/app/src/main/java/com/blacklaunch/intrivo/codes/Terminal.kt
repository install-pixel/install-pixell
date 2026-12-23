package com.blacklaunch.intrivo.codes

import com.blacklaunch.intrivo.calc.PalletInput
import com.blacklaunch.intrivo.calc.Pallets

/*
 * Коди для термінала (Zebra, екран приймання RcvPreCmp). Чистий Kotlin, з тестами.
 *
 * Послідовність (0.6, як на терміналі): «2112» + Enter (лише перший прийом у доставці) → QR PA + Enter → і далі по колу
 * на кожну палету / таг: QR SKU + Enter + Enter (перший Enter показує лінію, другий — підтверджує) → форма →
 * (CRTN) QR вузика + Enter. Після Enter форми термінал знову питає SKU, тому SKU — перед кожною формою.
 * Форма: кількість «240e» ↓ Locn «rec155» ↓ Type «oneway» ↓ (Cond — не чіпаємо) ↓ (SKU-LBL — не чіпаємо) ↓ дата ↓ pack.
 * Дата — «01» «10 » «2026» без стрілок: повне поле дня й місяця термінал перескакує сам (зі стрілкою рік ішов у Pack).
 * Owner термінал перескакує сам. Переходи після останнього заповненого поля не додаємо — курсор лишається там.
 */

/** Палети одного розміру: [pallets] штук по [qty] одиниць. */
data class PalletGroup(val pallets: Int, val qty: Long) {
    val total: Long get() = pallets * qty
}

/** Дата для полів Dzien / Mies / Rok. Місяць — дві цифри й пробіл (поле на три знаки). */
data class TermDate(val day: Int, val month: Int, val year: Int) {
    /** Справжня дата (31.02 — ні) з роком чотирма цифрами. */
    val valid: Boolean get() = year in 2000..2099 && runCatching { java.time.LocalDate.of(year, month, day) }.isSuccess
    fun dayText(): String = day.toString().padStart(2, '0')
    fun monthText(): String = month.toString().padStart(2, '0') + " "
    fun yearText(): String = year.toString()
}

/**
 * Налаштування термінала. [arrowO] — стрілка «ESC O B» замість «ESC [ B». [endEnter] — Enter після форми.
 * [enter] — яким символом у коді натискати Enter ([Terminal.ENTER_CR] …). У Гліфі був LF («\n») — сканер його не
 * натискав; стрілки ж (ESC [ B) працюють, тобто термінал — VT100, а там клавіша Return дає CR («\r»). Тому типово CR,
 * а що спрацює насправді — видно на «Перевірці сканера».
 */
data class TermSettings(val arrowO: Boolean = false, val endEnter: Boolean = false, val enter: Int = Terminal.ENTER_CR)

object Terminal {
    const val ENTER_LF = 0
    const val ENTER_CR = 1
    const val ENTER_CRLF = 2
    const val ENTER_NUM = 3
    const val ENTER_NONE = 4

    /** Символи Enter у коді; [ENTER_NONE] — нічого (Enter натискаєш на терміналі сам). */
    fun enter(s: TermSettings): String = enterOf(s.enter)

    fun enterOf(mode: Int): String = when (mode) {
        ENTER_LF -> "\n"
        ENTER_CRLF -> "\r\n"
        ENTER_NUM -> "\u001BOM"
        ENTER_NONE -> ""
        else -> "\r"
    }

    const val LOGIN = "2112"
    const val TYPE_PALLET = "oneway"
    // Два пробіли — рівно 6 знаків, як «oneway»: CRTN повністю затирає ONEWAY, що лишився в полі з минулого разу (з 0.8).
    const val TYPE_CART = "crtn  "

    fun down(s: TermSettings): String = if (s.arrowO) "\u001BOB" else "\u001B[B"

    fun advice(pa: String, s: TermSettings = TermSettings()): String = pa.trim() + enter(s)

    /** «2112» — вхід у приймання, з Enter. */
    fun login(s: TermSettings = TermSettings(), code: String = LOGIN): String = code.trim().ifEmpty { LOGIN } + enter(s)

    /** Вузик після форми CRTN: «WSH012» + Enter. */
    fun cart(vsh: String, s: TermSettings = TermSettings()): String = vsh.trim() + enter(s)

    /**
     * «12» → «WSH012», «*12» → «*WSH012»: «*» чи «+» спереду дописують навмисно (система вузик не пускає) — лишаються.
     * Уже з WSH — як є (великими).
     */
    fun vsh(text: String): String {
        val t = text.trim().uppercase().filterNot { it.isWhitespace() }
        if (t.isEmpty()) return ""
        // Вузики — WSH (не VSH): старе «VSH» теж розуміємо.
        val sign = t.takeWhile { it == '*' || it == '+' }
        val number = t.drop(sign.length).replace("VSH", "WSH").removePrefix("WSH")
        return if (number.isNotEmpty() && number.all { it in '0'..'9' }) sign + "WSH" + number.takeLast(3).padStart(3, '0') else t.replace("VSH", "WSH")
    }

    /** SKU + два Enter: перший показує лінію, другий її бере. */
    fun sku(sku: String, s: TermSettings = TermSettings()): String = sku.trim() + enter(s)

    /** «rec155» з номера рампи; 0 — порожньо. */
    fun locn(ramp: Int): String = if (ramp > 0) "rec$ramp" else ""

    /** Pack-config для термінала: SKU + «P». */
    fun pack(sku: String): String = sku.trim() + "P"

    /**
     * Форма однієї палети. [date] і [pack] — лише коли ввімкнено. Порожні поля в кінці відкидаються разом зі
     * стрілками перед ними.
     */
    fun form(qty: Long, locn: String, type: String, date: TermDate?, pack: String?, s: TermSettings): String {
        val fields = mutableListOf("${qty}e", locn.trim(), type, "", "")
        if (date != null) {
            // День (2 знаки) і місяць («10 », 3 знаки) заповнюють поле — термінал сам іде далі, стрілка зайва.
            fields += date.dayText() + date.monthText() + date.yearText()
        } else if (pack != null) {
            fields += listOf("", "", "")
        }
        if (pack != null) fields += pack
        while (fields.size > 1 && fields.last().isEmpty()) fields.removeAt(fields.lastIndex)
        return fields.joinToString(down(s)) + if (s.endEnter) enter(s) else ""
    }

    /** Типові групи з розрахунку палет: повні палети + неповна (якщо є). Порожньо — порахувати не можна. */
    fun defaultGroups(qty: Long, unitsPerBox: Long, boxesPerPallet: Long): List<PalletGroup> {
        val r = Pallets.calc(PalletInput(qty, unitsPerBox, boxesPerPallet)) ?: return emptyList()
        return buildList {
            if (r.fullPallets > 0) add(PalletGroup(r.fullPallets.toInt(), r.unitsPerFullPallet))
            if (r.hasPartial) add(PalletGroup(1, r.partialUnits))
        }
    }

    /** «51x45;20x30;1x15» → групи. Погане — пропускаємо. */
    fun parseGroups(text: String): List<PalletGroup> = text.split(';').mapNotNull { part ->
        val (p, q) = part.split('x').takeIf { it.size == 2 } ?: return@mapNotNull null
        val pallets = p.trim().toIntOrNull() ?: return@mapNotNull null
        val qty = q.trim().toLongOrNull() ?: return@mapNotNull null
        if (pallets in 1..MAX_PALLETS && qty in 1..MAX_QTY) PalletGroup(pallets, qty) else null
    }

    /** Перші [tags] тагів з [groups] і решта — для прийому частини (з 0.9.9.7). */
    fun split(groups: List<PalletGroup>, tags: Int): Pair<List<PalletGroup>, List<PalletGroup>> {
        var need = tags.coerceAtLeast(0)
        val first = mutableListOf<PalletGroup>()
        val rest = mutableListOf<PalletGroup>()
        for (g in groups) {
            val take = minOf(need, g.pallets)
            need -= take
            if (take > 0) first += g.copy(pallets = take)
            if (take < g.pallets) rest += g.copy(pallets = g.pallets - take)
        }
        return first to rest
    }

    fun formatGroups(groups: List<PalletGroup>): String = groups.joinToString(";") { "${it.pallets}x${it.qty}" }

    /** Кожна палета окремо: кількість на ній і чи вона «інша» (менша за найбільшу групу — неповна чи нестандартна). */
    fun expand(groups: List<PalletGroup>): List<PalletSlot> {
        val main = groups.maxOfOrNull { it.qty } ?: return emptyList()
        val total = groups.sumOf { it.pallets }
        var n = 0
        return groups.flatMap { g -> List(g.pallets) { PalletSlot(++n, total, g.qty, g.qty < main) } }
    }

    /**
     * Рядки редактора груп («палет», «по скільки») → групи. Рядок без кількості пропускаємо (палету, якої не буде,
     * можна просто лишити порожньою); порожня кількість палет — одна. null — поганий рядок або немає жодного.
     */
    fun groupsOf(rows: List<Pair<String, String>>): List<PalletGroup>? {
        val out = rows.mapNotNull { (p, q) ->
            if (q.isBlank()) return@mapNotNull null
            val pallets = if (p.isBlank()) 1 else p.trim().toIntOrNull()?.takeIf { it in 1..MAX_PALLETS } ?: return null
            val qty = q.trim().toLongOrNull()?.takeIf { it in 1..MAX_QTY } ?: return null
            PalletGroup(pallets, qty)
        }
        return out.ifEmpty { null }
    }

    const val MAX_PALLETS = 999
    const val MAX_QTY = 99_999L
}

/** Один код у черзі екрана кодів. [slot] — номер палети (з 0) для SKU / форми / вузика. */
data class CodeStep(val kind: Kind, val slot: Int = -1) {
    enum class Kind { Login, Advice, Sku, Form, Cart }
}

object CodeSteps {
    /** Черга: (2112) → PA → на кожну палету SKU → форма (→ вузик). */
    fun of(login: Boolean, pallets: Int, cart: Boolean): List<CodeStep> = buildList {
        if (login) add(CodeStep(CodeStep.Kind.Login))
        add(CodeStep(CodeStep.Kind.Advice))
        for (i in 0 until pallets.coerceAtLeast(1)) {
            add(CodeStep(CodeStep.Kind.Sku, i))
            add(CodeStep(CodeStep.Kind.Form, i))
            if (cart) add(CodeStep(CodeStep.Kind.Cart, i))
        }
    }
}

/** Одна палета в лічильнику: «Палета [number] з [of]», [qty] одиниць; [odd] — неповна, показуємо іншим кольором. */
/**
 * З чого починати коди (з 0.9.8: PA лишається в черзі, але екран відкривається на SKU). Чи треба на терміналі вводити PA (з 0.9.7): ні, якщо останнім прийняли SKU з того самого PA ([lastAdvice]) і відтоді
 * не починали коди SKU з іншого PA ([otherStartedAfter]) — термінал і так стоїть у цьому PA.
 */
object AdviceStep {
    fun needed(adviceId: Long, lastAdvice: Long?, otherStartedAfter: Boolean): Boolean =
        lastAdvice != adviceId || otherStartedAfter
}

data class PalletSlot(val number: Int, val of: Int, val qty: Long, val odd: Boolean)
