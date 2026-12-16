package dev.podbridge.ui.components

import android.content.Context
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import dev.podbridge.data.PodRepository
import dev.podbridge.data.Profiles
import dev.podbridge.data.exactModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Photo-style 3D render of the earbuds and charging case, in four original designs: Pro-style buds
 * with ear tips, long-stem open buds (1st/2nd gen style), short-stem open buds (3/4 style), and
 * over-ear headphones (Max style). The design follows the connected model ([LocalPodLook]).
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

    /** Which design to draw. */
    const val STYLE_PRO = 0f
    const val STYLE_CLASSIC = 1f
    const val STYLE_OPEN = 2f
    const val STYLE_MAX = 3f
    const val STYLE_PRO_3 = 4f
    const val STYLE_OPEN_4 = 5f

    /** The design for an exact model name (see `ModelNames`), or null if unknown. */
    fun styleFor(model: String?): Float? {
        val m = model?.lowercase() ?: return null
        return when {
            "max" in m -> STYLE_MAX
            "pro 3" in m -> STYLE_PRO_3
            "pro" in m -> STYLE_PRO
            "4" in m -> STYLE_OPEN_4
            "3rd" in m -> STYLE_OPEN
            "1st" in m || "2nd" in m || m.trim() == "airpods" -> STYLE_CLASSIC
            else -> null
        }
    }

    private val SOURCE = """
        uniform float2 iResolution;
        uniform float mode;
        uniform float ledAmber;
        uniform float style;
        uniform float3 tint;
        uniform float3 soft;

        bool isS(float k) { return abs(style - k) < 0.5; }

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
        float sdRoundBox(float3 p, float3 b, float r) {
            float3 q = abs(p) - b + r;
            return length(max(q, 0.0)) + min(max(q.x, max(q.y, q.z)), 0.0) - r;
        }
        // Rounded-rectangle profile in the yz plane, extruded along x with rounded edges.
        float sdCupX(float3 p, float2 hf, float rc, float hx, float re) {
            float d2 = sdRoundRect(p.yz, hf - re, rc - re);
            float2 w = float2(d2, abs(p.x) - hx + re);
            return min(max(w.x, w.y), 0.0) + length(max(w, 0.0)) - re;
        }
        float sdCylY(float3 p, float r, float h) {
            float2 d = abs(float2(length(p.xz), p.y)) - float2(r, h);
            return min(max(d.x, d.y), 0.0) + length(max(d, 0.0));
        }

        // style: 0 Pro / Pro 2, 1 AirPods 1st/2nd gen, 2 AirPods 3, 3 Max, 4 Pro 3, 5 AirPods 4.
        // Sizes follow Apple's published dimensions; 1 unit = 27.5 mm.
        // Earbud: top of head, depth of stem bottom below the head centre, scale to real size beside the case.
        float3 budDims() {
            if (isS(1.0)) return float3(0.47, 2.16, 0.560);   // 40.5 mm tall
            if (isS(2.0)) return float3(0.49, 1.54, 0.552);   // 30.8 mm
            if (isS(5.0)) return float3(0.49, 1.49, 0.555);   // 30.2 mm
            if (isS(4.0)) return float3(0.55, 1.60, 0.523);   // 30.9 mm
            return float3(0.52, 1.63, 0.523);                 // 30.9 mm
        }
        // Case half width, half height, half depth.
        float3 caseHalf() {
            if (isS(1.0)) return float3(0.805, 0.973, 0.387); // 44.3 x 53.5 x 21.3 mm
            if (isS(2.0)) return float3(0.989, 0.844, 0.389); // 54.4 x 46.4 x 21.4 mm
            if (isS(5.0)) return float3(0.911, 0.840, 0.385); // 50.1 x 46.2 x 21.2 mm
            if (isS(4.0)) return float3(1.131, 0.858, 0.396); // 62.2 x 47.2 x 21.8 mm
            return float3(1.102, 0.822, 0.395);               // 60.6 x 45.2 x 21.7 mm
        }

        // Earbud, local space: head at origin, ear side toward +x, stem down toward -x.
        // Materials: 1 glossy white, 2 silicone tip, 4 dark grille, 8 polished metal.
        float2 budPro(float3 p) {
            bool p3 = isS(4.0);
            float3 sa = float3(-0.16, -0.28, 0.04);
            float3 sb = p3 ? float3(-0.34, -1.55, 0.10) : float3(-0.38, -1.58, 0.10);
            float head = sdEllipsoid(p, p3 ? float3(0.55, 0.55, 0.66) : float3(0.60, 0.52, 0.60));
            float3 ax = normalize(sb - sa);
            // Stem with flattened front and back faces.
            float3 ps = p; ps.z = (ps.z - 0.07) * 1.18 + 0.07;
            float stem = sdCapsule(ps, sa, sb, p3 ? 0.15 : 0.16);
            stem = max(stem, dot(p - sb, ax) - 0.05);
            float body = smin(head, stem, 0.16);
            float tip = p3 ? sdEllipsoid(p - float3(0.46, -0.06, 0.34), float3(0.36, 0.40, 0.38))
                           : sdEllipsoid(p - float3(0.50, -0.06, 0.20), float3(0.33, 0.37, 0.35));
            float2 r = float2(body, 1.0);
            if (tip < r.x) r = float2(tip, 2.0);
            if (r.y < 1.5) {
                if (length(p - float3(-0.30, 0.38, 0.28)) < 0.10) r.y = 4.0;
                if (dot(p - sb, ax) > 0.012) r.y = 4.0;
                if (length(p - float3(0.20, -0.36, 0.40)) < 0.04) r.y = 4.0;
                // heart-rate sensor window on the Pro 3, beside the ear tip
                if (p3 && length(p - float3(0.18, -0.30, 0.52)) < 0.075) r.y = 4.0;
            }
            return r;
        }

        // Open-fit earbud (no ear tip): rounded head with an ear-facing speaker dome and a straight stem.
        float2 budOpen(float3 p) {
            bool classic = isS(1.0);
            float3 sa = float3(-0.14, -0.26, 0.04);
            float3 sb = classic ? float3(-0.30, -2.12, 0.08) : (isS(5.0) ? float3(-0.33, -1.45, 0.09) : float3(-0.34, -1.50, 0.09));
            float head = sdEllipsoid(p, classic ? float3(0.50, 0.47, 0.55) : float3(0.56, 0.49, isS(5.0) ? 0.58 : 0.62));
            float3 dc = float3(0.20, -0.05, 0.16);
            float dome = sdEllipsoid(p - dc, classic ? float3(0.40, 0.38, 0.39) : float3(0.44, 0.40, 0.48));
            head = smin(head, dome, 0.12);
            float3 ax = normalize(sb - sa);
            float sr = classic ? 0.145 : 0.14;
            float stem = sdCapsule(p, sa, sb, sr);
            float along = dot(p - sb, ax);
            stem = max(stem, along - 0.04);
            float body = smin(head, stem, 0.18);
            float m = 1.0;
            float3 ear = normalize(float3(0.80, -0.08, 0.60));
            float3 dp = normalize(p - dc);
            // speaker mesh facing the ear
            float3 eu = normalize(cross(ear, float3(0.0, 1.0, 0.0)));
            float2 ec = float2(dot(dp, eu), dp.y);
            if (dot(dp, ear) > 0.0 && length(ec / (classic ? float2(0.17, 0.24) : float2(0.22, 0.30))) < 1.0) m = 15.0;
            // small vent on top of the head
            if (length(p - float3(-0.12, 0.44, 0.24)) < (classic ? 0.075 : 0.06)) m = 4.0;
            // metal ring and microphone at the bottom of the stem
            if (along > -0.12) m = 8.0;
            if (along > 0.015) m = 4.0;
            // force sensor on AirPods 3/4 stems: a faint flat strip
            if (!classic && abs(dot(p - sa, ax) - 0.62) < 0.18 && dot(normalize(p - sa - ax * dot(p - sa, ax)), float3(0.0, 0.0, 1.0)) > 0.85) m = 14.0;
            return float2(body, m);
        }

        float2 bud(float3 p) { return (isS(0.0) || isS(4.0)) ? budPro(p) : budOpen(p); }

        // Case: rounded shell, front toward +z. Materials: 3 white, 5 status light, 6 seam, 7 lanyard slot.
        float2 caseShell(float3 p) {
            float3 hf = caseHalf();
            bool pro = isS(0.0) || isS(4.0);
            float r2 = pro ? 0.30 : 0.31;
            float rc = isS(1.0) ? 0.46 : (isS(2.0) ? 0.66 : (isS(5.0) ? 0.72 : 0.60));
            float seam = isS(1.0) ? 0.62 : (pro ? 0.30 : 0.28);
            float ledY = isS(1.0) ? 0.18 : -0.18;
            float d2 = sdRoundRect(p.xy, hf.xy - r2, rc - r2);
            float2 w = float2(d2, abs(p.z) - hf.z + r2);
            float d = min(max(w.x, w.y), 0.0) + length(max(w, 0.0)) - r2;
            d -= 0.035 * clamp(1.0 - (p.x * p.x) / (hf.x * hf.x * 1.07), 0.0, 1.0);
            float m = 3.0;
            if (abs(p.y - seam) < 0.007) m = 6.0;
            if (p.z > 0.2 && length(p.xy - float2(0.0, ledY)) < 0.028) m = 5.0;
            // lanyard loop on the Pro cases
            if (pro && p.x > hf.x - 0.1 && abs(p.y + 0.04) < 0.055 && abs(p.z) < 0.022) m = 7.0;
            // charging port on the bottom, and the Pro case speaker holes beside it
            if (p.y < -hf.y + 0.06) {
                float2 port = float2(p.x, p.z);
                if (sdRoundRect(port, float2(isS(1.0) || isS(2.0) ? 0.07 : 0.085, 0.028), 0.028) < 0.0) m = 7.0;
                if (pro && (length(port - float2(-0.30, 0.0)) < 0.02 || length(port - float2(-0.36, 0.0)) < 0.02 || length(port - float2(-0.42, 0.0)) < 0.02)) m = 7.0;
            }
            return float2(d, m);
        }

        // AirPods Max: aluminium ear cups (9), knit cushions (10, inner mesh 11), stainless steel
        // frame and arms (12) and a mesh canopy (13). Ear cups sit at +-x, front toward +z.
        float2 maxPhones(float3 p) {
            // 168.6 x 187.3 x 83.4 mm (w x h x d), 1 unit = 70.8 mm.
            float3 q = float3(abs(p.x), p.y, p.z);
            float2 c = float2(0.0, 0.70);
            float3 cq = q - float3(1.02, -0.25, 0.0);
            float cup = sdCupX(cq, float2(0.70, 0.59), 0.46, 0.15, 0.09);
            cup -= 0.03 * clamp(1.0 - dot(cq.yz, cq.yz) / 0.4, 0.0, 1.0) * step(0.0, cq.x);
            float2 res = float2(cup, 9.0);
            float cush = sdCupX(q - float3(0.80, -0.25, 0.0), float2(0.67, 0.56), 0.44, 0.10, 0.085);
            if (cush < res.x) {
                res = float2(cush, 10.0);
                if (q.x < 0.73 && length((q.yz - float2(-0.25, 0.0)) / float2(0.34, 0.25)) < 1.0) res.y = 11.0;
            }
            // telescoping arms from the cup hinge up into the frame
            float arm = sdCapsule(q, float3(1.02, 0.47, 0.0), float3(0.915, 1.07, 0.0), 0.034);
            arm = min(arm, sdRoundBox(q - float3(1.02, 0.47, 0.0), float3(0.05, 0.05, 0.11), 0.03));
            // stainless steel headband frame
            float rr = length(p.xy - c);
            float frame = max(length(float2(rr - 0.98, p.z)) - 0.038, 1.05 - p.y);
            // mesh canopy and the joints that hold it to the frame
            float canopy = max(sdRoundRect(float2(rr - 0.90, p.z), float2(0.03, 0.27), 0.028), 1.10 - p.y);
            float joint = sdCapsule(q, float3(0.80, 1.115, 0.0), float3(0.915, 1.07, 0.0), 0.045);
            float steel = min(min(arm, frame), joint);
            if (steel < res.x) res = float2(steel, 12.0);
            if (canopy < res.x) res = float2(canopy, 13.0);
            // Digital Crown and noise control button on top of the right cup
            if (p.x > 0.0) {
                float crown = sdCylY(p - float3(1.06, 0.48, -0.30), 0.075, 0.04);
                float btn = sdRoundBox(p - float3(1.06, 0.465, 0.26), float3(0.035, 0.03, 0.08), 0.02);
                float k = min(crown, btn);
                if (k < res.x) res = float2(k, 12.0);
            }
            return res;
        }

        float2 map(float3 p) {
            if (isS(3.0)) return maxPhones(p);
            if (mode < 0.5) {
                float2 res = caseShell(p);
                float3 hf = caseHalf();
                float3 bd = budDims();
                float s = bd.z;
                float bx = hf.x + 0.56;
                float by = -(hf.y + 0.01) + 0.09 + bd.y * s;
                float3 q = rotY(p - float3(-bx, by, 0.75), -0.45);
                float2 b = bud(q / s); b.x *= s;
                if (b.x < res.x) res = b;
                float3 q2 = p - float3(bx, by, 0.75);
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

        bool isMat(float m, float k) { return abs(m - k) < 0.5; }

        float4 render(float2 fragCoord) {
            float2 uv = (fragCoord - 0.5 * iResolution) / iResolution.y;
            uv.y = -uv.y;

            float3 bd = budDims();
            float bh = bd.x + bd.y;
            float3 hf = caseHalf();
            float dist = 7.2; float camH = 1.35; float3 ta = float3(0.0, -0.12 - (hf.y - 0.80) * 0.5, 0.0); float fl = 3.0; float gy = -(hf.y + 0.01); float a = 0.0;
            float fit = max(hf.y, 0.86) / 0.86;
            dist *= fit;
            float budDist = 4.6 * max(bh, 2.3) / 2.30 * 1.3;
            float budTa = bd.x - bh * 0.5 + 0.16;
            if (mode > 0.5 && mode < 1.5) { dist = budDist; camH = 0.6; ta = float3(0.0, budTa, 0.0); fl = 2.1; gy = -bd.y * 0.74; a = 0.35; }
            if (mode > 1.5 && mode < 2.5) { dist = budDist; camH = 0.6; ta = float3(0.0, budTa, 0.0); fl = 2.1; gy = -bd.y * 0.74; a = -0.35; }
            if (mode > 2.5) { dist = 4.4 * fit; camH = 1.5; ta = float3(0.0, 0.0, 0.0); fl = 2.3; gy = -(hf.y + 0.01); a = -0.25; }
            if (isS(3.0)) {
                dist = 7.0; camH = 1.25; ta = float3(0.0, 0.40, 0.0); fl = mode < 0.5 ? 1.95 : 1.8; gy = -0.96;
                a = mode < 0.5 ? 0.55 : (mode < 1.5 ? 0.8 : (mode < 2.5 ? -0.8 : 0.55));
            }
            float3 ro = ta + float3(sin(a) * dist, camH, cos(a) * dist);
            float3 fw = normalize(ta - ro);
            float3 rt = normalize(cross(fw, float3(0.0, 1.0, 0.0)));
            float3 up = cross(rt, fw);
            float3 rd = normalize(fw * fl + rt * uv.x + up * uv.y);
            float3 key = normalize(float3(-0.55, 0.85, 0.65));

            float t = 0.0; float m = -1.0;
            for (int i = 0; i < 140; i++) {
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
                float gloss = 70.0; float specK = 0.35; float reflK = 0.55; float metal = 0.0;
                if (isMat(m, 2.0)) { base = float3(0.82, 0.82, 0.85); gloss = 10.0; specK = 0.05; reflK = 0.12; }
                if (isMat(m, 4.0)) { base = float3(0.03, 0.03, 0.035); gloss = 40.0; specK = 0.25; reflK = 0.25; }
                if (isMat(m, 6.0)) { base = float3(0.62, 0.62, 0.64); }
                if (isMat(m, 7.0)) { base = float3(0.30, 0.30, 0.32); gloss = 20.0; specK = 0.1; }
                if (isMat(m, 8.0)) { base = float3(0.72, 0.73, 0.75); gloss = 120.0; specK = 0.8; reflK = 0.9; metal = 0.8; }
                if (isMat(m, 9.0)) { base = tint; gloss = 45.0; specK = 0.45; reflK = 0.55; metal = 0.6; }
                if (isMat(m, 10.0)) {
                    float knit = 0.93 + 0.07 * sin(p.y * 150.0) * sin((p.z + p.x) * 150.0);
                    base = soft * knit; gloss = 4.0; specK = 0.02; reflK = 0.04;
                }
                if (isMat(m, 11.0)) { base = soft * 0.38; gloss = 4.0; specK = 0.02; reflK = 0.03; }
                if (isMat(m, 12.0)) { base = float3(0.74, 0.75, 0.77); gloss = 160.0; specK = 1.0; reflK = 1.0; metal = 0.85; }
                if (isMat(m, 13.0)) {
                    float knit = 0.90 + 0.10 * sin(p.x * 170.0) * sin(p.z * 170.0);
                    base = soft * knit; gloss = 6.0; specK = 0.03; reflK = 0.05;
                }
                if (isMat(m, 15.0)) {
                    float holes = 0.85 + 0.15 * sin(p.y * 260.0) * sin((p.x + p.z) * 260.0);
                    base = float3(0.11, 0.11, 0.12) * holes; gloss = 20.0; specK = 0.12; reflK = 0.15;
                }
                if (isMat(m, 10.0)) { base *= 0.9; }
                if (isMat(m, 14.0)) { base = float3(0.88, 0.88, 0.90); gloss = 25.0; specK = 0.15; reflK = 0.3; }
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
                col = mix(col, base * studio(reflect(rd, n)) * ao * mix(0.6, 1.0, sh), metal * 0.7);
                col += float3(spe + spe2) * sh;
                col = mix(col, studio(reflect(rd, n)), clamp((0.03 + 0.55 * fre) * reflK * ao, 0.0, 1.0));
                if (isMat(m, 5.0)) {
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
    fun render(mode: Float, style: Float, w: Int, h: Int, ledAmber: Boolean, color: PodColor = PodColor.ALL[0]): Bitmap? {
        if (unavailable || w <= 0 || h <= 0) return null
        val key = "$mode/$style/${color.name}/$w/$h/$ledAmber"
        cache.get(key)?.let { return it }
        return try {
            val shader = RuntimeShader(SOURCE).apply {
                setFloatUniform("iResolution", w.toFloat(), h.toFloat())
                setFloatUniform("mode", mode)
                setFloatUniform("style", style)
                setFloatUniform("tint", color.tint[0], color.tint[1], color.tint[2])
                setFloatUniform("soft", color.soft[0], color.soft[1], color.soft[2])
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
    look: PodLook = LocalPodLook.current,
    fallback: @Composable () -> Unit,
) {
    var px by remember { mutableStateOf(IntSize.Zero) }
    var failed by remember { mutableStateOf(false) }
    val image by produceState<ImageBitmap?>(null, px, mode, look, ledAmber) {
        if (px.width == 0 || px.height == 0) return@produceState
        val bmp = withContext(Dispatchers.Default) { Pods3DScene.render(mode, look.style, px.width, px.height, ledAmber, look.color) }
        if (bmp == null) failed = true else value = bmp.asImageBitmap()
    }
    val alpha by animateFloatAsState(if (image != null) 1f else 0f, tween(350), label = "pods3dFade")
    Box(modifier.onSizeChanged { px = it }) {
        // The vector fallback only draws the Pro design.
        if (failed) fallback()
        image?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize().alpha(alpha)) }
    }
}

/**
 * A colour for the 3D picture: [tint] for the main body (AirPods Max ear cups), [soft] for the fabric
 * (cushions and canopy). Values are PodBridge's own approximations, in linear RGB.
 */
class PodColor(val name: String, val tint: FloatArray, val soft: FloatArray) {
    companion object {
        val ALL = listOf(
            PodColor("Silver", floatArrayOf(0.84f, 0.85f, 0.87f), floatArrayOf(0.90f, 0.90f, 0.91f)),
            PodColor("Space Grey", floatArrayOf(0.36f, 0.37f, 0.39f), floatArrayOf(0.24f, 0.24f, 0.25f)),
            PodColor("Sky Blue", floatArrayOf(0.63f, 0.76f, 0.86f), floatArrayOf(0.80f, 0.86f, 0.90f)),
            PodColor("Pink", floatArrayOf(0.92f, 0.73f, 0.70f), floatArrayOf(0.95f, 0.86f, 0.83f)),
            PodColor("Green", floatArrayOf(0.68f, 0.79f, 0.63f), floatArrayOf(0.84f, 0.89f, 0.80f)),
            PodColor("Midnight", floatArrayOf(0.18f, 0.20f, 0.25f), floatArrayOf(0.16f, 0.17f, 0.20f)),
            PodColor("Starlight", floatArrayOf(0.90f, 0.87f, 0.81f), floatArrayOf(0.93f, 0.91f, 0.87f)),
            PodColor("Blue", floatArrayOf(0.50f, 0.64f, 0.82f), floatArrayOf(0.70f, 0.78f, 0.88f)),
            PodColor("Purple", floatArrayOf(0.68f, 0.62f, 0.80f), floatArrayOf(0.82f, 0.78f, 0.88f)),
            PodColor("Orange", floatArrayOf(0.95f, 0.60f, 0.38f), floatArrayOf(0.97f, 0.80f, 0.68f)),
        )

        /** Colours each model was sold in, as indexes into [ALL]; empty when there's only white. */
        fun choicesFor(model: String?): List<Int> {
            val m = model?.lowercase() ?: return emptyList()
            return when {
                "max" in m && "usb-c" in m -> listOf(5, 6, 7, 8, 9)
                "max" in m -> listOf(0, 1, 2, 3, 4)
                else -> emptyList()
            }
        }
    }
}

/** What to draw: the design and, for AirPods Max, the colour. */
data class PodLook(val style: Float, val color: PodColor = PodColor.ALL[0])

/** The look of the current AirPods; provided by [PodTheme][dev.podbridge.ui.theme.PodTheme]. */
val LocalPodLook = compositionLocalOf { PodLook(Pods3DScene.STYLE_PRO) }

/**
 * The look of the current AirPods. Remembers the last known design so the right AirPods are shown
 * while they're disconnected, and falls back to the Pro design when nothing is known.
 */
@Composable
fun rememberPodLook(): PodLook {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("podbridge_ui", Context.MODE_PRIVATE) }
    val state by PodRepository.state.collectAsState()
    val profiles by Profiles.list.collectAsState()
    val current by Profiles.current.collectAsState()
    val profile = profiles.firstOrNull { it.address == current }
    val connectedHere = state.deviceAddress != null && state.deviceAddress == current
    // Each pair shows its own model: the one picked by hand, then what the AirPods reported, then what
    // this pair was last time. Only with no pair at all fall back to the last model seen.
    val known = Pods3DScene.styleFor(profile?.userModel)
        ?: Pods3DScene.styleFor(state.exactModel.takeIf { connectedHere })
        ?: Pods3DScene.styleFor(profile?.modelName)
        ?: Pods3DScene.styleFor(state.modelName.takeIf { connectedHere })
    LaunchedEffect(known) { if (known != null) prefs.edit().putFloat("pod_style", known).apply() }
    val style = known ?: prefs.getFloat("pod_style", Pods3DScene.STYLE_PRO)
    val colorIndex = profile?.color
    val color = colorIndex?.let { PodColor.ALL.getOrNull(it) }
        ?: if (style == Pods3DScene.STYLE_MAX && "usb-c" in (profile?.userModel ?: profile?.modelName ?: state.exactModel ?: "").lowercase()) PodColor.ALL[5] else PodColor.ALL[0]
    return PodLook(style, color)
}
