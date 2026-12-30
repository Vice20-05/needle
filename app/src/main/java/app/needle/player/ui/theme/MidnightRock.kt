package app.needle.player.ui.theme

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import app.needle.player.R
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Y2K grunge at night: a cold blue light on one side, a dark street, film dust, a worn stamp and CD cases. */
object MidnightRock : Base {
    override val id = "midnight-rock"
    override val font by lazy { family(R.font.sofia) }
    override val corner = 4.dp
    override val visualizer = VisualizerStyle.FOG
    private val amber = Color(0xFFE0A84E)
    private val red = Color(0xFFB5493C)
    override val colors = LookColors(
        background = Color(0xFF0A0B0D),
        surface = Color(0xFF15181C),
        text = Color(0xFFE9EEF1),
        dim = Color(0xFF9FAAB1),
        accent = Color(0xFF7FB4CC),
        onAccent = Color(0xFF0A0B0D),
        second = amber,
        third = Color(0xFF4F7488),
    )

    /** Film grain: one small tile, repeated. */
    private val grain by lazy {
        val random = Random(35)
        val dots = IntArray(256 * 256) {
            val light = random.nextInt(256)
            android.graphics.Color.argb(random.nextInt(24), light, light, light)
        }
        Bitmap.createBitmap(dots, 256, 256, Bitmap.Config.ARGB_8888).asImageBitmap()
    }

    /** A light far away and out of focus. */
    private fun DrawScope.light(color: Color, at: Offset, radius: Float, strength: Float) = drawCircle(
        Brush.radialGradient(
            0f to color.copy(alpha = strength), 0.55f to color.copy(alpha = strength * 0.75f), 1f to Color.Transparent,
            center = at, radius = radius,
        ),
        radius, at,
    )

    @Composable
    override fun Backdrop(colors: LookColors, tint: Color?) {
        // The strongest spot of the glow is a colour text is known to be readable on.
        val glow = tintedBackground(colors, tint ?: colors.accent)
        Box(Modifier.fillMaxSize().drawBehind { drawRect(colors.background) }) {
            Spacer(
                Modifier.fillMaxSize().drawWithCache {
                    val side = Brush.horizontalGradient(0f to glow, 0.12f to glow.copy(alpha = 0.6f), 0.62f to Color.Transparent)
                    val film = ShaderBrush(ImageShader(grain, TileMode.Repeated, TileMode.Repeated))
                    val random = Random(1999)
                    val scratches = List(7) {
                        val from = Offset(random.nextFloat() * size.width, random.nextFloat() * size.height)
                        from to Offset(from.x + (random.nextFloat() - 0.5f) * size.width * 0.16f, from.y + (0.3f + random.nextFloat()) * size.height * 0.06f)
                    }
                    val dust = List(50) { Offset(random.nextFloat() * size.width, random.nextFloat() * size.height) to random.nextFloat() }
                    onDrawBehind {
                        drawRect(side, alpha = 0.75f)
                        drawRect(film)
                        for ((from, to) in scratches) drawLine(Color.White.copy(alpha = 0.08f), from, to, 1f)
                        for ((at, bright) in dust) drawCircle(Color.White.copy(alpha = 0.05f + bright * 0.14f), (0.4f + bright * 0.5f).dp.toPx(), at)
                    }
                },
            )
        }
    }

    /** A worn CD case: hinge on the left, a slanted reflection and scuffs. */
    override fun DrawScope.coverFrame(seed: Int) {
        val w = size.width
        val h = size.height
        val hinge = w * 0.035f
        drawRect(Color.Black.copy(alpha = 0.42f), Offset.Zero, Size(hinge, h))
        drawLine(Color.White.copy(alpha = 0.30f), Offset(hinge, 0f), Offset(hinge, h), 1.dp.toPx())
        drawLine(Color.White.copy(alpha = 0.10f), Offset(hinge * 0.45f, 0f), Offset(hinge * 0.45f, h), 1.dp.toPx())
        for (y in listOf(0.07f, 0.86f)) drawRect(Color.White.copy(alpha = 0.12f), Offset(0f, h * y), Size(hinge, h * 0.07f))
        val glare = Path().apply { moveTo(w * 0.60f, 0f); lineTo(w * 0.86f, 0f); lineTo(w * 0.42f, h); lineTo(w * 0.16f, h); close() }
        drawPath(glare, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.17f), Color.White.copy(alpha = 0.04f)), Offset(w * 0.8f, 0f), Offset(w * 0.3f, h)))
        val random = Random(seed)
        repeat(16) {
            val from = Offset(w * random.nextFloat(), h * random.nextFloat())
            val angle = random.nextFloat() * 6.283f
            val far = w * (0.02f + random.nextFloat() * random.nextFloat() * 0.16f)
            drawLine(Color.White.copy(alpha = 0.07f + random.nextFloat() * 0.13f), from, Offset(from.x + cos(angle) * far, from.y + sin(angle) * far), 1f)
        }
        drawRect(Color.White.copy(alpha = 0.16f), style = Stroke(1.dp.toPx()))
    }

    @Composable
    override fun Title(colors: LookColors, modifier: Modifier) {
        val context = LocalContext.current
        val density = LocalDensity.current
        val stamp = remember(density) {
            val face = context.resources.getFont(R.font.sofia)
            with(density) { stamp("NEEDLE", face, 142.dp.roundToPx(), 58.dp.roundToPx()) }.asImageBitmap()
        }
        // The stamp's own ink, unless the theme picked its own colours.
        Image(stamp, "Needle", modifier.semantics { heading() }, colorFilter = if (colors === this.colors) null else ColorFilter.tint(colors.text))
    }

    /** Letters stretched to fill an oval, then worn away like an old rubber stamp. */
    private fun stamp(word: String, face: Typeface, width: Int, height: Int): Bitmap {
        val bitmap = createBitmap(width, height)
        val canvas = android.graphics.Canvas(bitmap)
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(226, 232, 235)
            typeface = face
            fontVariationSettings = "'wght' 900"
            textSize = 200f
            letterSpacing = 0.03f
        }
        val line = height * 0.055f
        val cx = width / 2f
        val cy = height / 2f
        ink.style = Paint.Style.STROKE
        ink.strokeWidth = line
        canvas.drawOval(RectF(line, line, width - line, height - line), ink)

        val flat = android.graphics.Path()
        ink.style = Paint.Style.FILL
        ink.getTextPath(word, 0, word.length, 0f, 0f, flat)
        val box = RectF().also { flat.computeBounds(it, true) }
        // Each point moves out to the oval above or below it, so the middle letters stand tallest.
        val halfW = cx - line * 4.2f
        val halfH = cy - line * 3f
        val bent = android.graphics.Path().apply { fillType = flat.fillType }
        val measure = android.graphics.PathMeasure(flat, true)
        val point = FloatArray(2)
        do {
            var at = 0f
            while (at < measure.length) {
                measure.getPosTan(at, point, null)
                val x = (point[0] - box.centerX()) / (box.width() / 2)
                val y = (point[1] - box.centerY()) / (box.height() / 2)
                val px = cx + x * halfW * 0.93f
                val py = cy + y * halfH * sqrt(1f - 0.80f * x * x)
                if (at == 0f) bent.moveTo(px, py) else bent.lineTo(px, py)
                at += 2f
            }
            bent.close()
        } while (measure.nextContour())
        canvas.drawPath(bent, ink)

        val random = Random(7)
        val wear = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }
        repeat(1500) {
            wear.alpha = 90 + random.nextInt(165)
            canvas.drawCircle(random.nextFloat() * width, random.nextFloat() * height, height * (0.003f + random.nextFloat() * random.nextFloat() * 0.018f), wear)
        }
        wear.maskFilter = BlurMaskFilter(height * 0.05f, BlurMaskFilter.Blur.NORMAL)
        repeat(9) {
            wear.alpha = 50 + random.nextInt(70)
            canvas.drawCircle(random.nextFloat() * width, random.nextFloat() * height, height * (0.05f + random.nextFloat() * 0.1f), wear)
        }
        // A little ink outside the lines.
        repeat(70) {
            val angle = random.nextFloat() * 6.283f
            val far = 0.96f + random.nextFloat() * 0.06f
            ink.alpha = 40 + random.nextInt(120)
            canvas.drawCircle(cx + cos(angle) * (cx - line) * far, cy + sin(angle) * (cy - line) * far, height * 0.008f, ink)
        }
        return bitmap
    }

    /** City lights through a dark window, out of focus. */
    override fun DrawScope.cover(colors: LookColors, seed: Int) {
        val random = Random(seed)
        val w = size.width
        drawRect(Brush.verticalGradient(listOf(Color(0xFF0D1116), colors.background)))
        val cold = colors.accent.copy(alpha = 0.30f + random.nextFloat() * 0.25f)
        drawRect(
            if (random.nextBoolean()) Brush.horizontalGradient(0f to cold, 0.4f to Color.Transparent)
            else Brush.horizontalGradient(0.6f to Color.Transparent, 1f to cold),
        )
        repeat(13) { i ->
            val color = when { i < 8 -> amber; i < 11 -> colors.accent; else -> red }
            val at = Offset(w * random.nextFloat(), size.height * (0.30f + random.nextFloat() * 0.5f))
            light(color, at, w * (0.025f + random.nextFloat() * random.nextFloat() * 0.11f), 0.25f + random.nextFloat() * 0.35f)
        }
        // Lit windows, a bit sharper than the rest.
        val x = w * (0.2f + random.nextFloat() * 0.5f)
        val y = size.height * (0.38f + random.nextFloat() * 0.2f)
        repeat(3) { drawRect(amber.copy(alpha = 0.5f), Offset(x + it * w * 0.045f, y), Size(w * 0.03f, w * 0.05f)) }
        repeat(14) { drawCircle(Color.White.copy(alpha = 0.18f), w * 0.003f, Offset(w * random.nextFloat(), size.height * random.nextFloat())) }
    }
}
