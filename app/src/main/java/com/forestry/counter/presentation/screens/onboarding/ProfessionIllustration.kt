package com.forestry.counter.presentation.screens.onboarding

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import com.forestry.counter.domain.journey.ProfessionProfile

/** Dessins locaux de la maquette 02. La carte porte déjà le libellé accessible. */
@Composable
internal fun ProfessionIllustration(profile: ProfessionProfile, dark: Boolean, modifier: Modifier) {
    val image = remember(profile, dark) { ProfessionDrawing(dark).draw(profile) }
    Image(imageVector = image, contentDescription = null, modifier = modifier)
}

private class ProfessionDrawing(private val dark: Boolean) {
    private val vector = ImageVector.Builder("Metier", 108.dp, 64.dp, 108f, 64f)
    private val ink = if (dark) Color(0xFFB8DFC4) else Color(0xFF07482F)
    private val leaf = if (dark) Color(0xFF47775B) else Color(0xFF76B94B)
    private val shade = if (dark) Color(0xFF305440) else Color(0xFF477F36)
    private val glass = if (dark) Color(0xFF233C30) else Color(0xFFE7F3DA)
    private val paper = if (dark) Color(0xFF14231B) else Color(0xFFFFFEF7)
    private val wood = if (dark) Color(0xFF8FBC9D) else Color(0xFFA48936)

    fun draw(profile: ProfessionProfile): ImageVector {
        when (profile) {
            ProfessionProfile.PUBLIC_TECHNICIAN -> forestShield()
            ProfessionProfile.PRIVATE_TECHNICIAN -> oakMap()
            ProfessionProfile.EXPERT -> woodSection()
            ProfessionProfile.LOGGING_CONTRACTOR -> harvester()
            ProfessionProfile.WORKSITE_SUPERVISOR -> hardHat()
            ProfessionProfile.TIMBER_TRADE -> timber()
            ProfessionProfile.OWNER -> property()
            ProfessionProfile.STUDENT -> graduation()
            ProfessionProfile.RESEARCHER_TEACHER -> microscope()
            ProfessionProfile.OTHER -> other()
            else -> error("Profil absent du sélecteur de métier")
        }
        return vector.build()
    }

    private fun path(d: String, fill: Color? = null, line: Color? = ink, width: Float = 2f) {
        vector.addPath(
            pathData = PathParser().parsePathString(d).toNodes(),
            fill = fill?.let { SolidColor(it) },
            stroke = line?.let { SolidColor(it) },
            strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
    }

    private fun circle(x: Int, y: Int, r: Int, fill: Color?, line: Color? = ink, width: Float = 2f) {
        path("M${x - r} $y a$r $r 0 1 0 ${2 * r} 0 a$r $r 0 1 0 ${-2 * r} 0 Z", fill, line, width)
    }

    private fun touches(shape: String, tint: Color, rays: String, accent: Color) {
        path(shape, if (dark) Color(0xFF23382E) else tint, null)
        path(rays, line = if (dark) Color(0xFF68927A) else accent, width = 1.8f)
    }

    private fun forestShield() {
        touches("M10 44 C11 28 36 29 55 15 C84 -7 102 11 98 30 C94 48 53 53 33 58 Q9 62 10 44Z",
            Color(0xFFCDDEF3), "M8 20 L16 22 M12 13 L19 18 M19 8 L24 15", Color(0xFF78AFE4))
        path("M36 47 V57 H39 V47 M57 46 V57 H60 V46", wood)
        path("M38 10 L29 24 H32 L25 37 H29 L22 49 H53 L46 37 H50 L43 24 H46Z", shade)
        path("M59 4 L50 20 H54 L46 33 H50 L42 47 H76 L68 33 H72 L64 20 H68Z", leaf)
        path("M38 16 L34 23 M59 10 L55 18", line = glass.copy(alpha = .55f), width = 1.4f)
        val shield = "M59 30 Q68 30 74 27 Q80 30 88 30 V44 Q88 53 74 59 Q59 53 59 44Z"
        path(shield, paper, paper, 4.5f)
        path(shield, paper)
        path("M74 32 L69 39 H71 L68 44 H70 L66 49 H73 V53 H75 V49 H82 L78 44 H80 L77 39 H79Z", ink, null)
    }

    private fun oakMap() {
        touches("M6 39 C10 24 30 31 39 19 C57 -3 94 18 90 36 C87 51 58 51 43 50 C27 50 4 57 6 39Z",
            Color(0xFFE3F0CF), "M89 13 L94 5 M94 17 L101 11", Color(0xFF82BE51))
        path("M22 47 C15 39 18 34 21 37 C15 23 19 19 24 26 C30 33 22 12 30 12 C35 12 36 24 38 14 C40 0 52 4 49 14 Q48 17 51 16 C60 14 60 23 50 25 Q42 28 49 29 C56 30 50 37 40 37 C30 37 47 41 39 44 Q30 47 22 47Z", leaf)
        path("M18 53 L44 20 M33 32 L32 24 M29 38 L37 37", width = 1.7f)
        path("M50 55 L61 25 L95 28 Q98 29 97 32 L92 59Z", paper)
        path("M51 54 L62 26 L81 28 L74 56Z", glass, null)
        path("M55 45 L59 45 M61 46 L65 46 M67 46 L70 47 M72 47 L75 47 M81 28 L74 57 M81 36 L86 37 M89 37 L95 38", width = 1.5f)
        path("M61 34 L64 35 M68 35 L69 35 M67 39 L66 42 M74 36 L75 36", line = leaf, width = 1.6f)
    }

    private fun woodSection() {
        touches("M8 41 C13 24 40 37 61 24 C84 10 112 27 88 42 C72 51 1 65 8 41Z",
            Color(0xFFFFEBC9), "M5 19 L14 20 M9 10 L17 15 M17 4 L22 11", Color(0xFFF7B845))
        path("M24 13 Q36 1 50 6 L57 8 L66 15 L70 22 L71 32 Q68 49 51 52 L43 53 L34 51 L26 46 L25 43 L21 39 Q15 25 24 13Z", shade)
        path("M21 27 C23 4 62 1 68 25 C74 55 21 61 21 27Z", paper, wood, 1.5f)
        circle(45, 28, 18, null, wood, 1.4f)
        circle(45, 28, 13, null, shade, 1.4f)
        circle(45, 28, 9, null, wood, 1.6f)
        circle(45, 28, 5, null, wood, 1.3f)
        path("M76 48 L88 59", line = ink, width = 5f)
        circle(68, 42, 13, paper.copy(alpha = .92f), paper, 6f)
        circle(68, 42, 13, null, ink, 4f)
        path("M61 40 Q62 35 67 35", line = wood.copy(alpha = .5f), width = 1.6f)
    }

    private fun harvester() {
        touches("M2 32 Q21 3 47 20 C61 30 84 19 82 43 C80 65 56 56 40 51 C25 46 -6 56 2 32Z",
            Color(0xFFF7D6C7), "M96 26 L103 20 M99 30 L107 27", Color(0xFFE18B60))
        path("M46 28 L72 4 L86 26 L82 29 L71 12 L50 34Z", shade)
        path("M70 10 Q68 4 74 4 L87 24 Q88 28 82 28Z", leaf)
        circle(72, 8, 1, paper, null)
        circle(84, 26, 1, paper, null)
        path("M85 27 V33 M84 30 C70 29 65 45 74 52 Q70 38 84 36 Q98 38 94 52 C104 43 98 30 84 30Z", shade)
        circle(84, 33, 4, leaf)
        path("M12 47 V37 H25 V26 H42 L50 41 V49 H12Z", leaf)
        path("M28 29 H32 V37 H28Z M34 29 H41 L46 40 H34Z", glass, ink, 1.5f)
        path("M13 44 H48 V49 H13Z", shade, null)
        for (x in listOf(16, 29, 45)) {
            circle(x, 52, 7, ink, paper, 1.3f)
            circle(x, 52, 3, paper, wood, 1.2f)
        }
    }

    private fun hardHat() {
        touches("M28 40 C43 23 47 3 76 10 C91 15 101 34 93 46 C83 62 64 53 46 58 Q15 60 28 40Z",
            Color(0xFFEDF4D7), "M8 43 L16 45 M11 36 L18 40 M17 31 L22 36", Color(0xFF96C65F))
        path("M31 22 Q32 9 44 6 V18 H47 V4 H55 V18 H58 V6 Q69 9 70 22Z", leaf)
        path("M32 21 Q33 12 43 7 V17 Q39 17 38 21Z M48 5 H51 V19 H48Z", shade, null)
        path("M29 24 H73 Q76 24 75 29 H27 Q26 24 29 24Z", shade)
        path("M57 35 H78 Q81 35 81 38 V59 Q81 62 78 62 H57 Q54 62 54 59 V38 Q54 35 57 35Z", paper)
        path("M62 33 H65 A3 3 0 0 1 71 33 H73 V37 H62Z", shade)
        circle(68, 33, 1, paper, null)
        path("M59 45 L61 47 L66 42 M59 54 L61 56 L66 51", line = leaf)
        path("M70 45 H76 M70 54 H76", width = 1.8f)
    }

    private fun timber() {
        touches("M5 37 C8 16 34 12 53 24 C78 37 95 26 97 48 C98 63 68 58 56 54 Q2 59 5 37Z",
            Color(0xFFD8F0EC), "M91 22 L95 15 M96 25 L102 20 M99 29 L106 27", Color(0xFF7BCACC))
        fun log(x: Int, y: Int, fill: Color) {
            path("M$x ${y - 9} l35 -4 q8 0 8 9 q0 8 -8 9 l-35 4Z", fill)
            path("M${x + 7} ${y + 5} l31 -4", line = ink.copy(alpha = .3f), width = 4f)
            circle(x, y, 9, paper, ink, 2.4f)
            circle(x, y, 4, null, wood, 1.5f)
        }
        log(24, 45, leaf)
        log(43, 45, shade)
        log(34, 27, shade)
        val tag = "M79 27 L92 32 L101 52 L82 60 L73 39Z"
        path(tag, paper, paper, 5f)
        path(tag, paper)
        path("M80 31 L76 39 L84 56 L97 51", line = wood, width = 1.2f)
        circle(82, 35, 2, ink, null)
        path("M82 35 Q76 22 73 28", line = wood, width = 1.5f)
    }

    private fun property() {
        touches("M14 30 C19 7 41 3 57 15 C68 23 91 10 103 23 C115 42 79 48 61 47 C39 45 11 53 14 30Z",
            Color(0xFFEBDDE7), "M3 43 H11 M5 35 L13 38 M11 28 L17 34", Color(0xFFAC79A1))
        path("M22 49 l4 -4 M30 41 l4 -4 M64 29 l5 1 M73 31 l5 1 M82 33 l5 1 M91 35 l5 1 l-4 4 M89 43 l-4 4 M82 50 l-4 4 M75 57 l-4 3 l-5 -1 M61 58 l-5 -1 M51 56 l-5 -1 M41 54 l-5 -1 M31 52 l-5 -1 M23 50 l-2 0")
        path("M58 10 H63 V25 H58Z M29 27 L47 10 L65 27 V42 H29Z", shade)
        path("M25 29 L47 7 L69 29 L65 29 L47 13 L29 29Z", leaf)
        path("M41 27 H46 V32 H41Z M48 27 H53 V32 H48Z M41 34 H46 V39 H41Z M48 34 H53 V39 H48Z", paper, null)
    }

    private fun graduation() {
        touches("M2 29 C5 12 33 -1 57 11 C73 17 104 22 100 44 C96 59 75 57 55 50 C30 41 0 57 2 29Z",
            Color(0xFFDFEFF5), "M94 14 L99 6 M98 18 L105 11 M101 22 L107 20", Color(0xFF8AC9EE))
        path("M35 32 V45 Q54 56 73 45 V32Z", shade)
        path("M21 21 L54 6 L87 21 L54 37Z", leaf, paper, 4f)
        path("M21 21 L54 6 L87 21 L54 37Z", shade)
        path("M25 21 L54 8 L81 21 L54 32Z", leaf.copy(alpha = .45f), null)
        path("M68 20 L81 24 V43")
        path("M77 52 L78 45 Q81 39 84 45 L85 52 Q81 55 77 52Z", wood)
    }

    private fun microscope() {
        touches("M12 45 C19 30 40 33 53 26 C78 8 101 25 94 45 C90 61 66 58 44 60 Q5 62 12 45Z",
            Color(0xFFFCE4D7), "M10 27 L18 29 M14 19 L21 24 M22 14 L27 21", Color(0xFFF89353))
        path("M58 16 C81 19 74 48 56 48 Q46 48 41 41", line = ink, width = 5f)
        path("M42 25 L56 6 L64 11 L50 30Z M39 30 L41 27 L49 32 L47 35Z M59 5 L61 2 L67 6 L65 9Z", leaf)
        path("M46 26 L57 11", line = shade, width = 3f)
        path("M33 40 H51", line = ink, width = 4f)
        path("M34 59 V56 Q34 53 37 53 H71 Q74 53 74 56 V59Z", shade)
    }

    private fun other() {
        touches("M11 33 C21 11 53 0 77 16 C97 31 89 58 67 59 C52 61 48 52 29 52 Q5 52 11 33Z",
            Color(0xFFECE5F0), "M89 18 L94 11 M94 22 L101 16 M97 26 L105 24", Color(0xFFAE82B4))
        listOf(36, 54, 72).forEach { circle(it, 33, 5, ink, null) }
    }
}
