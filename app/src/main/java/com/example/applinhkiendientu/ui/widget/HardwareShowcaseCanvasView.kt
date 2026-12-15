@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.ui.widget

import android.animation.ObjectAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import com.example.applinhkiendientu.data.model.CategoryIds

/**
 * Khung Trình chiếu Hình ảnh Sản phẩm Đa góc độ (1/5..5/5) & Mô phỏng Hộp Bán Lẻ + Phần cứng 3D 360°:
 * - Nếu người dùng vừa chụp ảnh thực tế bằng Camera hoặc chọn ảnh từ Thư viện: hiển thị ảnh chụp thực tế
 *   kèm khung định vị đối tượng AI Bounding Box sắc nét.
 * - Hỗ trợ chuyển đổi 5 góc nhìn thực tế (1/5 Hộp & Linh kiện, 2/5 Cận cảnh mạch PCB/Chip,
 *   3/5 Khe cắm & Cổng I/O, 4/5 Tem Nhãn Phụ Nghị định 43, 5/5 Bối cảnh lắp trong Case) và xoay 3D 360°.
 */
class HardwareShowcaseCanvasView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var capturedBitmap: Bitmap? = null
    private var categoryId: String = CategoryIds.VGA
    private var brandName: String = "ASUS"
    private var modelShort: String = "ROG STRIX RTX 4060 Ti"
    private var skuText: String = "ASUS-ROG-RTX4060TI-O8G"
    private var originText: String = "Made in China"
    private var angleIndex: Int = 0 // 0..4 tương ứng 1/5..5/5

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val srcRect = Rect()
    private val dstRect = RectF()

    val currentAngleNumber: Int get() = angleIndex + 1
    val totalAngles: Int get() = 5

    fun setShowcaseProduct(
        captured: Bitmap?,
        category: String,
        brand: String,
        title: String,
        sku: String,
        origin: String
    ) {
        capturedBitmap = captured
        categoryId = category
        brandName = brand.ifBlank { "PC PARTS" }.uppercase()
        modelShort = extractShortModel(title)
        skuText = sku
        originText = origin
        angleIndex = 0
        invalidate()
    }

    fun nextAngle(): Int {
        angleIndex = (angleIndex + 1) % totalAngles
        animate()
            .alpha(0.65f)
            .scaleX(0.96f)
            .scaleY(0.96f)
            .setDuration(90L)
            .withEndAction {
                invalidate()
                animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(180L).start()
            }
            .start()
        return currentAngleNumber
    }

    fun spin360Preview() {
        cameraDistance = 8000f * resources.displayMetrics.density
        ObjectAnimator.ofFloat(this, ROTATION_Y, 0f, 360f).apply {
            duration = 1150L
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }
    }

    private fun extractShortModel(title: String): String {
        val clean = title
            .replace("\\(.*?\\)".toRegex(), "")
            .replace("Card đồ họa", "", ignoreCase = true)
            .replace("Bộ vi xử lý", "", ignoreCase = true)
            .replace("Bo mạch chủ", "", ignoreCase = true)
            .replace("Bộ nhớ trong", "", ignoreCase = true)
            .replace("Ổ cứng thể rắn", "", ignoreCase = true)
            .trim()
        return if (clean.length > 26) clean.take(26) else clean
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val d = resources.displayMetrics.density
        val w = width.toFloat()
        val h = height.toFloat()

        // Nền studio sáng nhẹ như ảnh mẫu
        paint.shader = LinearGradient(
            0f, 0f, 0f, h,
            Color.parseColor("#FAFBFD"),
            Color.parseColor("#F1F5F9"),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null

        // Bóng đổ elip dưới sàn studio
        paint.color = Color.parseColor("#140F172A")
        rect.set(w * 0.22f, h * 0.78f, w * 0.78f, h * 0.89f)
        canvas.drawOval(rect, paint)

        val userBmp = capturedBitmap
        if (userBmp != null && !userBmp.isRecycled && angleIndex == 0) {
            drawCapturedPhotoWithAiFrame(canvas, userBmp, w, h, d)
            return
        }

        when (angleIndex) {
            0 -> drawRetailBoxAndHardwareComposite(canvas, w, h, d)
            1 -> drawCloseUpPcbAndDieAngle(canvas, w, h, d)
            2 -> drawConnectorAndPortsAngle(canvas, w, h, d)
            3 -> drawVietnameseSubLabelStickerAngle(canvas, w, h, d)
            else -> drawInstalledInPcBuildContextAngle(canvas, w, h, d)
        }
    }

    private fun drawCapturedPhotoWithAiFrame(canvas: Canvas, bmp: Bitmap, w: Float, h: Float, d: Float) {
        val pad = 16f * d
        val availW = w - pad * 2f
        val availH = h - pad * 2f
        val scale = minOf(availW / bmp.width.toFloat(), availH / bmp.height.toFloat())
        val dw = bmp.width * scale
        val dh = bmp.height * scale
        val left = (w - dw) / 2f
        val top = (h - dh) / 2f

        srcRect.set(0, 0, bmp.width, bmp.height)
        dstRect.set(left, top, left + dw, top + dh)
        canvas.drawBitmap(bmp, srcRect, dstRect, paint)

        // Khung góc xanh ngọc AI Vision khóa mục tiêu trên ảnh chụp thật
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2.5f * d
        paint.color = Color.parseColor("#119C72")
        val cLen = 18f * d
        val r = dstRect
        // 4 góc chữ L
        canvas.drawLine(r.left, r.top + cLen, r.left, r.top, paint)
        canvas.drawLine(r.left, r.top, r.left + cLen, r.top, paint)
        canvas.drawLine(r.right - cLen, r.top, r.right, r.top, paint)
        canvas.drawLine(r.right, r.top, r.right, r.top + cLen, paint)
        canvas.drawLine(r.left, r.bottom - cLen, r.left, r.bottom, paint)
        canvas.drawLine(r.left, r.bottom, r.left + cLen, r.bottom, paint)
        canvas.drawLine(r.right - cLen, r.bottom, r.right, r.bottom, paint)
        canvas.drawLine(r.right, r.bottom, r.right, r.bottom - cLen, paint)
        paint.style = Paint.Style.FILL
    }

    /** Góc 1/5: Hộp bán lẻ chính hãng phía sau + Sản phẩm phần cứng đặt nghiêng phía trước (giống hệt ảnh mẫu). */
    private fun drawRetailBoxAndHardwareComposite(canvas: Canvas, w: Float, h: Float, d: Float) {
        val cx = w * 0.5f
        val cy = h * 0.48f

        val (boxDark, boxAccent, stripeHex) = when {
            brandName.contains("INTEL") -> Triple("#0C2D6B", "#2563EB", "#38BDF8")
            brandName.contains("AMD") -> Triple("#27151D", "#DC2626", "#F97316")
            categoryId == CategoryIds.VGA -> Triple("#131522", "#9333EA", "#22C55E")
            else -> Triple("#161826", "#4F46E5", "#14B8A6")
        }

        // 1. Vỏ hộp Retail Box 3D phía sau bên trái
        val boxLeft = cx - 94f * d
        val boxTop = cy - 66f * d
        val boxRight = cx + 26f * d
        val boxBottom = cy + 16f * d

        // Cạnh hông 3D bên trái hộp
        val sidePath = Path().apply {
            moveTo(boxLeft - 14f * d, boxTop + 7f * d)
            lineTo(boxLeft, boxTop)
            lineTo(boxLeft, boxBottom)
            lineTo(boxLeft - 14f * d, boxBottom - 6f * d)
            close()
        }
        paint.color = Color.parseColor("#0B0D14")
        canvas.drawPath(sidePath, paint)

        // Mặt chính vỏ hộp
        rect.set(boxLeft, boxTop, boxRight, boxBottom)
        paint.shader = LinearGradient(
            boxLeft, boxTop, boxRight, boxBottom,
            Color.parseColor(boxDark),
            Color.parseColor(boxAccent),
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(rect, 5 * d, 5 * d, paint)
        paint.shader = null

        // Dải nhãn xanh/cam dưới đáy hộp (kiểu hộp GeForce RTX / Intel / Ryzen)
        paint.color = Color.parseColor(stripeHex)
        canvas.drawRect(boxLeft, boxBottom - 15f * d, boxRight, boxBottom, paint)

        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.color = Color.WHITE
        paint.textSize = 9.5f * d
        canvas.drawText(brandName, boxLeft + 8f * d, boxTop + 15f * d, paint)

        paint.textSize = 8.2f * d
        val shortLine = modelShort.take(18)
        canvas.drawText(shortLine, boxLeft + 8f * d, boxTop + 31f * d, paint)

        paint.color = Color.parseColor("#0B0F17")
        paint.textSize = 8f * d
        canvas.drawText(categoryId, boxLeft + 8f * d, boxBottom - 4.5f * d, paint)

        // 2. Linh kiện thực tế đặt nổi phía trước bên phải
        canvas.save()
        canvas.translate(cx + 18f * d, cy + 20f * d)
        canvas.rotate(-9f)

        when (categoryId) {
            CategoryIds.VGA -> drawThreeFanGpu(canvas, d)
            CategoryIds.CPU -> drawCpuChipPackage(canvas, d)
            CategoryIds.MAIN -> drawMotherboardPcb(canvas, d)
            CategoryIds.RAM -> drawDualRamSticks(canvas, d)
            CategoryIds.SSD -> drawNvmeSsdStick(canvas, d)
            else -> drawGenericHardwareUnit(canvas, d)
        }
        canvas.restore()
    }

    private fun drawThreeFanGpu(canvas: Canvas, d: Float) {
        val shroud = RectF(-76f * d, -25f * d, 76f * d, 25f * d)
        paint.color = Color.parseColor("#1E2230")
        canvas.drawRoundRect(shroud, 7 * d, 7 * d, paint)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.6f * d
        paint.color = Color.parseColor("#64748B")
        canvas.drawRoundRect(shroud, 7 * d, 7 * d, paint)

        // Dải đèn LED RGB chéo kiểu ROG Strix
        paint.style = Paint.Style.FILL
        paint.shader = LinearGradient(
            -70f * d, -24f * d, 70f * d, 24f * d,
            intArrayOf(Color.parseColor("#EC4899"), Color.parseColor("#6366F1"), Color.parseColor("#06B6D4")),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(-68f * d, -22f * d, 68f * d, -18.5f * d, paint)
        paint.shader = null

        // 3 quạt Axial-tech
        val centers = floatArrayOf(-47f * d, 0f, 47f * d)
        for (fx in centers) {
            paint.style = Paint.Style.FILL
            paint.color = Color.parseColor("#0F111A")
            canvas.drawCircle(fx, 2f * d, 18.5f * d, paint)

            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.2f * d
            paint.color = Color.parseColor("#475569")
            canvas.drawCircle(fx, 2f * d, 18.5f * d, paint)

            paint.style = Paint.Style.FILL
            paint.color = Color.parseColor("#E11D48")
            canvas.drawCircle(fx, 2f * d, 5.2f * d, paint)
        }

        // Chân cắm vàng PCIe x16 bên dưới
        paint.color = Color.parseColor("#F59E0B")
        canvas.drawRect(-45f * d, 25f * d, 32f * d, 29f * d, paint)
    }

    private fun drawCpuChipPackage(canvas: Canvas, d: Float) {
        rect.set(-36f * d, -36f * d, 36f * d, 36f * d)
        paint.color = Color.parseColor("#15803D")
        canvas.drawRoundRect(rect, 6 * d, 6 * d, paint)

        rect.set(-26f * d, -26f * d, 26f * d, 26f * d)
        paint.color = Color.parseColor("#CBD5E1")
        canvas.drawRoundRect(rect, 5 * d, 5 * d, paint)

        paint.color = Color.parseColor("#1E293B")
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textSize = 8.5f * d
        canvas.drawText(brandName.take(6), -16f * d, -2f * d, paint)
        paint.textSize = 7f * d
        canvas.drawText(modelShort.takeLast(8), -18f * d, 10f * d, paint)
    }

    private fun drawMotherboardPcb(canvas: Canvas, d: Float) {
        rect.set(-48f * d, -40f * d, 48f * d, 40f * d)
        paint.color = Color.parseColor("#181B26")
        canvas.drawRoundRect(rect, 5 * d, 5 * d, paint)
        // Socket + Khe RAM + Khe PCIe
        paint.color = Color.parseColor("#94A3B8")
        canvas.drawRect(-14f * d, -22f * d, 8f * d, 0f, paint)
        paint.color = Color.parseColor("#6366F1")
        canvas.drawRect(16f * d, -28f * d, 22f * d, 10f * d, paint)
        canvas.drawRect(26f * d, -28f * d, 32f * d, 10f * d, paint)
        paint.color = Color.parseColor("#CBD5E1")
        canvas.drawRect(-38f * d, 16f * d, 30f * d, 21f * d, paint)
    }

    private fun drawDualRamSticks(canvas: Canvas, d: Float) {
        for (offset in listOf(-12f * d, 10f * d)) {
            rect.set(-64f * d, offset - 10f * d, 64f * d, offset + 10f * d)
            paint.color = Color.parseColor("#1E2230")
            canvas.drawRoundRect(rect, 4 * d, 4 * d, paint)
            paint.shader = LinearGradient(
                -60f * d, 0f, 60f * d, 0f,
                intArrayOf(Color.parseColor("#8B5CF6"), Color.parseColor("#06B6D4"), Color.parseColor("#10B981")),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(-60f * d, offset - 10f * d, 60f * d, offset - 6f * d, paint)
            paint.shader = null
            paint.color = Color.parseColor("#F59E0B")
            canvas.drawRect(-54f * d, offset + 10f * d, 54f * d, offset + 13f * d, paint)
        }
    }

    private fun drawNvmeSsdStick(canvas: Canvas, d: Float) {
        rect.set(-68f * d, -18f * d, 68f * d, 18f * d)
        paint.color = Color.parseColor("#111827")
        canvas.drawRoundRect(rect, 4 * d, 4 * d, paint)
        paint.color = Color.parseColor("#F59E0B")
        canvas.drawRect(-68f * d, -12f * d, -62f * d, 12f * d, paint)
        paint.color = Color.WHITE
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textSize = 9f * d
        canvas.drawText("$brandName NVMe M.2", -46f * d, 3f * d, paint)
    }

    private fun drawGenericHardwareUnit(canvas: Canvas, d: Float) {
        rect.set(-54f * d, -32f * d, 54f * d, 32f * d)
        paint.color = Color.parseColor("#1E293B")
        canvas.drawRoundRect(rect, 8 * d, 8 * d, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f * d
        paint.color = Color.parseColor("#38BDF8")
        canvas.drawCircle(0f, 0f, 20f * d, paint)
        paint.style = Paint.Style.FILL
    }

    /** Góc 2/5: Cận cảnh bề mặt Bo mạch PCB & Chip xử lý bán dẫn. */
    private fun drawCloseUpPcbAndDieAngle(canvas: Canvas, w: Float, h: Float, d: Float) {
        rect.set(w * 0.16f, h * 0.16f, w * 0.84f, h * 0.80f)
        paint.color = Color.parseColor("#0F172A")
        canvas.drawRoundRect(rect, 14 * d, 14 * d, paint)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.2f * d
        paint.color = Color.parseColor("#1E3A8A")
        for (i in 1..5) {
            val y = h * 0.18f + i * 18f * d
            canvas.drawLine(w * 0.2f, y, w * 0.8f, y, paint)
        }
        paint.style = Paint.Style.FILL

        rect.set(w * 0.36f, h * 0.29f, w * 0.64f, h * 0.65f)
        paint.color = Color.parseColor("#94A3B8")
        canvas.drawRoundRect(rect, 8 * d, 8 * d, paint)

        paint.color = Color.parseColor("#0F172A")
        paint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        paint.textSize = 10f * d
        val lb = brandName.take(8)
        canvas.drawText(lb, w * 0.5f - paint.measureText(lb) / 2f, h * 0.47f, paint)
        paint.color = Color.parseColor("#38BDF8")
        val cap = "Góc 2/5 · Cận cảnh Chip & Bo mạch VRM"
        canvas.drawText(cap, w * 0.5f - paint.measureText(cap) / 2f, h * 0.75f, paint)
    }

    /** Góc 3/5: Cận cảnh Chân giao tiếp mạ vàng & Cổng kết nối I/O. */
    private fun drawConnectorAndPortsAngle(canvas: Canvas, w: Float, h: Float, d: Float) {
        rect.set(w * 0.14f, h * 0.26f, w * 0.86f, h * 0.68f)
        paint.color = Color.parseColor("#1E293B")
        canvas.drawRoundRect(rect, 12 * d, 12 * d, paint)

        for (i in 0..3) {
            val px = w * 0.22f + i * (w * 0.15f)
            rect.set(px, h * 0.39f, px + 34f * d, h * 0.52f)
            paint.color = Color.parseColor("#0F172A")
            canvas.drawRoundRect(rect, 4 * d, 4 * d, paint)
            paint.color = Color.parseColor("#F59E0B")
            canvas.drawRect(px + 5f * d, h * 0.45f, px + 29f * d, h * 0.48f, paint)
        }
        paint.color = Color.parseColor("#E2E8F0")
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textSize = 10.5f * d
        val cap = "Góc 3/5 · Cổng giao tiếp & Chân tiếp xúc mạ vàng"
        canvas.drawText(cap, w * 0.5f - paint.measureText(cap) / 2f, h * 0.63f, paint)
    }

    /** Góc 4/5: Ảnh chụp Tem Nhãn Phụ Tiếng Việt (Nghị định 43/2017/NĐ-CP) dán trên vỏ hộp. */
    private fun drawVietnameseSubLabelStickerAngle(canvas: Canvas, w: Float, h: Float, d: Float) {
        rect.set(w * 0.13f, h * 0.14f, w * 0.87f, h * 0.82f)
        paint.color = Color.WHITE
        canvas.drawRoundRect(rect, 10 * d, 10 * d, paint)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.5f * d
        paint.color = Color.parseColor("#94A3B8")
        canvas.drawRoundRect(rect, 10 * d, 10 * d, paint)
        paint.style = Paint.Style.FILL

        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textSize = 10.5f * d
        paint.color = Color.parseColor("#B91C1C")
        canvas.drawText("TEM NHÃN PHỤ HÀNG HÓA CHÍNH HÃNG (NĐ 43/2017/NĐ-CP)", w * 0.17f, h * 0.26f, paint)

        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        paint.textSize = 9.5f * d
        paint.color = Color.parseColor("#1E293B")
        canvas.drawText("• Mã SKU: $skuText", w * 0.17f, h * 0.39f, paint)
        canvas.drawText("• Thương hiệu: $brandName · $modelShort", w * 0.17f, h * 0.50f, paint)
        canvas.drawText("• Xuất xứ: $originText", w * 0.17f, h * 0.61f, paint)
        paint.color = Color.parseColor("#059669")
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText("✓ ĐÃ KIỂM ĐỊNH TEM NIÊM PHONG & MÃ QR BẢO HÀNH ĐIỆN TỬ", w * 0.17f, h * 0.74f, paint)
    }

    /** Góc 5/5: Bối cảnh lắp thực tế bên trong thùng máy PC Gaming ARGB. */
    private fun drawInstalledInPcBuildContextAngle(canvas: Canvas, w: Float, h: Float, d: Float) {
        rect.set(w * 0.18f, h * 0.12f, w * 0.82f, h * 0.82f)
        paint.color = Color.parseColor("#0B0F19")
        canvas.drawRoundRect(rect, 14 * d, 14 * d, paint)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2.5f * d
        val fanColors = listOf("#6366F1", "#EC4899", "#14B8A6")
        for (i in 0..2) {
            paint.color = Color.parseColor(fanColors[i])
            canvas.drawCircle(w * 0.74f, h * 0.26f + i * 36f * d, 13f * d, paint)
        }
        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#38BDF8")
        canvas.drawRoundRect(RectF(w * 0.26f, h * 0.42f, w * 0.62f, h * 0.56f), 6 * d, 6 * d, paint)

        paint.color = Color.WHITE
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textSize = 10f * d
        val cap = "Góc 5/5 · Bối cảnh lắp đặt thực tế trong Case"
        canvas.drawText(cap, w * 0.5f - paint.measureText(cap) / 2f, h * 0.76f, paint)
    }
}
