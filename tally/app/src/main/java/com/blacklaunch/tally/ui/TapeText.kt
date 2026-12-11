package com.blacklaunch.tally.ui

import android.content.res.Resources
import com.blacklaunch.tally.R
import com.blacklaunch.tally.calc.Display
import com.blacklaunch.tally.data.TapeEntry
import com.blacklaunch.tally.pallet
import com.blacklaunch.tally.palletResult
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Рядки стрічки — звичайним текстом, щоб вставити в повідомлення чи нотатки (керівнику, колезі): «08:58  PA 4700… —
 * 1 200 ÷ 15 = 80», «PA 4700… — 1 000 од. (15 од./кор., 32 кор./пал.) → палет: 3; повних 2 по 480 од.; неповна: …».
 */
object TapeText {
    fun lines(res: Resources, entries: List<TapeEntry>, comma: Boolean, withDate: Boolean): String {
        val time = SimpleDateFormat("HH:mm", Locale.ROOT)
        val body = entries.joinToString("\n") { e ->
            val label = if (e.label.isNotEmpty()) e.label + " — " else ""
            time.format(Date(e.createdAt)) + "  " + label + line(res, e, comma)
        }
        if (!withDate || entries.isEmpty()) return body
        val date = SimpleDateFormat("d MMMM yyyy", Locale.getDefault()).format(Date(entries.first().createdAt))
        return date + "\n" + body
    }

    private fun line(res: Resources, e: TapeEntry, comma: Boolean): String {
        fun n(v: Long) = Display.number(v.toString(), comma)
        if (e.kind != TapeEntry.KIND_PALLET) return Display.expr(e.expr, comma) + " = " + Display.number(e.result, comma)
        val p = e.pallet() ?: return res.getString(R.string.tape_pallet_result, e.result)
        val r = e.palletResult()
        val head = res.getString(R.string.copy_pallet, n(p.qty), n(p.unitsPerBox), n(p.boxesPerPallet), r?.totalPallets?.let(::n) ?: e.result)
        if (r == null) return head
        val parts = buildList {
            add(head)
            if (r.fullPallets > 0) add(res.getString(R.string.copy_full, n(r.fullPallets), n(r.unitsPerFullPallet)))
            if (r.hasPartial) {
                val inside = buildList {
                    if (r.partialBoxes > 0) add(res.getString(R.string.res_boxes_n, n(r.partialBoxes)))
                    if (r.looseUnits > 0) add(res.getString(R.string.res_loose_n, n(r.looseUnits)))
                }
                add(res.getString(R.string.copy_partial, res.getString(R.string.res_partial_units, n(r.partialUnits), inside.joinToString(" + "))))
            }
        }
        return parts.joinToString("; ")
    }
}
