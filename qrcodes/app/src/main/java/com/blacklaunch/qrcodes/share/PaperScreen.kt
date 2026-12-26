package com.blacklaunch.qrcodes.share

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blacklaunch.qrcodes.QrViewModel
import com.blacklaunch.qrcodes.R
import com.blacklaunch.qrcodes.data.PaperContents
import com.blacklaunch.qrcodes.data.Selection
import com.blacklaunch.qrcodes.label.LabelDesign
import com.blacklaunch.qrcodes.label.LabelPalette
import com.blacklaunch.qrcodes.label.LabelPrefs
import com.blacklaunch.qrcodes.label.LabelRenderer
import com.blacklaunch.qrcodes.label.LabelSize
import com.blacklaunch.qrcodes.label.PaperSheet
import com.blacklaunch.qrcodes.label.SizeDialog
import com.blacklaunch.qrcodes.ui.Glyph
import com.blacklaunch.qrcodes.ui.MenuRow
import com.blacklaunch.qrcodes.ui.SheetButton
import com.blacklaunch.qrcodes.ui.SheetDialog
import com.blacklaunch.qrcodes.ui.Tone
import com.blacklaunch.qrcodes.ui.WindowHint
import com.blacklaunch.qrcodes.ui.cardEdge
import com.blacklaunch.qrcodes.ui.theme.Oled
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Готові сторінки [pages] і скільки в них QR. */
class PaperPages(val pages: List<LabelDesign>, val codes: Int)

/** Сторінки «QR для друку» на наклейках [size]; null — стільки на папір не вміщається. */
fun paperPages(context: Context, c: PaperContents, size: LabelSize): PaperPages? {
    val sheet = PaperSheet(size)
    val parts = Paper.split(c.data, Paper.room(sheet.modules)) ?: return null
    val scan = context.getString(R.string.paper_scan)
    val pages = sheet.pages(
        parts,
        heading = c.heading ?: counts(context, c.codes, c.forms, 0),
        hint = { i -> if (parts.size == 1) scan else scan + " · " + context.getString(R.string.paper_part, i + 1, parts.size) },
        width = LabelRenderer.create(context)::textWidth,
    )
    return PaperPages(pages, parts.size)
}

/** «QR для друку»: як виглядатиме, скільки наклейок піде, хто це прочитає — і друк або картинка. */
@Composable
fun PaperDialog(vm: QrViewModel, what: Selection, onDismiss: () -> Unit, onMessage: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { LabelPrefs(context) }
    val renderer = remember { LabelRenderer.create(context) }
    // Та сама наклейка, що й на екрані друку: принтер у людини один.
    var size by remember { mutableStateOf(prefs.load().size.let { if (it.screen) LabelSize.DEFAULT else it }) }
    var sizeOpen by remember { mutableStateOf(false) }
    val contents by produceState<PaperContents?>(null, what) { value = vm.paper(what) }
    val made by produceState<Pair<LabelSize, PaperPages?>?>(null, contents, size) {
        val c = contents ?: return@produceState
        value = withContext(Dispatchers.Default) { size to paperPages(context, c, size) }
    }
    val title = stringResource(R.string.paper_title)
    val failed = stringResource(R.string.share_failed)
    PaperBody(
        made, contents?.labels ?: 0, onDismiss,
        onSize = { sizeOpen = true },
        onShare = { p ->
            scope.launch {
                val uris = withContext(Dispatchers.Default) { runCatching { renderer.renderPngs(context, p.pages) }.getOrNull() }
                if (uris == null || !LabelRenderer.shareImages(context, title, uris)) onMessage(failed)
                onDismiss()
            }
        },
        onPrint = { p ->
            renderer.printPages(context, title, p.pages)
            onDismiss()
        },
    )
    if (sizeOpen) SizeDialog(size, onDismiss = { sizeOpen = false }) {
        size = it
        // «Екран телефону» — лише для картинки, звичну наклейку не змінює.
        if (!it.screen) prefs.save(prefs.load().copy(size = it))
        sizeOpen = false
    }
}

/** [made] — розмір і сторінки: null — ще готується; сторінок нема — не вміщається. */
@Composable
fun PaperBody(made: Pair<LabelSize, PaperPages?>?, labels: Int, onDismiss: () -> Unit, onSize: () -> Unit, onShare: (PaperPages) -> Unit, onPrint: (PaperPages) -> Unit) {
    val ready = made?.second
    SheetDialog(onDismissRequest = onDismiss, title = stringResource(R.string.paper_title), menu = true, buttons = {
        SheetButton(stringResource(R.string.cancel), onDismiss)
        SheetButton(stringResource(R.string.print), { ready?.let(onPrint) }, tone = Tone.Confirm, enabled = ready != null)
    }) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val size = made?.first
            when {
                size == null -> Text(stringResource(R.string.near_preparing), color = Oled.TextPrimary, fontSize = 17.sp, modifier = Modifier.padding(vertical = 12.dp))
                ready == null -> Text(stringResource(R.string.paper_too_much), color = Oled.TextPrimary, fontSize = 16.sp, modifier = Modifier.fillMaxWidth().padding(8.dp))
                else -> {
                    Preview(ready.pages.first())
                    Text(
                        stringResource(R.string.paper_count, ready.codes, ready.pages.size),
                        color = Oled.TextPrimary, fontSize = 16.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    )
                }
            }
            if (size != null) {
                MenuRow(Glyph.Edit, stringResource(R.string.paper_size, "${LabelRenderer.fmt(size.widthMm)}×${LabelRenderer.fmt(size.heightMm)}"), onSize)
                if (ready != null) MenuRow(Glyph.Share, stringResource(R.string.paper_share), { onShare(ready) })
            }
            WindowHint(
                listOfNotNull(
                    stringResource(R.string.paper_hint),
                    if ((ready?.codes ?: 0) > 1) stringResource(R.string.paper_order) else null,
                    if (labels > 0) stringResource(R.string.paper_no_labels) else null,
                ).joinToString(" "),
            )
        }
    }
}

@Composable
private fun Preview(design: LabelDesign) {
    val context = LocalContext.current
    val renderer = remember { LabelRenderer.create(context) }
    val ratio = design.size.widthMm / design.size.heightMm
    Canvas(
        Modifier.heightIn(max = 200.dp).aspectRatio(ratio)
            .cardEdge(10.dp, seed = 23).clip(RoundedCornerShape(10.dp)),
    ) {
        drawIntoCanvas { renderer.draw(it.nativeCanvas, size.width / design.size.widthMm, design, LabelPalette.forView(design)) }
    }
}
