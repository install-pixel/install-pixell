package com.blacklaunch.qrcodes.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PersistableBundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blacklaunch.qrcodes.qr.codeKind
import com.blacklaunch.qrcodes.QrViewModel
import com.blacklaunch.qrcodes.R
import com.blacklaunch.qrcodes.SaveResult
import com.blacklaunch.qrcodes.qr.CodeFormat
import com.blacklaunch.qrcodes.data.QrCode
import com.blacklaunch.qrcodes.label.LabelScreen
import com.blacklaunch.qrcodes.scan.CameraScreen
import com.blacklaunch.qrcodes.ui.theme.Oled
import com.blacklaunch.qrcodes.ui.theme.pageBackground
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class BannerMsg(val text: String, val action: String? = null, val onAction: () -> Unit = {}, val id: Long = System.nanoTime(), val stamp: Boolean = false)

/**
 * Дві сторінки, гортаються свайпом: «Вибране» і «Створити». Поверх — камера, друк, код на весь екран, меню.
 */
@Composable
fun AppRoot(vm: QrViewModel, sharedText: String?, onSharedConsumed: () -> Unit, onLanguageChanged: () -> Unit, sharedFile: android.net.Uri? = null, onFileConsumed: () -> Unit = {}, sharedPictures: List<android.net.Uri> = emptyList(), onPicturesConsumed: () -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val saved by vm.all.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val foldersRead by vm.folders.collectAsStateWithLifecycle()
    val folders = foldersRead.orEmpty()
    // Папки: меню папки, назва нової (з двох кодів чи з «У папку…»), перейменування, вибір папки.
    var folderMenuFor by remember { mutableStateOf<com.blacklaunch.qrcodes.data.Folder?>(null) }
    var combine by remember { mutableStateOf<Pair<QrCode, QrCode>?>(null) }
    var folderDelete by remember { mutableStateOf<com.blacklaunch.qrcodes.data.Folder?>(null) }
    var folderRename by remember { mutableStateOf<com.blacklaunch.qrcodes.data.Folder?>(null) }
    var moveFor by remember { mutableStateOf<QrCode?>(null) }
    var newFolderFor by remember { mutableStateOf<QrCode?>(null) }
    val pager = rememberPagerState(initialPage = 0) { 2 }
    val focus = remember { FocusRequester() }

    var input by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue("")) }
    var mode by rememberSaveable { mutableStateOf(InputMode.Manual) }
    // Що створюємо: QR чи штрихкод (зберігається з кодом).
    val appSettings = remember { com.blacklaunch.qrcodes.settings.AppSettings(context) }
    var format by rememberSaveable { mutableStateOf(appSettings.lastFormat) }
    // Запам'ятовуємо вибір — хто робить лише штрихкоди, не перемикає щоразу.
    LaunchedEffect(format) { appSettings.lastFormat = format }
    // Назва з форми (Wi‑Fi, контакт, сайт) — стане назвою коду при збереженні.
    var pendingName by rememberSaveable { mutableStateOf<String?>(null) }
    var modeMenu by remember { mutableStateOf(false) }
    // Переживає перезапуск екрана після зміни мови: лишаєшся в налаштуваннях і можеш одразу вибрати іншу.
    var settingsOpen by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    // Пошук у збережених — у капсулі внизу (лупа в кінці порожньої капсули).
    var searching by rememberSaveable { mutableStateOf(false) }
    var searchValue by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue("")) }
    var formOpen by remember { mutableStateOf<FormKind?>(null) }
    var camera by rememberSaveable { mutableStateOf<InputMode?>(null) }
    var pendingCamera by remember { mutableStateOf<InputMode?>(null) }
    var fullscreen by remember { mutableStateOf<QrCode?>(null) }
    // Сусіди відкритого коду (вибране чи список, з якого відкрили) — гортаються вправо-вліво.
    var fullIds by remember { mutableStateOf<List<Long>>(emptyList()) }
    var fullStart by remember { mutableStateOf(0) }
    // Що зараз видно в списку «Створити» (з папкою й пошуком) — у тому ж порядку.
    var listVisible by remember { mutableStateOf<List<QrCode>>(emptyList()) }
    // Меню відкрили з екрана форми: на наклейку й картинкою вона йде такою, як зараз (з уже введеним).
    var menuNow by remember { mutableStateOf<String?>(null) }
    // Код на весь екран уже відпливає — сторінки під ним повертаються разом із цим, а не після.
    var fullLeaving by remember { mutableStateOf(false) }
    if (fullscreen == null) fullLeaving = false
    val dropZone = remember { DropZone() }
    var menuFor by remember { mutableStateOf<QrCode?>(null) }
    var renameFor by remember { mutableStateOf<QrCode?>(null) }
    var contentFor by remember { mutableStateOf<QrCode?>(null) }
    // Серія (false) чи список (true); null — закрито.
    var batchOpen by remember { mutableStateOf<Boolean?>(null) }
    val formStore = remember { com.blacklaunch.qrcodes.data.FormStore(context) }
    var forms by remember { mutableStateOf(formStore.load()) }
    var formEdit by remember { mutableStateOf<com.blacklaunch.qrcodes.qr.ScanForm?>(null) }
    var formEditing by remember { mutableStateOf(false) }
    var formFill by remember { mutableStateOf<com.blacklaunch.qrcodes.qr.ScanForm?>(null) }
    // «Вибрати кілька»: id вибраних кодів (null — звичайний список).
    var selection by remember { mutableStateOf<Set<Long>?>(null) }
    // Вибрали більше, ніж уміщається на наклейку, — питаємо, що робити.
    var capFor by remember { mutableStateOf<List<QrCode>?>(null) }
    var moveMany by remember { mutableStateOf<List<QrCode>?>(null) }
    // Порожня нова папка (з меню «Створити») і коди, знайдені на одному фото.
    var emptyFolderAsk by remember { mutableStateOf(false) }
    var manyFound by remember { mutableStateOf<List<Pair<String, com.blacklaunch.qrcodes.qr.CodeKind?>>?>(null) }
    var newFolderMany by remember { mutableStateOf<List<QrCode>?>(null) }
    val labelPrefs = remember { com.blacklaunch.qrcodes.label.LabelPrefs(context) }
    // Відкрита папка у списку — нові коди й форми створюються в ній.
    var currentFolder by rememberSaveable { mutableStateOf<Long?>(null) }
    // Форми, створені раніше, — теж рядками в списку.
    LaunchedEffect(Unit) { formStore.load().forEach { vm.linkForm(it, null) } }
    var labelFor by remember { mutableStateOf<List<QrCode>?>(null) }
    var myLabelsOpen by remember { mutableStateOf(false) }
    // Обмін з іншим Glyph: що передаємо → (камера) → запрошення з QR → передавання; прийняти; отриманий файл.
    var giveFor by remember { mutableStateOf<com.blacklaunch.qrcodes.data.Selection?>(null) }
    var inviteFor by remember { mutableStateOf<com.blacklaunch.qrcodes.data.Selection?>(null) }
    // «QR для друку»: що друкуємо, а під час сканування — зібрані частини (лише поки відкрита камера).
    var paperFor by remember { mutableStateOf<com.blacklaunch.qrcodes.data.Selection?>(null) }
    val paperStack = remember { com.blacklaunch.qrcodes.share.PaperStack() }
    val paperSeen = remember { HashSet<String>() }
    var paperHave by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var fromPaper by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf<Pair<com.blacklaunch.qrcodes.data.Selection, com.blacklaunch.qrcodes.share.Invite>?>(null) }
    var receiving by remember { mutableStateOf(false) }
    var got by remember { mutableStateOf<Pair<java.io.File, com.blacklaunch.qrcodes.data.Contents>?>(null) }
    // «На мій новий телефон»: чи відкрите вікно; з приватним чи без — відповідь чекає на вибір файлу.
    var moveOpen by remember { mutableStateOf(false) }
    var backupPrivate by rememberSaveable { mutableStateOf(false) }
    // Наклейка, відкрита з «Моїх наклейок» для змін (макет і номер).
    var labelSaved by remember { mutableStateOf<com.blacklaunch.qrcodes.label.SavedLabel?>(null) }
    var banner by remember { mutableStateOf<BannerMsg?>(null) }
    // Вібровідгук «так» на збереження.
    val rootHaptics = LocalHaptics.current
    var focusAfterCamera by remember { mutableIntStateOf(0) }

    // Приватне не потрапляє ні на наклейку, ні у вибір «зі збережених».
    val openCodes = remember(saved) { saved.orEmpty().filter { !it.isPrivate } }
    val guard = remember(saved) { com.blacklaunch.qrcodes.data.PrivateGuard(saved.orEmpty().filter { it.isPrivate }) }
    val textPrivateNo = stringResource(R.string.private_no_share)
    val textPrivateOn = stringResource(if (PrivateLock.available(context)) R.string.private_done else R.string.private_done_open)
    val textPrivateOff = stringResource(R.string.private_undone)
    val textPrivateFolder = stringResource(R.string.private_in_folder)
    val textNotOpened = stringResource(R.string.private_unlock_failed)
    val textShare = stringResource(R.string.give)
    val textGotFolder = stringResource(R.string.got_folder)
    val textSaved = stringResource(R.string.saved)
    val textAlready = stringResource(R.string.already_saved)
    val textDeleted = stringResource(R.string.deleted)
    val textUndo = stringResource(R.string.undo)
    val textMyLabels = stringResource(R.string.my_labels)
    val deletedManyText = stringResource(R.string.deleted_n)
    val textCopied = stringResource(R.string.copied)
    val textUnfavorited = stringResource(R.string.unfavorited)
    val textMovedTo = stringResource(R.string.folder_moved)
    val textTakenOut = stringResource(R.string.folder_taken_out)
    val textUngrouped = stringResource(R.string.folder_ungrouped)
    val textBatchMore = stringResource(R.string.batch_already)
    val textNewFolder = stringResource(R.string.folder_new)
    val textFolderDefault = stringResource(R.string.folder_default_name)
    // Типова назва нової папки: «Папка», далі «Папка 1», «Папка 2»… — перша вільна.
    val nextFolderName = remember(folders, textFolderDefault) {
        val taken = folders.map { it.name.trim() }.toSet()
        if (textFolderDefault !in taken) textFolderDefault else generateSequence(1) { it + 1 }.map { "$textFolderDefault $it" }.first { it !in taken }
    }
    val textNoCamera = stringResource(R.string.camera_denied)

    fun show(text: String, action: String? = null, stamp: Boolean = false, onAction: () -> Unit = {}) {
        banner = BannerMsg(text, action, onAction, stamp = stamp)
    }
    LaunchedEffect(banner) {
        val b = banner ?: return@LaunchedEffect
        // Штамп досьє тримається довше — щоб устиг «ляснути» й побути на місці.
        delay(if (b.action != null) UNDO_MS else if (b.stamp) 3200L else 2200L)
        if (banner?.id == b.id) banner = null
    }

    // Дуже багато кодів — один раз попереджаємо, що список може працювати повільніше (без заборони).
    val manyText = stringResource(R.string.many_codes, Limits.MANY_CODES)
    var warnedMany by rememberSaveable { mutableStateOf(false) }
    val tooMany = (saved?.size ?: 0) >= Limits.MANY_CODES
    LaunchedEffect(tooMany) {
        if (tooMany && !warnedMany) {
            warnedMany = true
            show(manyText)
        }
    }

    /** «Створено кодів: 5…» і чесно — скільки з них уже було (вони переїхали в цю папку). */
    fun batchText(done: String, codes: List<QrCode>, created: Int, folder: String): String =
        done.format(created, folder) + if (codes.size > created) " " + textBatchMore.format(codes.size - created) else ""

    fun formOf(code: QrCode): com.blacklaunch.qrcodes.qr.ScanForm? =
        com.blacklaunch.qrcodes.qr.ScanForm.idFromLink(code.content)?.let { id -> forms.firstOrNull { it.id == id } }

    val unlock = rememberUnlock { show(textNotOpened) }

    fun isPrivate(form: com.blacklaunch.qrcodes.qr.ScanForm?) = form != null && saved.orEmpty().any { it.isPrivate && it.content == form.link }

    /** Приватне — спершу відбиток чи PIN. Уже відкрите й зараз на екрані — вдруге не питаємо (меню → зміст, копіювати). */
    fun guarded(code: QrCode, action: () -> Unit) {
        val onScreen = fullscreen?.id == code.id || formFill?.link == code.content
        if (code.isPrivate && !onScreen) unlock(action) else action()
    }

    // Програму згорнули — відкрите приватне закривається.
    androidx.compose.runtime.DisposableEffect(Unit) {
        val hide = {
            if (fullscreen?.isPrivate == true) { fullscreen = null; menuFor = null }
            if (contentFor?.isPrivate == true) contentFor = null
            if (isPrivate(formFill)) { formFill = null; menuFor = null; formEditing = false }
            // Редактор форми відкривають і просто зі списку, без заповнення.
            if (isPrivate(formEdit)) formEditing = false
        }
        PrivateLock.onClose = hide
        onDispose { if (PrivateLock.onClose === hide) PrivateLock.onClose = null }
    }

    /** Дотик у списку: код — на весь екран, форма — відкрити заповнення. */
    fun openCode(code: QrCode, siblings: List<QrCode> = listOf(code)) = guarded(code) {
        if (code.isForm) {
            formOf(code)?.let { formFill = it }
        } else {
            // Форми відкриваються окремим екраном — серед сусідів їх немає.
            // Приватний відкривається сам, і до приватних не можна догортати від звичайних.
            val ids = (if (code.isPrivate) listOf(code) else siblings.filter { !it.isForm && !it.isPrivate }).map { it.id }.ifEmpty { listOf(code.id) }
            fullIds = if (code.id in ids) ids else listOf(code.id)
            fullStart = fullIds.indexOf(code.id).coerceAtLeast(0)
            fullscreen = code
        }
    }

    /** Коди — на наклейку; більше, ніж уміщається читабельних (25 мм із підписом), — спершу питаємо. */
    fun openLabel(list: List<QrCode>) {
        if (list.any { it.isPrivate }) show(textPrivateNo)
        val codes = list.filter { !it.isForm && !it.isPrivate }
        if (codes.isEmpty()) return
        val size = labelPrefs.load().size
        if (codes.size > 1 && codes.size > com.blacklaunch.qrcodes.label.LabelLayout.capacity(size)) capFor = codes else labelFor = codes
    }

    fun selectedCodes(): List<QrCode> = selection?.let { sel -> saved.orEmpty().filter { it.id in sel } }.orEmpty()

    fun delete(code: QrCode) {
        vm.delete(code)
        // Рядок-форма: видаляється й сама форма (з можливістю повернути).
        val form = if (code.isForm) formOf(code) else null
        if (form != null) forms = formStore.remove(form.id)
        rootHaptics.delete()
        show(textDeleted, textUndo) {
            vm.restore(code)
            if (form != null) forms = formStore.save(form)
            banner = null
        }
    }

    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            camera = pendingCamera
        } else {
            // Без дозволу камера не відкрилась — повертаємо значок «вручну».
            inviteFor = null
            mode = InputMode.Manual
            show(textNoCamera)
        }
        pendingCamera = null
    }

    // Експорт / імпорт кодів: файл вибирає користувач (системне вікно), доступ — лише до нього.
    val textExported = stringResource(R.string.backup_exported)
    val textBadFile = stringResource(R.string.backup_bad_file)
    val textGiveFailed = stringResource(R.string.give_failed)
    val textPreparing = stringResource(R.string.near_preparing)
    val textBackupFailed = stringResource(R.string.backup_failed)
    val textShareFailed = stringResource(R.string.share_failed)
    val textNoCodes = stringResource(R.string.scan_not_found)
    /** Файл (свій чи отриманий) — спершу показуємо, що в ньому. */
    fun look(file: java.io.File?) {
        scope.launch {
            val about = file?.let { vm.peek(it) }
            val empty = about != null && about.gift && about.codes + about.forms + about.labels == 0
            if (file == null || about == null || empty) show(textBadFile) else got = file to about
        }
    }

    /** Код із камери: частина «QR для друку» — збираємо; зібрали все — те саме вікно «Отримано», що й для файлу. */
    fun takePart(text: String): com.blacklaunch.qrcodes.scan.PartTaken {
        val taken = com.blacklaunch.qrcodes.scan.PartTaken.Taken
        if (inviteFor != null || !com.blacklaunch.qrcodes.share.Paper.isPaper(text)) return com.blacklaunch.qrcodes.scan.PartTaken.No
        // Той самий код камера бачить багато разів на секунду — кажемо про нього раз.
        if (text in paperSeen) return taken
        paperSeen += text
        when (val step = if (com.blacklaunch.qrcodes.share.Paper.isNewer(text)) null else paperStack.add(text)) {
            null -> show(context.getString(R.string.paper_newer))
            com.blacklaunch.qrcodes.share.PaperStack.Step.Broken -> { rootHaptics.delete(); show(context.getString(R.string.paper_broken)) }
            is com.blacklaunch.qrcodes.share.PaperStack.Step.More -> { rootHaptics.confirm(); paperHave = step.have to step.total }
            is com.blacklaunch.qrcodes.share.PaperStack.Step.Whole -> {
                rootHaptics.confirm()
                camera = null
                mode = InputMode.Manual
                scope.launch {
                    val file = vm.fromPaper(step.data)
                    if (file == null) show(context.getString(R.string.paper_broken)) else look(file)
                }
                return com.blacklaunch.qrcodes.scan.PartTaken.Done
            }
        }
        return taken
    }

    fun openFile(uri: android.net.Uri) {
        scope.launch {
            // Не в головному потоці: файл із хмари відкривається довго.
            val file = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { context.contentResolver.openInputStream(uri)?.let { vm.receive(it) } }.getOrNull() }
            look(file)
        }
    }

    fun add(file: java.io.File) {
        scope.launch {
            val a = vm.importFrom(file, textGotFolder)
            file.delete()
            // Форми з файлу вже в сховищі — перечитуємо, інакше їхні рядки не відкривались до перезапуску програми.
            forms = formStore.load()
            val already = if (a != null && a.already > 0) ". " + context.getString(R.string.got_already, a.already) else ""
            show(
                when {
                    a == null -> textBadFile
                    a.total == 0 -> context.getString(R.string.got_nothing_new)
                    else -> context.getString(R.string.got_added, com.blacklaunch.qrcodes.share.counts(context, a.codes, a.forms, a.labels)) + already
                },
            )
            if (a != null && a.codes + a.forms > 0) pager.animateScrollToPage(1, animationSpec = PAGE_ANIM)
        }
    }

    // Файл Glyph, який відкрили у «Файлах» чи яким поділились.
    LaunchedEffect(sharedFile) {
        val uri = sharedFile ?: return@LaunchedEffect
        onFileConsumed()
        openFile(uri)
    }

    // Ще жодного коду — відкриваємо «Створити», а не порожнє «Вибране».
    var startChosen by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(saved == null) {
        val list = saved ?: return@LaunchedEffect
        if (!startChosen && list.isEmpty()) pager.scrollToPage(1)
        startChosen = true
    }

    val exportFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val n = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { context.contentResolver.openOutputStream(uri, "wt")?.use { vm.exportTo(it, backupPrivate) } }.getOrNull() }
            show(if (n != null) textExported.format(n) else textBackupFailed)
        }
    }
    val importFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        openFile(uri)
    }

    /** Коди (чи наклейки) — іншому Glyph; з камерою для QR отримувача. */
    val nearby = com.blacklaunch.qrcodes.share.rememberNearbyGate { show(context.getString(it)) }

    fun startBackup(withPrivate: Boolean) {
        backupPrivate = withPrivate
        // Той самий .glyph, що й для іншої людини: дотик до файлу одразу відкриває Glyph (.json не відкривав).
        exportFile.launch("Glyph-backup-${java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(java.util.Date())}.glyph")
    }

    fun openCamera(m: InputMode) {
        focusManager.clearFocus()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            camera = m
        } else {
            pendingCamera = m
            cameraPermission.launch(Manifest.permission.CAMERA)
        }
    }

    /** Напряму на телефон поруч: дозвіл і Bluetooth, далі камера для QR з того телефона. */
    fun sendNearby(what: com.blacklaunch.qrcodes.data.Selection) = nearby(true) {
        inviteFor = what
        openCamera(InputMode.ScanQr)
    }

    LaunchedEffect(camera) {
        if (camera != null) return@LaunchedEffect
        paperStack.clear()
        paperSeen.clear()
        // Підказка доживає, поки камера зникає з екрана, — інакше текст блимнув би.
        kotlinx.coroutines.delay(400)
        paperHave = null
        if (pendingCamera == null) fromPaper = false
    }

    // Текст, яким поділились з іншої програми, — у поле, на сторінку створення.
    LaunchedEffect(sharedText) {
        val text = sharedText ?: return@LaunchedEffect
        input = TextFieldValue(text, TextRange(text.length))
        pager.scrollToPage(1)
        onSharedConsumed()
    }
    // Картинки з QR, якими поділились (месенджер, галерея): те саме, що й «з галереї» в камері, лише без камери.
    LaunchedEffect(sharedPictures) {
        if (sharedPictures.isEmpty()) return@LaunchedEffect
        val pictures = sharedPictures
        onPicturesConsumed()
        scope.launch {
            val found = pictures.flatMap { com.blacklaunch.qrcodes.scan.codesIn(context, it) }.distinctBy { it.first }
            val parts = found.map { takePart(it.first) }
            val codes = found.filterIndexed { i, _ -> parts[i] == com.blacklaunch.qrcodes.scan.PartTaken.No }
            if (com.blacklaunch.qrcodes.scan.PartTaken.Done in parts) {
                paperStack.clear()
                paperSeen.clear()
                paperHave = null
                return@launch
            }
            // Камеру відкрито — підказка з лічильником уже там.
            paperHave?.takeIf { codes.size < found.size }?.let { (have, total) ->
                show(context.getString(R.string.paper_more, have, total))
                return@launch
            }
            if (codes.isEmpty()) {
                if (found.isEmpty()) show(textNoCodes)
                return@launch
            }
            if (com.blacklaunch.qrcodes.share.Invite.parse(codes[0].first) != null) {
                show(context.getString(R.string.near_invite_seen))
                return@launch
            }
            pager.scrollToPage(1)
            if (codes.size == 1) {
                val (text, kind) = codes[0]
                input = TextFieldValue(text, TextRange(text.length))
                pendingName = null
                if (kind != null) format = kind
                mode = InputMode.Manual
            } else {
                manyFound = codes
            }
        }
    }
    // Пішли на «Вибране» — клавіатуру ховаємо.
    LaunchedEffect(pager.currentPage) {
        if (pager.currentPage == 0) {
            focusManager.clearFocus()
            keyboard?.hide()
        }
    }
    // Текст із фото — одразу в поле з клавіатурою, щоб підправити.
    LaunchedEffect(focusAfterCamera) {
        if (focusAfterCamera == 0) return@LaunchedEffect
        delay(150)
        runCatching { focus.requestFocus() }
        keyboard?.show()
    }

    /** Один вихід із пошуку — і кнопкою, і «Назад»: інакше поле лишалось у роботі й клавіатура вискакувала знову. */
    fun closeSearch() {
        searching = false
        searchValue = TextFieldValue("")
        focusManager.clearFocus()
        keyboard?.hide()
    }
    BackHandler(enabled = searching && camera == null && labelFor == null) { closeSearch() }
    BackHandler(enabled = !searching && pager.currentPage == 1 && camera == null && labelFor == null) {
        scope.launch { pager.animateScrollToPage(0, animationSpec = PAGE_ANIM) }
    }
    // «Назад» у режимі вибору — просто вийти з нього.
    BackHandler(enabled = selection != null && camera == null && labelFor == null) { selection = null }

    // Під меню й вікнами — розмитий і притемнений фон, як у Black Glass. Камера, друк і код на весь екран закривають
    // усе чорним — під ними нічого не розмиваємо (зайва робота для відеочипа й батареї).
    val blur = backdropAmount(capFor != null || moveMany != null || emptyFolderAsk || manyFound != null || newFolderMany != null || giveFor != null || sending != null || receiving || got != null || moveOpen || folderMenuFor != null || folderDelete != null || combine != null || folderRename != null || moveFor != null || newFolderFor != null || formOpen != null || settingsOpen || modeMenu || menuFor != null || renameFor != null || contentFor != null || batchOpen != null || formEditing || DialogMotion.open > 0)
    // Останні значення лишаються, поки екран плавно зникає.
    var lastCamera by remember { mutableStateOf(InputMode.ScanQr) }
    camera?.let { lastCamera = it }
    var lastLabel by remember { mutableStateOf<List<QrCode>>(emptyList()) }
    var lastFormFill by remember { mutableStateOf<com.blacklaunch.qrcodes.qr.ScanForm?>(null) }
    labelFor?.let { lastLabel = it }
    formFill?.let { lastFormFill = it }
    // Повноекранні екрани міняються «через тло»: нижній відступає й зникає, верхній виринає (THEMES.md 15.4).
    val baseCover = coverAmount(camera != null || formFill != null || labelFor != null || myLabelsOpen || (fullscreen != null && !fullLeaving))
    val formCover = coverAmount(labelFor != null || myLabelsOpen)
    val labelCover = coverAmount(myLabelsOpen)

    // Розмиття під будь-яким вікном — для всього під ним: сторінок, відкритої форми, наклейки, «Моїх наклейок»
    // (раніше розмивались лише сторінки, і крізь скляне вікно над формою чітко просвічували її поля).
    Box(Modifier.fillMaxSize().pageBackground().backdrop(blur)) {
        val hold = LocalPageHold.current
        Column(Modifier.fillMaxSize().recede(baseCover).screenTop().screenBottom().imePadding().swipePages(pager, hold, scope, PAGE_FLING)) {
            // Положення сторінки (0 — «Вибране», 1 — «Створити», між ними — поки їдуть): назви вгорі міняються разом із рухом.
            val position = { pager.currentPage + pager.currentPageOffsetFraction }
            PageTabs(position, selected = { pager.targetPage }, onSettings = { settingsOpen = true }) { scope.launch { pager.animateScrollToPage(it, animationSpec = PAGE_ANIM) } }
            HorizontalPager(
                state = pager,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                beyondViewportPageCount = 1,
                // Свайп — власний ([swipePages]): лише явний рух убік і не зі списку «Створити».
                userScrollEnabled = false,
            ) { page ->
                // Сторінка, що йде, трохи тьмяніє й зменшується; нова — проявляється.
                val pageModifier = Modifier.graphicsLayer {
                    val away = kotlin.math.abs((pager.currentPage - page) + pager.currentPageOffsetFraction).coerceIn(0f, 1f)
                    alpha = 1f - 0.45f * away
                    val sc = 1f - 0.05f * away
                    scaleX = sc
                    scaleY = sc
                }
                Box(pageModifier) {
                when (page) {
                    0 -> FavoritesPage(
                        favorites,
                        onOpen = { openCode(it, favorites.orEmpty()) },
                        onMenu = { menuFor = it },
                        onReorder = { vm.reorderFavorites(it) },
                        zone = dropZone,
                        // Форма з кодом на обкладинці — плитка показує її спільний код (як відкривається).
                        coverOf = { code -> if (code.isPrivate) null else formOf(code)?.takeIf { it.cover }?.let { f -> f.content(f.startValues(), f.startEnabled(), java.util.Date(), EnterWay.text) } },
                        onUnfavorite = { code ->
                            vm.unfavorite(code)
                            show(textUnfavorited, textUndo) {
                                vm.refavorite(code)
                                banner = null
                            }
                        },
                    )
                    else -> CreatePage(
                        input = input,
                        onInputChange = {
                            // Поле очистили — і запропонована формою назва вже ні до чого.
                            if (it.text.isEmpty()) pendingName = null
                            input = it
                        },
                        mode = mode,
                        onModeClick = { modeMenu = true },
                        onSave = {
                            vm.save(input.text, format, pendingName, currentFolder) {
                                if (it == SaveResult.Saved) rootHaptics.confirm()
                                // Збережено — у досьє сповіщення стає штампом «ЗБЕРЕЖЕНО» (Notice, stamp).
                                show(if (it == SaveResult.Saved) textSaved else textAlready, stamp = it == SaveResult.Saved)
                            }
                            // Збережено — назад на старт: поле порожнє, клавіатура схована, код уже в списку.
                            input = TextFieldValue("")
                            pendingName = null
                            mode = InputMode.Manual
                            focusManager.clearFocus()
                            keyboard?.hide()
                        },
                        // Папки ще читаються — список чекає їх, щоб коди з папок не майнули в загальному списку.
                        saved = saved.takeIf { foldersRead != null },
                        folders = folders,
                        listActions = SavedListActions(
                            onOpen = { openCode(it, listVisible) },
                            onVisible = { listVisible = it },
                            onCodeMenu = { menuFor = it },
                            onFolderMenu = { folderMenuFor = it },
                            onDelete = ::delete,
                            onReorder = { vm.reorder(it) },
                            onCombine = { dragged, target -> combine = dragged to target },
                            onIntoFolder = { code, folder ->
                                vm.moveToFolder(code, folder.id)
                                show(textMovedTo.format(folder.name))
                            },
                            selection = selection,
                            onToggle = { code ->
                                if (!code.isForm) selection = selection?.let { if (code.id in it) it - code.id else it + code.id }
                            },
                        ),
                        focusRequester = focus,
                        format = format,
                        onFormatChange = { format = it },
                        searching = searching,
                        searchValue = searchValue,
                        onSearchChange = { searchValue = it },
                        onSearch = {
                            searching = true
                            focusAfterCamera++
                        },
                        onCloseSearch = { closeSearch() },
                        openFolderId = currentFolder,
                        onOpenFolder = { currentFolder = it },
                        selectionCount = selection?.size,
                        onSelectionClose = { selection = null },
                        onSelectionLabel = {
                            openLabel(selectedCodes())
                            selection = null
                        },
                        onSelectionFolder = { moveMany = selectedCodes() },
                        onSelectionShare = {
                            giveFor = com.blacklaunch.qrcodes.data.Selection.Codes(selectedCodes().map { it.id })
                            selection = null
                        },
                        // Усе, що зараз у списку (папка чи знайдене); уже все вибрано — зняти.
                        onSelectionAll = {
                            val ids = listVisible.filter { !it.isForm }.map { it.id }.toSet()
                            selection = if (selection.orEmpty().containsAll(ids)) emptySet() else selection.orEmpty() + ids
                        },
                        onSelectionDelete = {
                            val gone = selectedCodes()
                            gone.forEach { vm.delete(it) }
                            selection = null
                            rootHaptics.delete()
                            show(deletedManyText.format(gone.size), textUndo) {
                                gone.forEach { vm.restore(it) }
                                banner = null
                            }
                        },
                    )
                }
                }
            }
        }

        // Заповнення форми для сканера — на весь екран (друк із форми відкривається поверх неї).
        AnimatedVisibility(
            visible = formFill != null,
            enter = ScreenEnter,
            exit = ScreenExit,
        ) {
            lastFormFill?.let { f ->
                androidx.compose.runtime.key(f.id, f.fields) {
                Box(Modifier.fillMaxSize().recede(formCover)) {
                    val closed = isPrivate(f)
                    KeepOffScreenshots(closed)
                    ScanFormScreen(
                        form = f,
                        saved = openCodes,
                        onClose = { formFill = null },
                        onEdit = { formEdit = f; formEditing = true },
                        onRemember = { updated -> forms = formStore.save(updated); if (formFill?.id == updated.id) formFill = updated },
                        onMessage = { show(it) },
                        covered = labelFor != null || menuFor != null || renameFor != null,
                        onMenu = { now ->
                            val entry = saved.orEmpty().firstOrNull { it.content == f.link }
                            if (entry != null) {
                                menuNow = now
                                menuFor = entry
                            }
                            entry != null
                        },
                        // Друк форми: коди такі, як зараз на екрані (не зберігаються в списку).
                        onPrint = { parts ->
                            if (closed) { show(textPrivateNo); return@ScanFormScreen }
                            labelFor = parts.mapIndexed { i, (content, title) ->
                                QrCode(id = -(i + 1).toLong(), content = content, name = title, format = com.blacklaunch.qrcodes.qr.CodeKind.QR.storage)
                            }
                        },
                    )
                }
                }
            }
        }

        AnimatedVisibility(
            visible = labelFor != null,
            enter = ScreenEnter,
            exit = ScreenExit,
        ) {
            // Новий набір кодів — новий макет наклейки.
            androidx.compose.runtime.key(lastLabel, labelSaved?.id) {
                Box(Modifier.fillMaxSize().recede(labelCover)) {
                LabelScreen(
                    start = lastLabel,
                    saved = openCodes,
                    guard = guard,
                    onClose = { labelFor = null; labelSaved = null },
                    onMessage = { show(it) },
                    onShare = { giveFor = it },
                    // Де подивитись збережені — кнопкою просто в сповіщенні.
                    onCollected = { show(it, textMyLabels) { banner = null; myLabelsOpen = true } },
                    startDesign = labelSaved?.design,
                    collectionId = labelSaved?.id,
                )
                }
            }
        }

        // «Мої наклейки» — збережені в галерею картинки (з меню «Більше» або з «Поділитися» на наклейці).
        AnimatedVisibility(
            visible = myLabelsOpen,
            enter = ScreenEnter,
            exit = ScreenExit,
        ) {
            com.blacklaunch.qrcodes.label.MyLabelsScreen(
                onClose = { myLabelsOpen = false },
                onMessage = { show(it) },
                guard = guard,
                onGive = { giveFor = com.blacklaunch.qrcodes.data.Selection.Labels(it) },
                // Відкрити збережену для змін: «Мої наклейки» відпливають, під ними — наклейка з цим макетом.
                onOpenSaved = { label ->
                    labelSaved = label
                    if (labelFor == null) labelFor = emptyList()
                    myLabelsOpen = false
                },
            )
        }

        // Камера — над формою й наклейками: звідти теж передають на телефон поруч і сканують його QR.
        AnimatedVisibility(
            visible = camera != null,
            enter = ScreenEnter,
            exit = ScreenExit,
        ) {
            val m = lastCamera
            // Розмір віконця — на весь час, поки камера відкрита: fromPaper гасне раніше, ніж вона зникне з екрана.
            val cameraForPaper = remember { fromPaper }
            CameraScreen(
                scanQr = m == InputMode.ScanQr,
                hint = when {
                    inviteFor != null -> stringResource(R.string.near_scan)
                    paperHave != null -> paperHave!!.let { (have, total) -> stringResource(R.string.paper_progress, have, total) }
                    fromPaper -> stringResource(R.string.paper_point)
                    else -> null
                },
                wide = m != InputMode.ScanQr || cameraForPaper,
                hints = if (cameraForPaper) listOf(stringResource(R.string.paper_point), stringResource(R.string.paper_progress, 20, 20)) else emptyList(),
                onPart = ::takePart,
                onResult = { text, scanned ->
                    val invite = com.blacklaunch.qrcodes.share.Invite.parse(text)
                    val what = inviteFor
                    inviteFor = null
                    if (what != null || invite != null) {
                        camera = null
                        when {
                            what == null -> show(context.getString(R.string.near_invite_seen))
                            invite == null -> show(context.getString(R.string.near_not_invite))
                            else -> sending = what to invite
                        }
                        return@CameraScreen
                    }
                    input = TextFieldValue(text, TextRange(text.length))
                    pendingName = null
                    // Дубль — того самого виду: зісканували штрихкод — створюємо штрихкод.
                    if (scanned != null) format = scanned
                    camera = null
                    mode = InputMode.Manual
                    if (m == InputMode.PhotoText) focusAfterCamera++
                },
                onClose = {
                    inviteFor = null
                    camera = null
                    mode = InputMode.Manual
                },
                onMessage = { show(it) },
                onMany = if (inviteFor != null) null else { list ->
                    camera = null
                    mode = InputMode.Manual
                    manyFound = list
                },
            )
        }

        DropZonePill(dropZone, stringResource(R.string.favorite_remove))
        DropGhost(dropZone)

        // Сповіщення — поверх усього (і камери), завжди вгорі.
        Banner(banner?.text, banner?.action, banner?.onAction ?: {}, stamp = banner?.stamp == true, key = banner?.id)
    }

    formOpen?.let { kind ->
        PayloadForm(kind, onDismiss = { formOpen = null }) { content, name ->
            formOpen = null
            // Готовий текст — у поле (код одразу видно вгорі), назва — при збереженні. Такі коди бувають лише QR.
            input = TextFieldValue(content, TextRange(content.length))
            pendingName = name
            format = com.blacklaunch.qrcodes.qr.CodeKind.QR
            mode = InputMode.Manual
        }
    }

    if (settingsOpen) {
        SettingsDialog(
            onDismiss = { settingsOpen = false },
            onLanguageChanged = onLanguageChanged,
            onMove = {
                settingsOpen = false
                moveOpen = true
            },
            onGiveAll = {
                settingsOpen = false
                giveFor = com.blacklaunch.qrcodes.data.Selection.Everything
            },
            onImport = {
                settingsOpen = false
                importFile.launch(ANY_FILE)
            },
        )
    }

    if (modeMenu) {
        ModeMenu(
            onDismiss = { modeMenu = false },
            onPick = { picked ->
                modeMenu = false
                mode = picked
                when (picked) {
                    InputMode.Manual -> focusAfterCamera++
                    InputMode.ScanQr, InputMode.PhotoText -> openCamera(picked)
                }
            },
            onNewFolder = {
                modeMenu = false
                emptyFolderAsk = true
            },
            onMyLabels = {
                modeMenu = false
                myLabelsOpen = true
            },
            onReceive = {
                modeMenu = false
                if (com.blacklaunch.qrcodes.share.Nearby.supported(context)) nearby(false) { receiving = true } else show(context.getString(R.string.near_old))
            },
            onPaper = {
                modeMenu = false
                fromPaper = true
                openCamera(InputMode.ScanQr)
            },
            onOpenFile = {
                modeMenu = false
                importFile.launch(ANY_FILE)
            },
            onFields = {
                // Нова форма для сканера — одразу редактор; готова з'явиться в списку збережених.
                modeMenu = false
                formEdit = null
                formEditing = true
            },
            onBatch = { list ->
                modeMenu = false
                batchOpen = list
            },
            onForm = {
                modeMenu = false
                formOpen = it
            },
        )
    }

    fullscreen?.let { shown ->
        // Свіжа версія запису (після перейменування чи зірочки).
        val code = saved?.firstOrNull { it.id == shown.id } ?: shown
        // Свіжі версії (після перейменування чи зірочки); зниклі (видалені) — випадають.
        val byId = saved.orEmpty().associateBy { it.id }
        val codes = fullIds.mapNotNull { byId[it] }.ifEmpty { listOf(code) }
        FullscreenCode(
            codes,
            start = fullStart,
            covered = menuFor != null || renameFor != null || contentFor != null || moveFor != null,
            onDismiss = { fullscreen = null },
            onLeaving = { fullLeaving = true },
            onMenu = { menuFor = it },
            onCurrent = { fullscreen = it },
        )
    }

    // Знайомство «Як це працює» — один раз, новачкові (ще немає жодного коду). «Я вже вмію» — ще й вимикає підказки.
    if (Helper.on && !Helper.tourShown && saved?.isEmpty() == true) {
        val store = remember { com.blacklaunch.qrcodes.settings.AppSettings(context) }
        fun tourDone(helper: Boolean) {
            Helper.tourShown = true
            store.tourShown = true
            if (!helper) {
                Helper.on = false
                store.helper = false
            }
        }
        SheetDialog(
            onDismissRequest = { tourDone(true) },
            title = stringResource(R.string.tour_title),
            buttons = {
                SheetButton(stringResource(R.string.tour_skip), { tourDone(false) })
                SheetButton(stringResource(R.string.tour_ok), { tourDone(true) }, tone = Tone.Confirm)
            },
        ) {
            Column(Modifier.bouncyScroll(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf(R.string.tour_1, R.string.tour_2, R.string.tour_3, R.string.tour_4).forEachIndexed { i, id ->
                    Row {
                        Text("${i + 1}", color = Oled.TextPrimary, fontSize = 17.sp, modifier = Modifier.width(26.dp))
                        Text(stringResource(id), color = Oled.TextSecondary, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    }
                }
                Text(stringResource(R.string.tour_note), color = Oled.TextSecondary.copy(alpha = 0.8f), fontSize = 13.sp)
            }
        }
    }

    menuFor?.let { shown ->
        val code = saved?.firstOrNull { it.id == shown.id } ?: shown
        ItemMenu(
            code,
            isForm = code.isForm,
            onDismiss = { menuFor = null; menuNow = null },
            onFavorite = {
                vm.toggleFavorite(code)
                menuFor = null
            },
            onRename = {
                menuFor = null
                renameFor = code
            },
            onContent = {
                menuFor = null
                guarded(code) {
                    if (code.isForm) {
                        formOf(code)?.let { formEdit = it; formEditing = true }
                    } else {
                        contentFor = code
                    }
                }
            },
            onShare = {
                menuFor = null
                val now = menuNow
                menuNow = null
                if (code.isPrivate) {
                    show(textPrivateNo)
                    return@ItemMenu
                }
                fullscreen = null
                val form = if (code.isForm) formOf(code) else null
                labelFor = if (form != null) {
                    // Форма — її спільний QR з усіх полів (з уже введеним, а зі списку — як відкривається), підпис — назва форми.
                    listOf(QrCode(id = -1, content = now ?: form.content(form.startValues(), form.startEnabled(), java.util.Date(), EnterWay.text), name = form.name, format = com.blacklaunch.qrcodes.qr.CodeKind.QR.storage))
                } else {
                    listOf(code)
                }
            },
            onGive = {
                val now = menuNow
                menuFor = null
                menuNow = null
                if (code.isPrivate) show(textPrivateNo) else {
                    fullscreen = null
                    giveFor = com.blacklaunch.qrcodes.data.Selection.Codes(listOf(code.id), filled = now)
                }
            },
            onPrivate = {
                menuFor = null
                when {
                    !code.isPrivate -> {
                        vm.setPrivate(listOf(code.id), true)
                        fullscreen = null
                        show(textPrivateOn)
                    }
                    folders.any { it.id == code.folderId && it.isPrivate } -> show(textPrivateFolder)
                    else -> guarded(code) {
                        vm.setPrivate(listOf(code.id), false)
                        show(textPrivateOff)
                    }
                }
            },
            onCopy = {
                menuFor = null
                guarded(code) {
                    copy(context, code)
                    show(textCopied)
                }
            },
            onDelete = {
                menuFor = null
                menuNow = null
                fullscreen = null
                // Видалили форму з її ж екрана — екран закривається.
                if (code.isForm && formFill?.let { it.link == code.content } == true) formFill = null
                delete(code)
            },
            onToFolder = {
                menuFor = null
                moveFor = code
            },
            onBrightness = if (fullscreen != null || formFill != null) {
                {
                    menuFor = null
                    QrBrightness.toggle()
                }
            } else {
                null
            },
            enterSilent = EnterWay.text.isEmpty(),
            enter = if (!code.isForm && com.blacklaunch.qrcodes.qr.Symbol.supportsEnter(code.codeKind)) EnterAfter.isOn(code.id) else null,
            // Перемикач прямо в меню: меню лишається відкритим, стан видно одразу.
            onEnter = { EnterAfter.toggle(context, code.id) },
            cover = if (code.isForm && code.isFavorite) formOf(code)?.cover else null,
            onCover = {
                menuFor = null
                formOf(code)?.let { f -> forms = formStore.save(f.copy(cover = !f.cover)) }
            },
            onSelect = if (code.isForm) null else {
                {
                    menuFor = null
                    fullscreen = null
                    selection = setOf(code.id)
                }
            },
            onFromFolder = if (code.folderId != null) {
                {
                    menuFor = null
                    vm.moveToFolder(code, null)
                    show(textTakenOut, textUndo) {
                        vm.putBack(listOf(code))
                        banner = null
                    }
                }
            } else {
                null
            },
        )
    }

    // Код кинули на інший код — нова папка з обох (назву питаємо).
    combine?.let { (dragged, target) ->
        FolderNameDialog(textNewFolder, "", onDismiss = { combine = null }, suggested = nextFolderName) { name ->
            vm.createFolder(name, listOf(target.id, dragged.id), target.sortOrder)
            combine = null
            show(textMovedTo.format(name))
        }
    }
    folderMenuFor?.let { folder ->
        val inside = saved.orEmpty().filter { it.folderId == folder.id }
        FolderMenu(
            folder,
            onDismiss = { folderMenuFor = null },
            onRename = {
                folderMenuFor = null
                folderRename = folder
            },
            onPrintAll = if (inside.isNotEmpty()) {
                {
                    folderMenuFor = null
                    openLabel(inside)
                }
            } else {
                null
            },
            onGive = if (inside.isNotEmpty()) {
                {
                    folderMenuFor = null
                    if (folder.isPrivate) show(textPrivateNo) else giveFor = com.blacklaunch.qrcodes.data.Selection.InFolder(folder.id)
                }
            } else {
                null
            },
            onPrivate = {
                folderMenuFor = null
                if (folder.isPrivate) {
                    unlock {
                        vm.setFolderPrivate(folder.id, false)
                        show(textPrivateOff)
                    }
                } else {
                    vm.setFolderPrivate(folder.id, true)
                    show(textPrivateOn)
                }
            },
            onUngroup = {
                folderMenuFor = null
                vm.ungroup(folder.id)
                show(textUngrouped, textUndo) {
                    vm.restoreFolder(folder, inside)
                    banner = null
                }
            },
            onDelete = {
                folderMenuFor = null
                folderDelete = folder
            },
        )
    }
    folderDelete?.let { folder ->
        val gone = saved.orEmpty().filter { it.folderId == folder.id }
        val count = gone.size
        val done = stringResource(R.string.folder_deleted)
        FolderDeleteDialog(folder, count, onDismiss = { folderDelete = null }) {
            folderDelete = null
            vm.deleteFolder(folder.id)
            // Видаляються й форми з папки — «Повернути» повертає і їх.
            val goneForms = gone.filter { it.isForm }.mapNotNull { formOf(it) }
            goneForms.forEach { forms = formStore.remove(it.id) }
            show(done, textUndo) {
                vm.restoreFolder(folder, gone)
                goneForms.forEach { forms = formStore.save(it) }
                banner = null
            }
        }
    }
    folderRename?.let { folder ->
        FolderNameDialog(stringResource(R.string.folder_rename), folder.name, onDismiss = { folderRename = null }) {
            vm.renameFolder(folder.id, it)
            folderRename = null
        }
    }
    // Нова порожня папка: назва → папка відкривається, і нові коди створюються вже в ній.
    if (emptyFolderAsk) {
        FolderNameDialog(textNewFolder, "", onDismiss = { emptyFolderAsk = false }, suggested = nextFolderName) { name ->
            emptyFolderAsk = false
            vm.createFolder(name.ifBlank { nextFolderName }, emptyList(), System.currentTimeMillis()) { id ->
                currentFolder = id
                scope.launch { pager.animateScrollToPage(1, animationSpec = PAGE_ANIM) }
            }
        }
    }
    // Кілька кодів на одному фото — вибрати й зберегти в нову папку.
    manyFound?.let { found ->
        val photoFolder = stringResource(R.string.many_folder)
        val doneText = stringResource(R.string.batch_done)
        val toLabel = stringResource(R.string.sel_to_label)
        // Що з цього вже збережено й де лежить — показується біля коду, такі не вибрані одразу.
        val existing = remember(found, saved, folders) {
            val folderNames = folders.associate { it.id to it.name }
            val byContent = saved.orEmpty().groupBy { it.content }
            found.mapNotNull { (text, kind) ->
                val k = (kind ?: com.blacklaunch.qrcodes.qr.CodeKind.QR).resolved(text)
                byContent[text]?.firstOrNull { it.codeKind.resolved(text) == k }?.let { c -> text to (c.folderId?.let { folderNames[it] } ?: "") }
            }.toMap()
        }
        ManyFoundDialog(found, photoFolder, existing, onDismiss = { manyFound = null }) { chosen, folderName ->
            manyFound = null
            vm.createBatch(chosen.map { it.first }, com.blacklaunch.qrcodes.qr.CodeKind.QR, folderName, kinds = chosen.map { it.second ?: com.blacklaunch.qrcodes.qr.CodeKind.QR }) { codes, created ->
                show(batchText(doneText, codes, created, folderName), toLabel) { openLabel(codes) }
            }
        }
    }
    // Вибрані — у папку (наявну чи нову).
    moveMany?.let { list ->
        FolderPicker(
            folders,
            null,
            onDismiss = { moveMany = null },
            onPick = { folder ->
                moveMany = null
                list.forEach { vm.moveToFolder(it, folder.id) }
                selection = null
                show(textMovedTo.format(folder.name))
            },
            onNew = {
                moveMany = null
                newFolderMany = list
            },
            // Хоч один вибраний — у папці: можна вийняти всі вибрані в загальний список.
            onTakeOut = if (list.any { it.folderId != null }) {
                {
                    moveMany = null
                    val inFolders = list.filter { it.folderId != null }
                    inFolders.forEach { vm.moveToFolder(it, null) }
                    selection = null
                    show(textTakenOut, textUndo) {
                        vm.putBack(inFolders)
                        banner = null
                    }
                }
            } else {
                null
            },
        )
    }
    newFolderMany?.let { list ->
        FolderNameDialog(textNewFolder, "", onDismiss = { newFolderMany = null }, suggested = nextFolderName) { name ->
            vm.createFolder(name, list.map { it.id }, list.maxOf { it.sortOrder })
            newFolderMany = null
            selection = null
            show(textMovedTo.format(name))
        }
    }
    // Вибрали більше, ніж уміщається на одну наклейку.
    capFor?.let { list ->
        val size = remember { labelPrefs.load().size }
        val cap = com.blacklaunch.qrcodes.label.LabelLayout.capacity(size)
        SheetDialog(onDismissRequest = { capFor = null }, title = stringResource(R.string.cap_title)) {
            Column {
                Text(
                    stringResource(R.string.cap_text, Math.round(size.widthMm), Math.round(size.heightMm), cap, list.size),
                    fontSize = 15.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
                MenuRow(Glyph.Grid, stringResource(R.string.cap_each, list.size), { capFor = null; labelFor = list })
                MenuRow(Glyph.Print, stringResource(R.string.cap_first, cap), { capFor = null; labelFor = list.take(cap) })
                MenuRow(Glyph.Close, stringResource(R.string.cancel), { capFor = null })
            }
        }
    }
    moveFor?.let { code ->
        FolderPicker(
            folders,
            code.folderId,
            onDismiss = { moveFor = null },
            onPick = { folder ->
                moveFor = null
                vm.moveToFolder(code, folder.id)
                show(textMovedTo.format(folder.name))
            },
            onNew = {
                moveFor = null
                newFolderFor = code
            },
        )
    }
    newFolderFor?.let { code ->
        FolderNameDialog(textNewFolder, "", onDismiss = { newFolderFor = null }, suggested = nextFolderName) { name ->
            vm.createFolder(name, listOf(code.id), code.sortOrder)
            newFolderFor = null
            show(textMovedTo.format(name))
        }
    }

    renameFor?.let { code ->
        RenameDialog(code, onDismiss = { renameFor = null }) {
            vm.rename(code, it)
            // Форма — та сама назва і в самій формі.
            if (code.isForm && it.isNotBlank()) formOf(code)?.let { f -> forms = formStore.save(f.copy(name = it.trim())) }
            renameFor = null
        }
    }
    // Форми для сканера: редактор (заповнення — на весь екран, вище).
    if (formEditing) {
        FormEditorDialog(formEdit, private = isPrivate(formEdit), onDismiss = { formEditing = false }) { f ->
            forms = formStore.save(f)
            // Нова форма — рядком у список (у відкриту папку); наявна — лише нова назва.
            vm.linkForm(f, currentFolder)
            formEditing = false
            // Відкрили редактор із заповнення — повертаємось до нього вже з новою формою.
            formFill = f
        }
    }
    batchOpen?.let { list ->
        val doneText = stringResource(R.string.batch_done)
        val printText = stringResource(R.string.sel_to_label)
        BatchDialog(list, format, onDismiss = { batchOpen = null }) { contents, folderName ->
            batchOpen = null
            vm.createBatch(contents, format, folderName) { codes, created ->
                show(batchText(doneText, codes, created, folderName), printText) { openLabel(codes) }
            }
        }
    }
    giveFor?.let { what ->
        com.blacklaunch.qrcodes.share.GiveDialog(
            vm, what,
            onDismiss = { giveFor = null },
            com.blacklaunch.qrcodes.share.GiveActions(
                nearby = {
                    giveFor = null
                    sendNearby(what)
                },
                file = {
                    giveFor = null
                    scope.launch { if (runCatching { com.blacklaunch.qrcodes.share.shareGlyphFile(context, vm, what, textShare) }.getOrDefault(false) != true) show(textGiveFailed) }
                },
                paper = {
                    giveFor = null
                    paperFor = what
                },
                pictures = { each ->
                    giveFor = null
                    scope.launch {
                        // Багато картинок малюються кілька секунд — кажемо, що робота йде (одна — миттєво, без слів).
                        val slow = launch { delay(500); show(textPreparing) }
                        val ok = runCatching { com.blacklaunch.qrcodes.share.sharePictures(context, vm, what, each, textShare) }.getOrDefault(false)
                        slow.cancel()
                        if (ok) { if (banner?.text == textPreparing) banner = null } else show(textShareFailed)
                    }
                },
                text = {
                    giveFor = null
                    scope.launch { com.blacklaunch.qrcodes.label.LabelRenderer.shareText(context, textShare, vm.text(what)) }
                },
                gallery = if (what is com.blacklaunch.qrcodes.data.Selection.Design && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    { each ->
                        giveFor = null
                        scope.launch {
                            val slow = launch { delay(500); show(textPreparing) }
                            val ok = runCatching { com.blacklaunch.qrcodes.share.picturesToGallery(context, vm, what, each) }.getOrDefault(false)
                            slow.cancel()
                            show(context.getString(if (ok) R.string.share_saved_gallery else R.string.share_save_failed))
                        }
                    }
                } else {
                    null
                },
            ),
        )
    }
    if (moveOpen) com.blacklaunch.qrcodes.share.MoveDialog(
        vm,
        onDismiss = { moveOpen = false },
        onNearby = { closed ->
            moveOpen = false
            val go = { sendNearby(com.blacklaunch.qrcodes.data.Selection.Move(closed)) }
            if (closed) unlock(go) else go()
        },
        onFile = { closed ->
            moveOpen = false
            if (closed) unlock { startBackup(true) } else startBackup(false)
        },
    )
    paperFor?.let { what -> com.blacklaunch.qrcodes.share.PaperDialog(vm, what, onDismiss = { paperFor = null }) { show(it) } }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val textSent = stringResource(R.string.near_sent)
        sending?.let { (what, invite) ->
            com.blacklaunch.qrcodes.share.SendDialog(vm, what, invite, onDismiss = { sending = null }) {
                sending = null
                rootHaptics.confirm()
                show(textSent, stamp = true)
            }
        }
        if (receiving) com.blacklaunch.qrcodes.share.ReceiveDialog(onDismiss = { receiving = false }) { file ->
            receiving = false
            rootHaptics.confirm()
            look(file)
        }
    }
    got?.let { (file, about) ->
        com.blacklaunch.qrcodes.share.GotDialog(about, onDismiss = { got = null; file.delete() }) {
            got = null
            add(file)
        }
    }
    contentFor?.let { code ->
        val changed = stringResource(R.string.content_saved)
        val exists = stringResource(R.string.content_exists)
        ContentDialog(code, onDismiss = { contentFor = null }) { text ->
            vm.editContent(code, text) { ok -> show(if (ok) changed else exists) }
            contentFor = null
        }
    }
}

/** Файл Glyph месенджери віддають під різними типами, тож показуємо всі; чи він наш — видно зі змісту. */
private val ANY_FILE = arrayOf("*/*")

/** Назви сторінок угорі: вибрана — підкреслена олівцем. Дотик — перейти. */
@Composable
private fun PageTabs(position: () -> Float, selected: () -> Int, onSettings: () -> Unit, onPick: (Int) -> Unit) {
    val haptics = LocalHaptics.current
    Box(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp)) {
        Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            listOf(R.string.page_favorites, R.string.page_create).forEachIndexed { i, title ->
                // Підкреслення — окремою анімацією, не від руху сторінок: щойно вкладку вибрано, лінія пишеться від
                // початку слова до кінця; з попередньої вкладки — просто тане.
                val grow = remember { androidx.compose.animation.core.Animatable(if (selected() == i) 1f else 0f) }
                val shown = remember { androidx.compose.animation.core.Animatable(if (selected() == i) 1f else 0f) }
                LaunchedEffect(Unit) {
                    androidx.compose.runtime.snapshotFlow { selected() == i }.collect { on ->
                        if (on) {
                            shown.snapTo(1f)
                            grow.snapTo(0f)
                            grow.animateTo(1f, androidx.compose.animation.core.tween(UNDERLINE_MS, easing = androidx.compose.animation.core.FastOutSlowInEasing))
                        } else {
                            shown.animateTo(0f, androidx.compose.animation.core.tween(UNDERLINE_OUT_MS))
                        }
                    }
                }
                Text(
                    stringResource(title),
                    color = Oled.TextPrimary,
                    fontSize = 20.sp,
                    modifier = Modifier
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { haptics.tap(); onPick(i) }
                        // Підкреслення — ПОЗА шаром прозорості назви: напівпрозорий шар обрізається по межах тексту, і
                        // лінія під ним (трохи нижче межі) зникала посередині, поки сторінки їдуть.
                        .drawBehind {
                            val a = shown.value
                            if (a > 0.02f) pencilStroke(size.height + 1.dp.toPx(), 0f, size.width, seed = i + 2, alpha = 0.8f * a, progress = grow.value)
                        }
                        // Яскравість назви — плавно, поки сторінки їдуть.
                        .graphicsLayer {
                            val near = 1f - kotlin.math.abs(position() - i).coerceIn(0f, 1f)
                            // Невибрана вкладка — ледь м'якша, але не «вимкнена».
                            alpha = 0.72f + 0.28f * near
                        }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
        }
        // Налаштування (мова, стиль) — шестірня праворуч, непомітна, щоб не заважала.
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 8.dp)
                .size(40.dp)
                .clip(androidx.compose.foundation.shape.CircleShape)
                .clickable { haptics.tap(); onSettings() },
            contentAlignment = Alignment.Center,
        ) {
            GlyphIcon(Glyph.Settings, stringResource(R.string.settings), tint = Oled.TextSecondary, size = 22.dp)
        }
    }
}

private const val UNDERLINE_MS = 320
private const val UNDERLINE_OUT_MS = 220

/**
 * Перехід між «Вибране» і «Створити» з дотику на назву: починається повільно, розганяється й так само плавно гальмує.
 */
private val PAGE_ANIM = androidx.compose.animation.core.tween<Float>(
    durationMillis = 520,
    easing = androidx.compose.animation.core.CubicBezierEasing(0.65f, 0f, 0.35f, 1f),
)

/**
 * Після свайпу — пружина без підскоку: підхоплює швидкість пальця (без ривка на початку) і м'яко зупиняється.
 */
private val PAGE_FLING = androidx.compose.animation.core.spring<Float>(
    dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
    stiffness = 220f,
)

/** Копіювати зміст; якщо в коду своя назва (може бути пароль) — позначити як приватне, щоб система не показувала його. */
private fun copy(context: Context, code: QrCode) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText(code.title, code.content)
    if ((code.name != null || code.isPrivate) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
    }
    clipboard.setPrimaryClip(clip)
}

/** Скільки тримається повідомлення з «Повернути»: щоб устигнути прочитати й дотягнутись. */
private const val UNDO_MS = 8000L
