package com.wzyplay.store.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class MascotKind(val label: String) {
    CAT("Gatinho"),
    DOG("Cachorrinho"),
    OWL("Corujinha"),
    BOT("Robô"),
    ROCKET("Foguete"),
    GHOST("Fantasminha"),
    BUNNY("Coelhinho"),
    SHIELD("Escudo"),
}

private val MASCOT_GRIDS: Map<MascotKind, List<String>> = mapOf(
    MascotKind.SHIELD to listOf(
        "...pppppp...",
        ".pppppppppp.",
        "pppccccccppp",
        "ppccccccccpp",
        "ppccppppccpp",
        "ppccppcccppp",
        "ppccppppccpp",
        "ppccccccccpp",
        ".ppccccccpp.",
        "..ppccccpp..",
        "...pppppp...",
        ".....pp.....",
    ),
    MascotKind.ROCKET to listOf(
        ".....pp.....",
        "....pppp....",
        "...ppccpp...",
        "...ppccpp...",
        "..pppppppp..",
        "..ppccccpp..",
        ".pppccccppp.",
        "pppppppppppp",
        "pp..pppp..pp",
        "....a..a....",
        "...aa..aa...",
        "....a..a....",
    ),
    MascotKind.BOT to listOf(
        ".....pp.....",
        ".....pp.....",
        "..pppppppp..",
        ".pppppppppp.",
        ".ppccppccpp.",
        ".ppccppccpp.",
        ".pppppppppp.",
        "..ppccccpp..",
        "..pppppppp..",
        "...pp..pp...",
        "..ppp..ppp..",
        "............",
    ),
    MascotKind.CAT to listOf(
        ".a........a.",
        ".aa......aa.",
        ".aaa....aaa.",
        ".aaaaaaaaaa.",
        ".aacaaaaaca.",
        ".aaaaaaaaaa.",
        ".aaaappaaaa.",
        ".aaaaccaaaa.",
        "..aaaaaaaa..",
        "...aaaaaa...",
        "............",
        "............",
    ),
    MascotKind.DOG to listOf(
        ".aa......aa.",
        "aaaa....aaaa",
        "aaaaaaaaaaaa",
        "aaacaaaaca..",
        ".aaaaaaaaaa.",
        ".aaaappaaaa.",
        ".aaaccccaaa.",
        "..aaaaaaaa..",
        "...aaaaaa...",
        "............",
        "............",
        "............",
    ),
    MascotKind.OWL to listOf(
        ".p........p.",
        ".pp......pp.",
        ".pppppppppp.",
        ".ppccppccpp.",
        ".ppcdppcdpp.",
        ".ppccppccpp.",
        ".ppppaaappp.",
        "..pppppppp..",
        "..ppccccpp..",
        "...pppppp...",
        "....a..a....",
        "............",
    ),
    MascotKind.GHOST to listOf(
        "...cccccc...",
        "..cccccccc..",
        ".cccccccccc.",
        ".ccddccddcc.",
        ".ccddccddcc.",
        ".cccccccccc.",
        ".cccccccccc.",
        ".cccccccccc.",
        ".cccccccccc.",
        ".cc.cccc.cc.",
        ".c...cc...c.",
        "............",
    ),
    MascotKind.BUNNY to listOf(
        "..cc....cc..",
        "..cp....pc..",
        "..cp....pc..",
        "..cccccccc..",
        ".cccccccccc.",
        ".ccddccddcc.",
        ".ccccppcccc.",
        ".cccccccccc.",
        "..cccccccc..",
        "...cccccc...",
        "............",
        "............",
    ),
)

@Composable
fun PixelMascot(
    kind: MascotKind,
    size: Dp = 48.dp,
    modifier: Modifier = Modifier,
) {
    val p = LocalWzyPalette.current
    val grid = MASCOT_GRIDS[kind] ?: return
    val rows = grid.size
    val cols = grid.firstOrNull()?.length ?: return

    Canvas(modifier = modifier.size(size)) {
        val cellW = this.size.width / cols
        val cellH = this.size.height / rows
        for (r in 0 until rows) {
            val line = grid[r]
            for (c in 0 until cols) {
                val color = when (line[c]) {
                    'p' -> p.primary
                    'c' -> p.text
                    'a' -> Color(0xFFFFB347)
                    'd' -> Color(0xFF111827)
                    else -> null
                }
                if (color != null) {
                    drawRect(
                        color = color,
                        topLeft = Offset(c * cellW, r * cellH),
                        size = Size(cellW + 0.5f, cellH + 0.5f),
                    )
                }
            }
        }
    }
}
