package app.pageheld

import android.content.Context
import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.opengl.EGLSurface
import android.os.Handler
import android.os.HandlerThread
import android.util.LruCache
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.*
import kotlinx.coroutines.*
import kotlinx.coroutines.android.asCoroutineDispatcher

private object BookGraphics {
    val handler = Handler(HandlerThread("Memospine book").apply { start() }.looper)
    val dispatcher = handler.asCoroutineDispatcher()
    private var gpu: BookGpu? = null
    private var windows = 0
    private var observedApplication: android.app.Application? = null
    private val retire = Runnable {
        if (windows == 0) {
            gpu?.close()
            gpu = null
        }
    }

    fun engine(context: Context): BookGpu {
        handler.removeCallbacks(retire)
        if (observedApplication == null) {
            val app = context.applicationContext as android.app.Application
            app.registerComponentCallbacks(object : android.content.ComponentCallbacks2 {
                override fun onConfigurationChanged(config: android.content.res.Configuration) {}
                override fun onLowMemory() { handler.post(retire) }
                override fun onTrimMemory(level: Int) {
                    if(level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) handler.post(retire)
                }
            })
            observedApplication = app
        }
        return gpu ?: BookGpu(context.applicationContext).also { gpu = it }
    }

    fun opened() {
        windows++
    }

    fun closed() {
        windows--
        handler.removeCallbacks(retire)
        handler.postDelayed(retire, 60_000)
    }

    data class Preview(val cover: CoverTexture.Key, val open: Boolean)

    val previews =
        object : LruCache<Preview, Bitmap>(10 * 1024 * 1024) {
            override fun sizeOf(key: Preview, value: Bitmap) = value.allocationByteCount
        }
}

@Composable
internal fun PhysicalStill(
    book: Notebook,
    title: String,
    design: CoverDesign,
    modifier: Modifier,
    open: Boolean = false,
    singlePage: Boolean = false,
) {
    val key =
        remember(title, design, open) {
            BookGraphics.Preview(CoverTexture.Key(title, design, if (open) 480 else 240), open)
        }
    var pixels by remember(key) { mutableStateOf(BookGraphics.previews.get(key)) }
    var failed by remember(key) { mutableStateOf(false) }
    LaunchedEffect(key) {
        if (pixels == null)
            try {
                pixels =
                    withContext(BookGraphics.dispatcher) {
                        BookGraphics.previews.get(key)
                            ?: run {
                                val texture = CoverTexture.compose(book.context, key.cover)
                                val skin = BookSkin(texture, texture)
                                val pose =
                                    if (open) BookPose(open = 1f)
                                    else BookPose(yaw = -13f, pitch = 8f)
                                val frame = if (open) 960 to 646 else 240 to 318
                                BookGraphics.engine(book.context)
                                    .snapshot(frame.first, frame.second, pose, skin)
                                    .also { BookGraphics.previews.put(key, it) }
                            }
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("PhysicalBook", "Book preview failed", e)
                failed = true
            }
    }
    Box(modifier) {
        pixels?.let {
            val image = remember(it, singlePage) {
                val offset = if (singlePage) it.width / 2 else 0
                BitmapPainter(it.asImageBitmap(), IntOffset(offset, 0), IntSize(it.width - offset, it.height))
            }
            Image(
                image,
                null,
                Modifier.fillMaxSize(),
                contentScale = if (open) ContentScale.FillBounds else ContentScale.Fit,
            )
        }
        if (failed) Text(wording("Book preview unavailable", "책 미리보기를 사용할 수 없어요"))
    }
}

private data class Frame(
    val front: CoverTexture.Key,
    val back: CoverTexture.Key,
    val pose: BookPose,
)

private class BookWindow(context: Context) :
    TextureView(context), TextureView.SurfaceTextureListener {
    private var frame: Frame? = null
    var presented: () -> Unit = {}
    var failed: () -> Unit = {}
    private var widthPx = 0
    private var heightPx = 0
    private var generation = 0
    private var queued = false
    // Owned exclusively by the render thread.
    private var window: EGLSurface? = null
    private var nativeSurface: Surface? = null

    init {
        isOpaque = false
        surfaceTextureListener = this
    }

    fun update(front: CoverTexture.Key, back: CoverTexture.Key, pose: BookPose) {
        val next = Frame(front, back, pose)
        if (frame != next) {
            frame = next
            schedule()
        }
    }

    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, w: Int, h: Int) {
        generation++
        widthPx = w
        heightPx = h
        BookGraphics.handler.post {
            val surface = Surface(texture)
            try {
                window = BookGraphics.engine(context).window(surface)
                nativeSurface = surface
                BookGraphics.opened()
            } catch (e: Exception) {
                surface.release()
                android.util.Log.e("PhysicalBook", "Book surface failed", e)
                post { failed() }
            }
        }
        schedule()
    }

    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, w: Int, h: Int) {
        widthPx = w
        heightPx = h
        schedule()
    }

    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) {}

    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
        generation++
        widthPx = 0
        queued = false
        BookGraphics.handler.post {
            window?.let {
                BookGraphics.engine(context).release(it)
                BookGraphics.closed()
            }
            window = null
            nativeSurface?.release()
            nativeSurface = null
            texture.release()
        }
        return false
    }

    private fun schedule() {
        val request = frame ?: return
        if (widthPx == 0 || heightPx == 0 || queued) return
        queued = true
        val token = generation
        val w = widthPx
        val h = heightPx
        BookGraphics.handler.post {
            val target = window
            val ok =
                try {
                    if (target != null) {
                        val skin =
                            BookSkin(
                                CoverTexture.compose(context, request.front),
                                CoverTexture.compose(context, request.back),
                            )
                        BookGraphics.engine(context).present(target, w, h, request.pose, skin)
                    }
                    target != null
                } catch (e: Exception) {
                    android.util.Log.e("PhysicalBook", "Book frame failed", e)
                    false
                }
            post {
                if (token == generation) {
                    queued = false
                    if (ok) presented() else failed()
                    if (frame != request || widthPx != w || heightPx != h) schedule()
                }
            }
        }
    }
}

@Composable
internal fun PhysicalBook(
    title: String,
    front: CoverDesign,
    back: CoverDesign,
    pose: BookPose,
    modifier: Modifier,
    ready: () -> Unit = {},
) {
    val recto = remember(title, front) { CoverTexture.Key(title, front, 640) }
    val verso = remember(title, back) { CoverTexture.Key(title, back, 640) }
    var failure by remember { mutableStateOf(false) }
    Box(modifier) {
        AndroidView(
            factory = { BookWindow(it) },
            modifier = Modifier.fillMaxSize(),
            update = {
                it.presented = ready
                it.failed = {
                    failure = true
                    ready()
                }
                it.update(recto, verso, pose)
            },
        )
        if (failure) Text(wording("Unable to render this book", "책을 표시할 수 없어요"))
    }
}

/**
 * Invert the orthographic camera at the face-on editing stops. Hit testing respects each object's
 * rotation, stacking order and the mirrored back-cover UV. Empty-board drags orbit.
 */
@Composable
internal fun StudioBook(
    title: String,
    front: CoverDesign,
    back: CoverDesign,
    reversed: Boolean,
    selected: String,
    select: (String) -> Unit,
    edit: (CoverLayer) -> Unit,
    flip: (Boolean) -> Unit,
    motion: Boolean,
    modifier: Modifier,
) {
    val target = if (reversed) 180f else 0f
    val rotation = remember { androidx.compose.animation.core.Animatable(target) }
    var orbit by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(target, orbit) {
        if (orbit == null) {
            if (motion) rotation.animateTo(target, androidx.compose.animation.core.tween(320))
            else rotation.snapTo(target)
        } else rotation.snapTo(orbit!!)
    }
    val state by rememberUpdatedState(if (reversed) back else front)
    val update by rememberUpdatedState(edit)
    val choose by rememberUpdatedState(select)
    val switch by rememberUpdatedState(flip)
    var dragging by remember(reversed) { mutableStateOf<CoverLayer?>(null) }
    val angle = orbit ?: rotation.value
    fun layerAt(x: Float, y: Float): CoverLayer? =
        state.layers.asReversed().firstOrNull { layer ->
            val a = Math.toRadians(-layer.angle.toDouble())
            val dx = x - layer.x
            val dy = (y - layer.y) * CLOSED_HEIGHT / .152f
            abs(dx * cos(a) - dy * sin(a)) <= layer.width / 2 &&
                abs(dx * sin(a) + dy * cos(a)) <= layer.width / (2 * layer.ratio)
        }
    BoxWithConstraints(modifier) {
        val coverFraction = .152f / CLOSED_WIDTH
        val offset = if (reversed) 0f else 1f - coverFraction
        val boardWidth = maxWidth * coverFraction
        val design = dragging?.let { active ->
            state.copy(layers = state.layers.map { if (it.id == active.id) active else it })
        } ?: state
        PhysicalBook(title, if (reversed) front else design, if (reversed) design else back,
            BookPose(yaw = angle), Modifier.fillMaxSize())
        if (abs(angle - target) < 1f)
            design.layers
                .find { it.id == selected }
                ?.let { layer ->
                    val width = boardWidth * layer.width
                    val height = width / layer.ratio
                    Spacer(
                        Modifier.offset(
                                maxWidth * offset + boardWidth * layer.x - width / 2,
                                maxHeight * layer.y - height / 2,
                            )
                            .size(width, height)
                            .then(Modifier.selectionOutline(layer.angle))
                    )
                }
        Spacer(
            Modifier.fillMaxSize()
                .pointerInput(reversed, motion) {
                    try { awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val hit =
                            layerAt(
                                (down.position.x / size.width - offset) / coverFraction,
                                down.position.y / size.height,
                            )
                        var current = hit
                        var moved = false
                        var travel = 0f
                        do {
                            val event = awaitPointerEvent()
                            val pan = event.calculatePan()
                            travel += pan.x
                            if (
                                !moved &&
                                    (abs(travel) > viewConfiguration.touchSlop ||
                                        event.changes.any {
                                            (it.position - down.position).getDistance() >
                                                viewConfiguration.touchSlop
                                        })
                            ) {
                                moved = true
                                choose(hit?.id.orEmpty())
                            }
                            if (moved && event.changes.any { it.pressed }) {
                                if (current != null) {
                                    val layer = current
                                    current =
                                        layer.copy(
                                            x =
                                                (layer.x + pan.x / (size.width * coverFraction))
                                                    .coerceIn(0f, 1f),
                                            y = (layer.y + pan.y / size.height).coerceIn(0f, 1f),
                                            width =
                                                (layer.width * event.calculateZoom()).coerceIn(
                                                    .04f,
                                                    2f,
                                                ),
                                            angle = (layer.angle + event.calculateRotation()) % 360f,
                                        )
                                    dragging = current
                                } else
                                    orbit =
                                        (target +
                                                travel / size.width *
                                                    200f *
                                                    (if (reversed) -1 else 1))
                                            .let {
                                                if (reversed)
                                                    180f - abs(it - 180f).coerceAtMost(180f)
                                                else abs(it).coerceAtMost(180f)
                                            }
                                event.changes.forEach { it.consume() }
                            }
                        } while (event.changes.any { it.pressed })
                        if (moved) dragging?.let(update) else choose(hit?.id.orEmpty())
                        dragging = null
                        if (orbit != null) {
                            val next = orbit!! >= 90f
                            orbit = null
                            switch(next)
                        }
                    } } finally { dragging = null; orbit = null }
                }
        )
    }
}

@Composable
private fun Modifier.selectionOutline(angle: Float) =
    this.graphicsLayer { rotationZ = angle }
        .border(androidx.compose.ui.unit.Dp(1f), sage, Binding.corner)
