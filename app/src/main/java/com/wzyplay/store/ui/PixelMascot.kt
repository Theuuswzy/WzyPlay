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

enum class MascotKind { SHIELD, ROCKET, BOT }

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
                    'a' -> Color(0xFFFFC15E)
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
