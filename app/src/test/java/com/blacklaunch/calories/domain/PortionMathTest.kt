package com.blacklaunch.calories.domain

import com.blacklaunch.calories.data.FoodItem
import org.junit.Assert.assertEquals
import org.junit.Test

class PortionMathTest {
    private fun food(unit: PortionUnit, unitGrams: Double, pack: Double? = null, piece: Double? = null) = FoodItem(
        ref = "c:1", name = "x", brand = null, imageKey = null, emoji = "", category = "", per100 = Nutr(100.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0),
        unit = unit, unitGrams = unitGrams, packageGrams = pack, health = Health.GREEN, warn = false, tags = emptySet(), pieceGrams = piece,
    )
    private fun grams(g: Double) = Portion(PortionUnit.GRAMS, g / 100, Size.M, g)

    @Test fun pieceWeight_nativeAndCustom() {
        assertEquals(120.0, PortionMath.gramsFor(food(PortionUnit.PIECE, 120.0), PortionUnit.PIECE), 0.01)
        // Ковбаса в грамах, користувач сказав «у пачці 8 шт» по 400 г → штука 50 г.
        val salami = food(PortionUnit.GRAMS, 100.0, pack = 400.0, piece = PortionMath.pieceFromPack(400.0, 8))
        assertEquals(50.0, PortionMath.gramsFor(salami, PortionUnit.PIECE), 0.01)
        assertEquals(400.0, PortionMath.gramsFor(salami, PortionUnit.PACKAGE), 0.01)
    }

    @Test fun gramsToPieces_convertsQuantity() {
        val f = food(PortionUnit.GRAMS, 100.0, piece = 50.0)
        assertEquals(4.0, PortionMath.switchUnit(f, grams(200.0), PortionUnit.PIECE).qty, 0.0)
        assertEquals(200.0, PortionMath.switchUnit(f, grams(200.0), PortionUnit.PIECE).grams, 0.01)
        assertEquals(2.5, PortionMath.switchUnit(f, grams(130.0), PortionUnit.PIECE).qty, 0.0)   // 2,6 → 2,5
        assertEquals(0.5, PortionMath.switchUnit(f, grams(10.0), PortionUnit.PIECE).qty, 0.0)    // не менше ½
        assertEquals(Limits.MAX_QTY, PortionMath.switchUnit(f, grams(5000.0), PortionUnit.PIECE).qty, 0.0)
    }

    @Test fun piecesToGrams_keepsWeight() {
        val f = food(PortionUnit.PIECE, 120.0)
        val p = PortionMath.portionOf(f, PortionUnit.PIECE, 1.5, Size.L)
        val g = PortionMath.switchUnit(f, p, PortionUnit.GRAMS)
        assertEquals(PortionUnit.GRAMS, g.unit)
        assertEquals(252.0, g.grams, 0.01)  // 120 × 1,5 × 1,4
    }

    @Test fun toPackage_isOnePackage() {
        val f = food(PortionUnit.GRAMS, 100.0, pack = 400.0, piece = 50.0)
        val p = PortionMath.switchUnit(f, grams(150.0), PortionUnit.PACKAGE)
        assertEquals(1.0, p.qty, 0.0)
        assertEquals(400.0, p.grams, 0.01)
    }

    @Test fun customPiece_hasNoSize() {
        // S/M/L лише для «розмірних» одиниць; упаковка — завжди M.
        val f = food(PortionUnit.GRAMS, 100.0, pack = 400.0)
        assertEquals(Size.M, PortionMath.portionOf(f, PortionUnit.PACKAGE, 1.0, Size.L).size)
        assertEquals(400.0, PortionMath.portionOf(f, PortionUnit.PACKAGE, 1.0, Size.L).grams, 0.01)
    }

    @Test fun defaultPortion_opensInPiecesWhenKnown() {
        assertEquals(PortionUnit.PIECE, PortionMath.defaultPortion(food(PortionUnit.GRAMS, 100.0, piece = 25.0)).unit)
        assertEquals(25.0, PortionMath.defaultPortion(food(PortionUnit.GRAMS, 100.0, piece = 25.0)).grams, 0.01)
        assertEquals(PortionUnit.GRAMS, PortionMath.defaultPortion(food(PortionUnit.GRAMS, 100.0)).unit)
        // Своя «людська» одиниця (скибка) важливіша за задану штуку.
        assertEquals(PortionUnit.SLICE, PortionMath.defaultPortion(food(PortionUnit.SLICE, 30.0, piece = 25.0)).unit)
    }

    @Test fun oldDishItems_becomePiecesOnlyWhenEven() {
        val f = food(PortionUnit.GRAMS, 100.0, piece = 50.0)
        assertEquals(Portion(PortionUnit.PIECE, 3.0, Size.M, 150.0), PortionMath.guessPortion(f, 150.0))
        assertEquals(Portion(PortionUnit.PIECE, 1.5, Size.M, 75.0), PortionMath.guessPortion(f, 75.0))
        assertEquals(PortionUnit.GRAMS, PortionMath.guessPortion(f, 160.0).unit)   // 3,2 шт — лишаємо грами
        assertEquals(PortionUnit.GRAMS, PortionMath.guessPortion(food(PortionUnit.GRAMS, 100.0), 150.0).unit)
    }

    @Test fun portionCode_roundTrip() {
        val p = Portion(PortionUnit.PIECE, 2.5, Size.L, 350.0)
        assertEquals(p, Portion.decode(p.encode(), 350.0))
        assertEquals(Portion(PortionUnit.PORTION, 1.0, Size.M, 80.0), Portion.decode("", 80.0))
    }

    @Test fun unitWeightFromSnapshot() {
        assertEquals(100.0, PortionMath.unitGramsOf(Portion(PortionUnit.PIECE, 2.0, Size.L, 280.0), 280.0), 0.01)
        assertEquals(100.0, PortionMath.unitGramsOf(Portion(PortionUnit.GRAMS, 2.8, Size.M, 280.0), 280.0), 0.01)
    }
}
