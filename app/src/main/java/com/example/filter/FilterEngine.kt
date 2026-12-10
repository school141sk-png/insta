package com.example.filter

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.util.LruCache
import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.example.model.FilterSpec
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min
import androidx.compose.ui.graphics.ColorMatrix as ComposeColorMatrix

object FilterEngine {

    private val imageCache = object : LruCache<String, ImageBitmap>(48) {}

    fun buildAndroidColorMatrix(spec: FilterSpec): ColorMatrix {
        // 1. Contrast + Fade (matte black-point lift) + Brightness
        val contrast = spec.contrast.coerceIn(0.5f, 2.0f)
        val fadeLift = spec.fade.coerceIn(0f, 1f) * 42f
        val brightnessShift = spec.brightness.coerceIn(-1f, 1f) * 85f
        val contrastOffset = 128f * (1f - contrast) + brightnessShift + fadeLift
        val effectiveContrast = contrast * (1f - spec.fade.coerceIn(0f, 1f) * 0.22f)

        val toneMatrix = ColorMatrix(
            floatArrayOf(
                effectiveContrast, 0f, 0f, 0f, contrastOffset,
                0f, effectiveContrast, 0f, 0f, contrastOffset,
                0f, 0f, effectiveContrast, 0f, contrastOffset,
                0f, 0f, 0f, 1f, 0f
            )
        )

        // 2. Saturation
        val satMatrix = ColorMatrix().apply {
            setSaturation(spec.saturation.coerceIn(0f, 2f))
        }
        toneMatrix.postConcat(satMatrix)

        // 3. Warmth (Red vs Blue balance) & Tint (Green vs Magenta balance)
        val warmth = spec.warmth.coerceIn(-1f, 1f)
        val tint = spec.tint.coerceIn(-1f, 1f)
        val rScale = 1f + warmth * 0.18f + tint * 0.07f
        val gScale = 1f - tint * 0.16f + warmth * 0.03f
        val bScale = 1f - warmth * 0.18f + tint * 0.07f
        val rShift = warmth * 16f
        val bShift = -warmth * 16f

        val colorBalanceMatrix = ColorMatrix(
            floatArrayOf(
                rScale, 0f, 0f, 0f, rShift,
                0f, gScale, 0f, 0f, 0f,
                0f, 0f, bScale, 0f, bShift,
                0f, 0f, 0f, 1f, 0f
            )
        )
        toneMatrix.postConcat(colorBalanceMatrix)

        return toneMatrix
    }

    fun buildComposeColorMatrix(spec: FilterSpec): ComposeColorMatrix {
        return ComposeColorMatrix(buildAndroidColorMatrix(spec).array)
    }

    fun bakeFilterToBitmap(source: Bitmap, spec: FilterSpec): Bitmap {
        val width = source.width
        val height = source.height
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(buildAndroidColorMatrix(spec))
        }
        canvas.drawBitmap(source, 0f, 0f, paint)

        val vignette = spec.vignette.coerceIn(0f, 1f)
        if (vignette > 0.01f) {
            val cx = width / 2f
            val cy = height / 2f
            val radius = max(width, height) * 0.72f
            val edgeAlpha = (vignette * 215f).toInt().coerceIn(0, 230)
            val edgeColor = (edgeAlpha shl 24)
            val gradient = RadialGradient(
                cx,
                cy,
                radius.coerceAtLeast(1f),
                intArrayOf(0x00000000, 0x00000000, edgeColor),
                floatArrayOf(0f, 0.48f, 1f),
                Shader.TileMode.CLAMP
            )
            val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = gradient
            }
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), vignettePaint)
        }
        return output
    }

    fun encodeBitmapToBase64Jpeg(bitmap: Bitmap, maxBase64Chars: Int = 460_000): String {
        var working = scaleDownIfNeeded(bitmap, 900)
        var quality = 86
        var encoded = compressToBase64(working, quality)

        while (encoded.length > maxBase64Chars && quality > 48) {
            quality -= 10
            encoded = compressToBase64(working, quality)
        }
        while (encoded.length > maxBase64Chars && max(working.width, working.height) > 420) {
            val nextMax = (max(working.width, working.height) * 0.75f).toInt()
            working = scaleDownIfNeeded(working, nextMax)
            encoded = compressToBase64(working, 72)
        }
        return encoded
    }

    private fun compressToBase64(bitmap: Bitmap, quality: Int): String {
        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, stream)
        return Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
    }

    fun decodeBase64ToImageBitmap(cacheKey: String, base64: String): ImageBitmap? {
        if (base64.isBlank()) return null
        imageCache.get(cacheKey)?.let { return it }
        return try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            val imageBitmap = bitmap.asImageBitmap()
            imageCache.put(cacheKey, imageBitmap)
            imageBitmap
        } catch (_: Exception) {
            null
        }
    }

    fun loadScaledBitmapFromUri(context: Context, uri: Uri, maxDim: Int = 1080): Bitmap? {
        return try {
            val rawBitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val w = info.size.width
                    val h = info.size.height
                    val longest = max(w, h)
                    if (longest > maxDim) {
                        val scale = maxDim.toFloat() / longest.toFloat()
                        decoder.setTargetSize(
                            (w * scale).toInt().coerceAtLeast(1),
                            (h * scale).toInt().coerceAtLeast(1)
                        )
                    }
                }
            } else {
                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, options)
                }
                val longest = max(options.outWidth, options.outHeight)
                var sampleSize = 1
                while (longest / sampleSize > maxDim * 2) {
                    sampleSize *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, decodeOpts)
                }
            }
            rawBitmap?.let { scaleDownIfNeeded(it, maxDim) }
        } catch (_: Exception) {
            null
        }
    }

    fun loadScaledBitmapFromDrawable(
        context: Context,
        @DrawableRes resId: Int,
        maxDim: Int = 1080
    ): Bitmap? {
        return try {
            val options = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bitmap = BitmapFactory.decodeResource(context.resources, resId, options) ?: return null
            scaleDownIfNeeded(bitmap, maxDim)
        } catch (_: Exception) {
            null
        }
    }

    fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val longest = max(w, h)
        if (longest <= maxDim || w <= 0 || h <= 0) return bitmap
        val ratio = maxDim.toFloat() / longest.toFloat()
        val targetW = max(1, (w * ratio).toInt())
        val targetH = max(1, (h * ratio).toInt())
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    fun createThumbnail(bitmap: Bitmap, sizePx: Int = 140): Bitmap {
        val side = min(bitmap.width, bitmap.height)
        val x = (bitmap.width - side) / 2
        val y = (bitmap.height - side) / 2
        val square = Bitmap.createBitmap(bitmap, x, y, side, side)
        return Bitmap.createScaledBitmap(square, sizePx, sizePx, true)
    }
}
