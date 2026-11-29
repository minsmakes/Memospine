package app.pageheld

import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.room.Room
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test

class PhysicalJournalTest {
    @Test fun chapterIndexUsesTheSelectedBooksBinding() {
        val runner = InstrumentationRegistry.getInstrumentation()
        val context = runner.targetContext
        assumeTrue(BuildConfig.FLAVOR == "tablet" && context.resources.configuration.smallestScreenWidthDp >= 600)
        val db = Room.inMemoryDatabaseBuilder(context, NotebookDb::class.java).build()
        val notebook = Notebook(context, db)
        val catalog = readCatalog(context)
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                for (blue in listOf(true, false)) {
                    val tint = if (blue) 0xff1845ca.toInt() else 0xffc53324.toInt()
                    val identity = LibraryBook(title = "Color check", front = CoverDesign(color = tint).encode())
                    scenario.onActivity { activity -> activity.setContent {
                        CompositionLocalProvider(LocalArtwork provides catalog, LocalBook provides identity) {
                            PageheldTheme(notebook, emptyMap()) {
                                DiaryHome(notebook, emptyList(), emptyList(), emptyList(),
                                    mapOf("openingCover" to "false"), "Diaries")
                            }
                        }
                    } }
                    val deadline = SystemClock.elapsedRealtime() + 5000
                    var matches: Int
                    do {
                        val screen = runner.uiAutomation.takeScreenshot()
                        matches = (0 until screen.width / 12).count { x ->
                            val pixel = screen.getPixel(x, screen.height / 2)
                            val difference = android.graphics.Color.blue(pixel) - android.graphics.Color.red(pixel)
                            if (blue) difference > 90 else difference < -90
                        }
                        screen.recycle()
                        if (matches < 2) SystemClock.sleep(80)
                    } while (matches < 2 && SystemClock.elapsedRealtime() < deadline)
                    org.junit.Assert.assertTrue("Missing saved cover tint at the chapter index edge", matches >= 2)
                }
            }
        } finally { db.close() }
    }

    @Test fun swipeAcrossThePhysicalSpreadAndReturnToTheSameEntry() {
        val runner = InstrumentationRegistry.getInstrumentation()
        val context = runner.targetContext
        assumeTrue(BuildConfig.FLAVOR == "tablet" && context.resources.configuration.screenWidthDp >= 600)
        val db = Room.inMemoryDatabaseBuilder(context, NotebookDb::class.java).build()
        val notebook = Notebook(context, db)
        val identity = LibraryBook(title = "Field notes", front = CoverDesign(color = coverColors[6]).encode())
        val entry = Page(bookId = identity.id, body = "Daisies beside the garden path.")
        try {
            runBlocking {
                notebook.library.insert(identity)
                notebook.dao.save(entry)
            }
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    activity.setContent {
                        CompositionLocalProvider(LocalTabletLibrary provides true, LocalBook provides identity) {
                            PageheldTheme(notebook, emptyMap()) {
                                Box(Modifier.windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))) {
                                    DiaryEditor(entry, notebook, emptyList(), emptyList(), emptyMap(), true, "", {}) {}
                                }
                            }
                        }
                    }
                }
                val readyBy = SystemClock.elapsedRealtime() + 10000
                var opened: WritingSession? = null
                while (opened == null && SystemClock.elapsedRealtime() < readyBy) {
                    scenario.onActivity {
                        opened = androidx.lifecycle.ViewModelProvider(it)[WritingEditorModel::class.java].session
                    }
                    if (opened == null) SystemClock.sleep(50)
                }
                val session = checkNotNull(opened)
                fun awaitSheet(sheet: Int) {
                    val deadline = SystemClock.elapsedRealtime() + 5000
                    do {
                        var current = -1
                        scenario.onActivity { current = session.layout.sheet }
                        if (current == sheet) return
                        SystemClock.sleep(50)
                    } while (SystemClock.elapsedRealtime() < deadline)
                    error("Physical Journal did not settle on sheet $sheet")
                }
                val metrics = context.resources.displayMetrics
                val left = (metrics.widthPixels * .24f).toInt()
                val right = metrics.widthPixels - left
                val y = (metrics.heightPixels * .58f).toInt()
                fun swipe(from: Int, to: Int) {
                    val result = runner.uiAutomation.executeShellCommand("input swipe $from $y $to $y 420")
                    ParcelFileDescriptor.AutoCloseInputStream(result).use { it.readBytes() }
                }
                runner.uiAutomation.waitForIdle(200, 3000)
                val deadline = SystemClock.elapsedRealtime() + 6000
                var widthFraction: Float
                do {
                    val screen = runner.uiAutomation.takeScreenshot()
                    val mid = screen.height / 2
                    val board = (0 until screen.width).filter { x ->
                        val c = screen.getPixel(x, mid)
                        android.graphics.Color.blue(c) - android.graphics.Color.red(c) > 22
                    }
                    widthFraction = if (board.isEmpty()) 0f else (board.last() - board.first()).toFloat() / screen.width
                    if (widthFraction > .4f && InstrumentationRegistry.getArguments().getString("captureJournal") == "true") {
                        java.io.File(context.cacheDir, "writing-spread.png").outputStream().use {
                            screen.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
                        }
                    }
                    screen.recycle()
                    if (widthFraction < .91f) SystemClock.sleep(80)
                } while (widthFraction < .91f && SystemClock.elapsedRealtime() < deadline)
                org.junit.Assert.assertTrue("Tablet binding spans only ${widthFraction * 100}% of the screen", widthFraction > .91f)
                repeat(2) {
                    swipe(right, left)
                    awaitSheet(2)
                    swipe(left, right)
                    awaitSheet(0)
                }
                scenario.onActivity { assertEquals(entry.body, session.page.body) }
            }
        } finally {
            db.close()
        }
    }
}
