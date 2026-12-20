package com.blacklaunch.calories.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** Власні контурні іконки (у material-icons-core їх немає). */
object AppIcons {
    private fun stroke(name: String, path: String): ImageVector = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(
        PathParser().parsePathString(path).toNodes(),
        stroke = SolidColor(Color.Black), strokeLineWidth = 2.2f,
        strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
    ).build()

    val Barcode = stroke("barcode", "M4 8V5h3M17 5h3v3M20 16v3h-3M7 19H4v-3M8 9v6M11 9v6M14 9v6M17 9v6")
    val Gallery = stroke("gallery", "M5 4h14a1 1 0 0 1 1 1v14a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V5a1 1 0 0 1 1-1zM4 16l4.5-4.5 3.5 3.5 2.5-2.5L20 18M15.5 8.5h.01")
    val Flash = stroke("flash", "M13 3L5 14h6l-1 7 8-11h-6l1-7z")
    val Glass = stroke("glass", "M6 4h12l-1.6 15.2a2 2 0 0 1-2 1.8H9.6a2 2 0 0 1-2-1.8L6 4zM6.9 11c1.7-1 3.4-1 5.1 0s3.4 1 5.1 0")
    val Drop = stroke("drop", "M12 3.5c3 3.8 6 7 6 10.5a6 6 0 0 1-12 0c0-3.5 3-6.7 6-10.5z")
    val Bowl = stroke("bowl", "M3 12h18M5 12a7 7 0 0 0 14 0M9 4c-1 1 1 2 0 3M13 4c-1 1 1 2 0 3M8 20h8")
    val Heart = stroke("heart", "M12 20s-7-4.4-7-10a4 4 0 0 1 7-2.6A4 4 0 0 1 19 10c0 5.6-7 10-7 10z")
    val Back = stroke("back", "M15 5l-7 7 7 7")
    val Close = stroke("close", "M6 6l12 12M18 6L6 18")
    val Plus = stroke("plus", "M12 5v14M5 12h14")
    val ListIcon = stroke("list", "M8 7h11M8 12h11M8 17h11M4.5 7h.01M4.5 12h.01M4.5 17h.01")
}
