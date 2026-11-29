package app.pageheld

import android.content.Context
import android.graphics.*
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.util.LruCache
import java.io.File
import kotlin.math.roundToInt

/** Disposable derived pixels. Room and the attachment store remain the editable originals. */
internal object CoverTexture {
    data class Key(val title: String, val design: CoverDesign, val width: Int)

    private val composites =
        object : LruCache<Key, Bitmap>(12 * 1024 * 1024) {
            override fun sizeOf(key: Key, value: Bitmap) = value.allocationByteCount
        }
    private val sources =
        object : LruCache<String, Bitmap>(12 * 1024 * 1024) {
            override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
        }
    private var catalog: Map<String, Artwork>? = null

    @Synchronized
    fun compose(context: Context, key: Key): Bitmap {
        composites.get(key)?.let {
            return it
        }
        val assets = catalog ?: readCatalog(context).associateBy { it.id }.also { catalog = it }
        fun art(id: String, neutral: Boolean = false): Bitmap? {
            val source = assets[id] ?: return null
            val path = (if (neutral) source.neutral else null) ?: source.path
            return sources.get(path)
                ?: context.assets
                    .open("artwork/vol01/$path")
                    .use { BitmapFactory.decodeStream(it) }
                    ?.also { sources.put(path, it) }
        }
        val d = key.design
        val w = key.width.toFloat()
        val h = (w * .210f / .152f).roundToInt().toFloat()
        val bitmap = Bitmap.createBitmap(key.width, h.toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawColor(d.color)
        art(d.material, true)?.let { cloth ->
            val tile = if (d.material == "checked_cloth") .34f else .49f
            val scale = w * tile / cloth.width
            paint.shader =
                BitmapShader(cloth, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR).apply {
                    setLocalMatrix(Matrix().apply { setScale(scale, scale) })
                }
            val c = if (d.material == "linen") .6f else .88f
            val mid =
                when (d.material) {
                    "linen" -> 125
                    "leather" -> 130
                    else -> 127
                }
            paint.colorFilter =
                ColorMatrixColorFilter(
                    floatArrayOf(
                        c,
                        0f,
                        0f,
                        0f,
                        Color.red(d.color) - mid * c,
                        0f,
                        c,
                        0f,
                        0f,
                        Color.green(d.color) - mid * c,
                        0f,
                        0f,
                        c,
                        0f,
                        Color.blue(d.color) - mid * c,
                        0f,
                        0f,
                        0f,
                        1f,
                        0f,
                    )
                )
            canvas.drawRect(0f, 0f, w, h, paint)
            paint.shader = null
            paint.colorFilter = null
        }
        if (d.border != "None") {
            paint.color = 0xffcbb47e.toInt()
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = w * .004f
            val inset = w * .048f
            canvas.drawRoundRect(
                inset,
                inset,
                w - inset,
                h - inset,
                inset * .6f,
                inset * .6f,
                paint,
            )
            if (d.border != "Simple") {
                val inner = inset + w * .011f
                paint.strokeWidth = w * .002f
                canvas.drawRoundRect(
                    inner,
                    inner,
                    w - inner,
                    h - inner,
                    inset * .6f,
                    inset * .6f,
                    paint,
                )
            }
            paint.style = Paint.Style.FILL
            paint.color = Color.WHITE
            if (d.border == "Botanical")
                art("leaf")?.let {
                    canvas.drawBitmap(it, null, RectF(0f, h - w * .30f, w * .24f, h), paint)
                    canvas.save()
                    canvas.rotate(180f, w / 2, h / 2)
                    canvas.drawBitmap(it, null, RectF(0f, h - w * .30f, w * .24f, h), paint)
                    canvas.restore()
                }
        }
        // Existing explicitly chosen elastic bands remain editable. The authored loose bookmark
        // is a separate mesh and is excluded from the physical renderer.
        if (d.ribbon != 0) {
            paint.color = d.ribbon
            canvas.drawRect(.88f * w, 0f, .912f * w, h, paint)
        }
        for (layer in d.layers) {
            val width = w * layer.width
            val height = width / layer.ratio
            paint.color = Color.WHITE
            paint.alpha = (layer.opacity * 255).roundToInt()
            canvas.save()
            canvas.translate(layer.x * w, layer.y * h)
            canvas.rotate(layer.angle)
            canvas.translate(-width / 2, -height / 2)
            canvas.clipRect(0f, 0f, width, height)
            when (layer.kind) {
                "text",
                "title" -> {
                    val face =
                        when (layer.font) {
                            "Sans" -> Typeface.SANS_SERIF
                            "Serif" -> context.resources.getFont(R.font.caslon_regular)
                            "Handwriting" -> context.resources.getFont(R.font.kalam)
                            else ->
                                context
                                    .importedFonts()
                                    .find { it.name == layer.font }
                                    ?.let { Typeface.Builder(it).build() }
                                    ?: context.resources.getFont(R.font.ownglyph_mongmongdays)
                        }
                    val pen =
                        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                            typeface = face
                            color = layer.color
                            alpha = (Color.alpha(color) * layer.opacity).roundToInt()
                            textSize = height * .43f
                        }
                    val words = if (layer.kind == "title") key.title else layer.asset
                    val alignment =
                        when (layer.align) {
                            "Left" -> Layout.Alignment.ALIGN_NORMAL
                            "Right" -> Layout.Alignment.ALIGN_OPPOSITE
                            else -> Layout.Alignment.ALIGN_CENTER
                        }
                    val layout =
                        StaticLayout.Builder.obtain(
                                words,
                                0,
                                words.length,
                                pen,
                                width.roundToInt().coerceAtLeast(1),
                            )
                            .setAlignment(alignment)
                            .setMaxLines(2)
                            .setIncludePad(false)
                            .setEllipsize(TextUtils.TruncateAt.END)
                            .build()
                    canvas.translate(0f, (height - layout.height) / 2)
                    layout.draw(canvas)
                }
                else -> {
                    val image =
                        if (layer.kind == "photo") photo(context, layer.asset, key.width)
                        else art(layer.asset)
                    if (image != null) {
                        val sx = width / image.width
                        val sy = height / image.height
                        val scale = if (layer.crop) maxOf(sx, sy) else minOf(sx, sy)
                        val dx = (width - image.width * scale) / 2
                        val dy = (height - image.height * scale) / 2
                        canvas.drawBitmap(
                            image,
                            null,
                            RectF(dx, dy, width - dx, height - dy),
                            paint,
                        )
                    }
                }
            }
            canvas.restore()
        }
        composites.put(key, bitmap)
        return bitmap
    }

    private fun photo(context: Context, id: String, width: Int): Bitmap? {
        val file = File(context.filesDir, "attachments/$id")
        val key = "$id:$width"
        return sources.get(key)
            ?: if (!file.isFile) null
            else
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        decoder.setTargetSampleSize(
                            (maxOf(info.size.width, info.size.height) / width).coerceAtLeast(1)
                        )
                    }
                    .also { sources.put(key, it) }
    }
}
