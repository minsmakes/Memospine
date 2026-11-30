package app.pageheld

import android.graphics.Bitmap
import android.graphics.Color
import java.io.File
import kotlin.math.roundToInt
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

class PhysicalBookTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun artworkReachesThePhysicalRimOnBothBoards() {
        val ink = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.MAGENTA) }
        val cloth = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GREEN) }
        val gpu = BookGpu(context)
        try {
            val width = 1024
            val height = 1400
            val scale = minOf(width / CLOSED_WIDTH, height / CLOSED_HEIGHT)
            for (back in listOf(false, true)) {
                val direction = if (back) -1 else 1
                val skin = if (back) BookSkin(cloth, ink, cloth) else BookSkin(ink, cloth, cloth)
                val image = gpu.snapshot(width, height, BookPose(yaw = if (back) 180f else 0f), skin)
                fun marked(x: Float, z: Float): Boolean {
                    val column = (width / 2 + direction * (.004f + x - .075775f) * scale).toInt()
                    val row = (height / 2 + z * scale).toInt()
                    val pixel = image.getPixel(column, row)
                    return Color.red(pixel) > 100 && Color.blue(pixel) > Color.green(pixel) + 60
                }
                try {
                    // 0.20 mm inside the physical cut, on the curved face at each edge.
                    for ((x, z) in listOf(.0002f to 0f, .1518f to 0f, .076f to -.1048f, .076f to .1048f)) {
                        assertTrue("Unprinted rim on back=$back at ($x, $z)", marked(x, z))
                    }
                    for ((x, z) in listOf(-.0003f to 0f, .076f to -.1053f, .076f to .1053f)) {
                        assertFalse("Artwork outside board on back=$back at ($x, $z)", marked(x, z))
                    }
                } finally { image.recycle() }
            }
        } finally { gpu.close(); ink.recycle(); cloth.recycle() }
    }

    @Test
    fun rotatedPhotosRemainVisibleOnBothSidesOfTheHingeGroove() {
        val frame = readCatalog(context).single { it.id == "polaroid" }
        val folder = File(context.filesDir, "attachments").apply { mkdirs() }
        val file = File(folder, uid() + ".photo")
        val source = Bitmap.createBitmap(140, 140, Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.MAGENTA)
        val blank = CoverDesign(color = coverColors[1], border = "None")
        val gpu = BookGpu(context)
        val missing = mutableListOf<String>()
        try {
            file.outputStream().use { source.compress(Bitmap.CompressFormat.PNG, 100, it) }
            for (reversed in listOf(false, true)) for (framed in listOf(false, true)) {
                val layer = CoverLayer(
                    kind = "photo", asset = file.name, x = if (reversed) .89f else .11f, y = .72f,
                    width = .42f, angle = -46f, ratio = if (framed) frame.ratio else 1f,
                    frame = if (framed) frame.id else "", crop = framed,
                )
                val marked = CoverDesign.read(blank.copy(layers = listOf(layer)).encode(), reversed)
                for (resolution in listOf(240, 640)) {
                    val skin = CoverTexture.skin(context,
                        CoverTexture.Key("", if (reversed) blank else marked, resolution),
                        CoverTexture.Key("", if (reversed) marked else blank, resolution))
                    val height = resolution * 3 / 2
                    val yaw = if (reversed) 180f else 0f
                    val render = gpu.snapshot(resolution, height, BookPose(yaw = yaw), skin)
                    val scale = minOf(resolution / CLOSED_WIDTH, height / CLOSED_HEIGHT)
                    val row = (height / 2f + (.72f - .5f) * CLOSED_HEIGHT * scale).roundToInt()
                    try {
                        for (u in listOf(.025f, .045f, .064f, .11f)) {
                            val x = ((.004f + .152f * u - .075775f) * scale)
                            val col = (resolution / 2f + if (reversed) -x else x).roundToInt()
                            val c = render.getPixel(col, row)
                            if (Color.red(c) < 150 || Color.blue(c) < 150 || Color.green(c) > 80)
                                missing.add("back=$reversed frame=$framed width=$resolution u=$u")
                        }
                        if (framed && resolution == 640 &&
                            InstrumentationRegistry.getArguments().getString("captureCoverEdge") == "true") {
                            File(context.cacheDir, "cover-edge-$reversed.png").outputStream().use {
                                render.compress(Bitmap.CompressFormat.PNG, 100, it)
                            }
                        }
                    } finally { render.recycle() }
                }
            }
        } finally { gpu.close(); source.recycle(); file.delete() }
        assertTrue("Photo clipped within the cover: $missing", missing.isEmpty())
    }

    @Test
    fun openAndClosingPaperMeetAcrossTheGutter() {
        val skin = CoverTexture.skin(context,
            CoverTexture.Key("", CoverDesign(color = Color.BLUE, border = "None"), 160),
            CoverTexture.Key("", CoverDesign(border = "None"), 160))
        val gpu = BookGpu(context)
        val width = 630
        val height = 420
        val phases = listOf(.64f, .74f, .87f, 1f, .87f, .74f, .64f)
        val violations = mutableListOf<String>()
        try {
            for ((i, phase) in phases.withIndex()) {
                val image = gpu.snapshot(width, height, BookPose(open = phase), skin)
                val scale = minOf(width / (CLOSED_WIDTH + phase * (OPEN_WIDTH - CLOSED_WIDTH)), height / CLOSED_HEIGHT)
                // The fixed right text block begins at model x=.006; walk inwards across the fold.
                val right = width / 2f + (.006f - .075775f * (1 - phase)) * scale
                for (y in listOf(height / 6, height / 2, height * 5 / 6)) {
                    for (x in (right - scale * .012f).roundToInt()..right.roundToInt()) {
                        val c = image.getPixel(x, y)
                        if (Color.alpha(c) != 255 || Color.blue(c) > Color.red(c) + 25) {
                            violations.add("phase=$phase x=$x y=$y")
                            break
                        }
                    }
                }
                if (InstrumentationRegistry.getArguments().getString("captureGutter") == "true") {
                    File(context.cacheDir, "gutter-$i.png").outputStream().use {
                        image.compress(Bitmap.CompressFormat.PNG, 100, it)
                    }
                }
                image.recycle()
            }
        } finally { gpu.close() }
        assertTrue("Exposed binding or background inside the spread: $violations", violations.isEmpty())
    }

    @Test
    fun framedPhotoKeepsItsApertureAndTransformAfterReload() {
        val frame = readCatalog(context).single { it.id == "polaroid" }
        val frames = mapOf(frame.id to frame)
        val image = Bitmap.createBitmap(150, 60, Bitmap.Config.ARGB_8888)
        image.eraseColor(Color.MAGENTA)
        val folder = File(context.filesDir, "attachments").apply { mkdirs() }
        val file = File(folder, uid() + ".photo")
        val photo = CoverLayer(kind = "photo", asset = file.name, ratio = 2.5f, crop = true)
        val holder = CoverLayer(kind = "art", asset = frame.id, ratio = frame.ratio,
            x = .32f, y = .42f, width = .54f, angle = 90f, opacity = .9f)
        try {
            file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val grouped = listOf(holder).placeOnCover(photo, holder.id, frames).single()
            assertEquals(holder.id, grouped.id)
            assertEquals(holder.opacity, grouped.opacity)
            assertTrue(grouped.crop)
            val front = CoverDesign(color = coverColors[6], border = "None", layers = listOf(grouped))
            val restored = CoverDesign.read(front.encode())
            assertEquals(front, restored)
            val texture = CoverTexture.compose(context, CoverTexture.Key("", restored, 320))
            fun pixel(u: Float, v: Float): Int {
                val w = texture.width * grouped.width
                val h = w / grouped.ratio
                // Apply the same 90-degree pivot in physical pixels to a point inside the frame.
                val x = texture.width * grouped.x - (v - .5f) * h
                val y = texture.height * grouped.y + (u - .5f) * w
                return texture.getPixel(x.roundToInt(), y.roundToInt())
            }
            val center = pixel(.5f, .5f)
            assertTrue(Color.red(center) > 190 && Color.blue(center) > 190 && Color.green(center) < 70)
            assertTrue(Color.green(pixel(.5f, .88f)) > 175)
            assertTrue(Color.red(pixel(.01f, .98f)) < 175)
            assertTrue(file.length() > 0)
            val decorations = listOf(grouped, CoverLayer(kind = "art", asset = "flower", x = 1f, y = 0f),
                CoverLayer(kind = "art", asset = "gingham", x = 0f, y = .70f, angle = -24f),
                CoverLayer(kind = "title", asset = "", x = .5f, y = .85f, width = .63f, ratio = 3f))
            val design = restored.copy(material = "checked_cloth", layers = decorations)
            val skin = CoverTexture.skin(context, CoverTexture.Key("Memospine", design, 320),
                CoverTexture.Key("", CoverDesign(layers = listOf(CoverLayer(kind = "art", asset = "leaf"))), 320))
            val gpu = BookGpu(context)
            try {
                val poses = listOf(BookPose(), BookPose(yaw = -42f, pitch = 12f), BookPose(yaw = 180f),
                    BookPose(open = .48f, pitch = 8f), BookPose(open = 1f))
                val initial = gpu.snapshot(320, 360, poses.first(), skin)
                for ((i, pose) in poses.withIndex()) {
                    val frameImage = gpu.snapshot(320, 360, pose, skin)
                    if (i > 0) assertFalse(initial.sameAs(frameImage))
                    if (InstrumentationRegistry.getArguments().getString("captureStudio") == "true")
                        File(context.cacheDir, "framed-pose-$i.png").outputStream().use {
                            frameImage.compress(Bitmap.CompressFormat.PNG, 100, it)
                        }
                    frameImage.recycle()
                }
                assertTrue(initial.sameAs(gpu.snapshot(320, 360, poses.first(), skin)))
                initial.recycle()
            } finally { gpu.close() }
        } finally { image.recycle(); file.delete() }
    }

    @Test
    fun decoratedFacesCannotTintTheBindingOrTheOppositeFace() {
        val materials = readCatalog(context).filter { it.category == "materials" }
        val gpu = BookGpu(context)
        try {
            for (material in materials) for (color in coverColors) {
                val front = CoverDesign(material = material.id, color = color, border = "None")
                fun skin(design: CoverDesign) = CoverTexture.skin(context,
                    CoverTexture.Key("", design, 96), CoverTexture.Key("", CoverDesign(color = Color.BLUE, border = "None"), 96))
                val plain = skin(front)
                assertTrue(plain.front.sameAs(plain.back))
                val edge = listOf(0f, .5f, 1f).flatMap { x -> listOf(0f, .5f, 1f).map { y ->
                    CoverLayer(kind = "art", asset = if (y == .5f) "gingham" else "flower", x=x, y=y, width=.65f, angle=27f)
                } }
                val marked = skin(front.copy(layers=edge))
                assertFalse(plain.front.sameAs(marked.front))
                assertTrue(plain.binding.sameAs(marked.binding))
                for (pose in listOf(BookPose(yaw=90f), BookPose(yaw=180f), BookPose(open=1f))) {
                    val before=gpu.snapshot(104, 124, pose, plain)
                    val after=gpu.snapshot(104, 124, pose, marked)
                    assertTrue("Face leaked at $pose on ${material.id}", before.sameAs(after))
                    before.recycle()
                    after.recycle()
                }
            }
        } finally { gpu.close() }
    }

    @Test
    fun authoredGeometryAndReversibleLeaf() {
        val model = BookModel.load(context)
        val front = model.nodes.single { it.name == "Cover_Front" }
        assertEquals("Paper_Stack_Left", model.nodes[front.children.single()].name)
        assertEquals(
            17,
            model.nodes.single { it.name == "Page_Turn" }.primitives.single().targets.size,
        )
        assertTrue(model.tracks.all { it.times.size == 192 && it.times.last() == 8f })
        val mesh = model.leaf
        val xs = FloatArray((mesh.columns + 1) * (mesh.rows + 1))
        val ys = FloatArray(xs.size)
        fun sample(t: Float, sign: Int): FloatArray {
            mesh.project(t, sign, 100f, 140f, 100f, xs, ys, FloatArray(17))
            return xs.copyOf()
        }
        assertTrue(sample(0f, 1)[mesh.columns] > 193f)
        assertTrue(sample(1f, 1)[mesh.columns] < 5f)
        assertArrayEquals(sample(.25f, 1), sample(.75f, -1), .001f)
        assertTrue(ys.all { it.isFinite() })
    }

    @Test
    fun gpuUsesIndependentUvMappedFrontAndBack() {
        val front = CoverDesign(color = Color.RED, border = "None", ribbon = 0)
        val back = front.copy(color = Color.BLUE)
        fun texture(design: CoverDesign) =
            CoverTexture.compose(context, CoverTexture.Key("", design, 192))
        val original = texture(front)
        assertSame(original, texture(front))
        val marked =
            texture(
                front.copy(
                    layers =
                        listOf(
                            CoverLayer(
                                kind = "art",
                                asset = "clover",
                                x = .3f,
                                y = .3f,
                                width = .4f,
                            )
                        )
                )
            )
        assertFalse(original.sameAs(marked))
        val book = BookGpu(context)
        try {
            val skin = BookSkin(marked, texture(back), original)
            fun render(pose: BookPose) = book.snapshot(192, 252, pose, skin)
            val closed = render(BookPose())
            val reversed = render(BookPose(yaw = 180f))
            val open = render(BookPose(open = 1f))
            val r = closed.getPixel(96, 126)
            val b = reversed.getPixel(96, 126)
            assertTrue(Color.red(r) > Color.blue(r) + 100)
            assertTrue(Color.blue(b) > Color.red(b) + 100)
            assertFalse(closed.sameAs(open))
            assertFalse(closed.sameAs(render(BookPose(open = .45f))))
            assertTrue(closed.sameAs(render(BookPose())))
        } finally {
            book.close()
        }
    }
}
