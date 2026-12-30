package app.needle.player.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.needle.player.R
import kotlin.random.Random

/** Quiet greys and sage, one thin line. */
object Calm : Base {
    override val id = "calm"
    override val font by lazy { family(R.font.manrope) }
    override val colors = LookColors(
        background = Color(0xFF101312),
        surface = Color(0xFF1A1F1D),
        text = Color(0xFFEBEFEC),
        dim = Color(0xFF9DA8A3),
        accent = Color(0xFFA3BDAF),
        onAccent = Color(0xFF0E1512),
        second = Color(0xFFC9C4B4),
        third = Color(0xFF8397A3),
    )

    override val corner = 12.dp
    override val visualizer = VisualizerStyle.LINE

    @Composable
    override fun Title(colors: LookColors, modifier: Modifier) =
        Text("Needle", modifier, colors.text, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)

    @Composable
    override fun Backdrop(colors: LookColors, tint: Color?) {
        val back = tintedBackground(colors, tint)
        Canvas(Modifier.fillMaxSize()) { drawRect(Brush.verticalGradient(listOf(back, colors.background))) }
    }

    override fun DrawScope.cover(colors: LookColors, seed: Int) {
        val random = Random(seed)
        val tone = lerp(listOf(colors.accent, colors.second, colors.third)[random.nextInt(3)], colors.background, 0.35f)
        drawRect(Brush.linearGradient(listOf(tone, lerp(tone, colors.background, 0.55f))))
        val middle = Offset(size.width * (0.25f + random.nextFloat() * 0.5f), size.height * (0.25f + random.nextFloat() * 0.5f))
        repeat(6) { drawCircle(colors.text.copy(alpha = 0.16f), size.width * (0.12f + it * 0.13f), middle, style = Stroke(size.width * 0.012f)) }
    }
}
