@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.ui.detail

import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.example.applinhkiendientu.R
import com.example.applinhkiendientu.data.model.HardwareLensResult
import com.example.applinhkiendientu.data.repository.CartRepository
import com.example.applinhkiendientu.ui.widget.Barcode1DView
import com.example.applinhkiendientu.ui.widget.QrCodeCanvasView
import com.example.applinhkiendientu.util.HardwareLensKnowledgeBase
import com.example.applinhkiendientu.util.StyledSheetHelper
import com.example.applinhkiendientu.util.ZaloContactHelper
import com.google.android.material.appbar.AppBarLayout

/**
 * Màn hình phụ chuyên biệt hiển thị đầy đủ:
 * 1. Chính sách hậu mãi & Bảo hành 36 tháng.
 * 2. Chứng nhận & Độ uy tín (ISO, CE, FCC, tem phân phối chính hãng).
 * 3. Truy xuất nguồn gốc chi tiết (Mã vạch EAN-13 1D, Mã QR, Số sê-ri, vị trí kệ kho).
 * 4. Thông tin bắt buộc trên nhãn / bao bì (Nghị định 43/2017/NĐ-CP).
 * Giúp màn hình Chi tiết sản phẩm chính luôn gọn gàng, thoáng mắt và đồng bộ 100% Light / Dark Mode.
 */
class ProductComplianceDetailActivity : AppCompatActivity() {

    companion object {
        private const val EXTRA_PRODUCT_ID = "extra_comp_product_id"
        private const val EXTRA_DYNAMIC_QUERY = "extra_comp_dynamic_query"

        /** Giữ tạm kết quả nhận diện Camera AI động (khi sản phẩm không nằm sẵn trong kho). */
        @Volatile
        private var transientLensResult: HardwareLensResult? = null

        fun startForProduct(context: Context, productId: String) {
            transientLensResult = null
            val intent = Intent(context, ProductComplianceDetailActivity::class.java).apply {
                putExtra(EXTRA_PRODUCT_ID, productId)
            }
            context.startActivity(intent)
        }

        fun startForLensResult(context: Context, result: HardwareLensResult) {
            transientLensResult = result
            val intent = Intent(context, ProductComplianceDetailActivity::class.java).apply {
                result.storeProduct?.id?.let { id -> putExtra(EXTRA_PRODUCT_ID, id) }
                putExtra(EXTRA_DYNAMIC_QUERY, result.displayName)
            }
            context.startActivity(intent)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        CartRepository.initPreferences(this)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_product_compliance_detail)

        val root = findViewById<CoordinatorLayout>(R.id.complianceRoot)
        val appBar = findViewById<AppBarLayout>(R.id.appBarCompliance)
        val scroll = findViewById<androidx.core.widget.NestedScrollView>(R.id.scrollCompliance)
        val btnBack = findViewById<FrameLayout>(R.id.btnComplianceBack)
        val btnZalo = findViewById<TextView>(R.id.btnComplianceZalo)

        val baseBottom = scroll.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            appBar.updatePadding(left = bars.left, top = bars.top, right = bars.right)
            scroll.updatePadding(bottom = baseBottom + bars.bottom)
            insets
        }

        btnBack.setOnClickListener { onBackPressedDispatcher.onBackPressed() }
        btnZalo.setOnClickListener { ZaloContactHelper.openShopZalo(this, root) }

        val productId = intent.getStringExtra(EXTRA_PRODUCT_ID).orEmpty()
        val dynQuery = intent.getStringExtra(EXTRA_DYNAMIC_QUERY).orEmpty()

        val resolvedResult: HardwareLensResult = transientLensResult
            ?: run {
                val catalog = CartRepository.products.value
                val storeProd = catalog.find { it.id == productId }
                if (storeProd != null) {
                    HardwareLensKnowledgeBase.buildFullLensResult(
                        storeProduct = storeProd,
                        aiPayload = null,
                        activeBuild = CartRepository.activeBuildProducts.value
                    )
                } else {
                    val dyn = HardwareLensKnowledgeBase.synthesizeDynamicHardwareFromText(
                        dynQuery.ifBlank { "RTX 4060 Ti" }
                    )
                    HardwareLensKnowledgeBase.buildFullLensResult(
                        storeProduct = catalog.firstOrNull(),
                        aiPayload = dyn,
                        activeBuild = CartRepository.activeBuildProducts.value
                    )
                }
            }

        bindComplianceData(resolvedResult)
    }

    private fun bindComplianceData(res: HardwareLensResult) {
        val tvSubtitle = findViewById<TextView>(R.id.tvComplianceProductSubtitle)
        val tvPostSales = findViewById<TextView>(R.id.tvCompPostSales)
        val tvCertifications = findViewById<TextView>(R.id.tvCompCertifications)
        val tvTraceDetails = findViewById<TextView>(R.id.tvCompTraceDetails)
        val barcodeView = findViewById<Barcode1DView>(R.id.compBarcodeView)
        val qrView = findViewById<QrCodeCanvasView>(R.id.compQrView)
        val layoutBarcodeQr = findViewById<LinearLayout>(R.id.layoutCompBarcodeQr)
        val tvDecree43 = findViewById<TextView>(R.id.tvCompDecree43)

        tvSubtitle.text = res.displayName
        tvPostSales.text = buildCheckList(res.postSales)
        tvCertifications.text = buildCheckList(res.certifications)

        barcodeView.setBarcode(res.trace.barcodeEan13)
        qrView.setQrPaymentData("VietQR", res.trace.traceUrl)

        val traceSb = SpannableStringBuilder()
        appendBoldKey(traceSb, "Mã SKU: ", res.trace.sku)
        appendBoldKey(traceSb, "Số Sê-ri: ", res.trace.serialNumber)
        appendBoldKey(traceSb, "Mã vạch EAN-13: ", res.trace.barcodeEan13)
        appendBoldKey(traceSb, "Phân loại: ", "${res.trace.categoryName} · ${res.trace.variant}")
        appendBoldKey(traceSb, "Phù hợp bộ phận: ", res.suitableFor.joinToString(" · "))
        appendBoldKey(traceSb, "Tồn kho hệ thống: ", res.trace.stockText)
        appendBoldKey(traceSb, "Vị trí kệ kho: ", res.trace.shelfLocation, addNewline = false)
        tvTraceDetails.text = traceSb

        layoutBarcodeQr.setOnClickListener {
            StyledSheetHelper.showCustomSheet(
                context = this,
                badgeText = "🛡 CHỨNG THƯ XÁC THỰC NGUỒN GỐC & GS1",
                title = "Chứng Thư Chính Hãng & Bảo Hành Điện Tử",
                subtitle = "SKU: ${res.trace.sku} · EAN-13: ${res.trace.barcodeEan13}",
                positiveText = "Đóng",
                negativeText = null
            ) { container, _ ->
                StyledSheetHelper.addHighlightCard(
                    context = this,
                    container = container,
                    badge = "✓ ĐÃ XÁC THỰC CHÍNH HÃNG 100%",
                    title = res.displayName,
                    body = "• Số Sê-ri định danh: ${res.trace.serialNumber}\n" +
                        "• Cổng truy xuất QR: ${res.trace.traceUrl}\n" +
                        "• Đơn vị chịu trách nhiệm: ${res.label.responsibleOrg}\n" +
                        "• Xuất xứ: ${res.label.origin}\n" +
                        "• Vị trí lưu kho: ${res.trace.shelfLocation}"
                )
            }
        }

        val lb = res.label
        val primaryTextColor = ContextCompat.getColor(this, R.color.text_primary)
        val decreeSb = SpannableStringBuilder()
        appendBoldKeyColored(decreeSb, "• Tên hàng hóa: ", lb.legalName, primaryTextColor)
        appendBoldKeyColored(decreeSb, "• Nhà sản xuất: ", lb.manufacturer, primaryTextColor)
        appendBoldKeyColored(decreeSb, "• Tổ chức nhập khẩu / phân phối: ", lb.responsibleOrg, primaryTextColor)
        appendBoldKeyColored(decreeSb, "• Xuất xứ hàng hóa: ", lb.origin, primaryTextColor)
        appendBoldKeyColored(decreeSb, "• Định lượng & Trọng lượng: ", "${lb.quantity} | ${lb.weight}", primaryTextColor)
        appendBoldKeyColored(decreeSb, "• Ngày sản xuất & Hạn sử dụng: ", "${lb.mfgDate} | ${lb.expiry}", primaryTextColor)
        appendBoldKeyColored(decreeSb, "• Thành phần cấu tạo: ", lb.composition, primaryTextColor)
        appendBoldKeyColored(decreeSb, "• Hướng dẫn lắp đặt & bảo quản: ", lb.usageStorage, primaryTextColor)
        appendBoldKeyColored(decreeSb, "• Cảnh báo an toàn: ", lb.warnings, primaryTextColor, addNewline = false)
        tvDecree43.text = decreeSb
    }

    private fun buildCheckList(lines: List<String>): SpannableStringBuilder {
        val sb = SpannableStringBuilder()
        val checkColor = ContextCompat.getColor(this, R.color.success)
        lines.forEachIndexed { idx, line ->
            val start = sb.length
            sb.append("✓ ")
            sb.setSpan(ForegroundColorSpan(checkColor), start, start + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            sb.setSpan(StyleSpan(Typeface.BOLD), start, start + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            sb.append(line)
            if (idx < lines.lastIndex) sb.append("\n")
        }
        return sb
    }

    private fun appendBoldKey(
        sb: SpannableStringBuilder,
        key: String,
        value: String,
        addNewline: Boolean = true
    ) {
        val start = sb.length
        sb.append(key)
        sb.setSpan(StyleSpan(Typeface.BOLD), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        sb.append(value)
        if (addNewline) sb.append("\n")
    }

    private fun appendBoldKeyColored(
        sb: SpannableStringBuilder,
        key: String,
        value: String,
        keyColor: Int,
        addNewline: Boolean = true
    ) {
        val start = sb.length
        sb.append(key)
        sb.setSpan(StyleSpan(Typeface.BOLD), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        sb.setSpan(ForegroundColorSpan(keyColor), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        sb.append(value)
        if (addNewline) sb.append("\n")
    }
}
