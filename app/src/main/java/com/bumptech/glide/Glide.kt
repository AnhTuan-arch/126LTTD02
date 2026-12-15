@file:Suppress("SpellCheckingInspection", "unused")

package com.bumptech.glide

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.view.View
import android.widget.ImageView
import androidx.annotation.DrawableRes
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.Executors
import kotlin.math.cos
import kotlin.math.sin

/**
 * Bộ tải ảnh mạng đa luồng (`Glide`) hỗ trợ:
 * 1. Tải trực tiếp URL ảnh thật (`.jpg`, `.png`, `.webp`) qua HTTPS kèm User-Agent chuẩn trình duyệt.
 * 2. Bộ nhớ đệm 2 tầng: RAM (`LruCache` theo KB) + Ổ đĩa (`cacheDir/real_hw_img_cache/`) giúp lướt danh sách & ViewPager2 mượt 60fps.
 * 3. Hỗ trợ đầy đủ `.placeholder(...)` và `.error(...)` + Hình minh họa phần cứng dự phòng khi thiết bị mất mạng.
 */
object Glide {

    private val maxMemoryKb = (Runtime.getRuntime().maxMemory() / 1024).toInt()
    private val cacheSizeKb = (maxMemoryKb / 8).coerceAtLeast(8 * 1024)

    private val bitmapCache = object : LruCache<String, Bitmap>(cacheSizeKb) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return (value.byteCount / 1024).coerceAtLeast(1)
        }
    }

    private val activeTargets = Collections.synchronizedMap(WeakHashMap<ImageView, String>())
    private val ioExecutor = Executors.newFixedThreadPool(6)
    private val mainHandler = Handler(Looper.getMainLooper())

    fun with(view: View): RequestManager = RequestManager(view.context.applicationContext)

    fun with(context: Context): RequestManager = RequestManager(context.applicationContext)

    class RequestManager(private val context: Context) {

        fun load(url: String?): RequestBuilder = RequestBuilder(context, url)

        fun clear(imageView: ImageView) {
            activeTargets.remove(imageView)
            imageView.setImageDrawable(null)
        }
    }

    class RequestBuilder(
        private val context: Context,
        private val url: String?
    ) {
        @DrawableRes
        private var placeholderRes: Int = 0

        @DrawableRes
        private var errorRes: Int = 0

        fun placeholder(@DrawableRes resId: Int): RequestBuilder {
            this.placeholderRes = resId
            return this
        }

        fun error(@DrawableRes resId: Int): RequestBuilder {
            this.errorRes = resId
            return this
        }

        fun centerCrop(): RequestBuilder = this

        fun into(imageView: ImageView) {
            val rawUrl = url?.trim().orEmpty()
            val fallbackRes = if (errorRes != 0) errorRes else placeholderRes

            if (rawUrl.isEmpty()) {
                activeTargets.remove(imageView)
                if (fallbackRes != 0) {
                    imageView.setImageResource(fallbackRes)
                } else {
                    imageView.setImageBitmap(renderPreviewBitmap("PC PARTS"))
                }
                return
            }

            val isRealRemoteImage =
                (rawUrl.startsWith("https://", ignoreCase = true) || rawUrl.startsWith("http://", ignoreCase = true)) &&
                    !rawUrl.contains("placehold.co", ignoreCase = true)

            if (!isRealRemoteImage) {
                activeTargets.remove(imageView)
                val label = extractLabel(rawUrl)
                val cacheKey = "illus|$label"
                val cached = bitmapCache.get(cacheKey)
                if (cached != null && !cached.isRecycled) {
                    imageView.setImageBitmap(cached)
                    return
                }
                val generated = renderHardwareThumbnail(label)
                bitmapCache.put(cacheKey, generated)
                imageView.setImageBitmap(generated)
                return
            }

            // 1. Kiểm tra RAM Cache tức thì
            val memCached = bitmapCache.get(rawUrl)
            if (memCached != null && !memCached.isRecycled) {
                activeTargets.remove(imageView)
                imageView.setImageBitmap(memCached)
                return
            }

            // 2. Hiện Placeholder ngay trong lúc tải để không bao giờ bị ô trắng trống
            activeTargets[imageView] = rawUrl
            if (placeholderRes != 0) {
                imageView.setImageResource(placeholderRes)
            } else {
                val quickLabel = extractLabel(rawUrl)
                imageView.setImageBitmap(renderPreviewBitmap(quickLabel))
            }

            // 3. Tải ngầm từ Disk Cache hoặc HTTPS CDN
            ioExecutor.execute {
                val downloaded = loadFromDiskOrNetwork(context, rawUrl)
                if (downloaded != null && !downloaded.isRecycled) {
                    bitmapCache.put(rawUrl, downloaded)
                    mainHandler.post {
                        if (activeTargets[imageView] == rawUrl) {
                            activeTargets.remove(imageView)
                            imageView.setImageBitmap(downloaded)
                        }
                    }
                } else {
                    val fallbackBmp = if (fallbackRes == 0) renderPreviewBitmap(extractLabel(rawUrl)) else null
                    mainHandler.post {
                        if (activeTargets[imageView] == rawUrl) {
                            activeTargets.remove(imageView)
                            if (fallbackRes != 0) {
                                imageView.setImageResource(fallbackRes)
                            } else if (fallbackBmp != null) {
                                imageView.setImageBitmap(fallbackBmp)
                            }
                        }
                    }
                }
            }
        }

        private fun loadFromDiskOrNetwork(ctx: Context, targetUrl: String): Bitmap? {
            return try {
                val cacheDir = File(ctx.cacheDir, "real_hw_img_cache").apply {
                    if (!exists()) mkdirs()
                }
                val diskFile = File(cacheDir, sha256Key(targetUrl) + ".img")
                if (diskFile.exists() && diskFile.length() > 256L) {
                    decodeSampledFile(diskFile, maxDim = 960)?.let { return it }
                }

                val bytes = downloadImageBytes(targetUrl) ?: return null
                if (bytes.size < 256) return null

                val tmp = File(cacheDir, diskFile.name + ".tmp")
                tmp.writeBytes(bytes)
                if (diskFile.exists()) diskFile.delete()
                tmp.renameTo(diskFile)

                decodeSampledFile(diskFile, maxDim = 960)
                    ?: BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            } catch (_: Exception) {
                null
            }
        }

        private fun downloadImageBytes(initialUrl: String): ByteArray? {
            var currentUrl = initialUrl
            repeat(4) {
                val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = true
                    connectTimeout = 8_000
                    readTimeout = 12_000
                    setRequestProperty(
                        "User-Agent",
                        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
                    )
                    setRequestProperty("Accept", "image/webp,image/apng,image/*,*/*;q=0.8")
                }
                try {
                    val code = conn.responseCode
                    if (code in 300..399) {
                        val loc = conn.getHeaderField("Location")?.trim().orEmpty()
                        conn.disconnect()
                        if (loc.isEmpty()) return null
                        currentUrl = if (loc.startsWith("//")) "https:$loc"
                        else if (loc.startsWith("http")) loc
                        else URL(URL(currentUrl), loc).toString()
                        return@repeat
                    }
                    if (code !in 200..299) {
                        conn.disconnect()
                        return null
                    }
                    val bytes = conn.inputStream.use { it.readBytes() }
                    conn.disconnect()
                    return bytes
                } catch (_: Exception) {
                    conn.disconnect()
                    return null
                }
            }
            return null
        }

        private fun decodeSampledFile(file: File, maxDim: Int): Bitmap? {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sample = 1
            while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            return BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
        }

        private fun sha256Key(input: String): String {
            val md = MessageDigest.getInstance("SHA-256")
            return md.digest(input.toByteArray(Charsets.UTF_8))
                .take(16)
                .joinToString("") { "%02x".format(it) }
        }

        private fun extractLabel(rawUrl: String): String {
            return try {
                val queryText = Uri.parse(rawUrl).getQueryParameter("text")
                if (!queryText.isNullOrBlank()) {
                    URLDecoder.decode(queryText, "UTF-8")
                } else {
                    rawUrl.substringAfterLast('/')
                        .substringBeforeLast('.')
                        .replace('-', ' ')
                        .replace('_', ' ')
                        .take(16)
                        .ifBlank { "PC PART" }
                }
            } catch (_: Exception) {
                "PC PART"
            }
        }

        fun renderPreviewBitmap(label: String): Bitmap {
            val cacheKey = "preview|$label"
            bitmapCache.get(cacheKey)?.takeIf { !it.isRecycled }?.let { return it }
            return renderHardwareThumbnail(label).also { bitmapCache.put(cacheKey, it) }
        }

        private fun renderHardwareThumbnail(label: String): Bitmap {
            val width = 280
            val height = 220
            val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)

            val upper = label.uppercase()
            val (startColor, endColor, accentColor) = pickPalette(upper)

            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, width.toFloat(), height.toFloat(),
                    startColor, endColor, Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

            val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                alpha = 18
                strokeWidth = 1.5f
            }
            for (x in 28 until width step 36) {
                canvas.drawLine(x.toFloat(), 0f, x.toFloat(), height.toFloat(), gridPaint)
            }
            for (y in 24 until height step 36) {
                canvas.drawLine(0f, y.toFloat(), width.toFloat(), y.toFloat(), gridPaint)
            }

            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentColor
                alpha = 45
            }
            canvas.drawCircle(width / 2f, height * 0.40f, 64f, glowPaint)

            when {
                upper.contains("I5") || upper.contains("I7") || upper.contains("I9") || upper.contains("RYZEN") ->
                    drawCpuIllustration(canvas, width / 2f, height * 0.39f, accentColor, upper.contains("RYZEN"))
                upper.contains("RTX") || upper.contains("RX ") || upper.contains("GTX") ->
                    drawGpuIllustration(canvas, width / 2f, height * 0.39f, accentColor)
                upper.contains("DDR") || upper.contains("FURY") ->
                    drawRamIllustration(canvas, width / 2f, height * 0.39f, accentColor)
                upper.contains("B660") || upper.contains("B760") || upper.contains("Z790") ||
                    upper.contains("B650") || upper.contains("X670") || upper.contains("B550") ->
                    drawMainboardIllustration(canvas, width / 2f, height * 0.39f, accentColor)
                upper.contains("W") && upper.any { it.isDigit() } ->
                    drawPsuIllustration(canvas, width / 2f, height * 0.39f, accentColor, label)
                upper.contains("980") || upper.contains("990") || upper.contains("NV2") || upper.contains("SN770") ->
                    drawSsdIllustration(canvas, width / 2f, height * 0.39f, accentColor)
                upper.contains("AK400") || upper.contains("212") || upper.contains("PA120") || upper.contains("KRAKEN") ->
                    drawCoolerIllustration(canvas, width / 2f, height * 0.39f, accentColor)
                else ->
                    drawCaseIllustration(canvas, width / 2f, height * 0.39f, accentColor)
            }

            val pillRect = RectF(16f, height - 54f, width - 16f, height - 12f)
            val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(150, 8, 12, 24)
            }
            canvas.drawRoundRect(pillRect, 14f, 14f, pillPaint)

            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.5f
                color = accentColor
                alpha = 140
            }
            canvas.drawRoundRect(pillRect, 14f, 14f, borderPaint)

            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textSize = if (label.length > 13) 20f else 23f
            }
            val displayLabel = if (label.length > 17) label.take(16) + "…" else label
            val textY = pillRect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText(displayLabel, pillRect.centerX(), textY, textPaint)

            return bmp
        }

        private fun drawCpuIllustration(canvas: Canvas, cx: Float, cy: Float, accent: Int, isAmd: Boolean) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.color = Color.parseColor("#FACC15")
            for (i in -3..3) {
                val offset = i * 11f
                canvas.drawRect(cx - 52f, cy + offset - 2f, cx - 44f, cy + offset + 2f, p)
                canvas.drawRect(cx + 44f, cy + offset - 2f, cx + 52f, cy + offset + 2f, p)
                canvas.drawRect(cx + offset - 2f, cy - 52f, cx + offset + 2f, cy - 44f, p)
                canvas.drawRect(cx + offset - 2f, cy + 44f, cx + offset + 2f, cy + 52f, p)
            }
            p.color = if (isAmd) Color.parseColor("#065F46") else Color.parseColor("#1E3A8A")
            canvas.drawRoundRect(RectF(cx - 44f, cy - 44f, cx + 44f, cy + 44f), 10f, 10f, p)
            p.color = Color.parseColor("#E2E8F0")
            canvas.drawRoundRect(RectF(cx - 33f, cy - 33f, cx + 33f, cy + 33f), 8f, 8f, p)
            p.color = if (isAmd) Color.parseColor("#EA580C") else Color.parseColor("#2563EB")
            canvas.drawRoundRect(RectF(cx - 20f, cy - 12f, cx + 20f, cy + 12f), 5f, 5f, p)
            p.color = Color.WHITE
            p.textAlign = Paint.Align.CENTER
            p.typeface = Typeface.DEFAULT_BOLD
            p.textSize = 13f
            canvas.drawText(if (isAmd) "RYZEN" else "CORE", cx, cy + 4.5f, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = 2f
            p.color = accent
            canvas.drawRoundRect(RectF(cx - 44f, cy - 44f, cx + 44f, cy + 44f), 10f, 10f, p)
        }

        private fun drawGpuIllustration(canvas: Canvas, cx: Float, cy: Float, accent: Int) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.color = Color.parseColor("#1E293B")
            val body = RectF(cx - 72f, cy - 36f, cx + 72f, cy + 34f)
            canvas.drawRoundRect(body, 10f, 10f, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = 2.5f
            p.color = accent
            canvas.drawRoundRect(body, 10f, 10f, p)
            p.style = Paint.Style.FILL
            p.color = Color.parseColor("#FACC15")
            canvas.drawRect(cx - 48f, cy + 34f, cx + 20f, cy + 40f, p)
            for (fanX in listOf(cx - 34f, cx + 34f)) {
                p.color = Color.parseColor("#0F172A")
                canvas.drawCircle(fanX, cy - 1f, 24f, p)
                p.style = Paint.Style.STROKE
                p.strokeWidth = 2f
                p.color = accent
                canvas.drawCircle(fanX, cy - 1f, 24f, p)
                for (a in 0 until 360 step 60) {
                    val rad = Math.toRadians(a.toDouble())
                    canvas.drawLine(
                        fanX, cy - 1f,
                        fanX + (20f * cos(rad)).toFloat(),
                        cy - 1f + (20f * sin(rad)).toFloat(),
                        p
                    )
                }
                p.style = Paint.Style.FILL
                p.color = accent
                canvas.drawCircle(fanX, cy - 1f, 6f, p)
            }
        }

        private fun drawRamIllustration(canvas: Canvas, cx: Float, cy: Float, accent: Int) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            for ((dx, dy) in listOf(-8f to -10f, 8f to 10f)) {
                val left = cx - 64f + dx
                val right = cx + 64f + dx
                val top = cy - 22f + dy
                val bottom = cy + 16f + dy
                p.shader = LinearGradient(
                    left, top, right, top,
                    intArrayOf(Color.parseColor("#EC4899"), Color.parseColor("#38BDF8"), Color.parseColor("#4ADE80")),
                    null, Shader.TileMode.CLAMP
                )
                canvas.drawRoundRect(RectF(left + 4f, top - 7f, right - 4f, top + 3f), 4f, 4f, p)
                p.shader = null
                p.color = Color.parseColor("#1E293B")
                canvas.drawRoundRect(RectF(left, top, right, bottom), 6f, 6f, p)
                p.style = Paint.Style.STROKE
                p.strokeWidth = 2f
                p.color = accent
                canvas.drawRoundRect(RectF(left, top, right, bottom), 6f, 6f, p)
                p.style = Paint.Style.FILL
                p.color = Color.parseColor("#334155")
                for (i in 0..3) {
                    val chipL = left + 14f + i * 26f
                    canvas.drawRect(chipL, top + 8f, chipL + 18f, bottom - 6f, p)
                }
                p.color = Color.parseColor("#FACC15")
                canvas.drawRect(left + 10f, bottom, right - 10f, bottom + 5f, p)
            }
        }

        private fun drawMainboardIllustration(canvas: Canvas, cx: Float, cy: Float, accent: Int) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val board = RectF(cx - 50f, cy - 46f, cx + 50f, cy + 46f)
            p.color = Color.parseColor("#0F172A")
            canvas.drawRoundRect(board, 8f, 8f, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = 2f
            p.color = accent
            canvas.drawRoundRect(board, 8f, 8f, p)
            p.style = Paint.Style.FILL
            p.color = Color.parseColor("#475569")
            canvas.drawRoundRect(RectF(cx - 42f, cy - 38f, cx - 26f, cy + 2f), 4f, 4f, p)
            p.color = Color.parseColor("#CBD5E1")
            canvas.drawRect(cx - 18f, cy - 30f, cx + 8f, cy - 4f, p)
            p.color = accent
            for (i in 0..3) {
                val x = cx + 16f + i * 6f
                canvas.drawRect(x, cy - 36f, x + 3f, cy + 2f, p)
            }
            p.color = Color.parseColor("#94A3B8")
            canvas.drawRect(cx - 38f, cy + 12f, cx + 24f, cy + 18f, p)
            canvas.drawRect(cx - 38f, cy + 26f, cx + 24f, cy + 31f, p)
            p.color = accent
            canvas.drawRoundRect(RectF(cx + 12f, cy + 12f, cx + 40f, cy + 36f), 4f, 4f, p)
        }

        private fun drawSsdIllustration(canvas: Canvas, cx: Float, cy: Float, accent: Int) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val pcb = RectF(cx - 68f, cy - 22f, cx + 68f, cy + 22f)
            p.color = Color.parseColor("#0F172A")
            canvas.drawRoundRect(pcb, 6f, 6f, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = 2f
            p.color = accent
            canvas.drawRoundRect(pcb, 6f, 6f, p)
            p.style = Paint.Style.FILL
            p.color = Color.parseColor("#FACC15")
            canvas.drawRect(cx - 73f, cy - 14f, cx - 66f, cy + 14f, p)
            p.color = Color.parseColor("#CBD5E1")
            canvas.drawRect(cx - 52f, cy - 12f, cx - 28f, cy + 12f, p)
            p.color = Color.parseColor("#1E293B")
            canvas.drawRect(cx - 18f, cy - 14f, cx + 18f, cy + 14f, p)
            canvas.drawRect(cx + 24f, cy - 14f, cx + 56f, cy + 14f, p)
            p.color = accent
            canvas.drawRect(cx - 16f, cy - 4f, cx + 54f, cy + 4f, p)
        }

        private fun drawPsuIllustration(canvas: Canvas, cx: Float, cy: Float, accent: Int, label: String) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val box = RectF(cx - 58f, cy - 38f, cx + 58f, cy + 38f)
            p.color = Color.parseColor("#1E293B")
            canvas.drawRoundRect(box, 10f, 10f, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = 2.5f
            p.color = accent
            canvas.drawRoundRect(box, 10f, 10f, p)
            p.strokeWidth = 1.8f
            canvas.drawCircle(cx - 20f, cy, 24f, p)
            canvas.drawCircle(cx - 20f, cy, 14f, p)
            p.style = Paint.Style.FILL
            p.color = Color.parseColor("#F59E0B")
            canvas.drawRoundRect(RectF(cx + 12f, cy - 18f, cx + 48f, cy + 18f), 6f, 6f, p)
            p.color = Color.BLACK
            p.textAlign = Paint.Align.CENTER
            p.typeface = Typeface.DEFAULT_BOLD
            p.textSize = 11f
            canvas.drawText("80+", cx + 30f, cy - 2f, p)
            canvas.drawText(label.take(5), cx + 30f, cy + 11f, p)
        }

        private fun drawCaseIllustration(canvas: Canvas, cx: Float, cy: Float, accent: Int) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val chassis = RectF(cx - 38f, cy - 46f, cx + 38f, cy + 46f)
            p.color = Color.parseColor("#1E293B")
            canvas.drawRoundRect(chassis, 8f, 8f, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = 2f
            p.color = accent
            canvas.drawRoundRect(chassis, 8f, 8f, p)
            p.style = Paint.Style.FILL
            p.color = Color.parseColor("#0F172A")
            canvas.drawRect(cx - 30f, cy - 38f, cx + 14f, cy + 36f, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = 2.5f
            val colors = listOf("#38BDF8", "#A855F7", "#4ADE80")
            for (i in 0..2) {
                p.color = Color.parseColor(colors[i])
                canvas.drawCircle(cx + 25f, cy - 24f + i * 24f, 8f, p)
            }
        }

        private fun drawCoolerIllustration(canvas: Canvas, cx: Float, cy: Float, accent: Int) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.color = Color.parseColor("#94A3B8")
            for (i in -4..4) {
                val y = cy + i * 7f - 4f
                canvas.drawRect(cx - 38f, y, cx + 38f, y + 4f, p)
            }
            p.color = Color.parseColor("#0F172A")
            canvas.drawCircle(cx, cy - 2f, 26f, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = 2.5f
            p.color = accent
            canvas.drawCircle(cx, cy - 2f, 26f, p)
            p.style = Paint.Style.FILL
            p.color = Color.parseColor("#EA580C")
            for (i in -2..2) {
                val x = cx + i * 11f
                canvas.drawRect(x - 2f, cy + 28f, x + 2f, cy + 44f, p)
            }
        }

        private fun pickPalette(upper: String): Triple<Int, Int, Int> {
            return when {
                upper.contains("I5") || upper.contains("I7") || upper.contains("Z790") || upper.contains("B760") || upper.contains("B660") ->
                    Triple(Color.parseColor("#0F172A"), Color.parseColor("#1D4ED8"), Color.parseColor("#38BDF8"))
                upper.contains("RYZEN") || upper.contains("RX") || upper.contains("B650") || upper.contains("X670") || upper.contains("B550") ->
                    Triple(Color.parseColor("#1F122B"), Color.parseColor("#991B1B"), Color.parseColor("#F97316"))
                upper.contains("RTX") ->
                    Triple(Color.parseColor("#06281E"), Color.parseColor("#15803D"), Color.parseColor("#4ADE80"))
                upper.contains("DDR") || upper.contains("FURY") ->
                    Triple(Color.parseColor("#1E1B4B"), Color.parseColor("#4338CA"), Color.parseColor("#818CF8"))
                upper.contains("W") && upper.any { it.isDigit() } ->
                    Triple(Color.parseColor("#27170A"), Color.parseColor("#B45309"), Color.parseColor("#FBBF24"))
                else ->
                    Triple(Color.parseColor("#0F172A"), Color.parseColor("#0F766E"), Color.parseColor("#2DD4BF"))
            }
        }
    }
}
