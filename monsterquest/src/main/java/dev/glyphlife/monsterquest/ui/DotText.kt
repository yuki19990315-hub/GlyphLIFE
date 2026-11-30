package dev.glyphlife.monsterquest.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Dot-matrix display text in the Nothing style.
 * Tiny built-in 5x7 font covering digits and the letters the HUD
 * needs. Unknown characters render as spaces. */
private val GLYPHS: Map<Char, List<String>> = mapOf(
    '0' to listOf(".###.", "#...#", "#..##", "#.#.#", "##..#", "#...#", ".###."),
    '1' to listOf("..#..", ".##..", "..#..", "..#..", "..#..", "..#..", ".###."),
    '2' to listOf(".###.", "#...#", "....#", "...#.", "..#..", ".#...", "#####"),
    '3' to listOf(".###.", "#...#", "....#", "..##.", "....#", "#...#", ".###."),
    '4' to listOf("...#.", "..##.", ".#.#.", "#..#.", "#####", "...#.", "...#."),
    '5' to listOf("#####", "#....", "####.", "....#", "....#", "#...#", ".###."),
    '6' to listOf(".###.", "#....", "####.", "#...#", "#...#", "#...#", ".###."),
    '7' to listOf("#####", "....#", "...#.", "..#..", ".#...", ".#...", ".#..."),
    '8' to listOf(".###.", "#...#", "#...#", ".###.", "#...#", "#...#", ".###."),
    '9' to listOf(".###.", "#...#", "#...#", ".####", "....#", "...#.", ".###."),
    'A' to listOf(".###.", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"),
    'Y' to listOf("#...#", "#...#", ".#.#.", "..#..", "..#..", "..#..", "..#.."),
    'B' to listOf("####.", "#...#", "#...#", "####.", "#...#", "#...#", "####."),
    'F' to listOf("#####", "#....", "#....", "####.", "#....", "#....", "#...."),
    'H' to listOf("#...#", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"),
    'P' to listOf("####.", "#...#", "#...#", "####.", "#....", "#....", "#...."),
    'G' to listOf(".###.", "#...#", "#....", "#.###", "#...#", "#...#", ".###."),
    'L' to listOf("#....", "#....", "#....", "#....", "#....", "#....", "#####"),
    'V' to listOf("#...#", "#...#", "#...#", "#...#", "#...#", ".#.#.", "..#.."),
    'T' to listOf("#####", "..#..", "..#..", "..#..", "..#..", "..#..", "..#.."),
    'O' to listOf(".###.", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."),
    'W' to listOf("#...#", "#...#", "#...#", "#.#.#", "#.#.#", "##.##", "#...#"),
    'N' to listOf("#...#", "##..#", "##..#", "#.#.#", "#..##", "#..##", "#...#"),
    'E' to listOf("#####", "#....", "#....", "####.", "#....", "#....", "#####"),
    'S' to listOf(".####", "#....", "#....", ".###.", "....#", "....#", "####."),
    'x' to listOf(".....", ".....", "#...#", ".#.#.", "..#..", ".#.#.", "#...#"),
    '+' to listOf(".....", "..#..", "..#..", "#####", "..#..", "..#..", "....."),
    '-' to listOf(".....", ".....", ".....", "#####", ".....", ".....", "....."),
    '/' to listOf("....#", "....#", "...#.", "..#..", ".#...", "#....", "#...."),
    '.' to listOf(".....", ".....", ".....", ".....", ".....", ".##..", ".##.."),
    ':' to listOf(".....", ".##..", ".##..", ".....", ".##..", ".##..", "....."),
    ' ' to listOf(".....", ".....", ".....", ".....", ".....", ".....", ".....")
)

@Composable
fun DotText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color(0xFFF5F5F5),
    dot: Dp = 2.4.dp,
    dimColor: Color = Color(0xFF232323)
) {
    val upper = text.uppercase().map { if (it == 'X') 'x' else it }
        .joinToString("")
    val cols = (upper.length * 6 - 1).coerceAtLeast(1)
    Canvas(modifier.width(dot * cols).height(dot * 7)) {
        val unit = size.height / 7f
        upper.forEachIndexed { ci, ch ->
            val glyph = GLYPHS[ch] ?: GLYPHS[' ']
            glyph!!.forEachIndexed { row, line ->
                line.forEachIndexed { col, px ->
                    val cx = (ci * 6 + col) * unit + unit / 2
                    val cy = row * unit + unit / 2
                    drawCircle(
                        if (px == '#') color else dimColor,
                        radius = unit * 0.42f,
                        center = Offset(cx, cy)
                    )
                }
            }
        }
    }
}

/** Segmented block bar (HP etc.) in place of a smooth progress bar. */
@Composable
fun SegmentedBar(
    fraction: Float,
    modifier: Modifier = Modifier,
    segments: Int = 24,
    fill: Color = Color(0xFFD71921),
    empty: Color = Color(0xFF262626),
    height: Dp = 10.dp
) {
    Canvas(modifier.height(height)) {
        val gap = 2f
        val segW = (size.width - gap * (segments - 1)) / segments
        val filled = (fraction.coerceIn(0f, 1f) * segments).toInt()
        for (i in 0 until segments) {
            drawRect(
                if (i < filled) fill else empty,
                topLeft = Offset(i * (segW + gap), 0f),
                size = androidx.compose.ui.geometry.Size(segW, size.height)
            )
        }
    }
}
