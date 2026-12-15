@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.ui.lens

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.View
import android.widget.LinearLayout
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import androidx.viewpager2.widget.ViewPager2
import com.example.applinhkiendientu.R
import com.example.applinhkiendientu.data.model.HardwareLensResult
import com.example.applinhkiendientu.data.repository.CartRepository
import com.example.applinhkiendientu.databinding.ActivityHardwareLensBinding
import com.example.applinhkiendientu.ui.auth.AuthActivity
import com.example.applinhkiendientu.ui.buildpc.BuildPcActivity
import com.example.applinhkiendientu.ui.detail.ProductComplianceDetailActivity
import com.example.applinhkiendientu.ui.detail.ProductImagePagerAdapter
import com.example.applinhkiendientu.ui.widget.DraggableAiBubble
import com.example.applinhkiendientu.util.AiAssistantHelper
import com.example.applinhkiendientu.util.CategoryUi
import com.example.applinhkiendientu.util.CheckoutFlowHelper
import com.example.applinhkiendientu.util.Formatters
import com.example.applinhkiendientu.util.GeminiVisionClient
import com.example.applinhkiendientu.util.HardwareLensKnowledgeBase
import com.example.applinhkiendientu.util.LucianUiEffects
import com.example.applinhkiendientu.util.StoreOperationsSheetHelper
import com.example.applinhkiendientu.util.StyledSheetHelper
import com.example.applinhkiendientu.util.ZaloContactHelper
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

/**
 * Màn hình AI Hardware Lens — "CHI TIẾT SẢN PHẨM & TRUY XUẤT":
 * - Cho phép chụp ảnh linh kiện trực tiếp bằng Camera, tải ảnh từ Thư viện máy hoặc chọn thẻ ảnh mẫu 1 chạm.
 * - Kết hợp AI Gemini Multimodal Vision & Cơ sở tri thức phần cứng Hybrid để nhận diện chính xác linh kiện.
 * - Hiển thị đầy đủ 3 nhóm dữ liệu:
 *   1. Thông tin bắt buộc trên nhãn / bao bì tại Việt Nam (Nghị định 43/2017/NĐ-CP).
 *   2. Thông tin bán hàng & thuyết phục khách (Giá, Ưu đãi, Video/3D 360°, Công dụng, Lợi ích, Hậu mãi, Chứng nhận).
 *   3. Quản lý dữ liệu & Truy xuất nguồn gốc (Mã SKU, Số Sê-ri, Mã vạch EAN-13 1D, Mã QR, Phân loại, Phù hợp bộ phận, Tồn kho & Vị trí kệ).
 */
class HardwareLensActivity : AppCompatActivity() {

    companion object {
        private const val EXTRA_INITIAL_PRODUCT_ID = "extra_lens_product_id"
        private const val EXTRA_AUTO_OPEN_CAMERA = "extra_lens_auto_camera"

        fun start(
            context: Context,
            productId: String? = null,
            autoOpenCamera: Boolean = false
        ) {
            val intent = Intent(context, HardwareLensActivity::class.java).apply {
                if (!productId.isNullOrBlank()) {
                    putExtra(EXTRA_INITIAL_PRODUCT_ID, productId)
                }
                putExtra(EXTRA_AUTO_OPEN_CAMERA, autoOpenCamera)
            }
            context.startActivity(intent)
        }
    }

    private lateinit var binding: ActivityHardwareLensBinding
    private var currentResult: HardwareLensResult? = null
    private var latestCapturedBitmap: Bitmap? = null
    private var pendingHighResPhotoUri: Uri? = null
    private var isShowing3dMode: Boolean = false
    private lateinit var galleryPagerAdapter: ProductImagePagerAdapter

    // Launcher chụp ảnh độ phân giải cao thực tế (1280px+) giúp AI Vision & OCR đọc rõ chữ "RTX 5090", Sê-ri, Barcode
    private val takeHighResPictureLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success: Boolean ->
        val uri = pendingHighResPhotoUri
        if (success && uri != null) {
            val bmp = decodeBitmapFromUri(uri, maxTargetDim = 1440)
            if (bmp != null) {
                latestCapturedBitmap = bmp
                // Tự động chạy ngay chuỗi 3 tầng AI Vision + OCR đọc ảnh thật!
                runAiAnalysis(bitmap = bmp, fileHint = "", userOrOcrHint = "")
                return@registerForActivityResult
            }
        }
        showToast("Đã hủy chụp ảnh — Bạn có thể chụp lại, chọn ảnh từ Thư viện hoặc chạm ảnh mẫu.")
    }

    // Dự phòng cho một số máy ảo cũ không hỗ trợ FileProvider Camera
    private val takePicturePreviewFallback = registerForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        if (bitmap != null) {
            latestCapturedBitmap = bitmap
            runAiAnalysis(bitmap = bitmap, fileHint = "", userOrOcrHint = "")
        }
    }

    // Launcher chọn ảnh linh kiện có sẵn trong Thư viện thiết bị
    private val pickImageLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val bmp = decodeBitmapFromUri(uri, maxTargetDim = 1440)
            val displayName = queryFileName(uri)
            if (bmp != null) {
                latestCapturedBitmap = bmp
                val cleanFileHint = if (
                    displayName.startsWith("IMG_", ignoreCase = true) ||
                    displayName.startsWith("DSC_", ignoreCase = true) ||
                    displayName.startsWith("Screenshot", ignoreCase = true) ||
                    displayName.startsWith("image", ignoreCase = true)
                ) "" else displayName
                // Tự động đẩy ảnh thẳng vào AI Vision 3 tầng & OCR để đọc trực tiếp chữ trên ảnh!
                runAiAnalysis(bitmap = bmp, fileHint = cleanFileHint, userOrOcrHint = "")
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        CartRepository.initPreferences(this)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityHardwareLensBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupWindowInsets()
        setupGalleryPager()
        setupSampleStrip()
        setupActions()
        updateAiEngineBadge()

        val initialProductId = intent.getStringExtra(EXTRA_INITIAL_PRODUCT_ID)
            ?.takeIf { it.isNotBlank() }
            ?: "vga_05" // Mặc định mở mẫu Card đồ họa ASUS ROG Strix RTX 4060 Ti 8GB chuẩn hình mẫu

        val catalog = CartRepository.products.value
        val initialProduct = catalog.find { it.id == initialProductId }
            ?: catalog.find { it.id == "vga_05" }
            ?: catalog.firstOrNull()

        val result = HardwareLensKnowledgeBase.buildFullLensResult(
            storeProduct = initialProduct,
            aiPayload = null,
            activeBuild = CartRepository.activeBuildProducts.value
        )
        renderLensResult(result, captured = null)

        // Gắn bong bóng trợ lý AI di chuyển tự do
        DraggableAiBubble.attach(binding.lensRoot, bottomMarginDp = 82) {
            openAiConsultationForCurrentResult()
        }

        if (intent.getBooleanExtra(EXTRA_AUTO_OPEN_CAMERA, false) && savedInstanceState == null) {
            binding.lensRoot.postDelayed({ launchCameraSafely() }, 280L)
        }
    }

    private fun setupWindowInsets() {
        val baseBottom = binding.lensBottomContent.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(binding.lensRoot) { _, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            binding.appBarLens.updatePadding(left = bars.left, top = bars.top, right = bars.right)
            binding.lensBottomContent.updatePadding(bottom = baseBottom + bars.bottom)
            insets
        }
    }

    private fun setupGalleryPager() {
        galleryPagerAdapter = ProductImagePagerAdapter(
            fallbackDrawableRes = R.drawable.ic_vga,
            onPhotoClick = { pos ->
                val count = galleryPagerAdapter.itemCount
                if (count > 1) {
                    binding.vpLensGallery.setCurrentItem((pos + 1) % count, true)
                }
            }
        )
        binding.vpLensGallery.adapter = galleryPagerAdapter
        binding.vpLensGallery.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                val total = galleryPagerAdapter.itemCount.coerceAtLeast(1)
                if (!isShowing3dMode) {
                    binding.tvLensAngleIndex.text = "${position + 1}/$total"
                    renderGalleryDots(total, position)
                }
            }
        })
    }

    private fun renderGalleryDots(total: Int, selectedIndex: Int) {
        val container = binding.layoutLensGalleryDots
        container.removeAllViews()
        if (total <= 1) {
            container.visibility = View.GONE
            return
        }
        container.visibility = View.VISIBLE
        val d = resources.displayMetrics.density
        for (i in 0 until total) {
            val active = i == selectedIndex
            val dot = View(this).apply {
                val w = (if (active) 18 * d else 6 * d).toInt()
                val h = (6 * d).toInt()
                layoutParams = LinearLayout.LayoutParams(w, h).apply {
                    marginStart = (3 * d).toInt()
                    marginEnd = (3 * d).toInt()
                }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 99 * d
                    setColor(
                        ContextCompat.getColor(
                            this@HardwareLensActivity,
                            if (active) R.color.brand_primary else R.color.dot_inactive
                        )
                    )
                }
            }
            container.addView(dot)
        }
    }

    private fun setupSampleStrip() {
        val d = resources.displayMetrics.density
        binding.layoutSampleChips.removeAllViews()
        HardwareLensKnowledgeBase.demoSamples.forEachIndexed { idx, sample ->
            val btn = MaterialButton(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    (32 * d).toInt()
                ).apply {
                    if (idx > 0) marginStart = (6 * d).toInt()
                }
                insetTop = 0
                insetBottom = 0
                minWidth = 0
                setPadding((10 * d).toInt(), 0, (10 * d).toInt(), 0)
                text = sample.shortLabel
                textSize = 10.5f
                setTypeface(typeface, Typeface.BOLD)
                cornerRadius = (99 * d).toInt()
                backgroundTintList = ColorStateList.valueOf(Color.parseColor("#232536"))
                setTextColor(Color.parseColor("#E2E8F0"))
                setOnClickListener {
                    latestCapturedBitmap = null
                    runAiAnalysis(
                        bitmap = null,
                        fileHint = sample.productId,
                        userOrOcrHint = sample.productId
                    )
                }
            }
            binding.layoutSampleChips.addView(btn)
        }
    }

    private fun setupActions() {
        binding.btnLensBack.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        binding.btnTakeCameraPhoto.setOnClickListener {
            launchCameraSafely()
        }

        binding.btnPickGalleryImage.setOnClickListener {
            try {
                pickImageLauncher.launch("image/*")
            } catch (_: Exception) {
                showToast("Không thể mở thư viện ảnh trên thiết bị này.", isWarning = true)
            }
        }

        val openAiConfigSheet: (View) -> Unit = { showAiConfigAndManualScanSheet() }
        binding.btnAiConfigAndOcr.setOnClickListener(openAiConfigSheet)
        binding.btnLensSearchHint.setOnClickListener(openAiConfigSheet)
        binding.tvAiScannerBadge.setOnClickListener(openAiConfigSheet)

        binding.btnLensShare.setOnClickListener {
            shareCurrentComplianceSheet()
        }

        // Video thực tế & Xoay 3D 360° & Trượt ảnh thật ViewPager2
        binding.btnLensRealVideo.setOnClickListener {
            CheckoutFlowHelper.openVideoTutorial(this)
        }
        binding.btnLens360View.setOnClickListener {
            isShowing3dMode = !isShowing3dMode
            if (isShowing3dMode) {
                binding.vpLensGallery.visibility = View.GONE
                binding.showcaseView.visibility = View.VISIBLE
                binding.layoutLensGalleryDots.visibility = View.GONE
                binding.showcaseView.spin360Preview()
                val newAngle = binding.showcaseView.nextAngle()
                binding.tvLensAngleIndex.text = "3D $newAngle/${binding.showcaseView.totalAngles}"
                binding.btnLens360View.text = "🖼 Xem ảnh thật"
                showToast("↻ Chế độ mô hình 3D 360° — Bấm 'Xem ảnh thật' để quay lại bộ ảnh")
            } else {
                binding.showcaseView.visibility = View.GONE
                binding.vpLensGallery.visibility = View.VISIBLE
                binding.btnLens360View.text = "↻ 3D 360°"
                val total = galleryPagerAdapter.itemCount.coerceAtLeast(1)
                val pos = binding.vpLensGallery.currentItem.coerceIn(0, total - 1)
                binding.tvLensAngleIndex.text = "${pos + 1}/$total"
                renderGalleryDots(total, pos)
            }
        }
        val cycleAngle: (View) -> Unit = {
            if (isShowing3dMode) {
                val newAngle = binding.showcaseView.nextAngle()
                binding.tvLensAngleIndex.text = "3D $newAngle/${binding.showcaseView.totalAngles}"
            } else {
                val count = galleryPagerAdapter.itemCount
                if (count > 1) {
                    val next = (binding.vpLensGallery.currentItem + 1) % count
                    binding.vpLensGallery.setCurrentItem(next, true)
                }
            }
        }
        binding.tvLensAngleIndex.setOnClickListener(cycleAngle)
        binding.showcaseView.setOnClickListener(cycleAngle)

        // Mở trang phụ chuyên biệt: Xuất xứ, Bảo hành 36T, Chứng nhận & Nhãn Nghị định 43/2017/NĐ-CP
        binding.cardOpenComplianceDetail.setOnClickListener {
            val res = currentResult ?: return@setOnClickListener
            ProductComplianceDetailActivity.startForLensResult(this, res)
        }

        // Bấm vào nhãn "Trả góp 0%" mở ngay bảng tính trả góp số cuộn #423
        binding.tvTagInstallment.setOnClickListener {
            val res = currentResult ?: return@setOnClickListener
            StoreOperationsSheetHelper.showInstallmentSimulatorSheet(
                context = this,
                totalAmount = res.salePrice,
                itemTitle = res.displayName
            )
        }

        // Bấm vào khu vực Mã vạch / QR (nếu có) để mở Chứng thư Truy xuất Chính hãng & Bảo hành điện tử
        binding.layoutBarcodeAndQr.setOnClickListener {
            showDigitalOriginCertificateSheet()
        }

        // 3 nút thanh dưới cùng: Tư vấn / Zalo (0796777437) | THÊM VÀO BUILD PC | MUA NGAY
        binding.btnLensConsultAi.setOnClickListener {
            ZaloContactHelper.showConsultChoiceSheet(
                context = this,
                anchorForToast = binding.lensRoot,
                onOpenAiChat = { openAiConsultationForCurrentResult() }
            )
        }

        binding.btnLensAddToBuild.setOnClickListener {
            handleAddToBuildPc()
        }

        binding.btnLensBuyNow.setOnClickListener {
            handleBuyNow()
        }
    }

    private fun launchCameraSafely() {
        try {
            val dir = File(cacheDir, "camera_captures").apply { mkdirs() }
            val photoFile = File(dir, "lens_capture_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(
                this,
                "$packageName.fileprovider",
                photoFile
            )
            pendingHighResPhotoUri = uri
            takeHighResPictureLauncher.launch(uri)
        } catch (_: Exception) {
            try {
                takePicturePreviewFallback.launch(null)
            } catch (_: Exception) {
                showToast("Máy ảo hiện không có Camera vật lý — Hãy chọn ảnh từ Thư viện hoặc Thẻ mẫu!", isWarning = true)
            }
        }
    }

    private fun updateAiEngineBadge() {
        val hasCloud = GeminiVisionClient.hasCloudApiKey(this)
        binding.tvAiEngineMode.text = if (hasCloud) {
            "● Gemini 3.5 Flash Vision"
        } else {
            "● Cloud AI Vision + OCR"
        }
    }

    private fun runAiAnalysis(
        bitmap: Bitmap?,
        fileHint: String,
        userOrOcrHint: String
    ) {
        lifecycleScope.launch {
            binding.layoutAiScanningBar.visibility = View.VISIBLE
            binding.tvAiScanningStatus.text = if (bitmap != null) {
                "🤖 AI Vision & OCR đang đọc chữ trên ảnh chụp (RTX 5090, CPU, Mainboard, Sê-ri...)..."
            } else {
                "⚡ AI đang trích xuất hồ sơ sản phẩm, mã SKU & nhãn Nghị định 43..."
            }

            if (bitmap == null) {
                delay(260L)
            }

            val outcome = GeminiVisionClient.analyzeHardwareImageDetailed(
                context = this@HardwareLensActivity,
                bitmap = bitmap,
                fileHint = fileHint,
                userOrOcrHint = userOrOcrHint,
                catalog = CartRepository.products.value,
                activeBuild = CartRepository.activeBuildProducts.value
            )

            binding.layoutAiScanningBar.visibility = View.GONE

            // Nếu máy đang Offline hoàn toàn (mất mạng) nên không gọi được AI Vision đọc ảnh -> Hỏi mã trên hộp thay vì đoán bừa ra 4060!
            if (outcome.needsOfflineManualHint || outcome.result == null) {
                promptOptionalLabelAfterPhoto(
                    bitmap = bitmap,
                    sourceTitle = "Thiết bị hiện đang Offline (chưa kết nối mạng tới máy chủ AI Vision)"
                )
                return@launch
            }

            val result = outcome.result
            renderLensResult(result, captured = bitmap, engineBadge = outcome.engineUsed)
            binding.scrollLens.smoothScrollTo(0, 0)
            showToast("✓ [${outcome.engineUsed}] Nhận diện (${result.confidencePct}%): ${result.displayName}")
        }
    }

    /**
     * Khi chụp ảnh trên máy chưa nhập Gemini API Key, cho phép người dùng bấm 1 chạm hoặc gõ vài ký tự
     * nhìn thấy trên vỏ hộp/mặt chip (vd: "4060 Ti", "i5-13400F", "B760M", "DDR5") để đạt độ chính xác 100%,
     * hoặc bấm "Nhận diện tự động từ màu ảnh".
     */
    private fun promptOptionalLabelAfterPhoto(bitmap: Bitmap?, sourceTitle: String) {
        var etLabel: TextInputEditText? = null
        StyledSheetHelper.showCustomSheet(
            context = this,
            badgeText = "📡 OFFLINE AI FALLBACK · NHẬP MÃ TRÊN HỘP / CHIP",
            title = "Nhập nhanh Ký hiệu trên Linh kiện",
            subtitle = sourceTitle,
            positiveText = "🔍 Phân tích chính xác ngay",
            negativeText = "Đóng",
            onPositive = {
                val hint = etLabel?.text?.toString()?.trim().orEmpty().ifBlank { "RTX 5090" }
                runAiAnalysis(bitmap = bitmap, fileHint = hint, userOrOcrHint = hint)
            }
        ) { container, _ ->
            StyledSheetHelper.addHighlightCard(
                context = this,
                container = container,
                badge = "⚠️ CHẾ ĐỘ OFFLINE KHÔNG ĐOÁN MÒ MÀU SẮC",
                title = "Bật Wi-Fi/4G để AI đọc ảnh tự động hoặc gõ mã hiệu",
                body = "• Khi có Internet, AI Vision & OCR sẽ tự động đọc thẳng chữ trên ảnh (vd: RTX 5090, RTX 4070, Ryzen 7 9800X3D...).\n" +
                    "• Khi đang Offline hoặc ảnh bị lóa mờ chữ, hãy gõ nhanh mã số in trên linh kiện (vd: RTX 5090, RTX 3060, i7-14700K, B760M...) để hiển thị chính xác 100%!"
            )
            etLabel = StyledSheetHelper.addStyledInput(
                context = this,
                container = container,
                label = "Mã trên linh kiện (vd: RTX 5090, RTX 5080, Ryzen 7 9800X3D...)"
            )
        }
    }

    private fun showAiConfigAndManualScanSheet() {
        var etQuery: TextInputEditText? = null
        var etApiKey: TextInputEditText? = null

        StyledSheetHelper.showCustomSheet(
            context = this,
            badgeText = "🤖 GEMINI VISION AI & SMART OCR LOOKUP",
            title = "Cấu hình Khóa AI & Truy xuất theo Mã hiệu",
            subtitle = "Đọc ảnh trực tiếp qua Gemini 2.5 Flash hoặc tra cứu nhanh bất kỳ linh kiện nào",
            positiveText = "⚡ Lưu & Phân tích AI",
            negativeText = "Đóng",
            onPositive = {
                val key = etApiKey?.text?.toString()?.trim().orEmpty()
                GeminiVisionClient.saveApiKey(this, key)
                updateAiEngineBadge()

                val manualQuery = etQuery?.text?.toString()?.trim().orEmpty()
                if (manualQuery.isNotEmpty() || latestCapturedBitmap != null) {
                    runAiAnalysis(
                        bitmap = latestCapturedBitmap,
                        fileHint = manualQuery,
                        userOrOcrHint = manualQuery
                    )
                } else {
                    showToast(
                        if (key.isNotEmpty()) "✓ Đã lưu khóa Gemini Vision AI!"
                        else "Đang dùng chế độ Hybrid AI Vision tích hợp sẵn."
                    )
                }
            }
        ) { container, _ ->
            StyledSheetHelper.addHighlightCard(
                context = this,
                container = container,
                badge = "🧠 CHẾ ĐỘ KÉP (CLOUD GEMINI + ON-DEVICE HYBRID)",
                title = "Hoạt động chính xác cả khi có mạng lẫn Offline",
                body = "• Nếu nhập Gemini API Key: Ảnh chụp Camera/Thư viện sẽ được gửi tới mô hình đa phương thức Gemini 2.5 Flash đọc trực tiếp từng dòng chữ trên bao bì & vi mạch.\n" +
                    "• Nếu để trống API Key: Hệ thống dùng bộ nhận diện Hybrid AI & Cơ sở dữ liệu Nghị định 43/2017 tích hợp sẵn (không bao giờ lỗi khi quay video báo cáo)."
            )
            etQuery = StyledSheetHelper.addStyledInput(
                context = this,
                container = container,
                label = "Nhập tên / mã vạch / số Sê-ri linh kiện cần truy xuất (tùy chọn)"
            )
            etApiKey = StyledSheetHelper.addStyledInput(
                context = this,
                container = container,
                label = "Gemini API Key (AIza... - để trống nếu dùng Hybrid AI sẵn có)",
                initialValue = GeminiVisionClient.getSavedApiKey(this)
            )
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Hiển thị toàn bộ kết quả lên 4 thẻ chuẩn bố cục mẫu
    // ---------------------------------------------------------------------------------------------

    private fun renderLensResult(
        res: HardwareLensResult,
        captured: Bitmap?,
        engineBadge: String = "AI Scanner"
    ) = with(binding) {
        currentResult = res
        isShowing3dMode = false
        showcaseView.visibility = View.GONE
        vpLensGallery.visibility = View.VISIBLE
        btnLens360View.text = "↻ 3D 360°"

        // 1. Khung ảnh trượt ngang 2 - 4 ảnh thật từ mạng (+ ảnh chụp Camera AI nếu có)
        val matchedStoreProd = res.storeProduct ?: CartRepository.products.value.firstOrNull {
            it.categoryId.equals(res.categoryId, ignoreCase = true)
        }
        val photoUrls = matchedStoreProd?.galleryImages.orEmpty()
        galleryPagerAdapter = ProductImagePagerAdapter(
            fallbackDrawableRes = CategoryUi.iconRes(res.categoryId),
            onPhotoClick = { pos ->
                val count = galleryPagerAdapter.itemCount
                if (count > 1) {
                    vpLensGallery.setCurrentItem((pos + 1) % count, true)
                }
            }
        )
        vpLensGallery.adapter = galleryPagerAdapter
        galleryPagerAdapter.submitUrls(photoUrls, leadingBitmap = captured)
        val totalSlides = galleryPagerAdapter.itemCount.coerceAtLeast(1)
        tvLensAngleIndex.text = "1/$totalSlides"
        renderGalleryDots(totalSlides, 0)

        tvAiScannerBadge.text = "⌜⌝ $engineBadge · ${res.confidencePct}%"
        showcaseView.setShowcaseProduct(
            captured = captured,
            category = res.categoryId,
            brand = res.brand,
            title = res.displayName,
            sku = res.trace.sku,
            origin = res.label.origin
        )

        tvLensScoreNum.text = String.format(Locale.US, "%.1f", res.rating)
        val soldFormatted = if (res.soldCount >= 1000) {
            String.format(Locale.US, "%.1fK", res.soldCount / 1000.0)
        } else {
            res.soldCount.toString()
        }
        tvLensReviewAndSold.text = "(${res.reviewCount} đánh giá) · Đã bán $soldFormatted"
        tvLensProductTitle.text = res.displayName

        // 2. Giá bán, Ưu đãi & Tóm tắt 2 - 3 ý nổi bật
        tvLensSalePrice.text = Formatters.vnd(this@HardwareLensActivity, res.salePrice)
        tvLensListPrice.paintFlags = tvLensListPrice.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
        tvLensListPrice.text = Formatters.vnd(this@HardwareLensActivity, res.listPrice)
        tvLensDiscountPct.text = "(-${res.discountPct}%)"

        tvTagInstallment.text = res.promoTags.getOrElse(0) { "Trả góp 0%" }
        tvTagFreeship.text = res.promoTags.getOrElse(1) { "Miễn phí vận chuyển" }
        tvTagGift.text = res.promoTags.getOrElse(2) { "Quà tặng hãng" }

        tvLensFunctionUsage.text = res.functionUsage
        tvLensHighlights.text = res.highlights.take(3).joinToString("\n") { "• $it" }

        // 3. Thông tin mua hàng nhanh: Mã SKU, Tồn kho & Độ tương thích với bộ Tự Build PC
        val traceBuilder = SpannableStringBuilder()
        appendBoldKeyLine(traceBuilder, "• Mã SKU: ", res.trace.sku)
        appendBoldKeyLine(traceBuilder, "• Trạng thái kho: ", res.trace.stockText)
        appendBoldKeyLine(
            traceBuilder,
            "• Phù hợp lắp cho: ",
            res.suitableFor.take(2).joinToString(" · "),
            addNewline = false
        )
        tvLensTraceLeftColumn.text = traceBuilder

        val shortCompat = res.buildCompatibility.take(2).joinToString("\n").ifBlank {
            "✓ Tương thích tốt với cấu hình Tự Build PC hiện tại"
        }
        tvLensBuildCheckStrip.text = shortCompat
        if (res.hasBuildConflict) {
            tvLensBuildCheckStrip.setBackgroundColor(
                ContextCompat.getColor(this@HardwareLensActivity, R.color.warning_container)
            )
            tvLensBuildCheckStrip.setTextColor(
                ContextCompat.getColor(this@HardwareLensActivity, R.color.warning)
            )
        } else {
            tvLensBuildCheckStrip.setBackgroundColor(
                ContextCompat.getColor(this@HardwareLensActivity, R.color.brand_primary_container)
            )
            tvLensBuildCheckStrip.setTextColor(
                ContextCompat.getColor(this@HardwareLensActivity, R.color.brand_on_primary_container)
            )
        }
    }

    private fun buildGreenCheckList(lines: List<String>): SpannableStringBuilder {
        val sb = SpannableStringBuilder()
        lines.forEachIndexed { idx, line ->
            val start = sb.length
            sb.append("✓ ")
            sb.setSpan(
                ForegroundColorSpan(Color.parseColor("#16A34A")),
                start,
                start + 1,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            sb.setSpan(
                StyleSpan(Typeface.BOLD),
                start,
                start + 1,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            sb.append(line)
            if (idx < lines.lastIndex) sb.append("\n")
        }
        return sb
    }

    private fun appendBoldKeyLine(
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

    private fun appendBoldKeyPairLine(
        sb: SpannableStringBuilder,
        key1: String,
        val1: String,
        key2: String,
        val2: String
    ) {
        val s1 = sb.length
        sb.append(key1)
        sb.setSpan(StyleSpan(Typeface.BOLD), s1, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        sb.append(val1)

        val s2 = sb.length
        sb.append(key2)
        sb.setSpan(StyleSpan(Typeface.BOLD), s2, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        sb.append(val2)
        sb.append("\n")
    }

    // ---------------------------------------------------------------------------------------------
    // Thao tác Chứng thư QR, Chia sẻ, Tư vấn AI, Đưa vào Build PC & Mua ngay
    // ---------------------------------------------------------------------------------------------

    private fun showDigitalOriginCertificateSheet() {
        val res = currentResult ?: return
        StyledSheetHelper.showCustomSheet(
            context = this,
            badgeText = "🛡 ELECTRONIC ORIGIN & GS1 BARCODE VERIFIED",
            title = "Chứng Thư Xác Thực Nguồn Gốc & Bảo Hành",
            subtitle = "Mã SKU: ${res.trace.sku} · EAN-13: ${res.trace.barcodeEan13}",
            positiveText = "Đóng chứng thư",
            negativeText = null
        ) { container, _ ->
            StyledSheetHelper.addHighlightCard(
                context = this,
                container = container,
                badge = "✓ XÁC THỰC CHÍNH HÃNG 100%",
                title = res.displayName,
                body = "• Số Sê-ri định danh: ${res.trace.serialNumber}\n" +
                    "• Cổng truy xuất QR: ${res.trace.traceUrl}\n" +
                    "• Đơn vị chịu trách nhiệm: ${res.label.responsibleOrg}\n" +
                    "• Xuất xứ: ${res.label.origin}\n" +
                    "• Vị trí lưu kho: ${res.trace.shelfLocation}",
                bgColorHex = "#ECFDF5",
                strokeColorHex = "#6EE7B7",
                badgeColorHex = "#047857"
            )
        }
    }

    private fun shareCurrentComplianceSheet() {
        val res = currentResult ?: return
        val shareBody = buildString {
            appendLine("=== HỒ SƠ SẢN PHẨM & TRUY XUẤT NGUỒN GỐC (PC PARTS AI LENS) ===")
            appendLine("Sản phẩm: ${res.displayName}")
            appendLine("Giá ưu đãi: ${Formatters.vnd(this@HardwareLensActivity, res.salePrice)} (Giá niêm yết: ${Formatters.vnd(this@HardwareLensActivity, res.listPrice)})")
            appendLine("Mã SKU: ${res.trace.sku} | EAN-13: ${res.trace.barcodeEan13} | ${res.trace.serialNumber}")
            appendLine("Phù hợp bộ phận: ${res.suitableFor.joinToString(" | ")}")
            appendLine("Xuất xứ: ${res.label.origin}")
            appendLine("Đơn vị chịu trách nhiệm: ${res.label.responsibleOrg}")
            append("Link truy xuất chính hãng: ${res.trace.traceUrl}")
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareBody)
        }
        startActivity(Intent.createChooser(intent, "Chia sẻ hồ sơ truy xuất linh kiện"))
    }

    private fun openAiConsultationForCurrentResult() {
        val res = currentResult
        val combined = buildList {
            addAll(CartRepository.activeBuildProducts.value)
            res?.storeProduct?.let { prod ->
                if (none { it.id == prod.id }) add(prod)
            }
        }
        AiAssistantHelper.showAssistantDialog(
            context = this,
            currentBuildProducts = combined,
            onOpenBuildPc = { handleAddToBuildPc() }
        )
    }

    private fun handleAddToBuildPc() {
        if (!CartRepository.isLoggedIn) {
            promptGuestLogin("Thêm linh kiện vừa quét vào Tự Build PC")
            return
        }
        val prod = currentResult?.storeProduct
        if (prod == null) {
            showToast("Linh kiện này là mẫu tham chiếu bên ngoài kho — Đang mở Tự Build PC để chọn mẫu tương đương!", isWarning = true)
            startActivity(Intent(this, BuildPcActivity::class.java))
            return
        }
        if (!prod.inStock) {
            showToast("Sản phẩm ${prod.name} hiện đang tạm hết hàng tại kho!", isWarning = true)
            return
        }
        CartRepository.setPendingBuildProduct(prod)
        startActivity(Intent(this, BuildPcActivity::class.java))
    }

    private fun handleBuyNow() {
        if (!CartRepository.isLoggedIn) {
            promptGuestLogin("Đặt mua ngay linh kiện vừa quét")
            return
        }
        val prod = currentResult?.storeProduct
        if (prod == null || !prod.inStock) {
            showToast("Linh kiện hiện chưa sẵn kho để đặt trực tiếp — Hãy bấm Tư vấn để đặt Pre-order!", isWarning = true)
            return
        }
        CartRepository.add(prod)
        CheckoutFlowHelper.startCheckoutFlow(
            context = this,
            onOrderSuccess = { order ->
                showToast("🎉 Đã đặt đơn hàng ${order.id} thành công!")
            }
        )
    }

    private fun promptGuestLogin(actionName: String) {
        StyledSheetHelper.showCustomSheet(
            context = this,
            badgeText = "🔒 YÊU CẦU ĐĂNG NHẬP TÀI KHOẢN",
            title = "Đăng nhập để tiếp tục",
            subtitle = "Chức năng: $actionName",
            positiveText = "🔑 Đăng nhập / Đăng ký ngay",
            negativeText = "Đóng",
            onPositive = {
                startActivity(Intent(this, AuthActivity::class.java))
            }
        ) { container, _ ->
            StyledSheetHelper.addHighlightCard(
                context = this,
                container = container,
                badge = "👤 CHẾ ĐỘ KHÁCH VÃNG LAI",
                title = "Khách vãng lai vẫn được dùng AI Scanner miễn phí",
                body = "Bạn có thể chụp ảnh linh kiện, tra cứu nhãn Nghị định 43/2017/NĐ-CP và kiểm tra mã vạch thoải mái. Để đưa vào Tự Build PC hoặc Mua ngay, vui lòng đăng nhập tài khoản!"
            )
        }
    }

    private fun decodeBitmapFromUri(uri: Uri, maxTargetDim: Int = 1280): Bitmap? {
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, boundsOpts)
            }
            var sample = 1
            while (boundsOpts.outWidth / sample > maxTargetDim || boundsOpts.outHeight / sample > maxTargetDim) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun queryFileName(uri: Uri): String {
        return try {
            contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx).orEmpty() else ""
            }.orEmpty()
        } catch (_: Exception) {
            uri.lastPathSegment.orEmpty()
        }
    }

    private fun showToast(message: String, isWarning: Boolean = false) {
        LucianUiEffects.showStackedToast(
            context = this,
            message = message,
            anchorOrRoot = binding.lensRoot,
            isWarning = isWarning
        )
    }
}
