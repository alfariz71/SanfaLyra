/*
 * Copyright (C) 2026 InterTune
 *
 * SPDX-License-Identifier: GPL-3.0
 */

package com.dd3boh.outertune.ui.screens.recap

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.dd3boh.outertune.R
import com.dd3boh.outertune.utils.coilCoroutine
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.pow
import kotlin.random.Random

/**
 * The Recap's colours: loud papers, an ink and a cream, as the calm shapes design has them
 * (experiments/features/recap/v5-shapes-calm/recap.src.html, C).
 */
internal object RecapInk {
    val Ink = Color(0xFF17131F)
    val Cream = Color(0xFFFFF4E2)
    val White = Color(0xFFFFFCF5)
    val Red = Color(0xFFED5564)
    val Blue = Color(0xFF3346FF)
    val Lemon = Color(0xFFFFE34A)
    val Pink = Color(0xFFFF6AB1)
    val Violet = Color(0xFF7B3DF5)
    val Mint = Color(0xFF3DE2A4)
    val Orange = Color(0xFFFF8B24)
    val Sky = Color(0xFF86CCFF)
    val Lilac = Color(0xFFCFB8FF)
    val Tomato = Color(0xFFFF5436)
    val Plum = Color(0xFF5B1FD1)
    val Sun = Color(0xFFFFD21F)

    /** Shadows are a deep plum, never grey. */
    val Shade = Color(0xFF190823)

    /** Number one's pill, a little lighter than the ink it floats on. */
    val NightPill = Color(0xFF2A2433)
}

/** SanfaLyra's dark Liquid Glass slate mark behind light icons. */
val RecapRed = Color(0xFF1E2330)

/**
 * A slide's colours: its paper, the words on it, the quieter words, an accent and the words on
 * the accent, and the two papers that run just ahead of its sheet as it grows over the last one.
 */
@Immutable
internal class SlidePaper(val paper: Color, val ink: Color, val accent: Color, val onAccent: Color, val rims: List<Color> = emptyList()) {
    /** The quieter words: as soft as the design's where the paper allows, stronger where it does not. */
    val ink2: Color = quieter(ink, paper)

    /** A dark paper: light words, and the light status bar icons with them. */
    val dark: Boolean get() = paper.luminance() < 0.18f
}

/** The countdown's papers, one for each step, from number five on, as the design gives them. */
internal class CountdownColours(val paper: Color, val blob: List<Color>, val star: Color, val bits: Color, val pill: Color)

internal val COUNTDOWN_COLOURS = listOf(
    CountdownColours(Color(0xFF1F1915), listOf(Color(0xFF2F2620), Color(0xFF45382F)), Color(0xFFE6EAF2), Color(0xFFF3F5FA), Color(0xFF333B4D)),
    CountdownColours(Color(0xFF121829), listOf(Color(0xFF1E2842), Color(0xFF2F3E64)), Color(0xFFD6E4FF), Color(0xFFF3F5FA), Color(0xFF2B354C)),
    CountdownColours(Color(0xFF15192B), listOf(Color(0xFF252C48), Color(0xFF394369)), Color(0xFFE0E5F5), Color(0xFFF3F5FA), Color(0xFF2E364D)),
    CountdownColours(Color(0xFF21161C), listOf(Color(0xFF34222C), Color(0xFF4A313F)), Color(0xFFF2DFE8), Color(0xFFF3F5FA), Color(0xFF3D2A35)),
)

/** The start screen's paper: SanfaLyra Liquid Glass obsidian dark. */
internal val START_PAPER = SlidePaper(
    paper = Color(0xFF0E1015),
    ink = Color(0xFFF3F5FA),
    accent = Color(0xFFE4E7EE),
    onAccent = Color(0xFF0D0F14),
    rims = listOf(Color(0xFF1D222F), Color(0xFF282E3E)),
)

/** Each slide's Liquid Glass dark palette: smoked obsidian, slate, cobalt, and subtle silver ink. */
internal fun paperOf(kind: SlideKind, step: Int = 0): SlidePaper {
    val lightInk = Color(0xFFF3F5FA)
    val darkOnAccent = Color(0xFF0D0F14)
    val frostAccent = Color(0xFFE4E7EE)
    val warmAccent = Color(0xFFF2E6D8)
    val iceAccent = Color(0xFFD6E4FF)
    val roseAccent = Color(0xFFF2DFE8)
    val darkRims = listOf(Color(0xFF1D222F), Color(0xFF282E3E))
    return when (kind) {
        SlideKind.SINCE -> SlidePaper(Color(0xFF131620), lightInk, frostAccent, darkOnAccent, darkRims)
        SlideKind.NOTE_READ -> SlidePaper(Color(0xFF15192B), lightInk, iceAccent, darkOnAccent, listOf(Color(0xFF222944), Color(0xFF30395C)))
        SlideKind.MINUTES -> SlidePaper(Color(0xFF181B24), lightInk, frostAccent, darkOnAccent, listOf(Color(0xFF252A38), Color(0xFF33394A)))
        SlideKind.SEASONS -> SlidePaper(Color(0xFF111E24), lightInk, Color(0xFFD4EEF2), darkOnAccent, listOf(Color(0xFF1C303A), Color(0xFF27424F)))
        SlideKind.HOUR -> SlidePaper(Color(0xFF1F1915), lightInk, warmAccent, darkOnAccent, listOf(Color(0xFF322821), Color(0xFF44372D)))
        SlideKind.NIGHT -> SlidePaper(Color(0xFF121829), lightInk, iceAccent, darkOnAccent, listOf(Color(0xFF1D2742), Color(0xFF29375B)))
        SlideKind.STREAK -> SlidePaper(Color(0xFF111E24), lightInk, Color(0xFFD6F2E6), darkOnAccent, listOf(Color(0xFF1B302C), Color(0xFF26423D)))
        SlideKind.WEEK -> SlidePaper(Color(0xFF21161C), lightInk, roseAccent, darkOnAccent, listOf(Color(0xFF33212B), Color(0xFF452E3A)))
        SlideKind.ARTISTS -> SlidePaper(Color(0xFF1B1526), lightInk, Color(0xFFE7DCFA), darkOnAccent, listOf(Color(0xFF2B223D), Color(0xFF3B2F52)))
        SlideKind.ONLY_HERE -> SlidePaper(Color(0xFF11141D), lightInk, frostAccent, darkOnAccent, listOf(Color(0xFF252B3B), Color(0xFF394156)))
        SlideKind.WHERE_FROM -> SlidePaper(Color(0xFF15192B), lightInk, iceAccent, darkOnAccent, listOf(Color(0xFF232945), Color(0xFF323B61)))
        SlideKind.SKIPPED -> SlidePaper(Color(0xFF21161C), lightInk, roseAccent, darkOnAccent, listOf(Color(0xFF34222B), Color(0xFF482F3C)))
        SlideKind.CAME_BACK -> SlidePaper(Color(0xFF181B24), lightInk, frostAccent, darkOnAccent, darkRims)
        SlideKind.COUNTDOWN -> {
            val st = COUNTDOWN_COLOURS[step.coerceIn(0, COUNTDOWN_COLOURS.lastIndex)]
            SlidePaper(st.paper, lightInk, st.star, darkOnAccent, listOf(Color(0xFF23293A), Color(0xFF323A52)))
        }
        SlideKind.NUMBER_ONE -> SlidePaper(Color(0xFF1F1915), lightInk, warmAccent, darkOnAccent, listOf(Color(0xFF312720), Color(0xFF44362C)))
        SlideKind.CARD -> SlidePaper(Color(0xFF181B24), lightInk, frostAccent, darkOnAccent, darkRims)
        SlideKind.NOTE_WRITE -> SlidePaper(Color(0xFF1B1526), lightInk, Color(0xFFE7DCFA), darkOnAccent, listOf(Color(0xFF2B223D), Color(0xFF3B2F52)))
        SlideKind.THANKS -> SlidePaper(Color(0xFF0E1015), lightInk, frostAccent, darkOnAccent, listOf(Color(0xFF1D222F), Color(0xFF30374A)))
    }
}

/**
 * The quieter words of a slide (kickers, artists, notes, ticks): [ink] at 74% over [paper] where
 * that reads at [least] to 1 or better, stronger where it does not. The grain darkens the paper by
 * about 6.5%, which matters for dark words, so both papers are checked.
 */
internal fun quieter(ink: Color, paper: Color, least: Double = 4.7): Color {
    fun channel(c: Float): Double = if (c <= 0.04045f) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    fun lum(r: Double, g: Double, b: Double) = 0.2126 * channel(r.toFloat()) + 0.7152 * channel(g.toFloat()) + 0.0722 * channel(b.toFloat())
    fun ratio(a: Double, b: Double) = (maxOf(a, b) + 0.05) / (minOf(a, b) + 0.05)
    val papers = listOf(1.0, 0.935).map { k -> doubleArrayOf(paper.red * k, paper.green * k, paper.blue * k) }
    var a = 0.74
    while (a < 1.0) {
        val ok = papers.all { p ->
            val mixed = lum(ink.red * a + p[0] * (1 - a), ink.green * a + p[1] * (1 - a), ink.blue * a + p[2] * (1 - a))
            ratio(mixed, lum(p[0], p[1], p[2])) >= least
        }
        if (ok) break
        a += 0.01
    }
    // A colour keeps its alpha in 255 steps: up to the next one, so the rounding never takes it below.
    return ink.copy(alpha = (ceil(minOf(1.0, a) * 255) / 255).toFloat())
}

/** The Recap's type: a heavy condensed face for what is shouted, the phone's own for the rest. */
internal object RecapFaces {
    private val condensed = DeviceFontFamilyName("sans-serif-condensed")

    val Display = FontFamily(
        Font(condensed, FontWeight.Black),
        Font(condensed, FontWeight.Bold),
    )

    /** The same face for the cards drawn on a Canvas: as heavy as the phone has it. */
    fun typeface(weight: Int): Typeface {
        val base = Typeface.create("sans-serif-condensed", Typeface.NORMAL)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) Typeface.create(base, weight, false)
        else Typeface.create(base, if (weight >= 600) Typeface.BOLD else Typeface.NORMAL)
    }
}

/**
 * Paper grain: a fixed tile of fine speckles, the same size whatever it lies on, darkening the
 * paper by about 6.5% as the design's does. Made once, from a fixed seed, so every picture of a
 * slide is the same.
 */
internal object PaperGrain {
    private const val SIDE = 128
    private val tile: Bitmap by lazy {
        val rnd = Random(7)
        val raw = FloatArray(SIDE * SIDE) { rnd.nextFloat() }
        val pixels = IntArray(SIDE * SIDE)
        for (y in 0 until SIDE) for (x in 0 until SIDE) {
            // A little smoothed, round the edges of the tile too, so the repeat does not show.
            var sum = 0f
            for (dy in -1..1) for (dx in -1..1) sum += raw[((y + dy + SIDE) % SIDE) * SIDE + (x + dx + SIDE) % SIDE]
            val v = ((sum / 9f - 0.5f) * 2.6f + 0.5f).coerceIn(0f, 1f)
            val alpha = (255 * 0.13f * (0.15f + 0.7f * v)).toInt()
            pixels[y * SIDE + x] = alpha shl 24
        }
        Bitmap.createBitmap(pixels, SIDE, SIDE, Bitmap.Config.ARGB_8888)
    }

    /** The grain as a brush, each speck about 0.7 dp at [density], or [scale] pixels for a card. */
    fun brush(density: Float, scale: Float = density * 0.7f): ShaderBrush =
        ShaderBrush(shader(scale))

    fun shader(scale: Float): Shader = BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).apply {
        setLocalMatrix(Matrix().apply { setScale(scale, scale) })
    }
}

/**
 * The covers the Recap draws, read once each and kept for as long as it is open: small for the
 * stickers, large for a share card.
 */
class RecapCovers(private val context: Context) {
    suspend fun bitmap(model: Any?, px: Int): Bitmap? {
        if (model == null) return null
        return withContext(coilCoroutine) {
            runCatching {
                context.imageLoader.execute(
                    ImageRequest.Builder(context).data(model).size(px, px).allowHardware(false).build()
                ).image?.toBitmap()
            }.getOrNull()
        }
    }
}

/** SanfaLyra Recap badge: animated 2-layer white + frosted glass mark inside a dark glass ring. */
@Composable
fun RecapMark(size: Dp, modifier: Modifier = Modifier) {
    com.dd3boh.outertune.ui.component.SanfaAnimatedLogo(
        size = size,
        modifier = modifier,
        showBadgeCircle = true,
        badgeColor = Color(0xFF0D0E12),
        badgeBorderAlpha = 0.24f,
    )
}

/** SanfaLyra Recap banner backdrop: dark obsidian Liquid Glass with cool silver-slate blooms. */
@Composable
fun BrandBackdrop(modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) {
        drawRect(Color(0xFF0E1015))
        drawRect(
            Brush.radialGradient(
                listOf(Color(0x38C4C7CE), Color(0x00C4C7CE)),
                center = Offset(size.width * 0.16f, size.height * 0.18f),
                radius = size.maxDimension * 0.62f,
            )
        )
        drawRect(
            Brush.radialGradient(
                listOf(Color(0x3D7A7D85), Color(0x007A7D85)),
                center = Offset(size.width * 0.90f, size.height * 0.86f),
                radius = size.maxDimension * 0.65f,
            )
        )
        drawRect(
            Brush.verticalGradient(
                listOf(Color(0x1EFFFFFF), Color.Transparent),
                startY = 0f,
                endY = size.height * 0.55f,
            )
        )
    }
}
