package com.elixryx.domex.data.tools

import android.graphics.Bitmap
import android.graphics.Matrix
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Pure on-device document enhancement engine.
 *
 * MAGIC_COLOR ("Magic Pro") is calibrated for both digital PDFs and camera-captured scans:
 *  1. Adaptive lighting analysis (detects uneven shadows vs already-clean white PDFs)
 *  2. Robust bright-percentile background estimation (no glare spikes, no blotchy halos)
 *  3. Smooth per-pixel shadow lifting & neutral paper brightening (no harsh binary cutoffs)
 *  4. Natural contrast & ink-deepening curve (preserves midtones, dark graphics & photos)
 *  5. Smooth continuous vibrance boost for pens, stamps, charts & highlighters
 *  6. Subtle halo-free luminance micro-sharpening for crisp text edges
 */
enum class DocumentFilterMode(val label: String, val shortLabel: String) {
    ORIGINAL("Original", "Original"),
    MAGIC_COLOR("Magic Pro", "Magic Pro"),
    LIGHTEN("Lighten", "Lighten"),
    GRAYSCALE("Grayscale", "Gray"),
    BW("B&W Pro", "B&W"),
}

object DocumentFilterEngine {

    private const val COARSE_MAX_DIM = 96
    private const val ENGINE_VERSION = "v3"

    private val previewCache: LruCache<String, Bitmap> = object : LruCache<String, Bitmap>(
        ((Runtime.getRuntime().maxMemory() / 1024L) / 10L).toInt().coerceIn(8 * 1024, 24 * 1024)
    ) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    fun getCachedFiltered(cacheKey: String): Bitmap? =
        previewCache.get("$ENGINE_VERSION|$cacheKey")?.takeIf { !it.isRecycled }

    fun clearPreviewCache() {
        previewCache.evictAll()
    }

    suspend fun getOrApplyFilteredPreview(
        cacheKey: String,
        source: Bitmap,
        mode: DocumentFilterMode,
        strength: Float,
    ): Bitmap {
        if (mode == DocumentFilterMode.ORIGINAL) return source
        val versionedKey = "$ENGINE_VERSION|$cacheKey"
        previewCache.get(versionedKey)?.takeIf { !it.isRecycled }?.let { return it }
        val processed = withContext(Dispatchers.Default) {
            applyFilter(source, mode, strength)
        }
        previewCache.put(versionedKey, processed)
        return processed
    }

    /**
     * Applies [mode] with [strength] (0.5f..1.5f, default 1.0f) and returns a new ARGB_8888 Bitmap.
     * Never mutates or recycles [source].
     */
    fun applyFilter(
        source: Bitmap,
        mode: DocumentFilterMode,
        strength: Float = 1.0f,
    ): Bitmap {
        val safeSrc = if (source.config == Bitmap.Config.ARGB_8888) {
            source
        } else {
            source.copy(Bitmap.Config.ARGB_8888, false)
        }
        if (mode == DocumentFilterMode.ORIGINAL) {
            return if (safeSrc === source) source.copy(Bitmap.Config.ARGB_8888, false) else safeSrc
        }

        val w = safeSrc.width
        val h = safeSrc.height
        val count = w * h
        val pixels = IntArray(count)
        safeSrc.getPixels(pixels, 0, w, 0, 0, w, h)
        if (safeSrc !== source) safeSrc.recycle()

        val s = strength.coerceIn(0.5f, 1.5f)
        val bg = estimateLocalBackground(pixels, w, h)

        when (mode) {
            DocumentFilterMode.MAGIC_COLOR -> applyMagicColorPro(pixels, w, h, bg, s)
            DocumentFilterMode.LIGHTEN -> applyLightenPro(pixels, w, h, bg, s)
            DocumentFilterMode.GRAYSCALE -> applyGrayscalePro(pixels, w, h, bg, s)
            DocumentFilterMode.BW -> applyAdaptiveBwPro(pixels, w, h, bg, s)
            DocumentFilterMode.ORIGINAL -> Unit
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    fun rotateBitmapCopy(source: Bitmap, degrees: Int): Bitmap {
        val norm = ((degrees % 360) + 360) % 360
        if (norm == 0) return source
        val matrix = Matrix().apply { postRotate(norm.toFloat()) }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    private class LocalBgField(
        val gw: Int,
        val gh: Int,
        val r: FloatArray,
        val g: FloatArray,
        val b: FloatArray,
        val medianLum: Float,
        val unevenScore: Float, // 0f = clean evenly-lit/digital PDF, 1f = heavily shadowed scan
    )

    /**
     * Smooth, glare-resistant local illumination map.
     * Uses the top-15% bright average per coarse cell instead of single-pixel max,
     * followed by light morphological closing and 3-pass separable box blur.
     */
    private fun estimateLocalBackground(pixels: IntArray, w: Int, h: Int): LocalBgField {
        val scale = min(1f, COARSE_MAX_DIM.toFloat() / max(w, h).coerceAtLeast(1))
        val gw = (w * scale).toInt().coerceIn(8, COARSE_MAX_DIM)
        val gh = (h * scale).toInt().coerceIn(8, COARSE_MAX_DIM)
        val gSize = gw * gh

        val maxLum = FloatArray(gSize) { 0f }
        val sumR = FloatArray(gSize)
        val sumG = FloatArray(gSize)
        val sumB = FloatArray(gSize)
        val hiCnt = IntArray(gSize)

        val stepY = (h / (gh * 6)).coerceIn(1, 6)
        val stepX = (w / (gw * 6)).coerceIn(1, 6)

        // Pass 1: find local cell maximum luminance
        var y = 0
        while (y < h) {
            val gy = ((y.toLong() * gh) / h).toInt().coerceIn(0, gh - 1)
            val rowOff = y * w
            val gRowOff = gy * gw
            var x = 0
            while (x < w) {
                val p = pixels[rowOff + x]
                val lum = 0.299f * ((p shr 16) and 0xFF) +
                    0.587f * ((p shr 8) and 0xFF) +
                    0.114f * (p and 0xFF)
                val gx = ((x.toLong() * gw) / w).toInt().coerceIn(0, gw - 1)
                val gi = gRowOff + gx
                if (lum > maxLum[gi]) maxLum[gi] = lum
                x += stepX
            }
            y += stepY
        }

        // Pass 2: average all pixels within 14% of the cell max (smooth & immune to single-pixel glare/noise)
        y = 0
        while (y < h) {
            val gy = ((y.toLong() * gh) / h).toInt().coerceIn(0, gh - 1)
            val rowOff = y * w
            val gRowOff = gy * gw
            var x = 0
            while (x < w) {
                val p = pixels[rowOff + x]
                val pr = ((p shr 16) and 0xFF).toFloat()
                val pg = ((p shr 8) and 0xFF).toFloat()
                val pb = (p and 0xFF).toFloat()
                val lum = 0.299f * pr + 0.587f * pg + 0.114f * pb
                val gx = ((x.toLong() * gw) / w).toInt().coerceIn(0, gw - 1)
                val gi = gRowOff + gx
                if (lum >= maxLum[gi] * 0.86f) {
                    sumR[gi] += pr
                    sumG[gi] += pg
                    sumB[gi] += pb
                    hiCnt[gi]++
                }
                x += stepX
            }
            y += stepY
        }

        val rawR = FloatArray(gSize)
        val rawG = FloatArray(gSize)
        val rawB = FloatArray(gSize)
        val hist = IntArray(256)
        var validCells = 0
        for (i in 0 until gSize) {
            val c = hiCnt[i]
            if (c > 0) {
                val r = (sumR[i] / c).coerceIn(1f, 255f)
                val g = (sumG[i] / c).coerceIn(1f, 255f)
                val b = (sumB[i] / c).coerceIn(1f, 255f)
                rawR[i] = r
                rawG[i] = g
                rawB[i] = b
                val l = (0.299f * r + 0.587f * g + 0.114f * b).toInt().coerceIn(0, 255)
                hist[l]++
                validCells++
            } else {
                rawR[i] = 250f
                rawG[i] = 250f
                rawB[i] = 250f
            }
        }

        // Measure page background percentiles to tell clean digital PDFs from shadowed camera scans
        val medianLum = percentileFromHistogram(hist, validCells, 0.50f).toFloat()
        val p15Lum = percentileFromHistogram(hist, validCells, 0.15f).toFloat()
        val p92Lum = percentileFromHistogram(hist, validCells, 0.92f).toFloat()
        val bgSpread = (p92Lum - p15Lum).coerceAtLeast(0f)

        // Clean white PDFs (median >= 238, spread <= 22) get minimal flattening so photos & dark cards stay spotless.
        // Dim or unevenly lit camera scans get strong smooth shadow removal.
        val darknessScore = ((238f - medianLum) / 68f).coerceIn(0f, 1f)
        val shadowScore = ((bgSpread - 18f) / 62f).coerceIn(0f, 1f)
        val unevenScore = max(darknessScore, shadowScore)

        // Light dilation (radius 1) fills thin text strokes without creating halos around photos/boxes
        var dilR = dilateMax(rawR, gw, gh, radius = 1)
        var dilG = dilateMax(rawG, gw, gh, radius = 1)
        var dilB = dilateMax(rawB, gw, gh, radius = 1)

        // 3-pass separable box blur gives an ultra-smooth Gaussian-like illumination plane
        val blurRadius = (max(gw, gh) / 14).coerceIn(4, 9)
        repeat(3) {
            dilR = boxBlur(dilR, gw, gh, blurRadius)
            dilG = boxBlur(dilG, gw, gh, blurRadius)
            dilB = boxBlur(dilB, gw, gh, blurRadius)
        }

        // Clamp safely so dark photos / colored headers never blow out into white halos
        val safeFloor = max(108f, medianLum * 0.56f).coerceIn(96f, 175f)
        for (i in 0 until gSize) {
            val br = dilR[i].coerceIn(safeFloor, 255f)
            val bg = dilG[i].coerceIn(safeFloor, 255f)
            val bb = dilB[i].coerceIn(safeFloor, 255f)
            val maxC = maxOf(br, bg, bb)
            // Gentle 52% per-channel white-balance keeps warm/cool light neutral without killing colored paper/photos
            dilR[i] = br * 0.52f + maxC * 0.48f
            dilG[i] = bg * 0.52f + maxC * 0.48f
            dilB[i] = bb * 0.52f + maxC * 0.48f
        }

        return LocalBgField(gw, gh, dilR, dilG, dilB, medianLum, unevenScore)
    }

    private fun percentileFromHistogram(hist: IntArray, total: Int, p: Float): Int {
        if (total <= 0) return 245
        val target = (total * p).toInt().coerceIn(0, total - 1)
        var acc = 0
        for (i in 0..255) {
            acc += hist[i]
            if (acc > target) return i
        }
        return 255
    }

    private fun dilateMax(src: FloatArray, w: Int, h: Int, radius: Int): FloatArray {
        val temp = FloatArray(w * h)
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                var m = src[row + x]
                val x0 = max(0, x - radius)
                val x1 = min(w - 1, x + radius)
                for (nx in x0..x1) {
                    val v = src[row + nx]
                    if (v > m) m = v
                }
                temp[row + x] = m
            }
        }
        val dst = FloatArray(w * h)
        for (x in 0 until w) {
            for (y in 0 until h) {
                var m = temp[y * w + x]
                val y0 = max(0, y - radius)
                val y1 = min(h - 1, y + radius)
                for (ny in y0..y1) {
                    val v = temp[ny * w + x]
                    if (v > m) m = v
                }
                dst[y * w + x] = m
            }
        }
        return dst
    }

    private fun boxBlur(src: FloatArray, w: Int, h: Int, radius: Int): FloatArray {
        val temp = FloatArray(w * h)
        for (y in 0 until h) {
            val row = y * w
            var sum = 0f
            var cnt = 0
            val initEnd = min(w - 1, radius)
            for (x in 0..initEnd) {
                sum += src[row + x]
                cnt++
            }
            for (x in 0 until w) {
                temp[row + x] = sum / cnt
                val removeX = x - radius
                if (removeX >= 0) {
                    sum -= src[row + removeX]
                    cnt--
                }
                val addX = x + radius + 1
                if (addX < w) {
                    sum += src[row + addX]
                    cnt++
                }
            }
        }
        val dst = FloatArray(w * h)
        for (x in 0 until w) {
            var sum = 0f
            var cnt = 0
            val initEnd = min(h - 1, radius)
            for (y in 0..initEnd) {
                sum += temp[y * w + x]
                cnt++
            }
            for (y in 0 until h) {
                dst[y * w + x] = sum / cnt
                val removeY = y - radius
                if (removeY >= 0) {
                    sum -= temp[removeY * w + x]
                    cnt--
                }
                val addY = y + radius + 1
                if (addY < h) {
                    sum += temp[addY * w + x]
                    cnt++
                }
            }
        }
        return dst
    }

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0).coerceAtLeast(0.0001f)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /**
     * Smooth, vivid, natural Magic Pro pipeline:
     *  - Clean PDFs stay razor-sharp & true to color with richer contrast and bright white paper.
     *  - Shadowed / dim camera scans smoothly flatten uneven lighting without halos or crushed ink.
     *  - Zero hard binary white cutoffs, so light shading, pencil notes & photos stay completely intact.
     */
    private fun applyMagicColorPro(
        pixels: IntArray,
        w: Int,
        h: Int,
        bg: LocalBgField,
        strength: Float,
    ) {
        val gw = bg.gw
        val gh = bg.gh
        val bgR = bg.r
        val bgG = bg.g
        val bgB = bg.b

        // Adaptive flattening blend: ultra-light on clean PDFs, smooth shadow lift on camera scans
        val flattenBlend = ((0.06f + 0.72f * bg.unevenScore) * (0.75f + 0.25f * strength)).coerceIn(0.05f, 0.88f)

        // Calibrated Magic Pro curve matching the bright, crisp, luminous Magic Color response:
        //  - Keeps shadows & dark photos rich (60 -> 64, never crushes 0..38)
        //  - Keeps midtones bright and clean (100 -> 119, 128 -> 156)
        //  - Deepens faded ink slightly while lifting off-white paper smoothly to #FFFFFF
        val gain = (1.24f + 0.22f * (strength - 0.6f)).coerceIn(1.22f, 1.44f)
        val offset = (-10f - 10f * (strength - 0.6f)).coerceIn(-20f, -8f)

        val lut = FloatArray(256) { i ->
            val base = (i * gain + offset).coerceIn(0f, 255f)
            val inkPull = (1f - smoothstep(10f, 95f, base)) * (5f * strength)
            val anchored = (base - inkPull).coerceAtLeast(0f)
            val paperLift = smoothstep(208f, 244f, anchored)
            (anchored + (255f - anchored) * paperLift * 0.85f).coerceIn(0f, 255f)
        }

        // Smooth continuous saturation boost (rich blue/red pens, stamps, charts, highlighters)
        val satFactor = (1.14f + 0.14f * (strength - 0.6f)).coerceIn(1.08f, 1.32f)
        // Subtle cool paper crispness matching the clean blue highlight balance
        val crispBlueLift = (2.8f * strength).coerceIn(1.5f, 4.5f)

        val scaleX = (gw - 1).toFloat() / (w - 1).coerceAtLeast(1)
        val scaleY = (gh - 1).toFloat() / (h - 1).coerceAtLeast(1)

        for (y in 0 until h) {
            val fy = y * scaleY
            val y0 = fy.toInt().coerceIn(0, gh - 1)
            val y1 = min(y0 + 1, gh - 1)
            val wy = fy - y0
            val wy0 = 1f - wy
            val gRow0 = y0 * gw
            val gRow1 = y1 * gw
            val rowOff = y * w

            for (x in 0 until w) {
                val fx = x * scaleX
                val x0 = fx.toInt().coerceIn(0, gw - 1)
                val x1 = min(x0 + 1, gw - 1)
                val wx = fx - x0
                val wx0 = 1f - wx

                val i00 = gRow0 + x0
                val i10 = gRow0 + x1
                val i01 = gRow1 + x0
                val i11 = gRow1 + x1

                val w00 = wx0 * wy0
                val w10 = wx * wy0
                val w01 = wx0 * wy
                val w11 = wx * wy

                val lBgR = bgR[i00] * w00 + bgR[i10] * w10 + bgR[i01] * w01 + bgR[i11] * w11
                val lBgG = bgG[i00] * w00 + bgG[i10] * w10 + bgG[i01] * w01 + bgG[i11] * w11
                val lBgB = bgB[i00] * w00 + bgB[i10] * w10 + bgB[i01] * w01 + bgB[i11] * w11

                val p = pixels[rowOff + x]
                val pr = ((p shr 16) and 0xFF).toFloat()
                val pg = ((p shr 8) and 0xFF).toFloat()
                val pb = (p and 0xFF).toFloat()

                // Softly blend normalized illumination back onto original pixel
                val normR = (pr * 255f / lBgR).coerceIn(0f, 255f)
                val normG = (pg * 255f / lBgG).coerceIn(0f, 255f)
                val normB = (pb * 255f / lBgB).coerceIn(0f, 255f)

                var r = pr + (normR - pr) * flattenBlend
                var g = pg + (normG - pg) * flattenBlend
                var b = pb + (normB - pb) * flattenBlend

                // Apply smooth contrast & paper-lift LUT per channel (prevents flat/muddy shifts and matches natural GPU curve)
                val lr = lut[r.toInt().coerceIn(0, 255)]
                val lg = lut[g.toInt().coerceIn(0, 255)]
                val lb = lut[b.toInt().coerceIn(0, 255)]

                // Subtle luminance-ratio blend keeps ink hues rich & faithful while delivering strong crisp contrast
                val origLum = 0.299f * r + 0.587f * g + 0.114f * b
                val mappedLum = lut[origLum.toInt().coerceIn(0, 255)]
                if (origLum > 1f) {
                    val ratio = mappedLum / origLum
                    val rr = (r * ratio).coerceIn(0f, 255f)
                    val rg = (g * ratio).coerceIn(0f, 255f)
                    val rb = (b * ratio).coerceIn(0f, 255f)
                    r = rr * 0.45f + lr * 0.55f
                    g = rg * 0.45f + lg * 0.55f
                    b = rb * 0.45f + lb * 0.55f
                } else {
                    r = lr
                    g = lg
                    b = lb
                }

                // Smooth vibrance boost (tapered off on bright neutral paper so white stays crisp & untinted)
                val lum = 0.299f * r + 0.587f * g + 0.114f * b
                val chroma = maxOf(r, g, b) - minOf(r, g, b)
                val neutralPaperWeight = smoothstep(218f, 246f, lum) * (1f - smoothstep(10f, 34f, chroma))
                val effectiveSat = 1f + (satFactor - 1f) * (1f - neutralPaperWeight)
                r = (lum + (r - lum) * effectiveSat).coerceIn(0f, 255f)
                g = (lum + (g - lum) * effectiveSat).coerceIn(0f, 255f)
                b = (lum + (b - lum) * effectiveSat).coerceIn(0f, 255f)

                // Softly lift bright near-neutral paper to pure clean white (smooth, zero speckling)
                if (neutralPaperWeight > 0.01f) {
                    val targetR = 255f
                    val targetG = 255f
                    val targetB = 255f
                    val lift = neutralPaperWeight * 0.78f
                    r += (targetR - r) * lift
                    g += (targetG - g) * lift
                    b += (targetB - b) * lift
                } else if (lum > 180f) {
                    b = (b + crispBlueLift * ((lum - 180f) / 75f)).coerceIn(0f, 255f)
                }

                val fr = r.toInt().coerceIn(0, 255)
                val fg = g.toInt().coerceIn(0, 255)
                val fb = b.toInt().coerceIn(0, 255)
                pixels[rowOff + x] = (0xFF shl 24) or (fr shl 16) or (fg shl 8) or fb
            }
        }

        // Gentle, halo-free micro-sharpening only on real ink edges (clean crisp letters, zero ringing)
        applyEdgeSafeUnsharpMask(pixels, w, h, amount = (0.24f * strength).coerceIn(0.10f, 0.36f), threshold = 13)
    }

    private fun applyLightenPro(
        pixels: IntArray,
        w: Int,
        h: Int,
        bg: LocalBgField,
        strength: Float,
    ) {
        val gw = bg.gw
        val gh = bg.gh
        val bgR = bg.r
        val bgG = bg.g
        val bgB = bg.b
        val blend = ((0.28f + 0.42f * bg.unevenScore) * strength).coerceIn(0.18f, 0.78f)
        val lift = 12f * strength

        val scaleX = (gw - 1).toFloat() / (w - 1).coerceAtLeast(1)
        val scaleY = (gh - 1).toFloat() / (h - 1).coerceAtLeast(1)

        for (y in 0 until h) {
            val fy = y * scaleY
            val y0 = fy.toInt().coerceIn(0, gh - 1)
            val y1 = min(y0 + 1, gh - 1)
            val wy = fy - y0
            val wy0 = 1f - wy
            val gRow0 = y0 * gw
            val gRow1 = y1 * gw
            val rowOff = y * w

            for (x in 0 until w) {
                val fx = x * scaleX
                val x0 = fx.toInt().coerceIn(0, gw - 1)
                val x1 = min(x0 + 1, gw - 1)
                val wx = fx - x0
                val wx0 = 1f - wx

                val i00 = gRow0 + x0
                val i10 = gRow0 + x1
                val i01 = gRow1 + x0
                val i11 = gRow1 + x1
                val w00 = wx0 * wy0
                val w10 = wx * wy0
                val w01 = wx0 * wy
                val w11 = wx * wy

                val lBgR = bgR[i00] * w00 + bgR[i10] * w10 + bgR[i01] * w01 + bgR[i11] * w11
                val lBgG = bgG[i00] * w00 + bgG[i10] * w10 + bgG[i01] * w01 + bgG[i11] * w11
                val lBgB = bgB[i00] * w00 + bgB[i10] * w10 + bgB[i01] * w01 + bgB[i11] * w11

                val p = pixels[rowOff + x]
                val pr = ((p shr 16) and 0xFF).toFloat()
                val pg = ((p shr 8) and 0xFF).toFloat()
                val pb = (p and 0xFF).toFloat()

                val normR = (pr * 255f / lBgR).coerceIn(0f, 255f)
                val normG = (pg * 255f / lBgG).coerceIn(0f, 255f)
                val normB = (pb * 255f / lBgB).coerceIn(0f, 255f)

                val nr = (pr + (normR - pr) * blend + lift).toInt().coerceIn(0, 255)
                val ng = (pg + (normG - pg) * blend + lift).toInt().coerceIn(0, 255)
                val nb = (pb + (normB - pb) * blend + lift).toInt().coerceIn(0, 255)
                pixels[rowOff + x] = (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
            }
        }
    }

    private fun applyGrayscalePro(
        pixels: IntArray,
        w: Int,
        h: Int,
        bg: LocalBgField,
        strength: Float,
    ) {
        val gw = bg.gw
        val gh = bg.gh
        val bgR = bg.r
        val bgG = bg.g
        val bgB = bg.b
        val flattenBlend = ((0.18f + 0.68f * bg.unevenScore) * (0.75f + 0.25f * strength)).coerceIn(0.15f, 0.88f)
        val blackPt = (10f + 10f * (strength - 0.6f)).coerceIn(4f, 24f)
        val whitePt = (246f - 18f * strength).coerceIn(214f, 238f)
        val invRange = 255f / (whitePt - blackPt).coerceAtLeast(160f)

        val scaleX = (gw - 1).toFloat() / (w - 1).coerceAtLeast(1)
        val scaleY = (gh - 1).toFloat() / (h - 1).coerceAtLeast(1)

        for (y in 0 until h) {
            val fy = y * scaleY
            val y0 = fy.toInt().coerceIn(0, gh - 1)
            val y1 = min(y0 + 1, gh - 1)
            val wy = fy - y0
            val wy0 = 1f - wy
            val gRow0 = y0 * gw
            val gRow1 = y1 * gw
            val rowOff = y * w

            for (x in 0 until w) {
                val fx = x * scaleX
                val x0 = fx.toInt().coerceIn(0, gw - 1)
                val x1 = min(x0 + 1, gw - 1)
                val wx = fx - x0
                val wx0 = 1f - wx

                val i00 = gRow0 + x0
                val i10 = gRow0 + x1
                val i01 = gRow1 + x0
                val i11 = gRow1 + x1
                val w00 = wx0 * wy0
                val w10 = wx * wy0
                val w01 = wx0 * wy
                val w11 = wx * wy

                val lBgLum = 0.299f * (bgR[i00] * w00 + bgR[i10] * w10 + bgR[i01] * w01 + bgR[i11] * w11) +
                    0.587f * (bgG[i00] * w00 + bgG[i10] * w10 + bgG[i01] * w01 + bgG[i11] * w11) +
                    0.114f * (bgB[i00] * w00 + bgB[i10] * w10 + bgB[i01] * w01 + bgB[i11] * w11)

                val p = pixels[rowOff + x]
                val lum = 0.299f * ((p shr 16) and 0xFF) + 0.587f * ((p shr 8) and 0xFF) + 0.114f * (p and 0xFF)
                val normLum = (lum * 255f / lBgLum.coerceAtLeast(80f)).coerceIn(0f, 255f)
                val blended = lum + (normLum - lum) * flattenBlend
                val v = ((blended - blackPt) * invRange).toInt().coerceIn(0, 255)
                pixels[rowOff + x] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
            }
        }
        applyEdgeSafeUnsharpMask(pixels, w, h, amount = (0.22f * strength).coerceIn(0.10f, 0.34f), threshold = 12)
    }

    /**
     * Smooth anti-aliased high-contrast B&W scan for crisp print-like text.
     */
    private fun applyAdaptiveBwPro(
        pixels: IntArray,
        w: Int,
        h: Int,
        bg: LocalBgField,
        strength: Float,
    ) {
        val gw = bg.gw
        val gh = bg.gh
        val bgR = bg.r
        val bgG = bg.g
        val bgB = bg.b
        val thresh = (176f + (strength - 1f) * 24f).coerceIn(142f, 210f)
        val band = 28f
        val lo = thresh - band
        val hi = thresh + band

        val scaleX = (gw - 1).toFloat() / (w - 1).coerceAtLeast(1)
        val scaleY = (gh - 1).toFloat() / (h - 1).coerceAtLeast(1)

        for (y in 0 until h) {
            val fy = y * scaleY
            val y0 = fy.toInt().coerceIn(0, gh - 1)
            val y1 = min(y0 + 1, gh - 1)
            val wy = fy - y0
            val wy0 = 1f - wy
            val gRow0 = y0 * gw
            val gRow1 = y1 * gw
            val rowOff = y * w

            for (x in 0 until w) {
                val fx = x * scaleX
                val x0 = fx.toInt().coerceIn(0, gw - 1)
                val x1 = min(x0 + 1, gw - 1)
                val wx = fx - x0
                val wx0 = 1f - wx

                val i00 = gRow0 + x0
                val i10 = gRow0 + x1
                val i01 = gRow1 + x0
                val i11 = gRow1 + x1
                val w00 = wx0 * wy0
                val w10 = wx * wy0
                val w01 = wx0 * wy
                val w11 = wx * wy

                val lBgLum = 0.299f * (bgR[i00] * w00 + bgR[i10] * w10 + bgR[i01] * w01 + bgR[i11] * w11) +
                    0.587f * (bgG[i00] * w00 + bgG[i10] * w10 + bgG[i01] * w01 + bgG[i11] * w11) +
                    0.114f * (bgB[i00] * w00 + bgB[i10] * w10 + bgB[i01] * w01 + bgB[i11] * w11)

                val p = pixels[rowOff + x]
                val lum = 0.299f * ((p shr 16) and 0xFF) + 0.587f * ((p shr 8) and 0xFF) + 0.114f * (p and 0xFF)
                val norm = (lum * 255f / lBgLum.coerceAtLeast(80f)).coerceIn(0f, 255f)
                val v = (smoothstep(lo, hi, norm) * 255f).toInt().coerceIn(0, 255)
                pixels[rowOff + x] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
            }
        }
    }

    /**
     * Subtle thresholded 3x3 luminance unsharp mask: sharpens ink edges without halos or noise.
     */
    private fun applyEdgeSafeUnsharpMask(
        pixels: IntArray,
        w: Int,
        h: Int,
        amount: Float,
        threshold: Int,
    ) {
        if (w < 3 || h < 3 || amount <= 0.01f) return
        val lum = IntArray(w * h)
        for (i in pixels.indices) {
            val p = pixels[i]
            lum[i] = ((p shr 16) and 0xFF) * 77 + ((p shr 8) and 0xFF) * 150 + (p and 0xFF) * 29 shr 8
        }

        val amountInt = (amount * 256f).toInt()
        for (y in 1 until h - 1) {
            val rPrev = (y - 1) * w
            val rCur = y * w
            val rNext = (y + 1) * w
            for (x in 1 until w - 1) {
                val c = lum[rCur + x]
                val blur = (
                    lum[rPrev + x - 1] + (lum[rPrev + x] shl 1) + lum[rPrev + x + 1] +
                        (lum[rCur + x - 1] shl 1) + (c shl 2) + (lum[rCur + x + 1] shl 1) +
                        lum[rNext + x - 1] + (lum[rNext + x] shl 1) + lum[rNext + x + 1]
                    ) shr 4
                val diff = c - blur
                if (abs(diff) <= threshold) continue

                val delta = ((diff * amountInt) shr 8).coerceIn(-22, 22)
                val p = pixels[rCur + x]
                val pr = (((p shr 16) and 0xFF) + delta).coerceIn(0, 255)
                val pg = (((p shr 8) and 0xFF) + delta).coerceIn(0, 255)
                val pb = ((p and 0xFF) + delta).coerceIn(0, 255)
                pixels[rCur + x] = (0xFF shl 24) or (pr shl 16) or (pg shl 8) or pb
            }
        }
    }
}
