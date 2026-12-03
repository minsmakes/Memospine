package app.pageheld

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.core.content.ContextCompat
import java.io.File
import java.time.*
import androidx.room.withTransaction
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun wording(en: String, ko: String) =
    if (LocalConfiguration.current.locales[0].language == "ko") ko else en

@Composable
internal fun displayStamp(ms: Long, skeleton: String) =
    stamp(ms, skeleton, LocalConfiguration.current.locales[0])

@Composable
private fun localToday(): LocalDate {
    val context = LocalContext.current
    var day by remember { mutableStateOf(LocalDate.now()) }
    var clock by remember { mutableIntStateOf(0) }
    DisposableEffect(context) {
        val receiver =
            object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    day = LocalDate.now()
                    clock++
                }
            }
        val filter =
            IntentFilter().apply {
                addAction(Intent.ACTION_DATE_CHANGED)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
                addAction(Intent.ACTION_SCREEN_ON)
            }
        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose { context.unregisterReceiver(receiver) }
    }
    LaunchedEffect(day, clock) {
        val zone = ZoneId.systemDefault()
        delay(
            (day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() -
                    System.currentTimeMillis())
                .coerceAtLeast(1)
        )
        day = LocalDate.now()
    }
    return day
}

@Composable
internal fun DiaryHome(
    book: Notebook,
    pages: List<Page>,
    chapters: List<Chapter>,
    places: List<DiaryLocation>,
    prefs: Map<String, String>,
    initialSection: String = "Today",
    library: (() -> Unit)? = null,
) {
    val identity = LocalBook.current
    val ownerId = identity?.id ?: LEGACY_BOOK
    val day = localToday()
    var section by rememberSaveable { mutableStateOf(initialSection) }
    var shelf by rememberSaveable {
        mutableStateOf(if (prefs["openingCover"] == "false") "Index" else "Cover")
    }
    var chapter by rememberSaveable { mutableStateOf("") }
    var entry by rememberSaveable { mutableStateOf("") }
    var newTemplate by rememberSaveable { mutableStateOf("Free Writing") }
    var entryTime by rememberSaveable { mutableLongStateOf(0L) }
    var attachment by rememberSaveable { mutableStateOf("") }
    var bookmarks by rememberSaveable { mutableStateOf(false) }
    var profileReturn by rememberSaveable { mutableStateOf("Today") }
    val search = rememberSaveable(saver = JournalSearch.saver) { JournalSearch() }
    val editing = section == "Diaries" && entry.isNotEmpty()
    val motion = systemMotionEnabled() && prefs["reduceMotion"] != "true"
    fun edit(page: Page, file: String = "") {
        entry = page.id
        newTemplate = page.template
        entryTime = page.created
        attachment = file
        section = "Diaries"
    }
    fun navigate(tab: String) {
        if (tab == "Diaries" && library != null) { library(); return }
        if (tab == "Profile") profileReturn = section
        section = tab
    }
    fun back() {
        when {
            section == "Profile" -> section = profileReturn
            section == "Diaries" && shelf in listOf("All", "Manage", "Chapter") -> shelf = "Index"
            section == "Diaries" && shelf == "Index" -> shelf = "Cover"
            library != null -> library()
            else -> section = "Today"
        }
    }
    BackHandler(!editing && (section != "Today" || library != null)) { back() }
    Column(
        Modifier.fillMaxSize()
            .background(notebookBackground)
            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
    ) {
        if (editing) {
            val seed =
                pages.find { it.id == entry }
                    ?: Page(
                        id = entry,
                        bookId = ownerId,
                        created = entryTime,
                        entryZone = java.time.ZoneId.systemDefault().id,
                        draft = true,
                        template = newTemplate,
                        chapter = chapter.takeIf { id -> chapters.any { it.id == id } },
                    )
            key(entry) {
                // Load the latest saved entry before opening an editing session.
                val entryId=entry
                val restored by produceState<Triple<Page, List<DiaryLocation>, Boolean>?>(null,entryId) {
                    val result=kotlinx.coroutines.CompletableDeferred<Triple<Page, List<DiaryLocation>, Boolean>>()
                    book.queue {
                        try {
                            result.complete(book.db.withTransaction {
                                val saved = book.dao.page(entryId)
                                require(saved == null || saved.bookId == ownerId)
                                Triple(saved ?: seed, book.dao.locationsFor(entryId), saved == null)
                            })
                        } catch(e: Exception) {
                            result.completeExceptionally(e)
                            book.errors.emit("Couldn’t load the entry. Please reopen it.")
                        }
                    }
                    value = try { result.await() } catch (e: Exception) {
                        if (e is kotlinx.coroutines.CancellationException) throw e
                        entry = ""
                        null
                    }
                }
                val ready=restored
                if(ready!=null) DiaryEditor(
                    ready.first,
                    book,
                    chapters,
                    ready.second,
                    prefs,
                    motion,
                    attachment,
                    navigate = {
                        entry = ""
                        attachment = ""
                        navigate(it)
                    },
                    newEntry = ready.third,
                    close = { saved ->
                        entry = ""
                        attachment = ""
                        section = "Diaries"
                        identity?.let { book.queue { book.library.rememberPage(it.id, saved.id) } }
                        chapter = saved.chapter ?: monthKey(saved)
                        shelf = "Chapter"
                    },
                )
            }
        } else {
            NavigationHeader(section, ::navigate)
            if (identity != null && section in listOf("Today","Moments")) Text(identity.title, Modifier.padding(horizontal=18.dp),color=sage)
            when (section) {
                "Today" ->
                    TodaySheet(
                        book,
                        pages,
                        prefs["owner"].orEmpty(),
                        day,
                        { p ->
                            shelf = "All"
                            chapter = ""
                            edit(p)
                        },
                        {
                            entry = ""
                            bookmarks = false
                            chapter = ""
                            shelf = "All"
                            section = "Diaries"
                        },
                        {
                            val current =
                                pages.firstOrNull {
                                    it.entryDate().toLocalDate() == day &&
                                        it.template == "Daily Diary"
                                }
                                    ?: pages.firstOrNull {
                                        it.entryDate().toLocalDate() == day &&
                                            it.template == "Free Writing"
                                    }
                            chapter = ""
                            edit(
                                current
                                    ?: Page(
                                        id = dailyId(ownerId, day),
                                        template = "Daily Diary",
                                        draft = true,
                                    )
                            )
                        },
                    )
                "Moments" ->
                    Box(Modifier.fillMaxSize().padding(10.dp).clip(round).paper("Blank", notebookBackground)) {
                        Memories(
                            book,
                            pages,
                            places,
                            open = { p -> edit(p) },
                            openMedia = { p, f -> edit(p, f) },
                        )
                    }
                "Profile" -> You(book, prefs, entries = pages)
                else -> {
                    val scope = rememberCoroutineScope()
                    val turn = remember { BookTurn(scope) { shelf = it.section } }
                    SideEffect { turn.motion = motion }
                    fun move(to: String, sign: Int = 1) {
                        if (shelf != to) turn.jump(Leaf(to), sign)
                    }
                    TurningLeaves(Leaf(shelf), turn, true, false, { null }, inset = 0.dp) { leaf, _
                        ->
                        when (leaf.section) {
                            "Cover" ->
                                if (identity != null) OpeningBook(book,identity,motion) {
                                    val last = pages.find { it.id == identity.readingPage }
                                    if (last != null) edit(last) else shelf = "Index"
                                } else DiaryCover(book, prefs["owner"].orEmpty(), day.year, motion) {
                                    shelf = "Index"
                                }
                            "Index" ->
                                ChapterIndex(
                                    book,
                                    pages,
                                    chapters,
                                    select = {
                                        chapter = it
                                        move("Chapter")
                                    },
                                    manage = {
                                        chapter = ""
                                        move("Manage")
                                    },
                                    all = {
                                        bookmarks = it
                                        move("All")
                                    },
                                    newStory = {
                                        chapter = ""
                                        edit(Page(draft = true))
                                    },
                                )
                            "All" ->
                                Journal(
                                    book,
                                    pages,
                                    places,
                                    bookmarks,
                                    { bookmarks = false },
                                    {
                                        chapter = ""
                                        edit(Page(draft = true))
                                    },
                                    search,
                                ) { p, _ ->
                                    edit(p)
                                }
                            "Manage" ->
                                Chapters(
                                    book,
                                    pages,
                                    chapters,
                                    chapter.ifEmpty { null },
                                    { chapter = it.orEmpty() },
                                    { edit(it) },
                                )
                            else ->
                                Column(Modifier.fillMaxSize().paper("Blank")) {
                                    Header(
                                        chapters.find { it.id == chapter }?.name
                                            ?: monthTitle(pages, chapter),
                                        {
                                            Action("arrow-left", "Chapter index") {
                                                move("Index", -1)
                                            }
                                        },
                                    ) {
                                        Action("plus", "New story") {
                                            edit(
                                                Page(
                                                    draft = true,
                                                    chapter =
                                                        chapter.takeIf { id ->
                                                            chapters.any { it.id == id }
                                                        },
                                                )
                                            )
                                        }
                                    }
                                    LazyColumn(contentPadding = PaddingValues(18.dp)) {
                                        items(
                                            pages.filter {
                                                it.chapter == chapter ||
                                                    it.chapter == null && monthKey(it) == chapter
                                            },
                                            key = { it.id },
                                        ) {
                                            RecentRow(book, it) { edit(it) }
                                        }
                                    }
                                }
                        }
                    }
                }
            }
        }
    }
}

private fun monthKey(p: Page) = "month:" + YearMonth.from(p.entryDate())

private fun monthTitle(pages: List<Page>, key: String) =
    pages.firstOrNull { monthKey(it) == key }?.let { it.entryStamp("yMMMM") } ?: "My chapters"

@Composable
internal fun NavigationHeader(section: String, select: (String) -> Unit) {
    val tablet = LocalTabletLibrary.current
    BoxWithConstraints(Modifier.fillMaxWidth().height(if(tablet) 40.dp else 57.dp).background(if (tablet) navPaper else notebookBackground)) {
        val compact = maxWidth < 610.dp
        Row(
            Modifier.align(Alignment.CenterStart).padding(start = if (compact) 8.dp else 22.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Botanical(Modifier.size(if (compact) 23.dp else 31.dp))
            if (!compact)
                Text("Memospine.", Modifier.padding(start = 6.dp), fontSize = uiSp(25), color = ink)
        }
        Row(
            Modifier.align(Alignment.Center),
            horizontalArrangement = Arrangement.spacedBy(if (compact) 1.dp else if (tablet) 6.dp else 16.dp),
        ) {
            tabs.forEach { (name, icon) ->
                val active = name == section || section == "Library" && name == "Diaries"
                Row(
                    Modifier.height(if (tablet) 40.dp else 42.dp)
                        .then(if (tablet) Modifier.widthIn(min = if (compact) 66.dp else 82.dp) else Modifier)
                        .clip(CircleShape)
                        .selectable(selected = active, role = Role.Tab) { select(name) }
                        .padding(vertical = if (tablet) 6.dp else 4.dp)
                        .then(if(tablet) Modifier.border(.6.dp, if (active) navOlive else navRule, CircleShape) else Modifier)
                        .background(
                            if (tablet) { if (active) navOlive else navChip }
                            else if (active && name == "Today") pale
                            else if (active) sage else Color.Transparent,
                            CircleShape,
                        )
                        .padding(horizontal = if (compact) 8.dp else 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    if (!tablet) Glyph(icon, tint = if (active && name != "Today") ivory else ink, size = 15)
                    Text(
                        if (LocalTabletLibrary.current) when(name) { "Diaries" -> wording("Library","서재"); "Today" -> wording("Today","오늘"); else -> wording("Moments","순간들") } else name,
                        Modifier.padding(start = if (tablet) 0.dp else 4.dp),
                        color = if (active && (tablet || name != "Today")) ivory else ink,
                        fontSize = uiSp(if (compact) 14 else 18),
                    )
                }
            }
        }
        Box(
            Modifier.align(Alignment.CenterEnd)
                .padding(end = 8.dp)
                .size(38.dp)
                .border(.6.dp, edge, CircleShape)
                .background(Color(0xfff3eadb), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Action("user-round", "Profile") { select("Profile") }
        }
        HorizontalDivider(Modifier.align(Alignment.BottomCenter), thickness = .6.dp, color = if (tablet) navRule else edge)
    }
}

@Composable
private fun RecentRow(book: Notebook, p: Page, click: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .clickable(onClick = click)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val thumb = Modifier.size(62.dp, 40.dp).clip(RoundedCornerShape(5.dp))
        val f = p.files().firstOrNull()
        if (f != null) Thumbnail(File(mediaDir(book), f), thumb)
        else
            Box(thumb.background(pale), contentAlignment = Alignment.Center) {
                Botanical(Modifier.size(23.dp))
            }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(p.heading(), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = uiSp(19))
            AtmosphereLine(p)
        }
        if (p.draft) Note(wording("Draft", "초안"))
        Note(p.entryStamp("MMMdEEE", LocalConfiguration.current.locales[0]))
        Glyph("chevron-right", size = 17)
    }
    HorizontalDivider(color = edge, thickness = .6.dp)
}

@Composable
private fun TodaySheet(
    book: Notebook,
    pages: List<Page>,
    owner: String,
    day: LocalDate,
    open: (Page) -> Unit,
    all: () -> Unit,
    write: () -> Unit,
) {
    val accent = sage
    BoxWithConstraints(
        Modifier.fillMaxSize()
            .background(Binding.desk)
            .drawBehind {
                val step = 18.dp.toPx()
                var x = 0f
                var y = size.height * .72f
                while (x < size.width) {
                    drawRect(
                        accent.copy(alpha = .13f),
                        Offset(x, y),
                        androidx.compose.ui.geometry.Size(step / 2, size.height - y),
                    )
                    x += step
                }
                while (y < size.height) {
                    drawRect(
                        accent.copy(alpha = .13f),
                        Offset(0f, y),
                        androidx.compose.ui.geometry.Size(size.width, step / 2),
                    )
                    y += step
                }
            }
            .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        val compact = maxWidth < 560.dp
        Column(
            Modifier.fillMaxSize()
                .shadow(4.dp, round)
                .clip(round)
                .paper("Blank")
                .verticalScroll(rememberScrollState())
                .padding(horizontal = if (compact) 16.dp else 32.dp, vertical = 18.dp)
        ) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = if (compact) 100.dp else 114.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Title(
                        if (owner.isBlank())
                            wording("What story will\nyou keep today?", "오늘도,\n나만의 이야기를\n남겨볼까요?")
                        else
                            wording(
                                "Hello, $owner.\nWhat will you keep today?",
                                "$owner 님,\n오늘은 어떤 하루였나요?",
                            ),
                        if (compact) 28 else 38,
                    )
                    TextButton(onClick = write) {
                        Glyph("pencil", size = 16)
                        Text(wording(" Today’s diary", " 오늘의 일기"))
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        displayStamp(
                            day.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(),
                            "yMMMEd",
                        ),
                        Modifier.shadow(1.dp, round).background(pale, round).padding(9.dp),
                        fontSize = uiSp(17),
                    )
                    Botanical(Modifier.padding(top = 8.dp).size(if (compact) 54.dp else 85.dp))
                }
            }
            Spacer(Modifier.height(6.dp))
            Column(
                Modifier.fillMaxWidth().border(1.dp, edge, round).clip(round).background(notebookBackground)
            ) {
                Row(
                    Modifier.fillMaxWidth().background(pale).padding(start = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Glyph("book-open", size = 20)
                    Text(
                        wording(" Recent writings", " 최근 기록"),
                        Modifier.weight(1f),
                        fontSize = uiSp(20),
                    )
                    TextButton(onClick = all) { Text(wording("View all  ›", "전체 보기  ›")) }
                }
                if (pages.isEmpty())
                    Empty(
                        wording("Your first page", "첫 번째 기록"),
                        wording("Begin with today’s diary.", "오늘의 일기를 써 보세요."),
                    )
                pages.take(3).forEach { RecentRow(book, it) { open(it) } }
            }
            pages
                .firstOrNull {
                    it.entryDate().let { d ->
                        d.year < day.year && d.month == day.month && d.dayOfMonth == day.dayOfMonth
                    }
                }
                ?.let { memory ->
                    TextButton(onClick = { open(memory) }) {
                        Text(wording("On this day · ", "지난 오늘 · ") + memory.heading())
                    }
                }
        }
        Row(
            Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            repeat(2) {
                Box(
                    Modifier.offset(y = (-4).dp)
                        .size(6.dp, 15.dp)
                        .shadow(1.dp, CircleShape)
                        .background(Color(0xffd1b38a), CircleShape)
                )
            }
        }
    }
}

@Composable
private fun DiaryCover(book: Notebook, owner: String, year: Int, motion: Boolean, open: () -> Unit) {
    val palette = LocalNotebookPalette.current
    val caption = owner.ifBlank { wording("A collection of my stories", "나의 이야기 모음") }
    val front = remember(palette,caption,year) {
        CoverDesign(color=palette.cloth.toArgb(), layers=listOf(
            CoverLayer("sprig","art","leaf",.5f,.30f,.16f,ratio=.75f),
            CoverLayer("title","title","",.5f,.48f,.80f,ratio=3.2f),
            CoverLayer("owner","text",caption,.5f,.60f,.86f,ratio=6f),
            CoverLayer("year","text",year.toString(),.5f,.86f,.4f,ratio=3.5f)))
    }
    var opening by remember { mutableStateOf(false) }
    fun start() { if(motion) opening=true else open() }
    if(opening) {
        val identity=remember(front) { LibraryBook(id=LEGACY_BOOK,title="Memospine.",front=front.encode()) }
        OpeningBook(book,identity,true,open=open)
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Desk()
        val h=minOf(maxHeight*.90f,maxWidth*1.15f)
        PhysicalStill(book,"Memospine.",front,Modifier.size(h*CLOSED_WIDTH/CLOSED_HEIGHT,h)
            .clickable(onClickLabel="Open cover") { start() })
        Button(
            onClick = ::start,
            colors = ButtonDefaults.buttonColors(containerColor = pale, contentColor = ink),
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        ) {
            Text(wording("Open cover  ›", "표지 열기  ›"))
        }
    }
}

@Composable
internal fun Desk() {
    Box(Modifier.fillMaxSize()) {
        Image(
            painterResource(R.drawable.diary_desk),
            null,
            Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
        Box(Modifier.fillMaxSize().background(Binding.desk.copy(alpha = .50f)))
    }
}

@Composable
private fun ChapterIndex(
    book: Notebook,
    pages: List<Page>,
    chapters: List<Chapter>,
    select: (String) -> Unit,
    manage: () -> Unit,
    all: (Boolean) -> Unit,
    newStory: () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()
        .then(if (LocalTabletLibrary.current) Modifier.libraryPaper() else Modifier)
        .padding(9.dp)) {
        val wide = maxWidth >= 580.dp
        val locale = LocalConfiguration.current.locales[0]
        val front = LocalBook.current?.front
        Stack(Modifier.fillMaxSize(), remember(front) { front?.let { CoverDesign.read(it) } })
        Row(
            Modifier.fillMaxSize()
                .padding(8.dp)
                .clip(FoldedTrim)
                .paper("Blank")
                .bindingShading(wide)
        ) {
            Column(Modifier.weight(1f).fillMaxHeight().padding(15.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.rotate(-2f)
                            .shadow(1.dp, round)
                            .paper("Blank")
                            .padding(horizontal = 15.dp, vertical = 6.dp)
                    ) {
                        Title(wording("My chapters", "나의 챕터들"), 26)
                    }
                    Spacer(Modifier.weight(1f))
                    Action("layers", "Manage chapters", click = manage)
                }
                LazyColumn(Modifier.weight(1f)) {
                    val groups =
                        chapters.map {
                            Triple(it.id, it.name, pages.count { p -> p.chapter == it.id })
                        } +
                            pages
                                .filter { it.chapter == null }
                                .groupBy(::monthKey)
                                .map { (key, rows) ->
                                    Triple(
                                        key,
                                        stamp(rows.first().created, "yMMMM", locale),
                                        rows.size,
                                    )
                                }
                    if (groups.isEmpty())
                        item {
                            Empty(
                                wording("An open chapter", "열린 챕터"),
                                wording(
                                    "Your first story starts this month’s chapter.",
                                    "새 이야기를 쓰면 이달의 챕터가 열려요.",
                                ),
                            )
                        }
                    items(groups, key = { it.first }) { (id, name, count) ->
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable { select(id) }
                                .padding(vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("📁")
                            Text(
                                name,
                                Modifier.weight(1f).padding(start = 9.dp),
                                fontSize = uiSp(21),
                            )
                            Note("($count)")
                            Glyph("chevron-right", size = 17)
                        }
                        HorizontalDivider(color = edge)
                    }
                }
                Row {
                    TextButton(onClick = { all(false) }) { Text(wording("All writings", "전체 기록")) }
                    Action("bookmark", "Bookmarks") { all(true) }
                }
                if (!wide) Button(onClick = newStory) { Text(wording("+ New story", "+ 새 이야기")) }
            }
            if (wide)
                BoxWithConstraints(Modifier.weight(1f).fillMaxHeight().padding(18.dp)) {
                    val printSize = minOf(maxWidth * .63f, maxHeight * .50f)
                    Column(
                        Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        val featured = remember(pages) { pages.firstNotNullOfOrNull { p ->
                            p.files().firstOrNull { it.endsWith(".photo") }?.let { name -> name to
                                (DiaryLayout.read(p).prints[name]?.frameStyle ?: PAPER_FRAME) }
                        } }
                        val photo = featured?.first
                        Box(Modifier.size(printSize)) {
                            MediaMount(Modifier.fillMaxSize().rotate(5f), taped = true, frameStyle = featured?.second ?: PAPER_FRAME) {
                                if (photo != null)
                                    Thumbnail(File(mediaDir(book), photo), Modifier.fillMaxSize())
                                else
                                    Box(
                                        Modifier.fillMaxSize().linen(pale),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Botanical(Modifier.fillMaxSize(.56f))
                                    }
                            }
                            Botanical(
                                Modifier.align(Alignment.BottomEnd).offset(12.dp, 9.dp).size(48.dp),
                                sage,
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(
                            wording(
                                "Even the ordinary days\nare stories worth keeping. ♡",
                                "지나온 하루들도\n소중한 이야기니까 ♡",
                            ),
                            fontSize = uiSp(19),
                        )
                    }
                    Button(onClick = newStory, modifier = Modifier.align(Alignment.BottomEnd)) {
                        Text(wording("+ New story", "+ 새 이야기"))
                    }
                }
        }
    }
}
