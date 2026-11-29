package app.pageheld

import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.setContent
import androidx.room.Room
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class StudioJourneyTest {
    private val runner = InstrumentationRegistry.getInstrumentation()

    private fun withControl(label: String, accept: (AccessibilityNodeInfo) -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + 10000
        fun perform(node: AccessibilityNodeInfo?): Boolean {
            if (node == null) return false
            if (
                node.isVisibleToUser &&
                    (node.text?.toString() == label || node.contentDescription?.toString() == label)
            ) {
                var target: AccessibilityNodeInfo? = node
                while (target != null) {
                    if (accept(target)) return true
                    target = target.parent
                }
            }
            return (0 until node.childCount).any { perform(node.getChild(it)) }
        }
        while (SystemClock.elapsedRealtime() < deadline) {
            if (android.os.Build.VERSION.SDK_INT >= 33) runner.uiAutomation.clearCache()
            if (perform(runner.uiAutomation.rootInActiveWindow)) {
                SystemClock.sleep(220)
                return
            }
            SystemClock.sleep(80)
        }
        error("Missing control: $label")
    }

    private fun click(label: String, long: Boolean = false) {
        val action = if (long) AccessibilityNodeInfo.ACTION_LONG_CLICK else AccessibilityNodeInfo.ACTION_CLICK
        withControl(label) { it.performAction(action) }
    }

    @Test
    fun tabletChromeAndPaperFollowTheBookIntoAndOutOfWriting() {
        val ctx = runner.targetContext
        assumeTrue(BuildConfig.FLAVOR == "tablet" && ctx.resources.configuration.smallestScreenWidthDp >= 600)
        val db = Room.inMemoryDatabaseBuilder(ctx, NotebookDb::class.java).build()
        val notebook = Notebook(ctx, db)
        val diary = LibraryBook(title = "Garden notebook", front = CoverDesign(color = coverColors[6]).encode())
        try {
            runBlocking { notebook.library.insert(diary) }
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                var korean = false
                var statusHeight = 0
                scenario.onActivity { host ->
                    korean = host.resources.configuration.locales[0].language == "ko"
                    statusHeight = host.window.decorView.rootWindowInsets.stableInsetTop
                    host.setContent { Pageheld(notebook) }
                }
                fun shot(name: String): android.graphics.Bitmap {
                    val image = runner.uiAutomation.takeScreenshot()
                    if (InstrumentationRegistry.getArguments().getString("captureChrome") == "true") {
                        java.io.File(ctx.cacheDir, "chrome-$name.png").outputStream().use {
                            image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
                        }
                    }
                    return image
                }
                fun closeColor(a: Int, b: Int, tolerance: Int) {
                    for (shift in listOf(0, 8, 16)) {
                        assertEquals(((a ushr shift) and 255).toDouble(), ((b ushr shift) and 255).toDouble(), tolerance.toDouble())
                    }
                }
                var paperTop = 0
                // Sample just below the header, outside the board shadow on the chapter index.
                fun paper(image: android.graphics.Bitmap) = image.getPixel(2, paperTop + 3)
                fun contains(node: AccessibilityNodeInfo?, label: String): Boolean =
                    node != null && (node.text?.toString() == label || node.contentDescription?.toString() == label ||
                        (0 until node.childCount).any { contains(node.getChild(it), label) })
                fun checkFrame(name: String, expected: Int) {
                    val image = shot(name)
                    try { closeColor(expected, paper(image), 12) } finally { image.recycle() }
                }
                withControl(diary.title) { true }
                val shelf = shot("library")
                val x = shelf.width / 4
                assertTrue(statusHeight > 0)
                val header = shelf.getPixel(x, statusHeight + 3)
                closeColor(shelf.getPixel(x, statusHeight / 2), header, 2)
                paperTop = (statusHeight + 4 until shelf.height / 3).first { shelf.getPixel(x, it) != header }
                val expected = paper(shelf)
                shelf.recycle()
                click(diary.title)
                SystemClock.sleep(250)
                checkFrame("opening", expected)
                withControl("Manage chapters") { true }
                checkFrame("index", expected)
                click(if (korean) "+ 새 이야기" else "+ New story")
                withControl("Back to chapter") { true }
                if (android.os.Build.VERSION.SDK_INT >= 33) runner.uiAutomation.clearCache()
                assertFalse(contains(runner.uiAutomation.rootInActiveWindow, "Profile"))
                shot("writing").recycle()
                click(if (korean) "완료" else "Done")
                withControl("Profile") { true }
                click(if (korean) "서재" else "Library")
                checkFrame("closing", expected)
                withControl(diary.title) { true }
                checkFrame("returned", expected)
            }
        } finally { db.close() }
    }

    @Test
    fun draggingNewStickerFrameAndPhotoKeepsArtworkVisibleAndSavesEachPosition() {
        val ctx = runner.targetContext
        assumeTrue(BuildConfig.FLAVOR == "tablet" && ctx.resources.configuration.smallestScreenWidthDp >= 600)
        val db = Room.inMemoryDatabaseBuilder(ctx, NotebookDb::class.java).build()
        val journal = Notebook(ctx, db)
        val file = java.io.File(mediaDir(journal), uid() + ".photo")
        val photo = CoverLayer(kind = "photo", asset = file.name, x = .24f, y = .27f, width = .20f)
        val fixture = LibraryBook(title = "Drag check", front = CoverDesign(
            color = coverColors[6], layers = listOf(photo)).encode())
        val catalog = readCatalog(ctx)
        lateinit var activityLocale: java.util.Locale
        fun label(en: String, ko: String) = if (activityLocale.language == "ko") ko else en
        try {
            val stamp = android.graphics.Bitmap.createBitmap(32, 32, android.graphics.Bitmap.Config.ARGB_8888)
            stamp.eraseColor(android.graphics.Color.MAGENTA)
            file.outputStream().use { stamp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            stamp.recycle()
            runBlocking { journal.library.insert(fixture) }
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { host ->
                    activityLocale = host.resources.configuration.locales[0]
                    host.setContent {
                    androidx.compose.runtime.CompositionLocalProvider(LocalArtwork provides catalog) {
                        PageheldTheme(journal, emptyMap()) {
                            androidx.compose.foundation.layout.Column {
                                BookStudio(journal, fixture, {}, {}, motion = false)
                            }
                        }
                    }
                } }
                fun surface(view: android.view.View): android.view.TextureView? {
                    if (view is android.view.TextureView) return view
                    val group = view as? android.view.ViewGroup ?: return null
                    return (0 until group.childCount).firstNotNullOfOrNull { surface(group.getChildAt(it)) }
                }
                lateinit var view: android.view.TextureView
                click(label("Stickers", "스티커"))
                scenario.onActivity { view = checkNotNull(surface(it.window.decorView)) }
                val origin = IntArray(2)
                scenario.onActivity { view.getLocationOnScreen(origin) }
                val fraction = .152f / CLOSED_WIDTH
                fun px(x: Float) = (view.width * (1f - fraction + fraction * x)).toInt()
                fun py(y: Float) = (view.height * y).toInt()
                fun waitForArt(x: Float, y: Float) {
                    val deadline = SystemClock.elapsedRealtime() + 5000
                    do {
                        var bright = 0
                        scenario.onActivity {
                            val image = view.getBitmap(300, 400) ?: return@onActivity
                            val cx = px(x) * image.width / view.width
                            val cy = py(y) * image.height / view.height
                            for (i in cx - 36..cx + 36 step 2) for (j in cy - 36..cy + 36 step 2) {
                                val c = image.getPixel(i, j)
                                if (android.graphics.Color.red(c) > 182) bright++
                            }
                            image.recycle()
                        }
                        if (bright > 70) return
                        SystemClock.sleep(50)
                    } while (SystemClock.elapsedRealtime() < deadline)
                    error("Decoration not visible at normalized cover position ($x, $y)")
                }
                fun drag(x: Float, y: Float, toX: Float, toY: Float) {
                    waitForArt(x, y)
                    val down = SystemClock.uptimeMillis()
                    fun event(action: Int, u: Float, v: Float) {
                        val input = android.view.MotionEvent.obtain(down, SystemClock.uptimeMillis(),
                            action, (origin[0] + px(u)).toFloat(), (origin[1] + py(v)).toFloat(), 0)
                        input.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
                        try { assertTrue(runner.uiAutomation.injectInputEvent(input, true)) } finally { input.recycle() }
                    }
                    event(android.view.MotionEvent.ACTION_DOWN, x, y)
                    try {
                        for (step in 1..8) {
                            SystemClock.sleep(25)
                            event(android.view.MotionEvent.ACTION_MOVE,
                                x + (toX - x) * step / 8, y + (toY - y) * step / 8)
                        }
                        waitForArt(toX, toY)
                    } finally { event(android.view.MotionEvent.ACTION_UP, toX, toY) }
                    waitForArt(toX, toY)
                }
                fun add(id: String) = catalog.single { it.id == id }.let { click(label(it.en, it.ko)) }
                add("flower")
                drag(.5f, .58f, .25f, .76f)
                click(label("Photos", "사진"))
                add("polaroid")
                drag(.5f, .58f, .73f, .39f)
                drag(photo.x, photo.y, .73f, .78f)
                // Attach a second frame to the selected photo; the first frame stays independent.
                add("polaroid")
                drag(.73f, .78f, .37f, .54f)
                // Grab the taped upper border, outside the photograph opening.
                drag(.37f, .482f, .57f, .482f)
                click(label("Undo", "실행 취소"))
                click(label("Redo", "다시 실행"))
                waitForArt(.57f, .54f)
                if (InstrumentationRegistry.getArguments().getString("captureStudio") == "true") {
                    val shot = runner.uiAutomation.takeScreenshot()
                    java.io.File(ctx.cacheDir, "framed-studio.png").outputStream().use {
                        shot.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
                    }
                    shot.recycle()
                }
                click(label("Done", "완료"))
                val saved = runBlocking { withTimeout(5000) {
                    journal.library.books().first { it.single().front != fixture.front }.single()
                } }
                val layers = CoverDesign.read(saved.front).layers
                assertEquals(listOf(file.name, "flower", "polaroid"), layers.map { it.asset })
                assertEquals("polaroid", layers.first().frame)
                assertTrue(layers.first().crop)
                for ((layer, target) in layers.zip(listOf(.57f to .54f, .25f to .76f, .73f to .39f))) {
                    assertEquals(target.first, layer.x, .035f)
                    assertEquals(target.second, layer.y, .035f)
                }
                assertEquals(photo.id, layers.first().id)
            }
        } finally { file.delete(); db.close() }
    }

    @Test
    fun accessibleLayerControlsSaveRotationSizeAndStackingOrderInKorean() {
        val ctx = runner.targetContext
        assumeTrue(BuildConfig.FLAVOR == "tablet" && ctx.resources.configuration.smallestScreenWidthDp >= 600)
        val db = Room.inMemoryDatabaseBuilder(ctx, NotebookDb::class.java).build()
        val journal = Notebook(ctx, db)
        val fixture = LibraryBook(title = "표지 확인")
        val locales = if (android.os.Build.VERSION.SDK_INT >= 33)
            ctx.getSystemService(android.app.LocaleManager::class.java) else null
        val previousLocales = if (android.os.Build.VERSION.SDK_INT >= 33) locales?.applicationLocales else null
        fun setProgress(label: String, value: Float) {
            val arguments = android.os.Bundle().apply {
                putFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE, value)
            }
            withControl(label) { it.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.id, arguments) }
        }
        try {
            if (android.os.Build.VERSION.SDK_INT >= 33)
                locales?.applicationLocales = android.os.LocaleList(java.util.Locale.KOREAN)
            runBlocking { journal.library.insert(fixture) }
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { host ->
                    host.setContent {
                        val config = android.content.res.Configuration(androidx.compose.ui.platform.LocalConfiguration.current)
                        config.setLocale(java.util.Locale.KOREAN)
                        androidx.compose.runtime.CompositionLocalProvider(
                            androidx.compose.ui.platform.LocalConfiguration provides config
                        ) { Pageheld(journal) }
                    }
                }
                click(fixture.title, true)
                // A platform dialog uses its window's resources. Older Android releases
                // do not provide per-app locale overrides for the instrumentation host.
                click(if (locales != null || ctx.resources.configuration.locales[0].language == "ko")
                    "표지 꾸미기 및 이름 변경" else "Customize or rename")
                click("스티커")
                val flower = readCatalog(ctx).single { it.id == "flower" }
                click(flower.ko)
                // Scroll the editor panel itself. Sliders also advertise scroll actions
                // to accessibility and may consume a forward action without moving the panel.
                val metrics = ctx.resources.displayMetrics
                val x = (metrics.widthPixels * .6f).toInt()
                val from = (metrics.heightPixels * .85f).toInt()
                val to = (metrics.heightPixels * .36f).toInt()
                val swipe = runner.uiAutomation.executeShellCommand("input swipe $x $from $x $to 450")
                android.os.ParcelFileDescriptor.AutoCloseInputStream(swipe).use { it.readBytes() }
                runner.uiAutomation.waitForIdle(200, 3000)
                setProgress("회전", 35f)
                setProgress("크기", .35f)
                click("뒤로")
                click("완료")
                val saved = runBlocking { withTimeout(5000) {
                    journal.library.books().first { it.single().front != fixture.front }.single()
                } }
                val layer = CoverDesign.read(saved.front).layers.first()
                assertEquals("flower", layer.asset)
                assertEquals(35f, layer.angle, .01f)
                assertEquals(.35f, layer.width, .001f)
            }
        } finally {
            if (android.os.Build.VERSION.SDK_INT >= 33 && previousLocales != null)
                locales?.applicationLocales = previousLocales
            db.close()
        }
    }

    @Test
    fun studioExposesSelectedTabMaterialAndColor() {
        val ctx = runner.targetContext
        assumeTrue(BuildConfig.FLAVOR == "tablet" && ctx.resources.configuration.smallestScreenWidthDp >= 600)
        val db = Room.inMemoryDatabaseBuilder(ctx, NotebookDb::class.java).build()
        val journal = Notebook(ctx, db)
        val fixture = LibraryBook(title = "Accessible cover")
        try {
            runBlocking { journal.library.insert(fixture) }
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { host -> host.setContent { Pageheld(journal) } }
                click("Manage books")
                click(fixture.title)
                click("Customize or rename")
                withControl("Cover") { it.isSelected }
                click("Leather")
                withControl("Leather") { it.isSelected || it.isChecked }
                click("Rose")
                withControl("Rose") { it.isSelected || it.isChecked }
                click("Stickers")
                withControl("Stickers") { it.isSelected }
                click("Flower")
                click("Done")
                val saved = runBlocking { withTimeout(5000) {
                    journal.library.books().first { it.single().front != fixture.front }.single()
                } }
                assertEquals("leather", CoverDesign.read(saved.front).material)
                assertEquals(coverColors[3], CoverDesign.read(saved.front).color)
            }
        } finally {
            db.close()
        }
    }

    @Test
    fun thirdShelfRestoresAndDesignDuplicationKeepsEntriesPrivate() {
        val ctx = runner.targetContext
        assumeTrue(BuildConfig.FLAVOR == "tablet" && ctx.resources.configuration.smallestScreenWidthDp >= 600)
        val db = Room.inMemoryDatabaseBuilder(ctx, NotebookDb::class.java).build()
        val journal = Notebook(ctx, db)
        val originalPage = runBlocking { journal.settings.first()["shelfPage"].orEmpty() }
        val books = (1..19).map { LibraryBook(title = "Shelf book $it") }
        try {
            runBlocking {
                journal.applySettings(mapOf("shelfPage" to "0"))
                books.forEach { journal.library.append(it) }
                journal.dao.save(Page(title = "Private entry", bookId = books.last().id))
            }
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { it.setContent { Pageheld(journal) } }
                for (page in 1..2) {
                    click("Next shelf")
                    runBlocking {
                        withTimeout(10000) { journal.settings.first { it["shelfPage"] == page.toString() } }
                    }
                }
                click(books.last().title, true)
                click("Duplicate design")
                click("Shelf book 19 (2)", true)
                click("Previous shelf page")
                runBlocking {
                    val order = withTimeout(5000) {
                        journal.library.books().first { it.size == 20 && it[10].title == "Shelf book 19 (2)" }
                    }
                    assertTrue(journal.library.pages(order[10].id).first().isEmpty())
                    assertEquals("Private entry", journal.library.pages(books.last().id).first().single().title)
                }
                // Rebuild from the fixture's persisted settings in the same host. Launching
                // MainActivity again briefly opens the unrelated installed library first.
                scenario.onActivity { it.setContent { androidx.compose.runtime.key("reopen") { Pageheld(journal) } } }
                click(books.last().title, true)
                click("Delete book")
                click("Cancel")
                click("Delete book")
                click("Delete")
                runBlocking {
                    withTimeout(5000) { journal.library.books().first { list -> list.none { it.id == books.last().id } } }
                    assertTrue(journal.library.pages(books.last().id).first().isEmpty())
                }
            }
        } finally {
            runBlocking { journal.applySettings(mapOf("shelfPage" to originalPage)) }
            db.close()
        }
    }

    @Test
    fun editableFrontAndBackSurviveDrawingUndoAndReopen() {
        val ctx = runner.targetContext
        assumeTrue(
            BuildConfig.FLAVOR == "tablet" &&
                ctx.resources.configuration.smallestScreenWidthDp >= 600
        )
        val db = Room.inMemoryDatabaseBuilder(ctx, NotebookDb::class.java).build()
        val book = Notebook(ctx, db)
        val initial = LibraryBook(title = "Studio test")
        runBlocking { book.library.insert(initial) }
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { host -> host.setContent { Pageheld(book) } }
                click(initial.title, true)
                click("Customize or rename")
                click("Leather")
                click("Stickers")
                click("Flower")
                click("Flower")
                click("Undo")
                click("Redo")
                click("Back")
                click("Cover")
                click("Paper")
                click("Done")
                val saved = runBlocking {
                    withTimeout(5000) {
                        book.library.books().first { it.single().front != initial.front }.single()
                    }
                }
                assertEquals("paper", CoverDesign.read(saved.front).material)
                assertEquals(2, CoverDesign.read(saved.front).layers.count { it.asset == "flower" })
                assertEquals("paper", CoverDesign.read(saved.back, true).material)
                click(initial.title, true)
                click("Customize or rename")
                click("Leather")
                click("‹ Library")
                click("Discard")
                assertEquals(saved, runBlocking { book.library.books().first().single() })
            }
        } finally {
            db.close()
        }
    }
}
