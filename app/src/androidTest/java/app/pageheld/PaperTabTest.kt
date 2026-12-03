package app.pageheld

import android.graphics.Rect
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

class PaperTabTest {
    @Test fun metadataLeavesPaperBoundsAndPaginationIntact() {
        val runner = InstrumentationRegistry.getInstrumentation()
        val db = Room.inMemoryDatabaseBuilder(runner.targetContext, NotebookDb::class.java).build()
        val book = Notebook(runner.targetContext, db)
        fun locate(node: AccessibilityNodeInfo?, label: String): AccessibilityNodeInfo? {
            node ?: return null
            if (node.contentDescription?.toString() == label || node.text?.toString() == label) return node
            return (0 until node.childCount).firstNotNullOfOrNull { locate(node.getChild(it), label) }
        }
        fun bounds(label: String): Rect {
            val end = SystemClock.uptimeMillis() + 5000
            do {
                val match = locate(runner.uiAutomation.rootInActiveWindow, label)
                if (match != null) return Rect().also(match::getBoundsInScreen)
                SystemClock.sleep(60)
            } while (SystemClock.uptimeMillis() < end)
            error("Missing $label")
        }
        try {
            for (wide in listOf(false, true)) {
                ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                    val entry = Page(title="The first snow", body="At the window, the garden was quiet. I watched the first snow settle on the branches.\n\n".repeat(12),
                        notebookLayout=DiaryLayout(mode="Pen").encode())
                    scenario.onActivity { host -> host.setContent {
                        CompositionLocalProvider(LocalTabletLibrary provides wide) {
                            PageheldTheme(book, mapOf("notebookTheme" to if (wide) "Denim" else "Rose")) {
                                Box((if (wide) Modifier.fillMaxSize() else Modifier.width(350.dp).fillMaxHeight())
                                    .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))) {
                                    DiaryEditor(entry, book, emptyList(), emptyList(), emptyMap(), false, "", {}) {}
                                }
                            }
                        }
                    } }
                    fun assertIvoryTool(label: String) {
                        val rect = bounds(label)
                        val shot = runner.uiAutomation.takeScreenshot()
                        try {
                            var ivoryPixels = 0
                            var total = 0
                            for (y in rect.top.coerceAtLeast(0) until rect.bottom.coerceAtMost(shot.height) step 2)
                                for (x in rect.left.coerceAtLeast(0) until rect.right.coerceAtMost(shot.width) step 2) {
                                    if (shot.getPixel(x,y) == android.graphics.Color.rgb(251,244,233)) ivoryPixels++
                                    total++
                                }
                            assertTrue("$label has $ivoryPixels ivory samples of $total", ivoryPixels > total / 3)
                        } finally { shot.recycle() }
                    }
                    val original = bounds("Ink page 1")
                    assertIvoryTool("Mood")
                    assertIvoryTool("Weather")
                    val session = scenario.writingSession()
                    val slices = session.sheets.toList()
                    scenario.onActivity { session.update(session.page.copy(weather="Snowy", temperatureC=-4.5,
                        mood="Peaceful")) }
                    bounds("Peaceful")
                    assertIvoryTool("Mood")
                    assertIvoryTool("Weather")
                    bounds("Snowy -4.5 °C")
                    if (InstrumentationRegistry.getArguments().getString("captureMetadata") == "true") {
                        val shot = runner.uiAutomation.takeScreenshot()
                        java.io.File(runner.targetContext.cacheDir, if (wide) "metadata-tablet.png" else "metadata-phone.png").outputStream().use {
                            shot.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
                        }
                        shot.recycle()
                    }
                    assertEquals(original, bounds("Ink page 1"))
                    assertEquals(slices, session.sheets)
                    scenario.onActivity { session.update(session.page.copy(hideAtmosphere=true)) }
                    runner.waitForIdleSync()
                    assertEquals(original, bounds("Ink page 1"))
                    assertEquals(slices, session.sheets)
                }
            }
        } finally { db.close() }
    }

    @Test fun frameSelectionKeepsMovieAndPicturePlacementThroughSaveUndoAndRemap() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(ctx, NotebookDb::class.java).build()
        val photos = listOf("still.photo", "clip.video")
        try {
            val placement = PrintPosition(2,.27f,.43f,.58f)
            val layout = DiaryLayout(prints=photos.associateWith { placement })
            val entry = Page(media=photos.joinToString("\n"), notebookLayout=layout.encode())
            val session = WritingSession(entry, Notebook(ctx,db), kotlinx.coroutines.MainScope())
            photos.forEach { session.setPrintFrame(it, NO_FRAME) }
            val expected = placement.copy(frameStyle=NO_FRAME)
            assertTrue(session.layout.prints.values.all { it == expected })
            session.undo(false)
            assertEquals(placement, session.layout.prints["clip.video"])
            assertEquals(expected, session.layout.prints["still.photo"])
            session.undo(true)
            val remapped = remapLayout(session.layout.encode(), photos.associateWith { "restored-$it" })
            assertEquals(photos.associate { "restored-$it" to expected },
                DiaryLayout.read(Page(notebookLayout=remapped)).prints)
        } finally { db.close() }
    }
}
