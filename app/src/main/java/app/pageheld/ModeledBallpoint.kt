package app.pageheld

import android.graphics.Canvas
import android.graphics.Matrix
import androidx.ink.brush.Brush
import androidx.ink.brush.InputToolType
import androidx.ink.brush.StockBrushes
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.ink.strokes.*

internal const val INK_BALLPOINT = 5
internal const val UNPRESSURED_BALLPOINT = 6
internal fun InkLine.isModeled() = instrument == INK_BALLPOINT || instrument == UNPRESSURED_BALLPOINT
private val inkRenderer by lazy { CanvasStrokeRenderer.create() }

// The page owns confirmed samples. Ink models only the newly arrived tail each frame.
internal fun ballpointBrush(line: InkLine, frame: InkFrame): Brush = Brush.createWithColorIntArgb(
        StockBrushes.pressurePen(StockBrushes.PressurePenVersion.V1),
        line.color, (line.width * frame.w).coerceAtLeast(.1f),
        (.05f * line.width * frame.w).coerceIn(.005f, .12f))

internal class ModeledBallpoint(private val line: InkLine, private val frame: InkFrame, completed: Stroke?) {
    private var model = if (completed == null) InProgressStroke().apply { start(ballpointBrush(line, frame)) } else null
    private var finished: Stroke? = completed
    private var count = 0
    private val transform = Matrix()
    private var inputs = model?.let { MutableStrokeInputBatch() }
    private var guesses = model?.let { MutableStrokeInputBatch() }

    private fun MutableStrokeInputBatch.append(p: NibPoint) {
        val pixel = frame.pixel(p)
        add(InputToolType.STYLUS, pixel.x, pixel.y, p.elapsedMs.toLong(),
            pressure = if (line.instrument == UNPRESSURED_BALLPOINT) StrokeInput.NO_PRESSURE else p.pressure.coerceIn(0f, 1f))
    }

    fun draw(canvas: Canvas, live: Boolean, prediction: NibPoint?, zoom: Float) {
        if (line.points.isEmpty()) return
        transform.setScale(zoom, zoom)
        val active = model
        if (active != null) {
            val measured = requireNotNull(inputs)
            val predicted = requireNotNull(guesses)
            measured.clear()
            predicted.clear()
            while (count < line.points.size) {
                val p = line.points[count++]
                val prev = line.points.getOrNull(count - 2)
                if (prev == null || prev.x != p.x || prev.y != p.y || prev.elapsedMs != p.elapsedMs)
                    measured.append(p)
            }
            if (live && prediction != null) predicted.append(prediction)
            active.enqueueInputs(measured, predicted)
            if (!live) active.finishInput()
            active.updateShape()
            if (live) {
                inkRenderer.draw(canvas, active, transform)
                return
            }
            finished = active.toImmutable()
            model = null
            inputs = null
            guesses = null
        }
        finished?.let { inkRenderer.draw(canvas, it, transform) }
    }
}
