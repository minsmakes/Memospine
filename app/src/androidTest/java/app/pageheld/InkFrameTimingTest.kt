package app.pageheld

import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.view.FrameMetrics
import android.view.InputDevice
import android.view.MotionEvent
import android.view.Window
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.room.Room
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.MainScope
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.sin

class InkFrameTimingTest {
    @Test fun writeOverPopulatedSheet() {
        val runner = InstrumentationRegistry.getInstrumentation()
        val context = runner.targetContext
        val db = Room.inMemoryDatabaseBuilder(context, NotebookDb::class.java).build()
        val notebook = Notebook(context, db)
        val frameThread = HandlerThread("Ink metrics").apply { start() }
        val frames = java.util.Collections.synchronizedList(mutableListOf<Long>())
        val listener = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
            frames += metrics.getMetric(FrameMetrics.TOTAL_DURATION)
        }
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                lateinit var session: WritingSession
                lateinit var root: android.view.View
                val lines = List(160) { i ->
                    InkLine(0, 0xff434736.toInt(), .002f, List(64) { j ->
                        NibPoint(.05f + j / 130f, .05f + i / 200f + .004f * sin(j.toFloat()), .8f)
                    }, 0)
                }
                scenario.onActivity { activity ->
                    session = WritingSession(Page(notebookLayout = DiaryLayout(mode="Pen", lines=lines).encode()), notebook, MainScope())
                    root = activity.window.decorView
                    activity.setContent {
                        Box(Modifier.fillMaxSize()) { InkSurface(0, session, true, 1f) }
                    }
                }
                runner.waitForIdleSync()
                SystemClock.sleep(500)
                scenario.onActivity { it.window.addOnFrameMetricsAvailableListener(listener, Handler(frameThread.looper)) }
                repeat(12) { row ->
                    val down = SystemClock.uptimeMillis()
                    repeat(38) { j ->
                        scenario.onActivity {
                            val point = MotionEvent.PointerCoords().apply {
                                x = root.width * (.12f + j * .014f)
                                y = root.height * (.20f + row * .027f + .009f * sin(j * .6f))
                                pressure = .5f + .2f * sin(j * .4f)
                            }
                            val pointer = MotionEvent.PointerProperties().apply {
                                id = 0
                                toolType = MotionEvent.TOOL_TYPE_STYLUS
                            }
                            val action = when(j) { 0 -> MotionEvent.ACTION_DOWN
                                37 -> MotionEvent.ACTION_UP
                                else -> MotionEvent.ACTION_MOVE }
                            val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, 1,
                                arrayOf(pointer), arrayOf(point), 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_STYLUS, 0)
                            session.observeInput(event)
                            root.dispatchTouchEvent(event)
                            event.recycle()
                        }
                        SystemClock.sleep(8)
                    }
                }
                runner.waitForIdleSync()
                scenario.onActivity {
                    it.window.removeOnFrameMetricsAvailableListener(listener)
                    assertEquals(172, session.layout.lines.size)
                    session.observeInput(null)
                }
                val sorted = synchronized(frames) { frames.sorted() }
                check(sorted.isNotEmpty())
                android.util.Log.i("MemospineInkQA", "frames=${sorted.size} median_ns=${sorted[sorted.size/2]} p95_ns=${sorted[(sorted.size-1)*95/100]} over16ms=${sorted.count { it > 16_666_667 }}")
            }
        } finally {
            frameThread.quitSafely()
            db.close()
        }
    }
}
