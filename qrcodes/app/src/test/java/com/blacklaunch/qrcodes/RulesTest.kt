package com.blacklaunch.qrcodes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Правила з RULES.md, які видно просто з коду й текстів. Швидкі: йдуть у кожному прогоні. Впав — або виправ код, або, якщо
 * правило справді змінилось (рішення Вадима), зміни спершу RULES.md.
 */
class RulesTest {
    private val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "RULES.md").exists() }
    private val main = File(root, "app/src/main")
    private val kotlin = File(main, "java").walkTopDown().filter { it.extension == "kt" }.associateWith { it.readText().replace("\r\n", "\n") }
    private val rules = File(root, "RULES.md").readText()

    private fun File.short() = relativeTo(File(main, "java/com/blacklaunch/qrcodes")).invariantSeparatorsPath

    /** Рядки коду без коментарів: (файл:номер, рядок). */
    private fun code(skip: (File) -> Boolean = { false }) = kotlin.filterKeys { !skip(it) }.flatMap { (f, t) ->
        t.lines().mapIndexed { i, l -> "${f.short()}:${i + 1}" to l }.filterNot { (_, l) -> l.trim().let { it.startsWith("//") || it.startsWith("*") || it.startsWith("/*") } }
    }

    private fun none(why: String, bad: List<String>) = assertTrue("$why\n" + bad.joinToString("\n"), bad.isEmpty())

    private fun strings(dir: String): Map<String, String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(main, "res/$dir/strings.xml"))
        val out = linkedMapOf<String, String>()
        for (tag in listOf("string", "string-array", "plurals")) doc.getElementsByTagName(tag).let { list ->
            for (i in 0 until list.length) list.item(i).let { n -> out[n.attributes.getNamedItem("name").nodeValue] = n.textContent }
        }
        return out
    }

    private val languages = listOf("values", "values-uk", "values-pl")

    // ---------- Кнопки й дотик ----------

    /** К2. Галочка в кнопці-виборі поверталась тричі — і щоразу кнопка міняла розмір. */
    @Test
    fun choiceButtonHasNoTick() {
        val body = kotlin.values.first { "fun ChoiceChip(" in it }.substringAfter("fun ChoiceChip(").substringBefore("\n}\n")
        assertTrue("ChoiceChip має сталу висоту", "ButtonSize.height" in body)
        assertTrue("У ChoiceChip знову значок: RULES.md, К2", "GlyphIcon" !in body && "✓" !in body)
    }

    /** Д2. Рамка разом зі звичайним clickable: іній і «вибране» з'являлись лише після першого дотику (1.50.1 і раніше). */
    @Test
    fun framedButtonsUseBodyClickable() {
        val bad = mutableListOf<String>()
        for ((f, text) in kotlin) {
            val lines = text.lines()
            fun chain(i: Int) = lines[i].trim().let { it.startsWith(".") || it.startsWith("//") }
            lines.forEachIndexed { i, l ->
                if (!Regex("""\.clickable\b""").containsMatchIn(l)) return@forEachIndexed
                var a = i
                while (a > 0 && chain(a)) a--
                var b = i
                while (b + 1 < lines.size && chain(b + 1)) b++
                if (lines.subList(a, b + 1).any { "pencilFrame(" in it }) bad += "${f.short()}:${i + 1}"
            }
        }
        none("Кнопка з рамкою — лише bodyClickable (RULES.md, Д2):", bad)
    }

    /** В1. Жодного стандартного вигляду Android. */
    @Test
    fun noStockControls() {
        val stock = Regex("""(?<![A-Za-z.])(Switch|Slider|AlertDialog|DropdownMenu|OutlinedTextField|OutlinedButton|TextButton|Checkbox|RadioButton|Snackbar|LinearProgressIndicator|CircularProgressIndicator)\(""")
        none("Стандартний елемент Android (RULES.md, В1):", code().filter { (_, l) -> stock.containsMatchIn(l) }.map { it.first })
    }

    /** В3. Текст читається: контраст із тлом теми не менший за 4,5. */
    @Test
    fun textContrast() {
        fun light(c: androidx.compose.ui.graphics.Color): Double {
            fun f(v: Float) = v.toDouble().let { if (it <= 0.03928) it / 12.92 else Math.pow((it + 0.055) / 1.055, 2.4) }
            return 0.2126 * f(c.red) + 0.7152 * f(c.green) + 0.0722 * f(c.blue)
        }
        val bad = com.blacklaunch.qrcodes.ui.ThemeMode.entries.flatMap { mode ->
            val p = com.blacklaunch.qrcodes.ui.theme.Palettes.of(mode)
            listOf("текст" to p.text, "пояснення" to p.secondary, "головна дія" to p.confirm, "видалити" to p.danger).mapNotNull { (what, c) ->
                val a = light(c); val b = light(p.page)
                val k = (maxOf(a, b) + 0.05) / (minOf(a, b) + 0.05)
                if (k < 4.5) "$mode · $what: %.2f".format(k) else null
            }
        }
        none("Блідий текст (RULES.md, В3):", bad)
    }

    // ---------- Тексти ----------

    /** Т1. Три мови: ті самі ключі й ті самі підстановки. */
    @Test
    fun threeLanguagesMatch() {
        val all = languages.associateWith { strings(it) }
        val base = all.getValue("values")
        // Те, чого не перекладають, живе лише в основному файлі.
        val doc = File(main, "res/values/strings.xml").readText()
        val fixed = Regex("""name="([^"]+)"[^>]*translatable="false"""").findAll(doc).map { it.groupValues[1] }.toSet()
        val holes = Regex("""%(\d+\$)?[ds]""")
        val bad = mutableListOf<String>()
        for (lang in languages.drop(1)) {
            val here = all.getValue(lang)
            (base.keys - fixed - here.keys).forEach { bad += "$lang: немає «$it»" }
            (here.keys - base.keys).forEach { bad += "$lang: зайвий «$it»" }
            for ((k, v) in here) {
                val want = holes.findAll(base[k] ?: continue).map { it.value }.toList().sorted()
                val got = holes.findAll(v).map { it.value }.toList().sorted()
                if (want.toSet() != got.toSet()) bad += "$lang: «$k» — $got замість $want"
            }
        }
        none("Мови розійшлись (RULES.md, Т1):", bad)
    }

    /** Т2. Жодного тексту в коді (назва мови самою мовою — не переклад). */
    @Test
    fun noWordsInCode() {
        val word = Regex(""""[^"\n]*[А-Яа-яІіЇїЄєҐґ]{2,}[^"\n]*"""")
        none("Текст у коді (RULES.md, Т2):", code().filter { (_, l) -> "Log." !in l && "error(" !in l && "require(" !in l && "AppLanguage." !in l && word.containsMatchIn(l.substringBefore(" // ")) }.map { "${it.first}  ${it.second.trim().take(120)}" })
    }

    /** Т4. Слова, яких у текстах для людей немає. */
    @Test
    fun wordsWeDoNotUse() {
        val banned = mapOf(
            "values-uk" to listOf("скло", "скля", "машинк", "OLED", "EdgeGlyph", "QRaft", "Помилка!", "Увага!"),
            "values-pl" to listOf("szkł", "maszyn", "OLED", "EdgeGlyph", "QRaft", "Błąd!", "Uwaga!", "naklej"),
            "values" to listOf("glass", "typewriter", "OLED", "EdgeGlyph", "QRaft", "Error!", "Warning!", "sticker"),
        )
        none("Слово, якого ми не вживаємо (RULES.md, Т4):", banned.flatMap { (lang, words) ->
            strings(lang).flatMap { (k, v) -> words.filter { v.contains(it, ignoreCase = true) }.map { "$lang/$k: «$it» у «${v.trim().take(80)}»" } }
        })
    }

    /** К9. Довідка й підказки звуть кнопку так, як вона підписана: «…» у тексті — справжній напис цією ж мовою. */
    @Test
    fun helpNamesRealButtons() {
        // Не кнопки: приклади, слова в переносному значенні, дозвіл Android і назви у відмінку.
        val notButtons = setOf(
            "⋯", "+", "−", "1234", "живий", "żywy", "living", "стрілка вниз", "strzałka w dół",
            "пристрої поруч", "urządzenia w pobliżu", "nearby devices", "приватна",
            "вибраному", "перевірку сканера", "моїх наклейках", "моїх наклейок",
            "ulubionych", "cofnąć", "moich etykietach", "moich etykiet",
        )
        fun bare(t: String) = t.replace("\\u00A0", "").replace(Regex("""\s*\(?%\d\$[ds]\)?|[:…]"""), "").trim().lowercase()
        val quotes = mapOf("values-uk" to "«»", "values-pl" to "„”", "values" to "“”")
        val bad = quotes.flatMap { (lang, q) ->
            val texts = strings(lang)
            val labels = texts.values.map { bare(it) }.toSet()
            texts.flatMap { (k, v) ->
                val foreign = v.filter { it in "«»„“”" && it !in q }.map { "$lang/$k: чужі лапки $it" }.distinct()
                foreign + Regex("${q[0]}([^$q]+)${q[1]}").findAll(v).flatMap { it.groupValues[1].split(" → ", " / ") }
                    .filter { '%' !in it && bare(it) !in labels && bare(it) !in notButtons }.map { "$lang/$k: «$it»" }
            }
        }
        none("У тексті названо кнопку, якої немає (RULES.md, К9):", bad)
    }

    /** Кожен текст десь показується: зайвий — слід забутої чи недоробленої функції. */
    @Test
    fun everyTextIsUsed() {
        val used = main.walkTopDown().filter { it.extension in setOf("kt", "xml") }.joinToString("\n") { it.readText() }
        none("Текст ніде не показується:", strings("values").keys.filter { !Regex("""(R\.(string|array)\.|@string/)$it\b""").containsMatchIn(used) })
    }

    /** Г1. Дію людини підтверджуємо без «хто»: «Видалено», а не «Видалила». */
    @Test
    fun peopleActionsAreImpersonal() {
        val bad = strings("values-uk").filter { (k, v) -> !k.startsWith("tip_") && !k.startsWith("help") && !k.startsWith("tour") && Regex("""^(Видалила|Зберегла|Скопіювала|Перенесла|Створила|Додала|Надіслала)\b""").containsMatchIn(v) }
        none("Дія людини — безособово (RULES.md, Г1):", bad.map { "${it.key}: ${it.value}" })
    }

    // ---------- Безпека ----------

    /** Б1, Б2. Без інтернету і без копії в Google. */
    @Test
    fun staysOnThePhone() {
        val manifest = File(main, "AndroidManifest.xml").readText()
        val internet = Regex("""<uses-permission[^>]*android\.permission\.INTERNET"[^>]*>""").findAll(manifest).toList()
        assertTrue("Дозвіл INTERNET (RULES.md, Б1)", internet.all { "tools:node=\"remove\"" in it.value } && internet.isNotEmpty())
        assertTrue("allowBackup (RULES.md, Б2)", "android:allowBackup=\"false\"" in manifest)
    }

    // ---------- Самі правила ----------

    /** Кожен тест, названий у RULES.md, справді існує: правило не лишиться «під охороною» тесту, якого вже немає. */
    @Test
    fun namedTestsExist() {
        val tests = File(root, "app/src/test/java").walkTopDown().filter { it.extension == "kt" }.associate { it.nameWithoutExtension to it.readText() }
        val named = Regex("""`([A-Z]\w+Test)(?:\.(\w+))?`""").findAll(rules).toList()
        assertTrue("RULES.md не називає тестів", named.size > 15)
        none("RULES.md посилається на тест, якого немає:", named.filter { m ->
            val file = tests[m.groupValues[1]]
            file == null || (m.groupValues[2].isNotEmpty() && "fun ${m.groupValues[2]}(" !in file)
        }.map { it.value }.toList())
    }

    /** Номери правил не повторюються, і кожне каже, хто його стереже. */
    @Test
    fun everyRuleHasGuard() {
        val rows = rules.lines().filter { Regex("""^\| [А-ЯІЇЄҐ]\d+ \|""").containsMatchIn(it) }
        assertTrue("у RULES.md замало правил", rows.size > 30)
        val ids = rows.map { it.split("|")[1].trim() }
        assertEquals("номер правила повторюється", ids.size, ids.toSet().size)
        none("Правило без «хто стереже» (назва тесту або «очі»):", rows.filter { r -> r.split("|").let { it.size < 5 || it[4].isBlank() } })
    }

    /** П2. На GitHub ідуть і тести екранів: до 1.50.2 вони там мовчки пропускались. */
    @Test
    fun serverRunsScreenTests() {
        val yml = File(root.parentFile, ".github/workflows/qrcodes.yml").readText()
        assertTrue("CI без -Pscreens (RULES.md, П2)", Regex("""testDebugUnitTest[^\n]*-Pscreens|-Pscreens[^\n]*testDebugUnitTest""").containsMatchIn(yml))
    }
}
