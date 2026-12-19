package com.blacklaunch.intrivo.glyph.label

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import com.blacklaunch.intrivo.ui.*
import com.blacklaunch.intrivo.ui.theme.*

import com.blacklaunch.intrivo.ui.recede
import com.blacklaunch.intrivo.ui.screenTop
import com.blacklaunch.intrivo.ui.screenBottom
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blacklaunch.intrivo.R
import com.blacklaunch.intrivo.ui.BackBar
import com.blacklaunch.intrivo.ui.Glyph
import com.blacklaunch.intrivo.ui.MenuRow
import com.blacklaunch.intrivo.ui.RoundButton
import com.blacklaunch.intrivo.ui.SheetButton
import com.blacklaunch.intrivo.ui.SheetDialog
import com.blacklaunch.intrivo.ui.Tone
import com.blacklaunch.intrivo.ui.cardEdge
import com.blacklaunch.intrivo.ui.theme.pageBackground
import com.blacklaunch.intrivo.ui.theme.Oled
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * «Мої наклейки»: картинки, які програма зберегла в галерею (Pictures/Glyph, раніше Pictures/EdgeGlyph і Pictures/QRaft). Android
 * показує програмі лише її власні збережені картинки — без жодних дозволів (після перевстановлення старі видно лише в
 * галереї телефону).
 */
object MyLabelsStore {
    data class Item(val uri: Uri, val name: String, val added: Long)

    fun load(context: Context): List<Item> {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q) return emptyList()
        val out = ArrayList<Item>()
        runCatching {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DISPLAY_NAME, MediaStore.Images.Media.DATE_ADDED),
                "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ? OR ${MediaStore.Images.Media.RELATIVE_PATH} LIKE ? OR ${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?",
                arrayOf("Pictures/Glyph%", "Pictures/EdgeGlyph%", "Pictures/QRaft%"),
                "${MediaStore.Images.Media.DATE_ADDED} DESC",
            )?.use { c ->
                val id = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val name = c.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val added = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                while (c.moveToNext()) {
                    val uri = android.content.ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, c.getLong(id))
                    out.add(Item(uri, c.getString(name).orEmpty(), c.getLong(added) * 1000))
                }
            }
        }
        return out
    }

    /** Картинка зменшена до [px] (мініатюра в сітці чи перегляд). */
    fun preview(context: Context, uri: Uri, px: Int): Bitmap? {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q) return null
        return runCatching { context.contentResolver.loadThumbnail(uri, android.util.Size(px, px), null) }.getOrNull()
    }

    fun delete(context: Context, uri: Uri): Boolean = runCatching { context.contentResolver.delete(uri, null, null) > 0 }.getOrDefault(false)

    fun openInGallery(context: Context, uri: Uri) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "image/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        }
    }
}

/** Що відкрито для перегляду: збережена в програмі наклейка (макет) чи картинка з галереї. */
private sealed interface Opened {
    data class Mine(val label: SavedLabel) : Opened
    data class Picture(val item: MyLabelsStore.Item) : Opened
}

/**
 * «Мої наклейки»: угорі — збережені в програмі (кнопкою-закладкою на наклейці; відкриваються для змін), нижче —
 * картинки, збережені в галерею.
 */
@Composable
fun MyLabelsScreen(onClose: () -> Unit, onMessage: (String) -> Unit, onOpenSaved: (SavedLabel) -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var reload by remember { mutableIntStateOf(0) }
    var pictures by remember { mutableStateOf<List<MyLabelsStore.Item>?>(null) }
    var mine by remember { mutableStateOf<List<SavedLabel>?>(null) }
    LaunchedEffect(reload) {
        mine = withContext(Dispatchers.IO) { CollectionStore.load(context) }
        pictures = withContext(Dispatchers.IO) { MyLabelsStore.load(context) }
    }
    var open by remember { mutableStateOf<Opened?>(null) }
    var menu by remember { mutableStateOf(false) }
    var deleteAsk by remember { mutableStateOf(false) }
    val deleteFailed = stringResource(R.string.gl_my_labels_delete_failed)
    val savedToGallery = stringResource(R.string.gl_share_saved_gallery)
    val saveFailed = stringResource(R.string.gl_share_save_failed)
    val shareTitle = stringResource(R.string.gl_share)
    val renderer = remember { LabelRenderer.create(context) }
    val dateFormat = remember { java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT) }
    fun dateOf(o: Opened) = dateFormat.format(java.util.Date(when (o) { is Opened.Mine -> o.label.time; is Opened.Picture -> o.item.added }))

    BackHandler { if (open != null) open = null else onClose() }

    // Відкрита наклейка — «через тло»: сітка відступає й зникає, наклейка виринає (не просвічують одна крізь одну).
    val gridCover = com.blacklaunch.intrivo.ui.coverAmount(open != null)
    Box(Modifier.fillMaxSize().pageBackground()) {
        Column(Modifier.fillMaxSize().recede(gridCover).screenTop().screenBottom()) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp).padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.gl_my_labels), color = Oled.TextPrimary, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val a = mine
            val b = pictures
            when {
                a == null || b == null -> Spacer(Modifier.weight(1f))
                a.isEmpty() && b.isEmpty() -> Box(Modifier.weight(1f).fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.gl_my_labels_empty), color = Oled.TextSecondary, fontSize = 15.sp, textAlign = TextAlign.Center)
                }
                else -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(150.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Підписи розділів — лише коли є обидва (інакше зайві слова).
                    val both = a.isNotEmpty() && b.isNotEmpty()
                    if (both) item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) { Section(stringResource(R.string.gl_my_labels_section_mine)) }
                    items(a, key = { "m" + it.id }) { label ->
                        Tile(dateOf(Opened.Mine(label))) { m -> Thumb(label.thumb, label.time, 360, m) }.let { tile ->
                            Box(Modifier.clip(RoundedCornerShape(14.dp)).clickable { open = Opened.Mine(label) }) { tile() }
                        }
                    }
                    if (both) item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) { Section(stringResource(R.string.gl_my_labels_section_gallery)) }
                    items(b, key = { "g" + it.uri.toString() }) { item ->
                        Tile(dateOf(Opened.Picture(item))) { m -> Preview(context, item.uri, 360, m) }.let { tile ->
                            Box(Modifier.clip(RoundedCornerShape(14.dp)).clickable { open = Opened.Picture(item) }) { tile() }
                        }
                    }
                }
            }
            BackBar(onClose)
        }

        // Перегляд однієї наклейки: «⋯» — дії, «Назад» — унизу.
        AnimatedVisibility(visible = open != null, enter = com.blacklaunch.intrivo.ui.ScreenEnter, exit = com.blacklaunch.intrivo.ui.ScreenExit) {
            var last by remember { mutableStateOf<Opened?>(null) }
            open?.let { last = it }
            val o = last ?: return@AnimatedVisibility
            Box(Modifier.fillMaxSize().pageBackground().clickable(interactionSource = null, indication = null) {}) {
                Column(Modifier.fillMaxSize().screenTop().screenBottom()) {
                    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(dateOf(o), color = Oled.TextPrimary, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 8.dp))
                        // Збережена в програмі — одразу видно, що її можна змінити.
                        if (o is Opened.Mine) RoundButton(Glyph.Edit, stringResource(R.string.gl_my_labels_edit), { onOpenSaved(o.label) }, size = 46.dp)
                    }
                    // Меню наклейки — довгим утриманням самої наклейки («⋯» в Intrivo немає).
                    Box(
                        Modifier.weight(1f).fillMaxWidth().padding(16.dp)
                            .pointerInput(Unit) { detectTapGestures(onLongPress = { menu = true }) },
                        contentAlignment = Alignment.Center,
                    ) {
                        when (o) {
                            is Opened.Mine -> Thumb(o.label.thumb, o.label.time, 1600, Modifier.fillMaxSize(), fit = true)
                            is Opened.Picture -> Preview(context, o.item.uri, 1600, Modifier.fillMaxSize(), fit = true)
                        }
                    }
                    BackBar({ open = null })
                }
            }
        }
    }

    if (menu) {
        val o = open
        SheetDialog(onDismissRequest = { menu = false }, title = null, menu = true) {
            Column {
                if (o is Opened.Mine) {
                    MenuRow(Glyph.Edit, stringResource(R.string.gl_my_labels_edit), { menu = false; onOpenSaved(o.label) })
                    MenuRow(Glyph.Share, stringResource(R.string.gl_share), {
                        menu = false
                        scope.launch {
                            val uri = withContext(Dispatchers.Default) { renderer.renderPng(context, o.label.design) }
                            LabelRenderer.shareImage(context, shareTitle, uri)
                        }
                    })
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                        MenuRow(Glyph.Download, stringResource(R.string.gl_share_save_gallery), {
                            menu = false
                            scope.launch {
                                val name = "Glyph-" + java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.ROOT).format(java.util.Date())
                                val ok = withContext(Dispatchers.IO) { renderer.saveToGallery(context, o.label.design, name) }
                                onMessage(if (ok) savedToGallery else saveFailed)
                                if (ok) reload++
                            }
                        })
                    }
                }
                if (o is Opened.Picture) {
                    MenuRow(Glyph.Share, stringResource(R.string.gl_share), {
                        menu = false
                        LabelRenderer.shareImage(context, shareTitle, o.item.uri)
                    })
                    MenuRow(Glyph.Gallery, stringResource(R.string.gl_my_labels_open_gallery), {
                        menu = false
                        MyLabelsStore.openInGallery(context, o.item.uri)
                    })
                }
                MenuRow(Glyph.Delete, stringResource(R.string.gl_delete), { menu = false; deleteAsk = true }, tone = Tone.Danger)
            }
        }
    }

    if (deleteAsk) {
        val o = open
        SheetDialog(
            onDismissRequest = { deleteAsk = false },
            title = stringResource(if (o is Opened.Mine) R.string.gl_collect_delete_ask else R.string.gl_my_labels_delete_ask),
            buttons = {
                SheetButton(stringResource(R.string.gl_cancel), { deleteAsk = false })
                SheetButton(stringResource(R.string.gl_delete), {
                    deleteAsk = false
                    when (o) {
                        is Opened.Mine -> scope.launch {
                            withContext(Dispatchers.IO) { CollectionStore.delete(context, o.label.id) }
                            open = null
                            reload++
                        }
                        is Opened.Picture -> scope.launch {
                            val ok = withContext(Dispatchers.IO) { MyLabelsStore.delete(context, o.item.uri) }
                            if (ok) {
                                open = null
                                reload++
                            } else {
                                onMessage(deleteFailed)
                            }
                        }
                        null -> Unit
                    }
                }, tone = Tone.Danger)
            },
        ) {}
    }
}

/** Підпис розділу в сітці. */
@Composable
private fun Section(text: String) {
    Text(text, color = Oled.TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(start = 4.dp, top = 6.dp))
}

/** Плитка: картинка й дата під нею. */
private fun Tile(date: String, picture: @Composable (Modifier) -> Unit): @Composable () -> Unit = {
    Column(Modifier.padding(4.dp)) {
        picture(Modifier.fillMaxWidth().aspectRatio(1f))
        Text(date, color = Oled.TextSecondary, fontSize = 13.sp, maxLines = 1, modifier = Modifier.padding(top = 6.dp, start = 4.dp))
    }
}

/** Мініатюра збереженої в програмі наклейки (із файлу). */
@Composable
private fun Thumb(file: java.io.File, version: Long, px: Int, modifier: Modifier, fit: Boolean = false) {
    val bitmap by produceState<Bitmap?>(null, file, version) {
        value = withContext(Dispatchers.IO) { runCatching { android.graphics.BitmapFactory.decodeFile(file.absolutePath) }.getOrNull() }
    }
    Box(
        modifier.then(if (fit) Modifier else Modifier.clip(RoundedCornerShape(12.dp)).background(Color(0x14FFFFFF)).cardEdge(12.dp, seed = 9)),
        contentAlignment = Alignment.Center,
    ) {
        bitmap?.let {
            Image(it.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Fit, modifier = if (fit) Modifier.fillMaxSize() else Modifier.fillMaxSize().padding(8.dp))
        }
    }
}

@Composable
private fun Preview(context: Context, uri: Uri, px: Int, modifier: Modifier, fit: Boolean = false) {
    val bitmap by produceState<Bitmap?>(null, uri, px) { value = withContext(Dispatchers.IO) { MyLabelsStore.preview(context, uri, px) } }
    Box(
        modifier
            .then(if (fit) Modifier else Modifier.clip(RoundedCornerShape(12.dp)).background(Color(0x14FFFFFF)).cardEdge(12.dp, seed = 7)),
        contentAlignment = Alignment.Center,
    ) {
        bitmap?.let {
            Image(
                it.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = if (fit) Modifier.fillMaxSize() else Modifier.fillMaxSize().padding(8.dp),
            )
        }
    }
}
