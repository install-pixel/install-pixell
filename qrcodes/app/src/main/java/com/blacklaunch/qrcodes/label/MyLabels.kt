package com.blacklaunch.qrcodes.label

import com.blacklaunch.qrcodes.ui.recede
import com.blacklaunch.qrcodes.ui.screenTop
import com.blacklaunch.qrcodes.ui.screenBottom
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
import com.blacklaunch.qrcodes.R
import com.blacklaunch.qrcodes.ui.BackBar
import com.blacklaunch.qrcodes.ui.Glyph
import com.blacklaunch.qrcodes.ui.MenuRow
import com.blacklaunch.qrcodes.ui.RoundButton
import com.blacklaunch.qrcodes.ui.SheetButton
import com.blacklaunch.qrcodes.ui.SheetDialog
import com.blacklaunch.qrcodes.ui.Tone
import com.blacklaunch.qrcodes.ui.cardEdge
import com.blacklaunch.qrcodes.ui.theme.pageBackground
import com.blacklaunch.qrcodes.ui.theme.Oled
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * «Мої наклейки»: картинки, які програма зберегла в галерею (Pictures/EdgeGlyph, раніше Pictures/QRaft). Android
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
                "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ? OR ${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?",
                arrayOf("Pictures/EdgeGlyph%", "Pictures/QRaft%"),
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

@Composable
fun MyLabelsScreen(onClose: () -> Unit, onMessage: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var reload by remember { mutableIntStateOf(0) }
    var items by remember { mutableStateOf<List<MyLabelsStore.Item>?>(null) }
    LaunchedEffect(reload) { items = withContext(Dispatchers.IO) { MyLabelsStore.load(context) } }
    var open by remember { mutableStateOf<MyLabelsStore.Item?>(null) }
    var menu by remember { mutableStateOf(false) }
    var deleteAsk by remember { mutableStateOf(false) }
    val deleteFailed = stringResource(R.string.my_labels_delete_failed)
    val shareTitle = stringResource(R.string.share)
    val dateFormat = remember { java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT) }

    BackHandler { if (open != null) open = null else onClose() }

    // Відкрита наклейка — «через тло»: сітка відступає й зникає, наклейка виринає (не просвічують одна крізь одну).
    val gridCover = com.blacklaunch.qrcodes.ui.coverAmount(open != null)
    Box(Modifier.fillMaxSize().pageBackground()) {
        Column(Modifier.fillMaxSize().recede(gridCover).screenTop().screenBottom()) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp).padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.my_labels), color = Oled.TextPrimary, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val list = items
            when {
                list == null -> Spacer(Modifier.weight(1f))
                list.isEmpty() -> Box(Modifier.weight(1f).fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.my_labels_empty), color = Oled.TextSecondary, fontSize = 15.sp, textAlign = TextAlign.Center)
                }
                else -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(150.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(list, key = { it.uri.toString() }) { item ->
                        Column(Modifier.clip(RoundedCornerShape(14.dp)).clickable { open = item }.padding(4.dp)) {
                            Preview(context, item.uri, 360, Modifier.fillMaxWidth().aspectRatio(1f))
                            Text(
                                dateFormat.format(java.util.Date(item.added)),
                                color = Oled.TextSecondary,
                                fontSize = 13.sp,
                                maxLines = 1,
                                modifier = Modifier.padding(top = 6.dp, start = 4.dp),
                            )
                        }
                    }
                }
            }
            BackBar(onClose)
        }

        // Перегляд однієї наклейки: «⋯» угорі праворуч (поділитися, відкрити в галереї, видалити), «Назад» — унизу.
        AnimatedVisibility(visible = open != null, enter = com.blacklaunch.qrcodes.ui.ScreenEnter, exit = com.blacklaunch.qrcodes.ui.ScreenExit) {
            val item = open ?: return@AnimatedVisibility
            Box(Modifier.fillMaxSize().pageBackground().clickable(interactionSource = null, indication = null) {}) {
                Column(Modifier.fillMaxSize().screenTop().screenBottom()) {
                    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            dateFormat.format(java.util.Date(item.added)),
                            color = Oled.TextPrimary,
                            fontSize = 20.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                        )
                    }
                    Box(Modifier.weight(1f).fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        Preview(context, item.uri, 1600, Modifier.fillMaxSize(), fit = true)
                    }
                    BackBar({ open = null }, onMore = { menu = true })
                }
            }
        }
    }

    if (menu) {
        val item = open
        SheetDialog(onDismissRequest = { menu = false }, title = null, menu = true) {
            Column {
                MenuRow(Glyph.Share, stringResource(R.string.share), {
                    menu = false
                    if (item != null) LabelRenderer.shareImage(context, shareTitle, item.uri)
                })
                MenuRow(Glyph.Gallery, stringResource(R.string.my_labels_open_gallery), {
                    menu = false
                    if (item != null) MyLabelsStore.openInGallery(context, item.uri)
                })
                MenuRow(Glyph.Delete, stringResource(R.string.delete), { menu = false; deleteAsk = true }, tone = Tone.Danger)
            }
        }
    }

    if (deleteAsk) {
        SheetDialog(
            onDismissRequest = { deleteAsk = false },
            title = stringResource(R.string.my_labels_delete_ask),
            buttons = {
                SheetButton(stringResource(R.string.cancel), { deleteAsk = false })
                SheetButton(stringResource(R.string.delete), {
                    deleteAsk = false
                    val item = open ?: return@SheetButton
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) { MyLabelsStore.delete(context, item.uri) }
                        if (ok) {
                            open = null
                            reload++
                        } else {
                            onMessage(deleteFailed)
                        }
                    }
                }, tone = Tone.Danger)
            },
        ) {}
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
