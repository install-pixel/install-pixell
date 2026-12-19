package com.blacklaunch.intrivo.scan

import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

/**
 * Розбір дампів ML Kit (OcrDump на телефоні) тим самим [AdviceParser], що в програмі, — на ПК, без телефона.
 * Запускається лише з `-PocrDumps=<папка>`; результат — `replay.tsv` у тій самій папці (рядки й рамки для перевірки).
 * Фото й дампи в репозиторій не йдуть.
 */
class OcrReplay {
    private class Dump(val name: String, val rot: Int, val words: List<OcrWord>, val codes: List<OcrCode>, val lineAngles: List<Pair<String, Float>>)

    private fun load(f: File): Dump {
        var name = f.name; var rot = 0
        val words = mutableListOf<OcrWord>(); val codes = mutableListOf<OcrCode>(); val angles = mutableListOf<Pair<String, Float>>()
        var tilt = Float.NaN; var len = 0
        f.readLines().forEach { l ->
            val p = l.split('\t')
            when (p[0]) {
                "B" -> if (p.size >= 5) codes += OcrCode(p[1], p[4].toFloatOrNull() ?: 0f)
                "L" -> { angles += p[1] to (p[6].replace(',', '.').toFloatOrNull() ?: 0f); tilt = angles.last().second; len = p[1].length }
                "W" -> words += OcrWord(p[1], p[2].toFloat(), p[3].toFloat(), p[4].toFloat(), p[5].toFloat(), tilt, len)
                else -> if (l.startsWith("# ")) {
                    name = l.substring(2).substringBefore(" rot=")
                    rot = l.substringAfter("rot=").substringBefore(' ').toInt()
                }
            }
        }
        return Dump(name, rot, words, codes, angles)
    }

    private fun angle(d: Dump): Float {
        val a = d.lineAngles.filter { it.first.length >= 4 }.map { it.second }.sorted()
        return if (a.isEmpty()) 0f else a[a.size / 2]
    }

    @Test
    fun replay() {
        val dir = System.getProperty("ocrDumps")?.let(::File)
        assumeTrue(dir != null && dir.isDirectory)
        val out = StringBuilder()
        dir!!.listFiles { f -> f.name.matches(Regex(""".*\.r\d+\.txt""")) }!!.map(::load).groupBy { it.name }.toSortedMap().forEach { (name, rots) ->
            // Як AdviceReader: найкраще прочитання (з повторним розбором зі штрихкодами) і рівне для рамок.
            var best: Pair<Dump, AdviceScan>? = null
            for (r in listOf(0, 90, 270, 180).mapNotNull { k -> rots.firstOrNull { it.rot == k } }) {
                val s = AdviceParser.parse(r.words, angle = angle(r))
                if (best == null || s.score > best.second.score) best = r to s
                if (abs(angle(r)) < 20f && s.lines.isNotEmpty() && s.number != null) break
            }
            val (d, first) = best ?: return@forEach
            if (first.lines.isEmpty() && first.number == null) return@forEach
            val scan = if (d.codes.isNotEmpty()) AdviceParser.parse(d.words, d.codes, angle(d)) else first
            out.append("# $name\trot=${d.rot}\tangle=${"%.1f".format(angle(d))}\tPA=${scan.number}\tpage=${scan.page}/${scan.pages}\tlines=${scan.lines.size}\n")
            scan.lines.forEach { l ->
                out.append("${l.lineNo}\t${l.sku}\t${l.qty}\t${l.boxesPerPallet}x${l.unitsPerBox}=${l.eachesPerPallet}\t${if (l.suspicious) "!" else ""}\t" +
                    "${l.left.toInt()},${l.top.toInt()},${l.right.toInt()},${l.bottom.toInt()}\t${l.description}\n")
            }
        }
        File(dir, "replay.tsv").writeText(out.toString())
    }

    /** Наклейки, деліверки, TAG — як AdviceReader: поворот з найбільшим балом (відомий документ, рівний, довжина тексту). */
    @Test
    fun docs() {
        val dir = System.getProperty("ocrDumps")?.let(::File)
        assumeTrue(dir != null && dir.isDirectory)
        val out = StringBuilder()
        dir!!.listFiles { f -> f.name.matches(Regex(""".*\.r\d+\.txt""")) }!!.map { it to load(it) }.groupBy { it.second.name }.toSortedMap().forEach { (name, rots) ->
            val doc = rots.maxByOrNull { (f, d) ->
                val chars = f.readLines().filter { it.startsWith("L\t") }.sumOf { it.split('\t')[1].length }
                (if (DocParser.kind(d.words) != null) 1000 else 0) + (if (abs(angle(d)) < 20f) 500 else 0) + chars / 10
            }!!
            val (f, d) = doc
            val codes = f.readLines().filter { it.startsWith("B\t") }.map { it.split('\t') }.filter { it.size >= 5 }
                .map { OcrCodeAt(it[1], it[3].toFloatOrNull() ?: 0f, it[4].toFloatOrNull() ?: 0f) }
            val found = DocParser.parse(d.words, codes, angle(d))
            out.append("# $name\trot=${d.rot}\tangle=${"%.1f".format(angle(d))}\tkind=${DocParser.kind(d.words, codes)}\tfound=${found.size}\n")
            found.forEach { s ->
                out.append("  ${s.kind}\tDN=${s.deliveryNote}\tHU=${s.hu}\tpage=${s.page}/${s.pages}\tcart=${s.cart}\n")
                s.rows.forEach { r -> out.append("  ${r.pos}\t${r.pa}\t${r.sku}\t${r.qty}\t${r.description}\n") }
            }
        }
        File(dir, "docs.tsv").writeText(out.toString())
    }
}
