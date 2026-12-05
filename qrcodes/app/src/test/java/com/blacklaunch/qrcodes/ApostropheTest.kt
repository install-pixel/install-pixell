package com.blacklaunch.qrcodes

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Український апостроф усередині слова — літерний «ʼ» (U+02BC): з ним слово не рветься при переносі
 * («з’» / «явиться»), як буває з «’» чи «'».
 */
class ApostropheTest {
    @Test
    fun ukrainianWordsKeepApostropheInside() {
        val file = listOf("src/main/res/values-uk/strings.xml", "app/src/main/res/values-uk/strings.xml").map(::File).first { it.exists() }
        val bad = Regex("[а-яіїєґА-ЯІЇЄҐ](\\\\'|’|')[а-яіїєґА-ЯІЇЄҐ]").findAll(file.readText()).map { it.value }.toList()
        assertTrue("Слова з неправильним апострофом: $bad", bad.isEmpty())
    }
}
