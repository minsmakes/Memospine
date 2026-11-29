package app.pageheld

import android.graphics.Color
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

class PhysicalBookTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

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
            val skin = BookSkin(marked, texture(back))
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
