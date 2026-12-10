package com.blacklaunch.tally

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.blacklaunch.tally.calc.Expr
import com.blacklaunch.tally.calc.Input
import com.blacklaunch.tally.calc.PalletInput
import com.blacklaunch.tally.calc.PalletResult
import com.blacklaunch.tally.calc.Pallets
import com.blacklaunch.tally.data.TapeDatabase
import com.blacklaunch.tally.data.TapeEntry
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.math.BigDecimal

sealed interface UiEvent {
    /** Так не можна (знак на початку, ділення на нуль…): клавіша відповідає «ні». */
    data class Rejected(val reason: Reason) : UiEvent
    data class Deleted(val entries: List<TapeEntry>) : UiEvent
    data object PalletSaved : UiEvent
    data object Placeholder : UiEvent

    enum class Reason { Key, DivByZero, TooBig, Incomplete, Long }
}

/**
 * Стан програми: вираз, що набирається, стрічка (з бази) і поля палет. Вираз і поля пам'ятаються між запусками —
 * закрив і відкрив, а все на місці.
 */
class TallyViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = TapeDatabase.get(app).tape()
    private val prefs = app.getSharedPreferences("state", android.content.Context.MODE_PRIVATE)

    val tape: StateFlow<List<TapeEntry>?> = dao.all().stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<UiEvent> = _events

    var input by mutableStateOf(
        Input(
            expr = prefs.getString(K_EXPR, "").orEmpty(),
            fresh = prefs.getBoolean(K_FRESH, false),
            chain = prefs.getLong(K_CHAIN, -1L).takeIf { it >= 0 },
        ),
    )
        private set

    // Палети.
    var qty by mutableStateOf(prefs.getString(K_QTY, "").orEmpty()); private set
    var unitsPerBox by mutableStateOf(prefs.getString(K_UPB, "").orEmpty()); private set
    var boxesPerPallet by mutableStateOf(prefs.getString(K_BPP, "").orEmpty()); private set
    var perRow by mutableStateOf(prefs.getString(K_ROW, "").orEmpty()); private set
    var rows by mutableStateOf(prefs.getString(K_ROWS, "").orEmpty()); private set
    var byRows by mutableStateOf(prefs.getBoolean(K_BY_ROWS, false)); private set
    var config by mutableStateOf(prefs.getString(K_CONFIG, "").orEmpty()); private set

    init {
        // Стрічка пам'ятає останні 30 днів.
        viewModelScope.launch { dao.deleteOlderThan(System.currentTimeMillis() - KEEP_DAYS * DAY_MS) }
    }

    // ——— Калькулятор ———

    /** Живий результат під виразом (null — показувати нічого). */
    val preview: Expr.Result?
        get() {
            val e = input.expr
            if (input.fresh || e.isEmpty() || Expr.isLoneNumber(e)) return null
            return Expr.eval(e, lenient = true)
        }

    private fun set(next: Input?): Boolean {
        if (next == null) {
            _events.tryEmit(UiEvent.Rejected(UiEvent.Reason.Key))
            return false
        }
        if (next.expr.length > Input.MAX_LENGTH) {
            _events.tryEmit(UiEvent.Rejected(UiEvent.Reason.Long))
            return false
        }
        input = next
        prefs.edit().putString(K_EXPR, next.expr).putBoolean(K_FRESH, next.fresh).putLong(K_CHAIN, next.chain ?: -1L).apply()
        return true
    }

    fun digit(d: Char) = set(input.digit(d))
    fun dot() = set(input.dot())
    fun op(o: Char) = set(input.op(o))
    fun percent() = set(input.percent())
    fun paren() = set(input.paren())
    fun backspace() = set(input.backspace())
    fun clear() = set(input.clear())

    /** «=»: записати рядок у стрічку, на екрані — результат (далі знак дії продовжить цей ланцюжок). */
    fun equals(): Boolean {
        val e = input.expr
        if (input.fresh || e.isEmpty() || Expr.isLoneNumber(e)) {
            _events.tryEmit(UiEvent.Rejected(UiEvent.Reason.Key))
            return false
        }
        val full = e.trimEnd { it in Expr.OPS || it == '.' } + ")".repeat((e.count { it == '(' } - e.count { it == ')' }).coerceAtLeast(0))
        return when (val r = Expr.eval(full)) {
            is Expr.Result.Ok -> {
                val now = System.currentTimeMillis()
                val chain = input.chain ?: now
                val result = Expr.plain(r.value)
                viewModelScope.launch { dao.insert(TapeEntry(createdAt = now, chain = chain, expr = full, result = result)) }
                set(Input(result, fresh = true, chain = chain))
            }
            Expr.Result.DivByZero -> { _events.tryEmit(UiEvent.Rejected(UiEvent.Reason.DivByZero)); false }
            Expr.Result.TooBig -> { _events.tryEmit(UiEvent.Rejected(UiEvent.Reason.TooBig)); false }
            Expr.Result.Incomplete -> { _events.tryEmit(UiEvent.Rejected(UiEvent.Reason.Incomplete)); false }
        }
    }

    /** Число зі стрічки — у вираз (дотик до рядка). */
    fun insert(plain: String, chain: Long?) = set(input.insert(plain, chain))

    /** Повторити вираз рядка — на екран, щоб підправити. */
    fun repeat(entry: TapeEntry) = set(Input(entry.expr, chain = entry.chain))

    fun delete(entries: List<TapeEntry>) {
        if (entries.isEmpty()) return
        viewModelScope.launch {
            dao.delete(entries)
            _events.emit(UiEvent.Deleted(entries))
        }
    }

    fun restore(entries: List<TapeEntry>) {
        viewModelScope.launch { entries.forEach { dao.insert(it) } }
    }

    fun label(entry: TapeEntry, text: String) {
        viewModelScope.launch { dao.update(entry.copy(label = text.trim().take(MAX_LABEL))) }
    }

    /** Сума вибраних рядків (палети не додаються — у них інший зміст). */
    fun sum(entries: List<TapeEntry>): BigDecimal =
        entries.filter { it.kind == TapeEntry.KIND_CALC }.fold(BigDecimal.ZERO) { acc, e -> acc + (e.result.toBigDecimalOrNull() ?: BigDecimal.ZERO) }

    // ——— Палети ———

    private fun field(v: String) = v.filter { it.isDigit() }.trimStart('0').take(8)

    fun changeQty(v: String) { qty = field(v); save() }
    fun changeUnitsPerBox(v: String) { unitsPerBox = field(v); syncConfig(); save() }
    fun changeBoxesPerPallet(v: String) { boxesPerPallet = field(v); syncConfig(); save() }
    fun changePerRow(v: String) { perRow = field(v); syncConfig(); save() }
    fun changeRows(v: String) { rows = field(v); syncConfig(); save() }
    fun changeByRows(on: Boolean) { byRows = on; syncConfig(); save() }

    /** Формат упаковки вписали — якщо розпізнали, заповнюємо коробки й одиниці. */
    fun changeConfig(v: String) {
        config = v.take(40)
        Pallets.parseConfig(config)?.let { c ->
            if (c.placeholder) {
                _events.tryEmit(UiEvent.Placeholder)
            } else {
                unitsPerBox = c.unitsPerBox.toString()
                boxesPerPallet = c.boxesPerPallet.toString()
                byRows = false
            }
        }
        save()
    }

    /** Поля поміняли вручну — формат більше не відповідає їм; прибираємо, щоб не плутав. */
    private fun syncConfig() {
        val c = Pallets.parseConfig(config) ?: return
        val bpp = currentBoxesPerPallet()
        if (c.unitsPerBox.toString() != unitsPerBox || c.boxesPerPallet != bpp) config = ""
    }

    fun currentBoxesPerPallet(): Long? =
        if (byRows) {
            val r = perRow.toLongOrNull() ?: return null
            val n = rows.toLongOrNull() ?: return null
            (r * n).takeIf { it in 1..Pallets.MAX }
        } else boxesPerPallet.toLongOrNull()

    val palletResult: PalletResult?
        get() {
            val q = qty.toLongOrNull() ?: return null
            val u = unitsPerBox.toLongOrNull() ?: return null
            val b = currentBoxesPerPallet() ?: return null
            return Pallets.calc(PalletInput(q, u, b))
        }

    fun clearPallet() {
        qty = ""; unitsPerBox = ""; boxesPerPallet = ""; perRow = ""; rows = ""; config = ""
        save()
    }

    /** Розрахунок палет — у стрічку (з полями, щоб відкрити знову). */
    fun savePallet() {
        val r = palletResult ?: run { _events.tryEmit(UiEvent.Rejected(UiEvent.Reason.Incomplete)); return }
        val now = System.currentTimeMillis()
        val data = listOf(qty, unitsPerBox, currentBoxesPerPallet()?.toString().orEmpty(), if (byRows) perRow else "0", if (byRows) rows else "0").joinToString(";")
        viewModelScope.launch {
            dao.insert(TapeEntry(createdAt = now, chain = now, kind = TapeEntry.KIND_PALLET, expr = "", result = r.totalPallets.toString(), data = data))
            _events.emit(UiEvent.PalletSaved)
        }
    }

    /** Відкрити збережений розрахунок палет — поля знову заповнені. */
    fun openPallet(entry: TapeEntry) {
        val p = entry.data.split(';')
        if (p.size < 5) return
        qty = p[0]; unitsPerBox = p[1]; boxesPerPallet = p[2]
        val row = p[3].toLongOrNull() ?: 0
        byRows = row > 0
        perRow = if (byRows) p[3] else ""
        rows = if (byRows) p[4] else ""
        config = ""
        save()
    }

    /** Рядок преадвайсу з доставки — у Палети (кількість і упаковка). */
    fun openLine(line: com.blacklaunch.tally.data.AdviceLine) {
        qty = line.qty.takeIf { it > 0 }?.toString().orEmpty()
        unitsPerBox = line.unitsPerBox.takeIf { it > 0 }?.toString().orEmpty()
        boxesPerPallet = line.boxesPerPallet.takeIf { it > 0 }?.toString().orEmpty()
        byRows = false
        perRow = ""; rows = ""
        config = if (line.unitsPerBox > 0 && line.boxesPerPallet > 0) Pallets.PackConfig(line.boxesPerPallet, line.unitsPerBox).text() else ""
        save()
    }

    private fun save() {
        prefs.edit()
            .putString(K_QTY, qty).putString(K_UPB, unitsPerBox).putString(K_BPP, boxesPerPallet)
            .putString(K_ROW, perRow).putString(K_ROWS, rows).putBoolean(K_BY_ROWS, byRows).putString(K_CONFIG, config)
            .apply()
    }

    companion object {
        const val MAX_LABEL = 40
        const val KEEP_DAYS = 30L
        const val DAY_MS = 24L * 60 * 60 * 1000
        private const val K_EXPR = "expr"
        private const val K_FRESH = "fresh"
        private const val K_CHAIN = "chain"
        private const val K_QTY = "qty"
        private const val K_UPB = "upb"
        private const val K_BPP = "bpp"
        private const val K_ROW = "per_row"
        private const val K_ROWS = "rows"
        private const val K_BY_ROWS = "by_rows"
        private const val K_CONFIG = "config"
    }
}

/** Поля збереженого розрахунку палет. */
data class PalletData(val qty: Long, val unitsPerBox: Long, val boxesPerPallet: Long, val perRow: Long, val rows: Long)

fun TapeEntry.pallet(): PalletData? {
    val p = data.split(';')
    if (p.size < 5) return null
    return PalletData(p[0].toLongOrNull() ?: return null, p[1].toLongOrNull() ?: return null, p[2].toLongOrNull() ?: return null, p[3].toLongOrNull() ?: 0, p[4].toLongOrNull() ?: 0)
}
