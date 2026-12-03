package app.pageheld

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.ink.authoring.InProgressStrokeId
import androidx.ink.authoring.InProgressStrokesFinishedListener
import androidx.ink.authoring.InProgressStrokesView
import androidx.ink.brush.InputToolType
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import androidx.ink.strokes.StrokeInput
import java.util.IdentityHashMap

/** Connect Ink's low-latency surface to the editor's page-local, undoable stroke model. */
internal class LiveBallpoint(private val frame: InkFrame, private val cache: IdentityHashMap<InkLine, InkShape>) {
    var view: InProgressStrokesView? = null
        private set
    private var id: InProgressStrokeId? = null
    private var count = 0
    private val real by lazy { MutableStrokeInputBatch() }
    private val predicted by lazy { MutableStrokeInputBatch() }
    private val input by lazy { StrokeInput() }
    private val waiting = mutableMapOf<InProgressStrokeId, InkLine>()
    private val owned = IdentityHashMap<InkLine, Boolean>()
    var revision by mutableIntStateOf(0)
        private set

    fun attach(surface: InProgressStrokesView) {
        view = surface
        surface.addFinishedStrokesListener(object : InProgressStrokesFinishedListener {
            override fun onStrokesFinished(strokes: Map<InProgressStrokeId, Stroke>) {
                strokes.forEach { (key, shape) ->
                    waiting.remove(key)?.let { line ->
                        owned.remove(line)
                        cache[line] = InkShape(line, frame, shape)
                    }
                }
                revision++
                surface.removeFinishedStrokes(strokes.keys)
            }
        })
    }

    fun owns(line: InkLine) = owned.containsKey(line)

    private fun sample(line: InkLine, p: NibPoint): StrokeInput {
        val pixel = frame.pixel(p)
        input.update(pixel.x, pixel.y, p.elapsedMs.toLong(), InputToolType.STYLUS,
            pressure = if (line.instrument == UNPRESSURED_BALLPOINT) StrokeInput.NO_PRESSURE else p.pressure)
        return input
    }

    fun render(line: InkLine, guess: NibPoint?) {
        val target = view ?: return
        val current = id ?: target.startStroke(sample(line, line.points.first()), ballpointBrush(line, frame)).also {
            id = it
            count = 1
        }
        real.clear()
        predicted.clear()
        while (count < line.points.size) real.add(sample(line, line.points[count++]))
        if (guess != null) predicted.add(sample(line, guess))
        if (!real.isEmpty() || !predicted.isEmpty()) target.addToStroke(real, current, predicted)
    }

    fun finish(line: InkLine) {
        val current = id ?: return
        waiting[current] = line
        owned[line] = true
        view?.finishStroke(sample(line, line.points.last()), current)
        id = null
        count = 0
    }

    fun cancel() {
        id?.let { view?.cancelStroke(it) }
        id = null
        count = 0
    }

    fun detach() {
        cancel()
        view?.clearFinishedStrokesListeners()
        view = null
        waiting.clear()
        owned.clear()
        revision++
    }
}
