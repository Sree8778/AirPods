package dev.podbridge.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import dev.podbridge.ui.theme.LocalPalette

/*
 * Original vector illustrations of AirPods Pro–style earbuds and their charging case, drawn in code
 * (no Apple artwork). Shapes follow the product's proportions: a rounded head with a silicone ear
 * tip, a short flat-ended stem, dark mic grilles; a wide pill-shaped case with lid seam, status
 * light and lanyard loop.
 */

private val Gloss = Color(0xFFFFFFFF)
private val Grille = Color(0xFF2C2C2E)
private val TipLight = Color(0xFFE6E6EA)
private val TipDark = Color(0xFFB9B9C0)
private val Edge = Color(0x22000000)

@Composable
fun BudGlyph(modifier: Modifier = Modifier, left: Boolean = true, dim: Boolean = false, background: Color? = null) {
    val p = LocalPalette.current
    Pods3D(
        modifier.alpha(if (dim) 0.35f else 1f), if (left) Pods3DScene.LEFT_BUD else Pods3DScene.RIGHT_BUD,
    ) { BudVector(modifier, left, dim) }
}

@Composable
private fun BudVector(modifier: Modifier, left: Boolean, dim: Boolean) {
    val p = LocalPalette.current
    Canvas(modifier.alpha(if (dim) 0.35f else 1f)) { drawBud(left, p.budBody, p.budShade, size) }
}

@Composable
fun CaseGlyph(modifier: Modifier = Modifier, dim: Boolean = false, charging: Boolean = false) {
    val p = LocalPalette.current
    Pods3D(
        modifier.alpha(if (dim) 0.35f else 1f), Pods3DScene.CASE, ledAmber = charging,
    ) { CaseVector(modifier, dim, charging) }
}

@Composable
private fun CaseVector(modifier: Modifier, dim: Boolean, charging: Boolean) {
    val p = LocalPalette.current
    Canvas(modifier.alpha(if (dim) 0.35f else 1f)) {
        drawCase(p.budBody, p.budShade, size, led = if (charging) Color(0xFFFFB340) else Color(0xFF34C759))
    }
}

/** Both earbuds in front of the case, rendered in 3D like a product shot. */
@Composable
fun HeroIllustration(modifier: Modifier = Modifier, background: Color? = null) {
    val p = LocalPalette.current
    Pods3D(
        modifier, Pods3DScene.HERO,
    ) { HeroVector(modifier) }
}

@Composable
private fun HeroVector(modifier: Modifier) {
    val p = LocalPalette.current
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        // ambient glow
        drawCircle(
            Brush.radialGradient(listOf(p.accent.copy(alpha = 0.16f), Color.Transparent), center = Offset(w / 2, h * 0.55f), radius = w * 0.45f),
            radius = w * 0.45f, center = Offset(w / 2, h * 0.55f),
        )
        // case (behind)
        val caseH = h * 0.62f
        val caseW = caseH * 1.34f
        val caseTop = h * 0.30f
        shadow(Offset(w / 2, caseTop + caseH * 0.98f), caseW * 0.48f, caseH * 0.10f, if (p.dark) 0.55f else 0.18f)
        translate(w / 2 - caseW / 2, caseTop) { drawCase(p.budBody, p.budShade, Size(caseW, caseH), led = Color(0xFF34C759)) }

        // buds (in front)
        val budH = h * 0.86f
        val budW = budH / 1.6f
        val gap = caseW * 0.40f
        shadow(Offset(w / 2 - gap - budW * 0.08f, h * 0.95f), budW * 0.32f, budH * 0.035f, if (p.dark) 0.5f else 0.16f)
        shadow(Offset(w / 2 + gap + budW * 0.08f, h * 0.95f), budW * 0.32f, budH * 0.035f, if (p.dark) 0.5f else 0.16f)
        translate(w / 2 - gap - budW * 0.62f, h * 0.06f) { drawBud(true, p.budBody, p.budShade, Size(budW, budH)) }
        translate(w / 2 + gap - budW * 0.38f, h * 0.06f) { drawBud(false, p.budBody, p.budShade, Size(budW, budH)) }
    }
}

private fun DrawScope.shadow(center: Offset, rx: Float, ry: Float, alpha: Float) {
    scale(1f, ry / rx, pivot = center) {
        drawCircle(
            Brush.radialGradient(listOf(Color.Black.copy(alpha = alpha), Color.Transparent), center = center, radius = rx),
            radius = rx, center = center,
        )
    }
}

/**
 * One earbud in a box of [area]. The left bud's ear tip faces right (inward); the right bud is mirrored.
 * Internally laid out on a unit grid U wide × 1.6U tall, centred in the box.
 */
fun DrawScope.drawBud(left: Boolean, body: Color, shade: Color, area: Size = size) {
    val u = minOf(area.width, area.height / 1.6f)
    val ox = (area.width - u) / 2
    val oy = (area.height - 1.6f * u) / 2
    fun o(x: Float, y: Float) = Offset(ox + x * u, oy + y * u)
    fun s(x: Float, y: Float) = Size(x * u, y * u)
    val mid = Offset(area.width / 2, area.height / 2)

    scale(if (left) 1f else -1f, 1f, pivot = mid) {
        // ── stem (behind the head), tilted so the bottom swings outward ──
        rotate(10f, pivot = o(0.46f, 0.55f)) {
            val x0 = 0.37f; val wS = 0.19f; val y0 = 0.50f; val len = 1.0f
            drawRoundRect(
                Brush.horizontalGradient(
                    0f to shade, 0.35f to body, 0.6f to Gloss, 1f to shade,
                    startX = ox + x0 * u, endX = ox + (x0 + wS) * u,
                ),
                topLeft = o(x0, y0), size = s(wS, len), cornerRadius = CornerRadius(wS * u / 2),
            )
            // flat force-sensor area
            drawRoundRect(shade.copy(alpha = 0.28f), topLeft = o(x0 + 0.055f, 0.78f), size = s(0.08f, 0.32f), cornerRadius = CornerRadius(0.04f * u))
            // bottom mic grille
            drawRoundRect(Grille, topLeft = o(x0 + 0.05f, y0 + len - 0.07f), size = s(0.09f, 0.035f), cornerRadius = CornerRadius(0.02f * u))
            drawRoundRect(Edge, topLeft = o(x0, y0), size = s(wS, len), cornerRadius = CornerRadius(wS * u / 2), style = Stroke(0.012f * u))
        }

        // ── silicone ear tip (inward side) ──
        rotate(-12f, pivot = o(0.83f, 0.46f)) {
            drawOval(
                Brush.radialGradient(listOf(TipLight, TipDark), center = o(0.80f, 0.40f), radius = 0.24f * u),
                topLeft = o(0.83f - 0.17f, 0.46f - 0.20f), size = s(0.34f, 0.40f),
            )
            drawOval(Grille.copy(alpha = 0.35f), topLeft = o(0.90f - 0.045f, 0.46f - 0.065f), size = s(0.09f, 0.13f))
        }

        // ── head ──
        rotate(-15f, pivot = o(0.52f, 0.42f)) {
            val tl = o(0.53f - 0.35f, 0.43f - 0.29f)
            val sz = s(0.70f, 0.58f)
            drawOval(
                Brush.radialGradient(
                    0f to Gloss, 0.6f to body, 1f to shade,
                    center = o(0.42f, 0.32f), radius = 0.55f * u,
                ),
                topLeft = tl, size = sz,
            )
            drawOval(Edge, topLeft = tl, size = sz, style = Stroke(0.012f * u))
            // specular highlight
            drawOval(Gloss.copy(alpha = 0.8f), topLeft = o(0.33f, 0.24f), size = s(0.20f, 0.09f))
        }
        // top mic grille and skin-detect sensor
        rotate(-35f, pivot = o(0.36f, 0.24f)) {
            drawOval(Grille, topLeft = o(0.36f - 0.06f, 0.24f - 0.025f), size = s(0.12f, 0.05f))
        }
        drawCircle(Grille.copy(alpha = 0.75f), radius = 0.03f * u, center = o(0.64f, 0.60f))
    }
}

/** Closed charging case, front view, in a box of [area]. */
fun DrawScope.drawCase(body: Color, shade: Color, area: Size = size, led: Color = Color(0xFF34C759)) {
    val cw = minOf(area.width, area.height * 1.36f) * 0.96f
    val ch = cw * 0.74f
    val left = (area.width - cw) / 2
    val top = (area.height - ch) / 2
    val r = CornerRadius(ch * 0.40f)

    // shell
    drawRoundRect(
        Brush.verticalGradient(0f to Gloss, 0.35f to body, 1f to shade, startY = top, endY = top + ch),
        topLeft = Offset(left, top), size = Size(cw, ch), cornerRadius = r,
    )
    // side shading for roundness
    drawRoundRect(
        Brush.horizontalGradient(
            0f to shade.copy(alpha = 0.55f), 0.18f to Color.Transparent, 0.82f to Color.Transparent, 1f to shade.copy(alpha = 0.55f),
            startX = left, endX = left + cw,
        ),
        topLeft = Offset(left, top), size = Size(cw, ch), cornerRadius = r,
    )
    // lid seam (dark line + light line under it)
    val seamY = top + ch * 0.31f
    val inset = ch * 0.05f
    drawLine(shade.copy(alpha = 0.95f), Offset(left + inset, seamY), Offset(left + cw - inset, seamY), strokeWidth = maxOf(1f, ch * 0.012f))
    drawLine(Gloss.copy(alpha = 0.9f), Offset(left + inset, seamY + ch * 0.014f), Offset(left + cw - inset, seamY + ch * 0.014f), strokeWidth = maxOf(1f, ch * 0.008f))
    // status light
    drawCircle(led.copy(alpha = 0.35f), radius = ch * 0.045f, center = Offset(left + cw / 2, top + ch * 0.56f))
    drawCircle(led, radius = ch * 0.022f, center = Offset(left + cw / 2, top + ch * 0.56f))
    // lanyard loop on the right side
    drawRoundRect(
        Grille.copy(alpha = 0.55f),
        topLeft = Offset(left + cw - ch * 0.035f, top + ch * 0.44f), size = Size(ch * 0.03f, ch * 0.16f),
        cornerRadius = CornerRadius(ch * 0.015f),
    )
    // outline
    drawRoundRect(Edge, topLeft = Offset(left, top), size = Size(cw, ch), cornerRadius = r, style = Stroke(maxOf(1f, ch * 0.01f)))
}
