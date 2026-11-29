package app.pageheld

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.*
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.res.imageResource
import kotlin.math.roundToInt
import kotlinx.coroutines.*

internal val LocalBook = staticCompositionLocalOf<LibraryBook?> { null }
internal val LocalTabletLibrary = staticCompositionLocalOf { false }

internal fun shelfCount(count: Int) = ((count + 8) / 9).coerceAtLeast(1)

@Composable
internal fun TabletLibrary(book: Notebook, prefs: Map<String, String>) {
    val books by remember(book) { book.library.books() }.collectAsState(initial = null)
    val all = books ?: return
    var active by rememberSaveable { mutableStateOf(prefs["activeBook"].orEmpty()) }
    var screen by rememberSaveable { mutableStateOf("Library") }
    var create by rememberSaveable { mutableStateOf(false) }
    var management by rememberSaveable { mutableStateOf(false) }
    var managedId by rememberSaveable { mutableStateOf("") }
    var deleting by rememberSaveable { mutableStateOf(false) }
    val current = all.find { it.id == active } ?: all.firstOrNull()
    val managed = all.find { it.id == managedId }
    fun select(b: LibraryBook, next: String) {
        active = b.id
        book.setting("activeBook", b.id)
        screen = next
    }
    val motion = systemMotionEnabled() && prefs["reduceMotion"] != "true"
    fun library() {
        screen = if (screen == "Diaries" && current != null && motion) "Closing" else "Library"
    }
    fun navigate(tab: String) {
        when {
            tab == "Diaries" -> library()
            current == null && tab != "Profile" -> create = true
            else -> screen = tab
        }
    }
    BackHandler(screen != "Library") { library() }
    LaunchedEffect(book) {
        book.errors.collect {
            android.widget.Toast.makeText(book.context, it, android.widget.Toast.LENGTH_LONG).show()
        }
    }
    CompositionLocalProvider(
        LocalTabletLibrary provides true,
        LocalBook provides current,
    ) {
        if (screen == "Closing" && current != null) {
            Column(Modifier.fillMaxSize()) {
                NavigationHeader("Library", ::navigate)
                OpeningBook(book, current, motion, closing = true) { screen = "Library" }
            }
        } else if (screen in listOf("Library", "Studio") || current == null) {
            Column(
                Modifier.fillMaxSize()
                    .background(notebookBackground)
                    .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
            ) {
                if (screen != "Studio")
                    NavigationHeader(if (screen == "Profile") "Profile" else "Library", ::navigate)
                when {
                    screen == "Studio" && current != null ->
                        key(current.id) { BookStudio(book, current, ::library, ::navigate, motion) }
                    screen == "Profile" -> You(book, prefs)
                    else ->
                        Bookshelf(
                            book,
                            all,
                            prefs,
                            { create = true },
                            { management = true },
                            { select(it, "Diaries") },
                            { managedId = it.id },
                        )
                }
            }
        } else {
            key(current.id, screen) {
                val pages by
                    remember { book.library.pages(current.id) }.collectAsState(initial = null)
                val chapters by
                    remember { book.library.chapters(current.id) }.collectAsState(initial = null)
                val places by
                    remember { book.library.locations(current.id) }.collectAsState(initial = null)
                if (pages != null && chapters != null && places != null)
                    DiaryHome(
                        book,
                        pages.orEmpty(),
                        chapters.orEmpty(),
                        places.orEmpty(),
                        prefs,
                        screen,
                        ::library,
                    )
            }
        }
        if (create)
            NewBookDialog({ create = false }) { title, design ->
                if (!create) return@NewBookDialog
                create = false
                val b = LibraryBook(title = title, front = design.encode())
                book.queue {
                    book.library.append(b)
                    withContext(Dispatchers.Main) {
                        create = false
                        select(b, "Studio")
                    }
                }
            }
        if (management)
            AlertDialog(
                onDismissRequest = { management = false },
                title = { Title(wording("My books", "나의 책")) },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        all.forEach { b ->
                            TextButton(
                                onClick = {
                                    managedId = b.id
                                    management = false
                                }
                            ) {
                                Text(b.title)
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { management = false }) { Text(wording("Close", "닫기")) }
                },
            )
        if (managed != null) {
            if (deleting)
                AlertDialog(
                    onDismissRequest = { deleting = false },
                    title = { Title(wording("Delete book?", "책을 삭제할까요?")) },
                    text = {
                        Text(
                            wording(
                                "Delete “${managed.title}” with its entries, chapters, places and cover designs?",
                                "‘${managed.title}’의 일기, 챕터, 장소와 표지를 삭제할까요?",
                            )
                        )
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                book.queue { book.deleteBook(managed.id) }
                                managedId = ""
                                deleting = false
                            }
                        ) {
                            Text(wording("Delete", "삭제"))
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { deleting = false }) { Text(wording("Cancel", "취소")) }
                    },
                )
            else
                AlertDialog(
                    onDismissRequest = { managedId = "" },
                    title = { Title(managed.title) },
                    text = {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            TextButton(
                                onClick = {
                                    managedId = ""
                                    select(managed, "Studio")
                                }
                            ) {
                                Text(wording("Customize or rename", "표지 꾸미기 및 이름 변경"))
                            }
                            TextButton(
                                onClick = {
                                    book.queue {
                                        book.library.append(
                                            managed.copy(
                                                id = uid(),
                                                title = managed.title + " (2)",
                                                created = System.currentTimeMillis(),
                                                modified = System.currentTimeMillis(),
                                                readingPage = "",
                                            )
                                        )
                                    }
                                    managedId = ""
                                }
                            ) {
                                Text(wording("Duplicate design", "디자인 복제"))
                            }
                            listOf(
                                    -9 to wording("Previous shelf page", "이전 책장"),
                                    -1 to wording("Move earlier", "앞으로 이동"),
                                    1 to wording("Move later", "뒤로 이동"),
                                    9 to wording("Next shelf page", "다음 책장"),
                                )
                                .forEach { (delta, label) ->
                                    val i = all.indexOf(managed)
                                    TextButton(
                                        enabled = if (delta < 0) i > 0 else i < all.lastIndex,
                                        onClick = {
                                            book.queue { book.library.move(managed.id, delta) }
                                            managedId = ""
                                        },
                                    ) {
                                        Text(label)
                                    }
                                }
                            TextButton(onClick = { deleting = true }) {
                                Text(wording("Delete book", "책 삭제"))
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { managedId = "" }) { Text(wording("Close", "닫기")) }
                    },
                )
        }
    }
}

@Composable
private fun Bookshelf(
    book: Notebook,
    books: List<LibraryBook>,
    prefs: Map<String, String>,
    create: () -> Unit,
    manage: () -> Unit,
    open: (LibraryBook) -> Unit,
    options: (LibraryBook) -> Unit,
) {
    val count = shelfCount(books.size)
    val bounds = remember { mutableMapOf<String, Rect>() }
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }
    var lifting by remember { mutableStateOf<LibraryBook?>(null) }
    val lift = remember { Animatable(0f) }
    val latestOpen by rememberUpdatedState(open)
    LaunchedEffect(lifting) {
        lifting?.let { chosen ->
            lift.animateTo(1f, tween(260))
            latestOpen(chosen)
        }
    }
    val pager =
        rememberPagerState(
            initialPage = (prefs["shelfPage"]?.toIntOrNull() ?: 0).coerceIn(0, count - 1)
        ) {
            count
        }
    val motion = systemMotionEnabled() && prefs["reduceMotion"] != "true"
    val scope = rememberCoroutineScope()
    fun turn(to: Int) {
        scope.launch { if (motion) pager.animateScrollToPage(to) else pager.scrollToPage(to) }
    }
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect { book.setting("shelfPage", it.toString()) }
    }
    BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned { rootOrigin=it.boundsInRoot().topLeft }.libraryPaper()) {
        val w = maxWidth
        val h = maxHeight
        Box(
            Modifier.align(Alignment.TopCenter).height(h * .135f),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val accent=sage
                Box(Modifier.drawBehind {
                    val line=Path().apply { moveTo(0f,size.height*.96f); quadraticTo(size.width*.30f,size.height*.83f,size.width*.56f,size.height*.91f); quadraticTo(size.width*.80f,size.height*.99f,size.width,size.height*.89f) }
                    drawPath(line,accent,style=androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                }.padding(bottom=3.dp)) {Title(wording("My Library", "나의 서재"), 29)}
                Botanical(Modifier.size(20.dp))
            }
        }
        Row(
            Modifier.align(Alignment.TopEnd).padding(end = w * .07f).height(h * .135f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (books.isNotEmpty())
                Action("ellipsis-vertical", wording("Manage books", "책 관리"), click = manage)
            Button(
                onClick = create,
                contentPadding = PaddingValues(horizontal = 15.dp, vertical = 2.dp),
            ) {
                Text(wording("+ New Book", "+ 새 책"))
            }
        }
        HorizontalPager(
            pager,
            Modifier.fillMaxSize().padding(top = h * .125f, bottom = h * .055f),
        ) { page ->
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                repeat(3) { row ->
                    BoxWithConstraints(Modifier.fillMaxWidth(.78f).weight(1f)) {
                        val height = maxHeight
                        val lip = height * .095f
                        Row(
                            Modifier.fillMaxSize()
                                .padding(horizontal = maxWidth * .022f)
                                .padding(bottom = lip),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            repeat(3) { col ->
                                val b = books.getOrNull(page * 9 + row * 3 + col)
                                BoxWithConstraints(
                                    Modifier.weight(1f).fillMaxHeight(),
                                    contentAlignment = Alignment.BottomCenter,
                                ) {
                                    if (b != null) {
                                        val design = remember(b.front) { CoverDesign.read(b.front) }
                                        val width =
                                            minOf(
                                                maxWidth * .82f,
                                                maxHeight * .93f * CLOSED_WIDTH / CLOSED_HEIGHT,
                                            )
                                        PhysicalStill(
                                            book,
                                            b.title,
                                            design,
                                            Modifier.size(width, width * CLOSED_HEIGHT / CLOSED_WIDTH).shadow(3.dp, Binding.corner)
                                                .onGloballyPositioned { bounds[b.id]=it.boundsInRoot() }
                                                .alpha(if(lifting?.id==b.id) 0f else 1f)
                                                .combinedClickable(
                                                    onLongClickLabel =
                                                        wording("Manage book", "책 관리"),
                                                    onLongClick = { options(b) },
                                                    onClick = { if(motion && bounds.containsKey(b.id)) lifting=b else open(b) },
                                                )
                                                .semantics { contentDescription = b.title },
                                            reverse = b.back,
                                        )
                                    }
                                }
                            }
                        }
                        Shelf(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(lip))
                    }
                }
            }
        }
        if (books.isEmpty())
            Text(
                wording("Create your first book", "첫 번째 책을 만들어 보세요"),
                Modifier.align(Alignment.Center),
                color = ink,
            )
        for (direction in listOf(-1, 1)) {
            val previous = direction < 0
            val label =
                if (previous) wording("Previous shelf", "이전 책장") else wording("Next shelf", "다음 책장")
            val enabled = pager.currentPage + direction in 0 until count
            Box(
                Modifier.align(if (previous) Alignment.CenterStart else Alignment.CenterEnd)
                    .padding(horizontal = w * .035f)
                    .size(48.dp)
                    .clickable(enabled = enabled, onClickLabel = label) {
                        turn(pager.currentPage + direction)
                    }
                    .semantics { contentDescription = label }
                    .padding(7.dp)
                    .shadow(2.dp, CircleShape)
                    .background(ivory, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Glyph(
                    if (previous) "arrow-left" else "chevron-right",
                    size = 19,
                    tint = if (enabled) ink else muted.copy(.55f),
                )
            }
        }
        Row(
            Modifier.align(Alignment.BottomCenter).height(h * .055f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (count <= 9)
                repeat(count) {
                    Box(
                        Modifier.size(if (it == pager.currentPage) 8.dp else 6.dp)
                            .background(if (it == pager.currentPage) sage else edge, CircleShape)
                    )
                }
            else Note("${pager.currentPage+1} / $count")
        }
        lifting?.let { chosen ->
            val rect = bounds[chosen.id] ?: return@let
            val p = lift.value
            val density = LocalDensity.current
            val startX = with(density) { (rect.left-rootOrigin.x).toDp() }
            val startY = with(density) { (rect.top-rootOrigin.y).toDp() }
            val startW = with(density) { rect.width.toDp() }
            val startH = with(density) { rect.height.toDp() }
            val endH = minOf(h*.90f,w*CLOSED_HEIGHT/OPEN_WIDTH)
            val endW = endH*CLOSED_WIDTH/CLOSED_HEIGHT
            Spacer(Modifier.fillMaxSize().graphicsLayer { alpha = p }.libraryPaper().clickable { })
            PhysicalStill(book,chosen.title,remember(chosen.front) { CoverDesign.read(chosen.front) },
                Modifier.offset(startX*(1f-p)+(w-endW)/2*p,startY*(1f-p)+(h-endH)/2*p)
                    .size(startW*(1f-p)+endW*p,startH*(1f-p)+endH*p), reverse = chosen.back)
        }
    }
}

@Composable
internal fun Modifier.libraryPaper(): Modifier =
    paper("Blank", lerp(notebookBackground, ivory, .53f)).drawWithCache {
        val light = Brush.linearGradient(
            listOf(Color(0xffefcca6).copy(.16f), Color.Transparent, Color(0xffaa8962).copy(.09f)),
            Offset.Zero, Offset(size.width, size.height))
        onDrawBehind { drawRect(light) }
    }

@Composable
private fun Shelf(modifier: Modifier) {
    val wood = ImageBitmap.imageResource(R.drawable.diary_desk)
    Canvas(modifier.shadow(6.dp, RoundedCornerShape(2.dp), clip = false)) {
        val w = size.width
        val h = size.height
        // The lip projects beyond the wall. The soft shadow falls down and to the left.
        val shadowRadius = w * .50f
        val shadowCenter = Offset(w * .49f, h * 1.18f)
        val shadow = Brush.radialGradient(
            listOf(Color(0xff60412c).copy(.28f), Color(0xff745037).copy(.15f), Color.Transparent),
            shadowCenter, shadowRadius)
        scale(1f, h * 1.12f / shadowRadius, shadowCenter) {
            drawCircle(shadow, shadowRadius, shadowCenter)
        }
        val bevel = h * .35f
        val outline = Path().apply {
            moveTo(bevel * 1.8f, 0f)
            lineTo(w - bevel * 1.8f, 0f)
            lineTo(w, bevel)
            lineTo(w - bevel * .35f, h)
            lineTo(bevel * .35f, h)
            lineTo(0f, bevel)
            close()
        }
        // The centre of the existing desk photograph contains uninterrupted horizontal grain.
        clipPath(outline) {
            drawImage(wood, IntOffset(wood.width / 5, wood.height / 2),
                IntSize(wood.width * 3 / 5, (wood.height / 16).coerceAtLeast(1)),
                IntOffset.Zero, IntSize(w.roundToInt(), h.roundToInt()))
            drawRect(Brush.verticalGradient(
                0f to Color.White.copy(.28f), .32f to Color.White.copy(.48f),
                .38f to Color(0xff925e35).copy(.18f), .82f to Color.Transparent,
                1f to Color(0xff53321d).copy(.48f)))
        }
    }
}

@Composable
internal fun OpeningBook(book: Notebook, identity: LibraryBook, motion: Boolean, closing: Boolean = false, open: () -> Unit) {
    val progress = remember(identity.id, closing) { Animatable(if (closing) 1f else 0f) }
    var ready by remember { mutableStateOf(false) }
    val complete by rememberUpdatedState(open)
    LaunchedEffect(identity.id, closing, motion, ready) {
        if (motion && !ready) return@LaunchedEffect
        if (motion) progress.animateTo(if (closing) 0f else 1f, tween(720))
        complete()
    }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (LocalTabletLibrary.current) Spacer(Modifier.fillMaxSize().libraryPaper()) else Desk()
        val h = minOf(maxHeight * .90f, maxWidth * CLOSED_HEIGHT / OPEN_WIDTH)
        val p = progress.value
        if(!ready) PhysicalStill(book,identity.title,remember(identity.front) { CoverDesign.read(identity.front) },
            Modifier.size(h*(if(closing) OPEN_WIDTH else CLOSED_WIDTH)/CLOSED_HEIGHT,h),open=closing, reverse=identity.back)
        PhysicalBook(identity.title, remember(identity.front) { CoverDesign.read(identity.front) },
            remember(identity.back) { CoverDesign.read(identity.back, true) }, BookPose(open = p),
            Modifier.size(h * OPEN_WIDTH / CLOSED_HEIGHT, h)) { ready = true }
    }
}
