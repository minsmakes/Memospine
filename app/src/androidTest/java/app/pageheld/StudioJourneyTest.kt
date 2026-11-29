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
                fun scrollPanel() {
                    fun scroll(node: AccessibilityNodeInfo?): Boolean {
                        if (node == null) return false
                        if (node.isScrollable && node.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) return true
                        return (0 until node.childCount).any { scroll(node.getChild(it)) }
                    }
                    repeat(3) {
                        scroll(runner.uiAutomation.rootInActiveWindow)
                        SystemClock.sleep(200)
                    }
                }
                scrollPanel()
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
                assertEquals("leather", CoverDesign.read(saved.front).material)
                assertEquals(2, CoverDesign.read(saved.front).layers.count { it.asset == "flower" })
                assertEquals("paper", CoverDesign.read(saved.back, true).material)
                click(initial.title, true)
                click("Customize or rename")
                click("Paper")
                click("‹ Library")
                click("Discard")
                assertEquals(saved, runBlocking { book.library.books().first().single() })
            }
        } finally {
            db.close()
        }
    }
}
