package app.pageheld

import android.content.Context
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import kotlin.math.roundToInt
import org.json.JSONArray
import org.json.JSONObject

/** Reader for the measured Memospine Blender export. The mesh payload is mapped on demand. */
internal class BookModel private constructor(private val data: ByteBuffer) {
    private val json: JSONObject
    private val binary: Int

    init {
        require(
            data.getInt(0) == 0x46546c67 && data.getInt(4) == 2 && data.getInt(8) == data.limit()
        )
        val length = data.getInt(12)
        require(data.getInt(16) == 0x4e4f534a && data.getInt(24 + length) == 0x004e4942)
        json =
            JSONObject(
                String(
                    ByteArray(length).also {
                        data.position(20)
                        data.get(it)
                    },
                    Charsets.UTF_8,
                )
            )
        binary = length + 28
    }

    private val views = json.getJSONArray("bufferViews")
    private val accessors = json.getJSONArray("accessors")

    private fun slice(offset: Int, length: Int): ByteBuffer =
        data
            .duplicate()
            .apply {
                position(offset)
                limit(offset + length)
            }
            .slice()
            .order(ByteOrder.LITTLE_ENDIAN)

    private fun viewOffset(id: Int) = binary + views.getJSONObject(id).optInt("byteOffset")

    fun accessor(id: Int): ByteBuffer {
        val a = accessors.getJSONObject(id)
        val components =
            when (a.getString("type")) {
                "VEC2" -> 2
                "VEC3" -> 3
                "VEC4" -> 4
                "SCALAR" -> 1
                else -> error("Unsupported book accessor")
            }
        val stride =
            components *
                when (a.getInt("componentType")) {
                    5123 -> 2
                    5125,
                    5126 -> 4
                    else -> error("Unsupported book component")
                }
        val size = stride * a.getInt("count")
        val base =
            if (a.has("bufferView")) {
                val view = a.getInt("bufferView")
                require(views.getJSONObject(view).optInt("byteStride", stride) == stride)
                slice(viewOffset(view) + a.optInt("byteOffset"), size)
            } else null
        val sparse = a.optJSONObject("sparse") ?: return requireNotNull(base)
        val result = ByteBuffer.allocateDirect(size).order(ByteOrder.LITTLE_ENDIAN)
        if (base != null) result.put(base)
        val indices = sparse.getJSONObject("indices")
        val values = sparse.getJSONObject("values")
        val indexStart = viewOffset(indices.getInt("bufferView")) + indices.optInt("byteOffset")
        val valueStart = viewOffset(values.getInt("bufferView")) + values.optInt("byteOffset")
        for (i in 0 until sparse.getInt("count")) {
            val index =
                when (indices.getInt("componentType")) {
                    5121 -> data.get(indexStart + i).toInt() and 255
                    5123 -> data.getShort(indexStart + 2 * i).toInt() and 65535
                    5125 -> data.getInt(indexStart + 4 * i)
                    else -> error("Unsupported sparse index")
                }
            result.position(index * stride)
            result.put(slice(valueStart + i * stride, stride))
        }
        result.position(0)
        return result
    }

    data class Primitive(
        val pos: Int,
        val normal: Int,
        val uv: Int,
        val index: Int,
        val count: Int,
        val indexType: Int,
        val material: Int,
        val targets: List<Pair<Int, Int>>,
    )

    data class Node(
        val name: String,
        val translation: FloatArray,
        val children: IntArray,
        val primitives: List<Primitive>,
    )

    data class Material(val roughness: Float, val sheen: Float, val specular: Float)

    val materials =
        json.getJSONArray("materials").objects().map { mat ->
            val ext = mat.getJSONObject("extensions")
            Material(
                mat.getJSONObject("pbrMetallicRoughness")
                    .optDouble("roughnessFactor", 1.0)
                    .toFloat(),
                ext.getJSONObject("KHR_materials_sheen")
                    .getDouble("sheenRoughnessFactor")
                    .toFloat(),
                ext.getJSONObject("KHR_materials_specular").getDouble("specularFactor").toFloat(),
            )
        }
    val roots =
        json.getJSONArray("scenes").getJSONObject(json.getInt("scene")).getJSONArray("nodes").ints()
    val nodes =
        json.getJSONArray("nodes").objects().map { n ->
            val mesh =
                if (n.has("mesh")) json.getJSONArray("meshes").getJSONObject(n.getInt("mesh"))
                else null
            val primitives =
                mesh?.getJSONArray("primitives")?.objects().orEmpty().map { p ->
                    val attr = p.getJSONObject("attributes")
                    val idx = p.getInt("indices")
                    val index = accessors.getJSONObject(idx)
                    Primitive(
                        attr.getInt("POSITION"),
                        attr.getInt("NORMAL"),
                        attr.getInt("TEXCOORD_0"),
                        idx,
                        index.getInt("count"),
                        index.getInt("componentType"),
                        p.getInt("material"),
                        p.optJSONArray("targets")?.objects().orEmpty().map {
                            it.getInt("POSITION") to it.getInt("NORMAL")
                        },
                    )
                }
            Node(
                n.getString("name"),
                FloatArray(3) { n.optJSONArray("translation")?.getDouble(it)?.toFloat() ?: 0f },
                n.optJSONArray("children")?.ints() ?: intArrayOf(),
                primitives,
            )
        }

    class Track(val node: Int, val path: String, val times: FloatArray, val values: FloatArray) {
        val width = values.size / times.size

        fun sample(seconds: Float, out: FloatArray) {
            val found = times.binarySearch(seconds)
            val lo = if (found >= 0) found else (-found - 2).coerceIn(times.indices)
            val hi = (lo + 1).coerceAtMost(times.lastIndex)
            val t =
                if (lo == hi) 0f
                else ((seconds - times[lo]) / (times[hi] - times[lo])).coerceIn(0f, 1f)
            // Blender may change quaternion sign between two equivalent orientations.
            val sign =
                if (
                    path == "rotation" &&
                        (0..3).sumOf {
                            (values[lo * width + it] * values[hi * width + it]).toDouble()
                        } < 0
                )
                    -1f
                else 1f
            for (i in 0 until width) out[i] =
                (1f - t) * values[lo * width + i] + t * sign * values[hi * width + i]
        }
    }

    private fun floats(id: Int) =
        accessor(id).asFloatBuffer().let { buf -> FloatArray(buf.remaining()).also(buf::get) }

    val tracks =
        json.getJSONArray("animations").objects().flatMap { animation ->
            animation.getJSONArray("channels").objects().map { c ->
                val target = c.getJSONObject("target")
                val s = animation.getJSONArray("samplers").getJSONObject(c.getInt("sampler"))
                require(s.getString("interpolation") == "LINEAR")
                Track(
                    target.getInt("node"),
                    target.getString("path"),
                    floats(s.getInt("input")),
                    floats(s.getInt("output")),
                )
            }
        }

    // Retain a UV-indexed sample of the exported turning sheet for the Compose writing layers.
    // Both sides can draw their existing display lists without reading handwriting back from the
    // GPU.
    val leaf by lazy {
        val node = nodes.indexOfFirst { it.name == "Page_Turn" }
        val p = nodes[node].primitives.single()
        val cols = 16
        val rows = 4
        val uv = accessor(p.uv).asFloatBuffer()
        val indices = IntArray((cols + 1) * (rows + 1))
        for (i in 0 until uv.limit() / 2) {
            val x = uv[2 * i] * cols
            val y = uv[2 * i + 1] * rows
            if (
                kotlin.math.abs(x - x.roundToInt()) < .0001f &&
                    kotlin.math.abs(y - y.roundToInt()) < .0001f
            )
                indices[y.roundToInt() * (cols + 1) + x.roundToInt()] = i
        }
        val samples =
            (listOf(p.pos) + p.targets.map { it.first }).map { id ->
                val v = accessor(id).asFloatBuffer()
                FloatArray(3 * indices.size) { v[3 * indices[it / 3] + it % 3] }
            }
        LeafMesh(cols, rows, samples, tracks.single { it.node == node })
    }

    companion object {
        const val ASSET = "models/memospine_book_v01.glb"
        const val CLOSED = 24f / 24f
        const val OPEN = 88f / 24f
        const val TURN_START = 108f / 24f
        const val TURN_END = 168f / 24f
        @Volatile private var shared: BookModel? = null

        fun load(context: Context): BookModel =
            shared
                ?: synchronized(this) {
                    shared
                        ?: context.assets
                            .openFd(ASSET)
                            .use { fd ->
                                FileInputStream(fd.fileDescriptor).channel.use { channel ->
                                    BookModel(
                                        channel
                                            .map(
                                                FileChannel.MapMode.READ_ONLY,
                                                fd.startOffset,
                                                fd.length,
                                            )
                                            .order(ByteOrder.LITTLE_ENDIAN)
                                    )
                                }
                            }
                            .also { shared = it }
                }
    }
}

internal class LeafMesh(
    val columns: Int,
    val rows: Int,
    private val positions: List<FloatArray>,
    private val track: BookModel.Track,
) {
    fun project(
        progress: Float,
        sign: Int,
        sheet: Float,
        height: Float,
        hinge: Float,
        xs: FloatArray,
        ys: FloatArray,
        weights: FloatArray,
    ) {
        val t = if (sign > 0) progress else 1f - progress
        track.sample(
            BookModel.TURN_START + (BookModel.TURN_END - BookModel.TURN_START) * t,
            weights,
        )
        fun coordinate(i: Int, component: Int): Float {
            val offset = 3 * i + component
            var value = positions[0][offset]
            for (k in 1 until positions.size) {
                val weight = weights[k - 1]
                if (weight != 0f) value += positions[k][offset] * weight
            }
            return value
        }
        for (i in xs.indices) {
            val x = coordinate(i, 0)
            val y = coordinate(i, 1)
            val z = coordinate(i, 2)
            val perspective = .84f / (.84f - (y - .01255f))
            val spineIndex = i / (columns + 1) * (columns + 1)
            val hingeMotion = coordinate(spineIndex, 0)
            val span = positions[0][3 * (spineIndex + columns)] - positions[0][3 * spineIndex]
            xs[i] = hinge + (x - hingeMotion) / span * sheet * perspective
            val vRest = (i / (columns + 1)).toFloat() / rows
            val dz = z - positions[0][3 * i + 2]
            ys[i] = height * (.5f + (vRest - .5f + dz / .2033f) * perspective)
        }
    }
}

private fun JSONArray.objects() = List(length()) { getJSONObject(it) }

private fun JSONArray.ints() = IntArray(length()) { getInt(it) }
