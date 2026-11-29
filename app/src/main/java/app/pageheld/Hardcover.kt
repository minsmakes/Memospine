package app.pageheld

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import kotlin.math.*

internal object Binding {
    val cloth: Color @Composable get() = LocalNotebookPalette.current.cloth
    val board: Color @Composable get() = sage
    val desk: Color @Composable get() = LocalNotebookPalette.current.desk
    val foil = Color(0xfff4ebcd)
    val ribbon = Color(0xffa78b72)
    val tabs =
        listOf(
            Color(0xffbcc5aa),
            Color(0xffc8b99f),
            Color(0xffabbdb7),
            Color(0xffc9b3a4),
            Color(0xffbdbaaa),
        )
    val hand = FontFamily(Font(R.font.kalam))
    val corner = RoundedCornerShape(5.dp)
    val margin = 28.dp
    val outer = 24.dp
    val rail = 48.dp
    val grip = 14.dp
    val elevation = 9.dp
    const val pageRatio = .76f
    const val coverMillis = 620
    const val turnMillis = 460
}

// A seamless woven tile. Threads vary along the warp and weft as well as between fibres.
private val linen by lazy {
    val random = java.util.Random(73)
    val pixels =
        IntArray(96 * 96) { i ->
            val x = i % 96
            val y = i / 96
            val light = (x % 4 == 0) xor (y % 3 == 0)
            android.graphics.Color.argb(
                random.nextInt(13) + if (light) 16 else 8,
                if (light) 245 else 39,
                if (light) 241 else 47,
                if (light) 219 else 35,
            )
        }
    android.graphics.Paint().apply {
        shader =
            android.graphics.BitmapShader(
                android.graphics.Bitmap.createBitmap(
                    pixels,
                    96,
                    96,
                    android.graphics.Bitmap.Config.ARGB_8888,
                ),
                android.graphics.Shader.TileMode.REPEAT,
                android.graphics.Shader.TileMode.REPEAT,
            )
    }
}

internal fun Modifier.linen(color: Color) =
    background(color).drawBehind {
        drawContext.canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, linen)
    }

@Composable
internal fun Imprint(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(java.util.Locale.getDefault()),
        modifier,
        color = muted,
        fontFamily = FontFamily.SansSerif,
        fontSize = uiSp(11),
        lineHeight = uiSp(17),
        fontWeight = FontWeight.Medium,
        letterSpacing = 1.7.sp,
    )
}

@Composable
internal fun Botanical(modifier: Modifier, color: Color = sage) {
    Canvas(modifier) {
        val unit = size.minDimension / 100f
        withTransform({
            translate((size.width - 100f * unit) / 2, (size.height - 100f * unit) / 2)
            scale(unit, unit, Offset.Zero)
        }) {
            val stem =
                Path().apply {
                    moveTo(50f, 46f)
                    quadraticTo(49f, 73f, 34f, 94f)
                }
            drawPath(stem, color, style = Stroke(3f, cap = StrokeCap.Round))
            val leaf =
                Path().apply {
                    moveTo(50f, 48f)
                    cubicTo(40f, 44f, 25f, 27f, 31f, 16f)
                    cubicTo(36f, 6f, 46f, 8f, 50f, 15f)
                    cubicTo(54f, 5f, 66f, 8f, 69f, 17f)
                    cubicTo(74f, 30f, 59f, 44f, 50f, 48f)
                    close()
                }
            repeat(4) { i ->
                rotate(25f + i * 89f, Offset(50f, 48f)) {
                    drawPath(
                        leaf,
                        Brush.linearGradient(
                            listOf(lerp(color, Color(0xffc5d683), .55f), color),
                            Offset(34f, 10f),
                            Offset(56f, 48f),
                        ),
                    )
                    drawPath(leaf, color, style = Stroke(1f))
                    drawLine(color.copy(alpha = .45f), Offset(50f, 46f), Offset(50f, 18f), .65f)
                }
            }
        }
    }
}

@Composable
internal fun BoardFace(inner: Boolean, letteringScale: Float) {
    BoxWithConstraints(
        Modifier.fillMaxSize()
            .clip(Binding.corner)
            .linen(if (inner) pale else Binding.cloth)
            .drawWithCache {
                val joint =
                    Brush.horizontalGradient(
                        listOf(
                            Color.Black.copy(alpha = .17f),
                            Color.White.copy(alpha = .1f),
                            Color.Black.copy(alpha = .14f),
                            Color.Transparent,
                        ),
                        endX = 20.dp.toPx(),
                    )
                val inset = size.minDimension * .067f
                onDrawBehind {
                    drawRect(joint)
                    if (!inner) {
                        val corner = CornerRadius(3.dp.toPx())
                        for (extra in listOf(0f, 3.dp.toPx())) {
                            val p = inset + extra
                            drawRoundRect(
                                Binding.foil.copy(alpha = if (extra == 0f) .48f else .22f),
                                Offset(p, p),
                                Size(size.width - 2 * p, size.height - 2 * p),
                                corner,
                                style = Stroke(.7.dp.toPx()),
                            )
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val width = maxWidth
        val height = maxHeight
        if (!inner)
            Column(
                Modifier.graphicsLayer { scaleY = letteringScale },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Botanical(Modifier.width(width * .42f).height(height * .18f), Binding.foil)
                Spacer(Modifier.height(12.dp))
                Text(
                    PAGEHELD_WORDMARK,
                    fontFamily = Binding.hand,
                    color = Binding.foil,
                    fontSize = (width.value * .145f).coerceIn(34f, 80f).sp,
                    style =
                        androidx.compose.ui.text.TextStyle(
                            shadow = Shadow(Color.Black.copy(alpha = .34f), Offset(0f, 1.5f), 1f)
                        ),
                )
                Glyph("sprout", tint = Binding.foil, size = 18)
            }
    }
}

@Composable
internal fun Ribbon(modifier: Modifier, color: Color = Binding.ribbon) {
    Canvas(
        modifier.drawWithCache {
            val path =
                Path().apply {
                    moveTo(0f, 0f)
                    lineTo(size.width, 0f)
                    lineTo(size.width, size.height)
                    lineTo(size.width * .5f, size.height - 5.dp.toPx())
                    lineTo(0f, size.height)
                    close()
                }
            onDrawBehind {
                clipPath(path) {
                    drawRect(color)
                    drawContext.canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, linen)
                    for (fraction in listOf(.14f, .86f)) drawLine(
                        Binding.foil.copy(alpha = .55f),
                        Offset(size.width * fraction, 0f),
                        Offset(size.width * fraction, size.height),
                        .6.dp.toPx(),
                    )
                }
            }
        }
    ) {}
}

internal fun Modifier.bindingShading(wide: Boolean) = drawWithCache {
    val x = if (wide) size.width / 2 else 0f
    val reach = minOf(size.width * .065f, 38.dp.toPx())
    val shadow =
        Brush.horizontalGradient(
            0f to Color.Transparent,
            .27f to Color.White.copy(alpha = .14f),
            .47f to ink.copy(alpha = .10f),
            .5f to ink.copy(alpha = .31f),
            .54f to ink.copy(alpha = .14f),
            .8f to Color.White.copy(alpha = .20f),
            1f to Color.Transparent,
            startX = x - reach,
            endX = x + reach,
        )
    onDrawWithContent {
        drawContent()
        drawRect(shadow, Offset(x - reach, 0f), Size(2 * reach, size.height))
    }
}

@Composable
internal fun Stack(modifier: Modifier, design: CoverDesign? = null) {
    val cloth = design?.let { Color(it.color) } ?: Binding.board
    Box(
        modifier
            .shadow(Binding.elevation, Binding.corner)
            .clip(Binding.corner)
            .linen(cloth)
    ) {
        if (design != null) ArtImage(design.material, Modifier.matchParentSize(), cloth)
        Box(Modifier.matchParentSize()
            .padding(start = 3.dp, end = 4.dp, top = 3.dp, bottom = 4.dp)
            .background(edge, Binding.corner)
            .drawWithCache {
                val glint = Color.White.copy(alpha = .66f)
                onDrawBehind {
                    repeat(3) { index ->
                        val inset = ((index + 1) * 1.4f).dp.toPx()
                        drawLine(
                            glint,
                            Offset(1f, size.height - inset),
                            Offset(size.width - inset, size.height - inset),
                            1f,
                        )
                        drawLine(
                            glint,
                            Offset(size.width - inset, inset),
                            Offset(size.width - inset, size.height - inset),
                            1f,
                        )
                    }
                }
            }
        )
    }
}

/** Offset silhouettes expose the curved fore edge of each half of the spread. */
@Composable
internal fun TabletPageEdges(modifier: Modifier) {
    Spacer(modifier.drawWithCache {
        val path = (TabletFoldedTrim.createOutline(size, layoutDirection, this) as Outline.Generic).path
        val step = 3.45.dp.toPx()
        val leaves = listOf(0xffc6ac90, 0xffe8d2bc, 0xffdec5ab, 0xfff3dfc9,
            0xffe7ceb5, 0xfff7e8d5)
        onDrawBehind {
            leaves.forEachIndexed { index, color ->
                val inset = index * step
                withTransform({
                    scale(1f - 2f * inset / size.width, 1f - .55f * inset / size.height,
                        Offset(size.width / 2f, size.height * .30f))
                }) { drawPath(path, Color(color)) }
            }
        }
    })
}

internal val FoldedTrim: Shape = SpreadOutline(5.dp)
internal val TabletFoldedTrim: Shape = SpreadOutline(10.dp)

private class SpreadOutline(private val corner: Dp) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val w = size.width
        val h = size.height
        val x = w / 2
        val rise = with(density) { corner.toPx() }
        val reach = minOf(w * .12f, with(density) { 58.dp.toPx() })
        val path =
            Path().apply {
                moveTo(0f, rise)
                quadraticTo(0f, 0f, rise, 0f)
                lineTo(x - reach, 0f)
                quadraticTo(x - reach * .36f, 0f, x, rise)
                quadraticTo(x + reach * .32f, 0f, x + reach, 0f)
                lineTo(w - rise, 0f)
                quadraticTo(w, 0f, w, rise)
                lineTo(w, h - rise)
                quadraticTo(w, h, w - rise, h)
                lineTo(x + reach, h)
                quadraticTo(x + reach * .26f, h, x, h - rise)
                quadraticTo(x - reach * .3f, h, x - reach, h)
                lineTo(rise, h)
                quadraticTo(0f, h, 0f, h - rise)
                close()
            }
        return Outline.Generic(path)
    }
}
