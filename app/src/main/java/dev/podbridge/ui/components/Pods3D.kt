package dev.podbridge.ui.components

import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.graphics.HardwareRenderer
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.hardware.HardwareBuffer
import android.media.ImageReader
import android.util.Log
import android.util.LruCache
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Photo-style 3D render of AirPods Pro–shaped earbuds and charging case.
 *
 * The geometry is modelled from scratch with signed distance functions (ellipsoids, capsules and an
 * extruded rounded rectangle) and ray-marched in an AGSL shader: studio key/fill lighting, sky
 * ambient, glossy highlights, Fresnel reflections of a soft-box environment, ambient occlusion,
 * soft contact shadows, 4× anti-aliasing and filmic tone mapping. Each view is rendered once
 * off-screen into a bitmap (transparent background) and cached. No external models or artwork are used.
 */
object Pods3DScene {
    const val HERO = 0f
    const val LEFT_BUD = 1f
    const val RIGHT_BUD = 2f
    const val CASE = 3f

    private val SOURCE = """
        uniform float2 iResolution;
        uniform float mode;
        uniform float ledAmber;

        float sdEllipsoid(float3 p, float3 r) {
            float k0 = length(p / r);
            float k1 = length(p / (r * r));
            return k0 * (k0 - 1.0) / k1;
        }
        float sdCapsule(float3 p, float3 a, float3 b, float r) {
            float3 pa = p - a; float3 ba = b - a;
            float h = clamp(dot(pa, ba) / dot(ba, ba), 0.0, 1.0);
            return length(pa - ba * h) - r;
        }
        float smin(float a, float b, float k) {
            float h = clamp(0.5 + 0.5 * (b - a) / k, 0.0, 1.0);
            return mix(b, a, h) - k * h * (1.0 - h);
        }
        float3 rotY(float3 p, float a) {
            float c = cos(a); float s = sin(a);
            return float3(c * p.x + s * p.z, p.y, -s * p.x + c * p.z);
        }
        float sdRoundRect(float2 p, float2 b, float r) {
            float2 q = abs(p) - b + r;
            return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
        }

        // Earbud, local space: head at origin, ear tip toward +x, stem down toward -x.
        // Materials: 1 glossy white, 2 silicone tip, 4 dark grille.
        float2 bud(float3 p) {
            float3 sa = float3(-0.16, -0.28, 0.04);
            float3 sb = float3(-0.40, -1.78, 0.10);
            float head = sdEllipsoid(p, float3(0.60, 0.52, 0.56));
            float3 ax = normalize(sb - sa);
            float stem = sdCapsule(p, sa, sb, 0.165);
            stem = max(stem, dot(p - sb, ax) - 0.05);
            float body = smin(head, stem, 0.16);
            float tip = sdEllipsoid(p - float3(0.50, -0.06, 0.16), float3(0.33, 0.37, 0.35));
            float2 r = float2(body, 1.0);
            if (tip < r.x) r = float2(tip, 2.0);
            if (r.y < 1.5) {
                if (length(p - float3(-0.30, 0.38, 0.28)) < 0.10) r.y = 4.0;
                if (dot(p - sb, ax) > 0.012) r.y = 4.0;
                if (length(p - float3(0.20, -0.36, 0.40)) < 0.04) r.y = 4.0;
            }
            return r;
        }

        // Case: pebble-like shell, front toward +z. Materials: 3 white, 5 status light, 6 seam, 7 lanyard slot.
        float2 caseShell(float3 p) {
            float r2 = 0.32;
            float d2 = sdRoundRect(p.xy, float2(1.10, 0.80) - r2, 0.58 - r2);
            float2 w = float2(d2, abs(p.z) - 0.46 + r2);
            float d = min(max(w.x, w.y), 0.0) + length(max(w, 0.0)) - r2;
            d -= 0.035 * clamp(1.0 - (p.x * p.x) / 1.3, 0.0, 1.0);
            float m = 3.0;
            if (abs(p.y - 0.30) < 0.007) m = 6.0;
            if (p.z > 0.2 && length(p.xy - float2(0.0, -0.16)) < 0.028) m = 5.0;
            if (p.x > 1.0 && abs(p.y + 0.04) < 0.055 && abs(p.z) < 0.022) m = 7.0;
            return float2(d, m);
        }

        float2 map(float3 p) {
            if (mode < 0.5) {
                float2 res = caseShell(p);
                float s = 0.50;
                float3 q = rotY(p - float3(-1.62, 0.17, 0.75), -0.45);
                float2 b = bud(q / s); b.x *= s;
                if (b.x < res.x) res = b;
                float3 q2 = p - float3(1.62, 0.17, 0.75);
                q2.x = -q2.x;
                q2 = rotY(q2, -0.45);
                float2 b2 = bud(q2 / s); b2.x *= s;
                if (b2.x < res.x) res = b2;
                return res;
            }
            if (mode < 1.5) return bud(p);
            if (mode < 2.5) { float3 q = p; q.x = -q.x; return bud(q); }
            return caseShell(p);
        }

        float3 calcNormal(float3 p) {
            float2 e = float2(0.0012, -0.0012);
            return normalize(e.xyy * map(p + e.xyy).x + e.yyx * map(p + e.yyx).x +
                             e.yxy * map(p + e.yxy).x + e.xxx * map(p + e.xxx).x);
        }

        float softShadow(float3 ro, float3 rd) {
            float res = 1.0; float t = 0.03;
            for (int i = 0; i < 32; i++) {
                float h = map(ro + rd * t).x;
                res = min(res, 6.0 * h / t);
                t += clamp(h, 0.02, 0.3);
                if (res < 0.003 || t > 7.0) break;
            }
            res = clamp(res, 0.0, 1.0);
            return res * res * (3.0 - 2.0 * res);
        }

        float calcAO(float3 p, float3 n) {
            float occ = 0.0; float sca = 1.0;
            for (int i = 0; i < 5; i++) {
                float h = 0.02 + 0.12 * float(i);
                occ += (h - map(p + n * h).x) * sca;
                sca *= 0.8;
            }
            return clamp(1.0 - 2.0 * occ, 0.0, 1.0);
        }

        float3 studio(float3 r) {
            float g = smoothstep(-0.4, 0.9, r.y);
            float3 c = mix(float3(0.18), float3(1.0), g);
            c += float3(2.4) * smoothstep(0.86, 0.98, dot(r, normalize(float3(-0.45, 0.62, 0.65))));
            c += float3(1.2) * smoothstep(0.80, 0.97, dot(r, normalize(float3(0.85, 0.30, 0.42))));
            return c;
        }

        float3 aces(float3 x) {
            return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
        }

        float4 render(float2 fragCoord) {
            float2 uv = (fragCoord - 0.5 * iResolution) / iResolution.y;
            uv.y = -uv.y;

            float dist = 7.2; float camH = 1.35; float3 ta = float3(0.0, -0.12, 0.0); float fl = 3.0; float gy = -0.81; float a = 0.0;
            if (mode > 0.5 && mode < 1.5) { dist = 4.6; camH = 0.6; ta = float3(0.0, -0.55, 0.0); fl = 2.1; gy = -1.35; a = 0.35; }
            if (mode > 1.5 && mode < 2.5) { dist = 4.6; camH = 0.6; ta = float3(0.0, -0.55, 0.0); fl = 2.1; gy = -1.35; a = -0.35; }
            if (mode > 2.5) { dist = 4.4; camH = 1.5; ta = float3(0.0, 0.0, 0.0); fl = 2.3; gy = -0.81; a = -0.25; }
            float3 ro = ta + float3(sin(a) * dist, camH, cos(a) * dist);
            float3 fw = normalize(ta - ro);
            float3 rt = normalize(cross(fw, float3(0.0, 1.0, 0.0)));
            float3 up = cross(rt, fw);
            float3 rd = normalize(fw * fl + rt * uv.x + up * uv.y);
            float3 key = normalize(float3(-0.55, 0.85, 0.65));

            float t = 0.0; float m = -1.0;
            for (int i = 0; i < 120; i++) {
                float2 h = map(ro + rd * t);
                if (h.x < 0.0008 * t) { m = h.y; break; }
                t += h.x;
                if (t > 22.0) break;
            }
            float tg = rd.y < 0.0 ? (gy - ro.y) / rd.y : -1.0;

            if (m > 0.0 && (tg < 0.0 || t < tg)) {
                float3 p = ro + rd * t;
                float3 n = calcNormal(p);
                float3 base = float3(0.92, 0.92, 0.93);
                float gloss = 70.0; float specK = 0.35; float reflK = 0.55;
                if (m > 1.5 && m < 2.5) { base = float3(0.82, 0.82, 0.85); gloss = 10.0; specK = 0.05; reflK = 0.12; }
                if (m > 3.5 && m < 4.5) { base = float3(0.03, 0.03, 0.035); gloss = 40.0; specK = 0.25; reflK = 0.25; }
                if (m > 5.5 && m < 6.5) { base = float3(0.62, 0.62, 0.64); }
                if (m > 6.5) { base = float3(0.30, 0.30, 0.32); gloss = 20.0; specK = 0.1; }
                float dif = clamp((dot(n, key) + 0.2) / 1.2, 0.0, 1.0);
                float sh = softShadow(p + n * 0.01, key);
                float ao = calcAO(p, n);
                float sky = 0.55 + 0.45 * n.y;
                float fill = clamp(dot(n, normalize(float3(0.8, 0.25, 0.55))), 0.0, 1.0);
                float3 hv = normalize(key - rd);
                float spe = pow(clamp(dot(n, hv), 0.0, 1.0), gloss) * specK;
                float spe2 = pow(clamp(dot(n, hv), 0.0, 1.0), 400.0) * specK * 1.5;
                float fre = pow(1.0 - clamp(dot(n, -rd), 0.0, 1.0), 5.0);
                float3 col = base * (0.55 * ao * sky + 0.75 * dif * mix(0.4, 1.0, sh) + 0.25 * fill * ao);
                col += float3(spe + spe2) * sh;
                col = mix(col, studio(reflect(rd, n)), clamp((0.03 + 0.55 * fre) * reflK * ao, 0.0, 1.0));
                if (m > 4.5 && m < 5.5) {
                    col = ledAmber > 0.5 ? float3(1.6, 0.85, 0.2) : float3(0.35, 1.5, 0.6);
                }
                return float4(col * 1.05, 1.0);
            }
            if (tg > 0.0) {
                float3 gp = ro + rd * tg;
                float d = map(gp).x;
                float occ = 0.45 + 0.55 * smoothstep(0.0, 0.9, d);
                float sh = softShadow(gp + float3(0.0, 0.01, 0.0), key);
                float fade = exp(-0.18 * dot(gp.xz, gp.xz));
                float dark = (1.0 - occ * mix(0.55, 1.0, sh)) * fade;
                return float4(0.0, 0.0, 0.0, clamp(dark * 0.75, 0.0, 1.0));
            }
            return float4(0.0);
        }

        half4 main(float2 fragCoord) {
            float4 acc = float4(0.0);
            for (int i = 0; i < 4; i++) {
                float2 o = float2(float(i - (i / 2) * 2), float(i / 2)) * 0.5 - 0.25;
                float4 s = render(fragCoord + o);
                acc += float4(s.rgb * s.a, s.a);
            }
            acc *= 0.25;
            if (acc.a < 0.001) return half4(0.0);
            float3 c = aces(acc.rgb / acc.a);
            c = pow(c, float3(0.4545));
            return half4(half3(c * acc.a), half(acc.a));
        }
    """.trimIndent()

    @Volatile private var unavailable = false
    private val cache = LruCache<String, Bitmap>(16)

    /** Renders [mode] at [w]×[h] px (cached). Returns null if the device can't run the shader. */
    fun render(mode: Float, w: Int, h: Int, ledAmber: Boolean): Bitmap? {
        if (unavailable || w <= 0 || h <= 0) return null
        val key = "$mode/$w/$h/$ledAmber"
        cache.get(key)?.let { return it }
        return try {
            val shader = RuntimeShader(SOURCE).apply {
                setFloatUniform("iResolution", w.toFloat(), h.toFloat())
                setFloatUniform("mode", mode)
                setFloatUniform("ledAmber", if (ledAmber) 1f else 0f)
            }
            renderOffscreen(w, h, shader)?.also { cache.put(key, it) }
        } catch (t: Throwable) {
            Log.w("Pods3D", "3D render unavailable, using vector art", t)
            unavailable = true
            null
        }
    }

    /** GPU-only shaders can't draw on a software Canvas, so render through HardwareRenderer into an ImageReader. */
    private fun renderOffscreen(w: Int, h: Int, shader: RuntimeShader): Bitmap? {
        val reader = ImageReader.newInstance(
            w, h, PixelFormat.RGBA_8888, 1,
            HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or HardwareBuffer.USAGE_GPU_COLOR_OUTPUT,
        )
        val node = RenderNode("pods3d").apply { setPosition(0, 0, w, h) }
        val canvas = node.beginRecording()
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { this.shader = shader })
        node.endRecording()
        val renderer = HardwareRenderer().apply {
            setSurface(reader.surface)
            setContentRoot(node)
            isOpaque = false
        }
        try {
            renderer.createRenderRequest().setWaitForPresent(true).syncAndDraw()
            val image = reader.acquireNextImage() ?: return null
            image.use {
                val buffer = it.hardwareBuffer ?: return null
                buffer.use { hb ->
                    return Bitmap.wrapHardwareBuffer(hb, ColorSpace.get(ColorSpace.Named.SRGB))
                        ?.copy(Bitmap.Config.ARGB_8888, false)
                }
            }
        } finally {
            renderer.destroy()
            node.discardDisplayList()
            reader.close()
        }
    }
}

/**
 * Shows a cached 3D render filling [modifier]'s size, fading in when ready.
 * Falls back to [fallback] if the device can't render it.
 */
@Composable
fun Pods3D(
    modifier: Modifier,
    mode: Float,
    ledAmber: Boolean = false,
    fallback: @Composable () -> Unit,
) {
    var px by remember { mutableStateOf(IntSize.Zero) }
    var failed by remember { mutableStateOf(false) }
    val image by produceState<ImageBitmap?>(null, px, mode, ledAmber) {
        if (px.width == 0 || px.height == 0) return@produceState
        val bmp = withContext(Dispatchers.Default) { Pods3DScene.render(mode, px.width, px.height, ledAmber) }
        if (bmp == null) failed = true else value = bmp.asImageBitmap()
    }
    val alpha by animateFloatAsState(if (image != null) 1f else 0f, tween(350), label = "pods3dFade")
    Box(modifier.onSizeChanged { px = it }) {
        if (failed) fallback()
        image?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize().alpha(alpha)) }
    }
}
