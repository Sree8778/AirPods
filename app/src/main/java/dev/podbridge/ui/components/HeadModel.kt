package dev.podbridge.ui.components

import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint as AndroidPaint
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import dev.podbridge.ui.theme.LocalPalette
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A sculpted 3D head and shoulders that turns and nods with the wearer's real head, with an AirPod in each ear.
 * The head is a smooth-shaded mesh (brow, eye sockets, nose, lips and chin are shaped into the surface, not
 * painted on), lit softly from the upper left and drawn in perspective. A ring around the neck shows which way
 * the head is turned, and an arc beside it shows the nod.
 *
 * @param highlight tints the ring and arc, e.g. green after a nod and red after a shake; null for the accent colour.
 */
@Composable
fun HeadModel(pitch: Float, yaw: Float, modifier: Modifier = Modifier, highlight: Color? = null) {
    val p = LocalPalette.current
    val rx by animateFloatAsState(pitch.coerceIn(-35f, 35f), spring(stiffness = Spring.StiffnessMediumLow), label = "pitch")
    val ry by animateFloatAsState(yaw.coerceIn(-50f, 50f), spring(stiffness = Spring.StiffnessMediumLow), label = "yaw")
    val ring by animateColorAsState(highlight ?: p.accent, label = "ring")
    val dark = p.background.luminance() < 0.5f
    val skinDark = if (dark) Color(0xFF23262C) else Color(0xFF9DA2AB)
    val skinLight = if (dark) Color(0xFF9AA0AA) else Color(0xFFF4F5F7)
    val mesh = remember { HeadMesh() }

    Canvas(modifier) {
        val r = min(size.width / 3.7f, size.height / 3.3f)
        val c = Offset(size.width / 2, size.height * 0.40f)
        // positive pitch tips the top of the head towards the viewer (looking down)
        val view = View(-rx.toRad(), ry.toRad(), c, r)
        val shade = { light: Float -> lerp(skinDark, skinLight, light.coerceIn(0f, 1f)) }

        drawShoulders(c, r, shade)
        drawYawRing(c, r, ry, ring, p.separator, front = false)
        val ears = listOf(-1f, 1f).map { side -> side to view.turn(V3(side, 0f, 0f)).z }
        ears.filter { it.second < 0 }.forEach { drawEar(view, it.first, shade, p.budBody, p.budShade) }
        drawIntoCanvas { mesh.draw(it.nativeCanvas, view, skinDark.toArgb(), skinLight.toArgb()) }
        ears.filter { it.second >= 0 }.forEach { drawEar(view, it.first, shade, p.budBody, p.budShade) }
        drawYawRing(c, r, ry, ring, p.separator, front = true)
        drawPitchArc(c, r, rx, ring, p.separator)
    }
}

private fun Float.toRad() = this * PI.toFloat() / 180f

private data class V3(val x: Float, val y: Float, val z: Float) {
    operator fun minus(o: V3) = V3(x - o.x, y - o.y, z - o.z)
    fun cross(o: V3) = V3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
    fun dot(o: V3) = x * o.x + y * o.y + z * o.z
    fun norm(): V3 { val l = sqrt(dot(this)).coerceAtLeast(1e-6f); return V3(x / l, y / l, z / l) }
}

private val LIGHT = V3(-0.35f, 0.45f, 0.82f).norm()
private const val PIVOT = 0.55f   // the neck pivot sits this far below the head's centre
private const val EYE = 4.5f      // camera distance, in head radii

/** Head space (x right, y up, z towards the viewer, head radius 1) to screen: nod about the neck, then turn. */
private class View(pitch: Float, yaw: Float, val c: Offset, val r: Float) {
    private val cp = cos(pitch); private val sp = sin(pitch)
    private val cy = cos(yaw); private val sy = sin(yaw)
    /** Rotates a direction (no pivot). */
    fun turn(v: V3): V3 {
        val y1 = v.y * cp + v.z * sp; val z1 = -v.y * sp + v.z * cp
        return V3(v.x * cy + z1 * sy, y1, -v.x * sy + z1 * cy)
    }
    /** Moves a point. */
    fun place(v: V3): V3 = turn(V3(v.x, v.y + PIVOT, v.z)).let { V3(it.x, it.y - PIVOT, it.z) }
    fun scale(z: Float) = EYE / (EYE - z)
    fun project(v: V3): Offset { val s = scale(v.z); return Offset(c.x + v.x * s * r, c.y - v.y * s * r) }
}

private const val A = 0.80f; private const val B = 1.0f; private const val C = 0.90f

private fun smooth(t: Float) = t.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
/** 0 above the cheekbones, 1 at the chin. */
private fun jaw(y: Float) = smooth((-0.2f - y) / 0.35f)
/** Narrower jaw and chin. */
private fun taper(y: Float) = if (y >= -0.1f) 1f else 1f - 0.32f * ((-y - 0.1f) / 0.9f).let { it * sqrt(it) }
private fun g(u: Float) = exp(-u * u)

/** Facial relief added to the front of the head. */
private fun sculpt(x: Float, y: Float): Float {
    val ax = abs(x)
    val nose = 0.15f * g(x / 0.07f) * ((0.16f - y) / 0.30f).coerceIn(0f, 1f) * g((y + 0.12f) / 0.14f) +
        0.05f * g(x / 0.06f) * g((y - 0.05f) / 0.12f)
    val brow = 0.05f * g((y - 0.27f) / 0.07f) * g(x / 0.42f)
    val eyes = -0.045f * g((ax - 0.29f) / 0.12f) * g((y - 0.13f) / 0.08f)
    val cheek = 0.03f * g((ax - 0.36f) / 0.12f) * g((y + 0.08f) / 0.12f)
    val lips = 0.035f * g(x / 0.16f) * g((y + 0.44f) / 0.06f) - 0.02f * g(x / 0.2f) * g((y + 0.52f) / 0.03f)
    val chin = 0.05f * g(x / 0.18f) * g((y + 0.76f) / 0.1f)
    return nose + brow + eyes + cheek + lips + chin
}

/** A latitude-longitude head mesh with smooth vertex normals, drawn as Gouraud-shaded triangles in one call. */
private class HeadMesh {
    private val lat = 46; private val lon = 64
    private val n = (lat + 1) * lon
    private val pos = Array(n) { V3(0f, 0f, 0f) }
    private val nrm = Array(n) { V3(0f, 0f, 0f) }
    private val tris: IntArray   // 3 vertex indices per triangle

    init {
        for (i in 0..lat) {
            val th = -PI / 2 * 0.86 + PI * 0.93 * i / lat   // open at the neck
            for (j in 0 until lon) {
                val ph = 2 * PI * j / lon
                val y = (B * sin(th)).toFloat()
                val front = max(0f, cos(ph).toFloat())
                val x = (A * taper(y) * sin(ph) * cos(th)).toFloat()
                val z = (C * (1 - 0.07f * jaw(y) * front) * cos(ph) * cos(th)).toFloat()
                pos[i * lon + j] = V3(x, y, z + sculpt(x, y) * front * front)
            }
        }
        for (i in 0..lat) for (j in 0 until lon) {
            val l = pos[i * lon + (j + lon - 1) % lon]; val rgt = pos[i * lon + (j + 1) % lon]
            val dn = pos[max(i - 1, 0) * lon + j]; val up = pos[min(i + 1, lat) * lon + j]
            var nn = (rgt - l).cross(up - dn).norm()
            val p = pos[i * lon + j]
            if (nn.dot(V3(p.x, p.y + 0.1f, p.z)) < 0) nn = V3(-nn.x, -nn.y, -nn.z)
            nrm[i * lon + j] = nn
        }
        val t = ArrayList<Int>(lat * lon * 6)
        for (i in 0 until lat) for (j in 0 until lon) {
            val a = i * lon + j; val b = i * lon + (j + 1) % lon; val c = (i + 1) * lon + (j + 1) % lon; val d = (i + 1) * lon + j
            t += listOf(a, b, c, a, c, d)
        }
        tris = t.toIntArray()
    }

    private val verts = FloatArray(n * 2)
    private val colors = IntArray(n)
    private val depth = FloatArray(n)
    private val triCount = tris.size / 3
    private val order = Array(triCount) { it }
    private val triZ = FloatArray(triCount)
    private val indices = ShortArray(tris.size)
    private val paint = AndroidPaint()

    fun draw(canvas: AndroidCanvas, v: View, dark: Int, light: Int) {
        for (k in 0 until n) {
            val p = v.place(pos[k]); val o = v.project(p)
            verts[2 * k] = o.x; verts[2 * k + 1] = o.y; depth[k] = p.z
            val nn = v.turn(nrm[k])
            val lit = 0.18f + 0.82f * max(0f, nn.dot(LIGHT)) + 0.12f * (1f - nn.z.coerceIn(0f, 1f))
            colors[k] = mix(dark, light, lit)
        }
        // keep triangles that face the camera, then paint far to near so the nose covers the cheek when turned
        var m = 0
        for (t in 0 until triCount) {
            val a = tris[3 * t]; val b = tris[3 * t + 1]; val c = tris[3 * t + 2]
            val cross = (verts[2 * b] - verts[2 * a]) * (verts[2 * c + 1] - verts[2 * a + 1]) -
                (verts[2 * b + 1] - verts[2 * a + 1]) * (verts[2 * c] - verts[2 * a])
            if (cross >= 0f) continue   // screen-space winding: back-facing or edge-on
            order[m++] = t
            triZ[t] = depth[a] + depth[b] + depth[c]
        }
        java.util.Arrays.sort(order, 0, m) { x, y -> triZ[x].compareTo(triZ[y]) }
        for (k in 0 until m) {
            val t = order[k]
            indices[3 * k] = tris[3 * t].toShort(); indices[3 * k + 1] = tris[3 * t + 1].toShort(); indices[3 * k + 2] = tris[3 * t + 2].toShort()
        }
        canvas.drawVertices(AndroidCanvas.VertexMode.TRIANGLES, verts.size, verts, 0, null, 0, colors, 0, indices, 0, 3 * m, paint)
    }

    private fun mix(a: Int, b: Int, t: Float): Int {
        val u = t.coerceIn(0f, 1f)
        fun ch(s: Int) = (((a shr s) and 0xFF) + (((b shr s) and 0xFF) - ((a shr s) and 0xFF)) * u).toInt()
        return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }
}

/** Ear with an AirPod: the bud sits in the ear and the stem points down and slightly forward. */
private fun DrawScope.drawEar(v: View, side: Float, shade: (Float) -> Color, bud: Color, budShade: Color) {
    val ex = side * (A + 0.01f)
    val ear = Path()
    for (k in 0..20) {
        val t = 2 * PI.toFloat() * k / 20
        val pt = v.project(v.place(V3(ex + side * 0.09f * (1 + cos(t)) * 0.5f, 0.03f + 0.22f * sin(t), -0.08f + 0.11f * cos(t))))
        if (k == 0) ear.moveTo(pt.x, pt.y) else ear.lineTo(pt.x, pt.y)
    }
    ear.close()
    val out = v.turn(V3(side, 0f, 0f))
    drawPath(ear, shade(0.25f + 0.6f * max(0f, out.dot(LIGHT))))

    val budC = v.place(V3(side * (A + 0.05f), -0.02f, 0.04f))
    val stemEnd = v.place(V3(side * (A + 0.04f), -0.34f, 0.12f))
    val k = v.scale(budC.z)
    val pc = v.project(budC); val pe = v.project(stemEnd)
    drawLine(budShade, pc, pe, strokeWidth = v.r * 0.065f * k, cap = StrokeCap.Round)
    drawLine(bud, pc, pe, strokeWidth = v.r * 0.048f * k, cap = StrokeCap.Round)
    drawCircle(
        Brush.radialGradient(listOf(bud, budShade), center = pc + Offset(-v.r * 0.015f, -v.r * 0.015f), radius = v.r * 0.09f * k),
        v.r * 0.065f * k, pc,
    )
}

/** Neck and shoulders stay still while the head moves. */
private fun DrawScope.drawShoulders(c: Offset, r: Float, shade: (Float) -> Color) {
    val neckTop = c.y + r * 0.55f; val neckBottom = c.y + r * 1.25f
    drawRect(
        Brush.horizontalGradient(listOf(shade(0.15f), shade(0.45f), shade(0.2f)), c.x - r * 0.36f, c.x + r * 0.36f),
        Offset(c.x - r * 0.36f, neckTop), Size(r * 0.72f, neckBottom - neckTop),
    )
    val sh = Path().apply {
        moveTo(c.x - r * 0.36f, neckBottom - r * 0.1f)
        cubicTo(c.x - r * 0.9f, neckBottom, c.x - r * 1.35f, neckBottom + r * 0.15f, c.x - r * 1.45f, size.height)
        lineTo(c.x + r * 1.45f, size.height)
        cubicTo(c.x + r * 1.35f, neckBottom + r * 0.15f, c.x + r * 0.9f, neckBottom, c.x + r * 0.36f, neckBottom - r * 0.1f)
        close()
    }
    drawPath(sh, Brush.verticalGradient(listOf(shade(0.4f), shade(0.12f)), neckBottom - r * 0.1f, size.height))
}

/** A ring around the neck; the dot shows which way the head is turned. Drawn in two halves around the head. */
private fun DrawScope.drawYawRing(c: Offset, r: Float, yawDeg: Float, color: Color, track: Color, front: Boolean) {
    val cy = c.y + r * 0.95f; val w = r * 1.35f; val h = r * 0.24f
    val rect = Rect(c.x - w, cy - h, c.x + w, cy + h)
    drawArc(track, if (front) 0f else 180f, 180f, false, rect.topLeft, rect.size, style = Stroke(r * 0.025f))
    if (!front) return
    val a = (90f - yawDeg * 1.4f).toRad()   // 90° is the front of the ring; turning right moves the dot right
    drawArc(color, 90f, -yawDeg * 1.4f, false, rect.topLeft, rect.size, style = Stroke(r * 0.04f, cap = StrokeCap.Round))
    drawCircle(color, r * 0.06f, Offset(c.x + w * cos(a), cy + h * sin(a)))
}

/** An arc beside the head; the dot follows the chin as the head nods. */
private fun DrawScope.drawPitchArc(c: Offset, r: Float, pitchDeg: Float, color: Color, track: Color) {
    val rad = r * 1.55f
    val rect = Rect(c.x - rad, c.y - rad, c.x + rad, c.y + rad)
    drawArc(track, -35f, 70f, false, rect.topLeft, rect.size, style = Stroke(r * 0.025f, cap = StrokeCap.Round))
    val ang = pitchDeg.coerceIn(-35f, 35f)   // > 0 is looking down
    drawArc(color, 0f, ang, false, rect.topLeft, rect.size, style = Stroke(r * 0.04f, cap = StrokeCap.Round))
    val t = ang.toRad()
    drawCircle(color, r * 0.06f, Offset(c.x + rad * cos(t), c.y + rad * sin(t)))
}
