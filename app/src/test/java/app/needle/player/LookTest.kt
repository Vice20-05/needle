package app.needle.player

import androidx.compose.ui.graphics.Color
import app.needle.player.ui.theme.ALL
import app.needle.player.ui.theme.contrast
import app.needle.player.ui.theme.inkOn
import app.needle.player.ui.theme.readableOn
import app.needle.player.ui.theme.tintedBackground
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LookTest {
    private val tints = listOf(
        Color.White, Color.Black, Color.Red, Color.Yellow, Color.Blue, Color.Green, Color(0xFF7F7F7F), Color(0xFFE8C9A0),
    )

    @Test fun `text is readable in every theme`() = ALL.forEach { look ->
        val c = look.colors
        for (back in listOf(c.background, c.surface)) for ((name, front) in listOf("text" to c.text, "dim" to c.dim, "accent" to c.accent))
            assertTrue("${look.name} $name ${contrast(front, back)}", contrast(front, back) >= 4.5f)
        assertTrue("${look.name} button", contrast(c.onAccent, c.accent) >= 4.5f)
    }

    @Test fun `text stays readable over any cover colour`() = ALL.forEach { look ->
        for (tint in tints) {
            val back = tintedBackground(look.colors, tint)
            assertTrue("${look.name} $tint", contrast(look.colors.text, back) >= 4.5f)
            assertTrue("${look.name} $tint dim", contrast(look.colors.dim, back) >= 4.5f)
            assertTrue("${look.name} $tint accent", contrast(readableOn(tint, back), back) >= 4.5f)
            assertTrue("${look.name} $tint play button", readableOn(tint, back).let { contrast(inkOn(it, look.colors), it) } >= 4.5f)
        }
    }

    @Test fun `every theme has its own id`() = assertEquals(ALL.size, ALL.map { it.id }.toSet().size)

    @Test fun `fonts have Hungarian and Cyrillic letters`() {
        // The JDK's font reader, reached by name because Android's own classes don't include it.
        val font = Class.forName("java.awt.Font")
        for (name in listOf("sofia", "manrope")) {
            val loaded = font.getMethod("createFont", Int::class.java, File::class.java).invoke(null, 0, File("src/main/res/font/$name.ttf"))
            val missing = font.getMethod("canDisplayUpTo", String::class.java).invoke(loaded, "őűŐŰáéíóöüÁÉдогиЖЯщёЁ") as Int
            assertEquals(name, -1, missing)
        }
    }
}
