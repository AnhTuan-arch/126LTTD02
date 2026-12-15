@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.util

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.applinhkiendientu.data.model.BuildCategory
import com.example.applinhkiendientu.data.model.Order
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Trình xuất Bảng Báo Giá Cấu Hình PC & Hóa Đơn Điện Tử ra file Ảnh PNG sắc nét
 * (Lưu trực tiếp vào Thư viện Ảnh `Pictures/PCParts` thông qua MediaStore).
 */
object QuoteImageExporter {

    data class ExportResult(
        val success: Boolean,
        val displayPath: String
    )

    fun exportPcBuildQuotePng(
        context: Context,
        selectedCategories: List<BuildCategory>,
        totalPrice: Long,
        totalTdp: Int,
        recommendedPsu: Int,
        customerName: String
    ): ExportResult {
        val rows = selectedCategories.mapNotNull { cat ->
            val p = cat.selectedProduct ?: return@mapNotNull null
            Triple(
                "[${cat.name}] ${p.name}",
                "SKU: ${p.id.uppercase()} · Bảo hành ${p.warrantyMonths} tháng",
                Formatters.vnd(context, p.price)
            )
        }
        val dateStr = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())
        val footerLines = listOf(
            "Khách hàng lập cấu hình : $customerName",
            "Ngày xuất báo giá       : $dateStr",
            "Công suất tiêu thụ TDP  : ${totalTdp}W (Khuyến nghị nguồn PSU ≥ ${recommendedPsu}W)",
            "Chính sách ưu đãi       : Hỗ trợ Trả góp 0% · Bảo hành điện tử 36 tháng chính hãng"
        )
        val bitmap = renderDocumentBitmap(
            badge = "PC PARTS OFFICIAL · CUSTOM BUILD QUOTATION",
            title = "BẢNG BÁO GIÁ CẤU HÌNH PC",
            subtitle = "Hệ thống Tự Build PC Kiểm tra Tương thích Phần cứng Thông minh",
            rows = rows,
            totalLabel = "TỔNG THÀNH TIỀN DÀN PC",
            totalValue = Formatters.vnd(context, totalPrice),
            footerLines = footerLines,
            stampText = "BÁO GIÁ CHÍNH THỨC"
        )
        val fileName = "BaoGia_PCParts_${System.currentTimeMillis() % 1000000}.png"
        return saveBitmapToGallery(context, bitmap, fileName)
    }

    fun exportOrderInvoicePng(
        context: Context,
        order: Order
    ): ExportResult {
        val rows = order.items.map { item ->
            Triple(
                "${item.product.name} (×${item.quantity})",
                "SKU: ${item.product.id.uppercase()} · Đơn giá: ${Formatters.vnd(context, item.product.price)}",
                Formatters.vnd(context, item.lineTotal)
            )
        }
        val paidLabel = if (order.isPaidOnline) "Đã thanh toán QR Online" else order.paymentMethod
        val footerLines = buildList {
            add("Mã đơn hàng    : ${order.id} · Trạng thái: ${order.status.label}")
            add("Khách hàng     : ${order.customerName} (${order.customerPhone})")
            add("Địa chỉ nhận   : ${order.address}")
            add("Hình thức lắp  : ${order.assemblyOption.label}")
            add("Thanh toán     : $paidLabel · Thời gian: ${order.createdAt}")
            if (order.scheduledDate.isNotBlank()) {
                add("Lịch hẹn giao  : ${order.scheduledDate}")
            }
            if (order.discountAmount > 0) {
                add("Giảm giá KM    : -${Formatters.vnd(context, order.discountAmount)}")
            }
        }
        val bitmap = renderDocumentBitmap(
            badge = "PC PARTS STORE · ELECTRONIC VAT INVOICE",
            title = "HÓA ĐƠN ĐIỆN TỬ ${order.id}",
            subtitle = "Kiêm Phiếu Kích Hoạt Bảo Hành Điện Tử Chính Hãng",
            rows = rows,
            totalLabel = "TỔNG THANH TOÁN ĐƠN HÀNG",
            totalValue = Formatters.vnd(context, order.totalAmount),
            footerLines = footerLines,
            stampText = if (order.isPaidOnline) "ĐÃ THANH TOÁN QR" else "XÁC NHẬN ĐƠN HÀNG"
        )
        val cleanId = order.id.replace("#", "")
        val fileName = "HoaDon_${cleanId}_${System.currentTimeMillis() % 100000}.png"
        return saveBitmapToGallery(context, bitmap, fileName)
    }

    private fun renderDocumentBitmap(
        badge: String,
        title: String,
        subtitle: String,
        rows: List<Triple<String, String, String>>,
        totalLabel: String,
        totalValue: String,
        footerLines: List<String>,
        stampText: String
    ): Bitmap {
        val width = 1080
        val headerH = 250
        val rowH = 112
        val summaryH = 155
        val footerH = 70 + footerLines.size * 42 + 120
        val height = headerH + (rows.size * rowH) + summaryH + footerH + 60

        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.parseColor("#F4F2EE"))

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val boldType = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        val regularType = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)

        // Khung nền thẻ chính
        val cardRect = RectF(36f, 32f, width - 36f, height - 32f)
        paint.color = Color.WHITE
        canvas.drawRoundRect(cardRect, 36f, 36f, paint)

        // Header Obsidian (#13141C)
        val headerRect = RectF(36f, 32f, width - 36f, headerH.toFloat())
        paint.color = Color.parseColor("#13141C")
        canvas.drawRoundRect(headerRect, 36f, 36f, paint)
        canvas.drawRect(36f, headerH - 40f, width - 36f, headerH.toFloat(), paint)

        // Dải Gradient Lucian dưới đáy Header
        val gradPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                36f, 0f, width - 36f, 0f,
                intArrayOf(
                    Color.parseColor("#6A57F2"),
                    Color.parseColor("#2F8FE0"),
                    Color.parseColor("#119C72")
                ),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(36f, headerH - 8f, width - 36f, headerH.toFloat(), gradPaint)

        // Chữ trên Header
        paint.typeface = boldType
        paint.textSize = 22f
        paint.color = Color.parseColor("#B7A4FF")
        canvas.drawText(badge, 76f, 92f, paint)

        paint.textSize = 42f
        paint.color = Color.WHITE
        canvas.drawText(title, 76f, 152f, paint)

        paint.typeface = regularType
        paint.textSize = 24f
        paint.color = Color.parseColor("#A5F2D3")
        canvas.drawText(subtitle, 76f, 198f, paint)

        // Danh sách linh kiện
        var y = headerH + 34f
        rows.forEachIndexed { idx, (name, meta, priceStr) ->
            if (idx % 2 == 1) {
                paint.color = Color.parseColor("#F8F6F2")
                canvas.drawRoundRect(RectF(62f, y - 16f, width - 62f, y + rowH - 22f), 18f, 18f, paint)
            }
            val shortName = if (name.length > 44) name.take(42) + "…" else name
            paint.typeface = boldType
            paint.textSize = 26f
            paint.color = Color.parseColor("#16151B")
            canvas.drawText("${idx + 1}. $shortName", 78f, y + 24f, paint)

            paint.typeface = regularType
            paint.textSize = 21f
            paint.color = Color.parseColor("#676370")
            canvas.drawText(meta, 108f, y + 62f, paint)

            paint.typeface = boldType
            paint.textSize = 26f
            paint.color = Color.parseColor("#6A57F2")
            val pw = paint.measureText(priceStr)
            canvas.drawText(priceStr, width - 82f - pw, y + 36f, paint)

            // Đường kẻ mảnh
            paint.color = Color.parseColor("#ECE9E2")
            canvas.drawRect(78f, y + rowH - 20f, width - 78f, y + rowH - 18f, paint)
            y += rowH
        }

        // Hộp Tổng tiền nổi bật
        val sumRect = RectF(66f, y + 10f, width - 66f, y + 124f)
        paint.color = Color.parseColor("#F2EFFF")
        canvas.drawRoundRect(sumRect, 24f, 24f, paint)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        paint.color = Color.parseColor("#6A57F2")
        canvas.drawRoundRect(sumRect, 24f, 24f, paint)
        paint.style = Paint.Style.FILL

        paint.typeface = boldType
        paint.textSize = 25f
        paint.color = Color.parseColor("#16151B")
        canvas.drawText(totalLabel, 96f, y + 76f, paint)

        paint.textSize = 36f
        paint.color = Color.parseColor("#D93A55")
        val tw = paint.measureText(totalValue)
        canvas.drawText(totalValue, width - 96f - tw, y + 80f, paint)

        y += summaryH

        // Thông tin chân trang
        paint.typeface = regularType
        paint.textSize = 22f
        paint.color = Color.parseColor("#474350")
        footerLines.forEach { line ->
            val clipped = if (line.length > 62) line.take(60) + "…" else line
            canvas.drawText("• $clipped", 78f, y + 26f, paint)
            y += 42f
        }

        // Con dấu xác thực cửa hàng ở góc dưới phải
        val stampRect = RectF(width - 390f, y + 10f, width - 82f, y + 92f)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3.5f
        paint.color = Color.parseColor("#119C72")
        canvas.drawRoundRect(stampRect, 18f, 18f, paint)
        paint.style = Paint.Style.FILL

        paint.typeface = boldType
        paint.textSize = 22f
        val sw = paint.measureText("✓ $stampText")
        canvas.drawText(
            "✓ $stampText",
            stampRect.centerX() - sw / 2f,
            stampRect.centerY() + 8f,
            paint
        )

        paint.typeface = regularType
        paint.textSize = 19f
        paint.color = Color.parseColor("#8E8A97")
        canvas.drawText("PC Parts Store · Nhóm 17 · 126LTTD02", 78f, y + 62f, paint)

        return bmp
    }

    private fun saveBitmapToGallery(
        context: Context,
        bitmap: Bitmap,
        fileName: String
    ): ExportResult {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/PCParts")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    resolver.openOutputStream(uri)?.use { out ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    return ExportResult(true, "Thư viện Ảnh / Pictures/PCParts/$fileName")
                }
            }
            val dir = File(context.cacheDir, "exported_quotes").apply { mkdirs() }
            val file = File(dir, fileName)
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            ExportResult(true, file.absolutePath)
        } catch (e: Exception) {
            ExportResult(false, e.message ?: "Lỗi lưu ảnh PNG")
        }
    }
}
