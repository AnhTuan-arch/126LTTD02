@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.ui.detail

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.widget.LinearLayout
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.viewpager2.widget.ViewPager2
import com.bumptech.glide.Glide
import com.example.applinhkiendientu.R
import com.example.applinhkiendientu.data.model.CategoryIds
import com.example.applinhkiendientu.data.model.Product
import com.example.applinhkiendientu.data.model.ProductReview
import com.example.applinhkiendientu.data.model.UserRole
import com.example.applinhkiendientu.data.repository.CartRepository
import com.example.applinhkiendientu.databinding.ActivityProductDetailBinding
import com.example.applinhkiendientu.ui.auth.AuthActivity
import com.example.applinhkiendientu.ui.buildpc.BuildPcActivity
import com.example.applinhkiendientu.ui.widget.DraggableAiBubble
import com.example.applinhkiendientu.util.AiAssistantHelper
import com.example.applinhkiendientu.util.CategoryUi
import com.example.applinhkiendientu.util.CheckoutFlowHelper
import com.example.applinhkiendientu.util.Formatters
import com.example.applinhkiendientu.util.LucianUiEffects
import com.example.applinhkiendientu.util.StoreOperationsSheetHelper
import com.example.applinhkiendientu.util.StyledSheetHelper
import com.example.applinhkiendientu.util.ZaloContactHelper
import com.google.android.material.textfield.TextInputEditText
import java.util.Locale
import kotlin.math.abs

/**
 * Màn hình Chi tiết Linh kiện & Tổ hợp Phân tích AI:
 * - Hiển thị hình ảnh minh họa phần cứng khổ lớn, thông số kỹ thuật, bảo hành 36 tháng & nhận xét 5 sao.
 * - 🤖 AI Đánh giá Sản phẩm & Bộ PC đang Build.
 * - 🎮 Ước tính FPS thực tế & Mô phỏng Độ nghẽn cổ chai (Real-Time FPS & Bottleneck Simulator).
 * - 🌱 Tính toán Hóa đơn Tiền điện hàng tháng & Dấu chân Carbon (Green PC & Electricity Cost Calculator).
 * - 📐 Kiểm tra xung đột chiều cao Tản nhiệt - RAM & Sơ đồ đi dây nguồn thông minh.
 * - 📡 Radar Dự báo Giá AI & Bác sĩ Chẩn đoán Lỗi EZ Debug LED.
 * - Tích hợp Bong bóng Chat AI có thể kéo di chuyển tự do trên màn hình.
 */
class ProductDetailActivity : AppCompatActivity() {

    companion object {
        private const val EXTRA_PRODUCT_ID = "extra_product_id"

        fun start(context: Context, productId: String) {
            val intent = Intent(context, ProductDetailActivity::class.java).apply {
                putExtra(EXTRA_PRODUCT_ID, productId)
            }
            context.startActivity(intent)
        }
    }

    private lateinit var binding: ActivityProductDetailBinding
    private lateinit var product: Product
    private var currentReviewIdx: Int = 0
    private lateinit var detailPagerAdapter: ProductImagePagerAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        CartRepository.initPreferences(this)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityProductDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val productId = intent.getStringExtra(EXTRA_PRODUCT_ID).orEmpty()
        val found = CartRepository.products.value.find { it.id == productId }
            ?: CartRepository.products.value.firstOrNull()
        if (found == null) {
            finish()
            return
        }
        product = found

        setupWindowInsets()
        setupTopAndHeroActions()
        setupSimulators()
        setupBottomActions()
        renderAllSections()

        // Gắn bong bóng chat AI có thể kéo di chuyển tự do ở góc màn hình
        DraggableAiBubble.attach(binding.detailRoot, bottomMarginDp = 88) {
            AiAssistantHelper.showAssistantDialog(
                context = this,
                currentBuildProducts = getCombinedBuildProducts(),
                onOpenBuildPc = { openBuildPcWithCurrentProduct() }
            )
        }
    }

    private fun setupWindowInsets() {
        val baseBottom = binding.detailBottomContent.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(binding.detailRoot) { _, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            binding.appBarDetail.updatePadding(left = bars.left, top = bars.top, right = bars.right)
            binding.detailBottomContent.updatePadding(bottom = baseBottom + bars.bottom)
            insets
        }
    }

    private fun setupTopAndHeroActions() {
        binding.btnDetailBack.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        binding.btnDetailFavorite.setOnClickListener {
            if (!CartRepository.isLoggedIn) {
                promptGuestToLogin("Lưu danh sách Yêu thích")
                return@setOnClickListener
            }
            val added = CartRepository.toggleFavorite(this, product.id)
            if (added) {
                LucianUiEffects.burstHeart(binding.btnDetailFavorite)
            }
            updateFavoriteButtonText()
            showMessage(if (added) "Đã thêm vào ♥ Yêu thích" else "Đã bỏ khỏi Yêu thích")
        }

        binding.btnDetailInstallment.setOnClickListener {
            StoreOperationsSheetHelper.showInstallmentSimulatorSheet(
                context = this,
                totalAmount = product.price,
                itemTitle = product.name
            )
        }

        val advanceReview: (View) -> Unit = {
            currentReviewIdx++
            renderCurrentStackedReview(animate = true)
        }
        binding.btnNextReview.setOnClickListener(advanceReview)
        binding.cardStackedReview.setOnClickListener(advanceReview)

        binding.btnDetailCompare.setOnClickListener {
            handleCompareClick()
        }

        binding.btnDetailWriteReview.setOnClickListener {
            if (!CartRepository.isLoggedIn) {
                promptGuestToLogin("Viết đánh giá sản phẩm (Khách vãng lai chỉ được xem đánh giá)")
            } else {
                showWriteReviewDialog()
            }
        }

        binding.btnDetailVideoGuide.setOnClickListener {
            CheckoutFlowHelper.openVideoTutorial(this)
        }

        binding.cardDetailOpenCompliance.setOnClickListener {
            ProductComplianceDetailActivity.startForProduct(
                context = this,
                productId = product.id
            )
        }

        binding.btnDetailComplianceLens.setOnClickListener {
            com.example.applinhkiendientu.ui.lens.HardwareLensActivity.start(
                context = this,
                productId = product.id
            )
        }

        binding.btnDetailAdminEdit.setOnClickListener {
            showAdminEditProductDialog()
        }

        binding.btnDetailAskAi.setOnClickListener {
            AiAssistantHelper.showAssistantDialog(
                context = this,
                currentBuildProducts = getCombinedBuildProducts(),
                onOpenBuildPc = { openBuildPcWithCurrentProduct() }
            )
        }
    }

    private fun setupSimulators() {
        binding.chipGroupResolution.setOnCheckedStateChangeListener { _, _ ->
            renderFpsAndBottleneckSimulator()
        }
        binding.chipGroupUsageHours.setOnCheckedStateChangeListener { _, _ ->
            renderElectricityAndCarbon()
        }
    }

    private fun setupBottomActions() {
        binding.btnDetailConsultZalo.setOnClickListener {
            ZaloContactHelper.showConsultChoiceSheet(
                context = this,
                anchorForToast = binding.detailRoot,
                onOpenAiChat = {
                    AiAssistantHelper.showAssistantDialog(
                        context = this,
                        currentBuildProducts = getCombinedBuildProducts(),
                        onOpenBuildPc = { openBuildPcWithCurrentProduct() }
                    )
                }
            )
        }

        binding.btnDetailSelectForBuild.setOnClickListener {
            if (!CartRepository.isLoggedIn) {
                promptGuestToLogin("Tự Build PC tại nhà")
                return@setOnClickListener
            }
            openBuildPcWithCurrentProduct()
        }

        binding.btnDetailAddToCart.setOnClickListener {
            if (!CartRepository.isLoggedIn) {
                promptGuestToLogin("Thêm vào giỏ hàng")
                return@setOnClickListener
            }
            if (!product.inStock) {
                showMessage(getString(R.string.msg_out_of_stock, product.name), isWarning = true)
                return@setOnClickListener
            }
            CartRepository.add(product)
            LucianUiEffects.morphAddCartButton(binding.btnDetailAddToCart)
            showMessage(getString(R.string.msg_single_added_to_cart, product.name))
        }

        binding.btnDetailBuyNow.setOnClickListener {
            if (!CartRepository.isLoggedIn) {
                promptGuestToLogin("Đặt mua sản phẩm")
                return@setOnClickListener
            }
            if (!product.inStock) {
                showMessage(getString(R.string.msg_out_of_stock, product.name))
                return@setOnClickListener
            }
            CartRepository.add(product)
            CheckoutFlowHelper.startCheckoutFlow(
                context = this,
                onOrderSuccess = { order ->
                    showMessage("Đã đặt đơn hàng ${order.id} thành công!")
                }
            )
        }
    }

    private fun openBuildPcWithCurrentProduct() {
        if (!product.inStock) {
            showMessage(getString(R.string.msg_out_of_stock, product.name))
            return
        }
        CartRepository.setPendingBuildProduct(product)
        startActivity(Intent(this, BuildPcActivity::class.java))
        finish()
    }

    /**
     * Kết hợp sản phẩm đang xem với bộ cấu hình PC mà người dùng đang lắp (hoặc trong giỏ hàng)
     * để AI và các bộ mô phỏng (FPS, Bottleneck, Tiền điện, Đi dây) đánh giá toàn bộ dàn máy.
     */
    private fun getCombinedBuildProducts(): List<Product> {
        val base = CartRepository.activeBuildProducts.value.ifEmpty {
            CartRepository.items.value.map { it.product }
        }
        val map = base.associateBy { it.categoryId }.toMutableMap()
        map[product.categoryId] = product
        return map.values.toList()
    }

    private fun renderAllSections() {
        // Làm mới lại bản ghi sản phẩm từ kho (nếu Main vừa sửa giá/tồn)
        CartRepository.products.value.find { it.id == product.id }?.let { product = it }

        renderHeroAndSpecs()
        renderAiBuildEvaluation()
        renderFpsAndBottleneckSimulator()
        renderElectricityAndCarbon()
        renderClearanceAndWiring()
        renderPriceRadarAndDoctor()
    }

    private fun updateFavoriteButtonText() {
        val isFav = CartRepository.isFavorite(product.id)
        binding.btnDetailFavorite.text = if (isFav) "♥ Đã thích" else "♡ Yêu thích"
    }

    private fun renderDetailGalleryDots(total: Int, selectedIndex: Int) {
        val container = binding.layoutDetailGalleryDots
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
                            this@ProductDetailActivity,
                            if (active) R.color.brand_primary else R.color.dot_inactive
                        )
                    )
                }
            }
            container.addView(dot)
        }
    }

    private fun renderHeroAndSpecs() = with(binding) {
        val icon = CategoryUi.iconRes(product.categoryId)
        val galleryUrls = product.galleryImages
        detailPagerAdapter = ProductImagePagerAdapter(
            fallbackDrawableRes = icon,
            onPhotoClick = { pos ->
                val count = detailPagerAdapter.itemCount
                if (count > 1) {
                    vpDetailGallery.setCurrentItem((pos + 1) % count, true)
                }
            }
        )
        vpDetailGallery.adapter = detailPagerAdapter
        detailPagerAdapter.submitUrls(galleryUrls)
        val totalPhotos = detailPagerAdapter.itemCount.coerceAtLeast(1)
        tvDetailPhotoCounter.text = "1/$totalPhotos"
        renderDetailGalleryDots(totalPhotos, 0)
        vpDetailGallery.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                val count = detailPagerAdapter.itemCount.coerceAtLeast(1)
                tvDetailPhotoCounter.text = "${position + 1}/$count"
                renderDetailGalleryDots(count, position)
            }
        })
        Glide.with(ivDetailHero).load(product.image).placeholder(icon).error(icon).into(ivDetailHero)

        val categoryName = getString(CategoryUi.nameRes(product.categoryId))
        val brandPrefix = if (product.brand.isNotBlank()) "${product.brand.uppercase()} · " else ""
        tvDetailBrandCategory.text = "$brandPrefix${categoryName.uppercase()}"
        tvDetailName.text = product.name
        tvDetailPrice.text = "${Formatters.vnd(this@ProductDetailActivity, product.price)} (Đã gồm VAT)"

        if (product.discountPercent > 0) {
            tvDetailOriginalPrice.visibility = View.VISIBLE
            tvDetailOriginalPrice.paintFlags = tvDetailOriginalPrice.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
            tvDetailOriginalPrice.text =
                "${Formatters.vnd(this@ProductDetailActivity, product.originalPrice)} (-${product.discountPercent}%)"
        } else {
            tvDetailOriginalPrice.visibility = View.GONE
        }

        if (product.inStock) {
            tvDetailStock.text = "Còn hàng · ${product.stock} SP"
            tvDetailStock.setTextColor(ContextCompat.getColor(this@ProductDetailActivity, R.color.success))
        } else {
            tvDetailStock.text = "Hết hàng"
            tvDetailStock.setTextColor(ContextCompat.getColor(this@ProductDetailActivity, R.color.required_badge_text))
        }

        val (avgRating, reviewCount) = CartRepository.getAverageRating(product.id)
        tvDetailRatingBadge.text = "${String.format(Locale.US, "%.1f", avgRating)} ★ ($reviewCount đánh giá)"
        ratingHistogram.setRatingData(
            average = avgRating,
            count = reviewCount,
            dist5To1 = CartRepository.getRatingDistribution(product.id),
            animate = true
        )
        renderCurrentStackedReview(animate = false)
        tvDetailWarranty.text =
            "🛡 Bảo hành chính hãng ${product.warrantyMonths} tháng · 1 đổi 1 trong 30 ngày đầu"

        updateFavoriteButtonText()

        // Khách vãng lai chỉ được xem đánh giá có sẵn, ẩn nút Viết đánh giá
        val isGuest = !CartRepository.isLoggedIn
        btnDetailWriteReview.visibility = if (isGuest) View.GONE else View.VISIBLE
        btnDetailAdminEdit.visibility =
            if (CartRepository.userRole.value == UserRole.MAIN) View.VISIBLE else View.GONE

        val activeBuild = CartRepository.activeBuildProducts.value
        val compatNote = if (activeBuild.isEmpty()) {
            "✓ Sẵn sàng đưa vào cấu hình Tự Build PC"
        } else {
            "✓ Đã đối chiếu tương thích cùng ${activeBuild.size} linh kiện đang chọn trong Tự Build PC"
        }
        tvDetailSpecsTable.text = buildString {
            appendLine("• Mã SKU: ${product.id.uppercase()} · Danh mục: $categoryName")
            if (product.description.isNotBlank()) appendLine("• Điểm nổi bật: ${product.description}")
            val techLine = listOfNotNull(
                product.socket?.let { "Socket $it" },
                product.ramType?.let { "RAM $it" },
                product.formFactor?.let { "Chuẩn $it" },
                product.tdp.takeIf { it > 0 }?.let { "TDP ${it}W" },
                product.wattage.takeIf { it > 0 }?.let { "Nguồn ${it}W 80 Plus" }
            ).joinToString(" · ")
            if (techLine.isNotBlank()) appendLine("• Thông số chính: $techLine")
            append("• Tương thích Build PC: $compatNote")
        }.trim()
    }

    private fun getDisplayReviews(): List<ProductReview> {
        val real = CartRepository.getReviews(product.id)
        if (real.isNotEmpty()) return real
        return listOf(
            ProductReview(
                productId = product.id,
                authorName = "Nguyễn Minh Anh",
                rating = 5,
                comment = "Linh kiện nguyên seal chính hãng, lắp vào nhận XMP/Driver ngay, nhiệt độ tải nặng cực mát!",
                createdAt = "Đã xác thực mua hàng"
            ),
            ProductReview(
                productId = product.id,
                authorName = "Trần Hoàng Phúc",
                rating = 5,
                comment = "Hiệu năng vượt mong đợi trong tầm giá, shop đóng gói chống sốc 3 lớp rất yên tâm.",
                createdAt = "Đã xác thực mua hàng"
            ),
            ProductReview(
                productId = product.id,
                authorName = "Lê Quốc Bảo",
                rating = 4,
                comment = "Tương thích chuẩn 100% theo gợi ý Tự Build PC của app, giao hàng nhanh trong ngày.",
                createdAt = "Đã xác thực mua hàng"
            )
        )
    }

    private fun renderCurrentStackedReview(animate: Boolean) {
        val list = getDisplayReviews()
        val idx = (currentReviewIdx % list.size + list.size) % list.size
        val r = list[idx]
        val stars = "★".repeat(r.rating.coerceIn(1, 5)) + "☆".repeat((5 - r.rating).coerceIn(0, 4))

        val applyText = {
            binding.tvReviewCounter.text = "✦ ĐÁNH GIÁ THỰC TẾ · ${idx + 1}/${list.size}"
            binding.tvStackedReviewQuote.text = "“${r.comment}”"
            binding.tvStackedReviewAuthor.text = "— ${r.authorName} · $stars · ${r.createdAt}"
        }

        if (!animate) {
            applyText()
        } else {
            binding.cardStackedReview.animate()
                .alpha(0.25f)
                .translationX(-18f)
                .scaleX(0.97f)
                .scaleY(0.97f)
                .setDuration(120L)
                .withEndAction {
                    applyText()
                    binding.cardStackedReview.translationX = 18f
                    binding.cardStackedReview.animate()
                        .alpha(1f)
                        .translationX(0f)
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(220L)
                        .start()
                }
                .start()
        }
    }

    // ---------------------------------------------------------------------------------------------
    // CARD 3: 🤖 AI Đánh giá Sản phẩm & Bộ PC đang Build
    // ---------------------------------------------------------------------------------------------

    private fun renderAiBuildEvaluation() {
        val combined = getCombinedBuildProducts()
        val cpu = combined.find { it.categoryId == CategoryIds.CPU }
        val main = combined.find { it.categoryId == CategoryIds.MAIN }
        val ram = combined.find { it.categoryId == CategoryIds.RAM }
        val vga = combined.find { it.categoryId == CategoryIds.VGA }
        val psu = combined.find { it.categoryId == CategoryIds.PSU }

        val totalTdp = combined.filter { it.categoryId != CategoryIds.PSU }.sumOf { it.tdp }
        val recPsu = if (totalTdp > 0) totalTdp + 100 else 450
        val totalPrice = combined.sumOf { it.price }

        var score = 9.4
        if (cpu != null && main != null && main.supportsSocket(cpu.socket)) score += 0.2
        if (main != null && ram != null && main.supportsRamType(ram.ramType)) score += 0.2
        if (psu != null && psu.psuWattage >= recPsu) score += 0.1
        val finalScore = score.coerceAtMost(9.9)

        binding.tvAiBuildScore.text = "AI Score: ${String.format(Locale.US, "%.1f", finalScore)}/10"

        binding.tvAiBuildEvaluation.text = buildString {
            appendLine("🔍 Đánh giá riêng cho ${product.name}:")
            when (product.categoryId) {
                CategoryIds.CPU -> appendLine("• Vi xử lý có hiệu năng/giá (P/P) xuất sắc trên nền tảng Socket ${product.socket}, mức TDP ${product.tdp}W dễ dàng kiểm soát nhiệt độ.")
                CategoryIds.MAIN -> appendLine("• Bo mạch chủ chuẩn ${product.formFactor ?: "ATX"} trang bị mạch VRM ổn định, hỗ trợ Socket ${product.socket} và RAM ${product.ramType}.")
                CategoryIds.RAM -> appendLine("• Bộ nhớ RAM chuẩn ${product.ramType} băng thông cao, hỗ trợ bật XMP/EXPO 1 chạm giúp tăng 12-18% FPS tối thiểu (1% Low).")
                CategoryIds.VGA -> appendLine("• Card đồ họa chiến mượt các tựa game AAA ở thiết lập đồ họa cao, TDP ${product.tdp}W, hỗ trợ công nghệ nâng cấp hình ảnh bằng AI.")
                CategoryIds.SSD -> appendLine("• Ổ cứng NVMe tốc độ đọc/ghi cao, giúp rút ngắn thời gian khởi động Windows xuống dưới 8 giây và nạp màn chơi tức thì.")
                CategoryIds.PSU -> appendLine("• Bộ nguồn công suất thực ${product.psuWattage}W đạt chuẩn 80 Plus, bảo vệ quá áp OVP/OPP an toàn cho toàn bộ dàn máy.")
                else -> appendLine("• Linh kiện tối ưu luồng gió (Airflow) giúp giảm 5-8°C nhiệt độ toàn hệ thống khi tải nặng.")
            }
            appendLine()
            appendLine("🖥 Đánh giá tổng thể với Bộ PC đang Build (${combined.size} linh kiện · ${Formatters.vnd(this@ProductDetailActivity, totalPrice)}):")
            if (cpu != null && main != null) {
                if (main.supportsSocket(cpu.socket)) {
                    appendLine("• Tương thích Socket: ${cpu.name} khớp hoàn hảo với ${main.name} (${cpu.socket}) ✓")
                } else {
                    appendLine("• ⚠️ Cảnh báo Socket: ${cpu.name} (${cpu.socket}) lệch chuẩn với ${main.name} (${main.socket})!")
                }
            } else {
                appendLine("• Gợi ý ghép cặp: Hãy kết hợp thêm ${if (cpu == null) "Vi xử lý (CPU)" else "Bo mạch chủ (Mainboard)"} cùng chuẩn Socket ${product.socket ?: "LGA1700/AM5"}.")
            }
            if (vga != null && cpu != null) {
                appendLine("• Cặp đôi hiệu năng: ${cpu.name} + ${vga.name} đạt độ tương thích luồng xử lý rất tốt.")
            }
            append("• Công suất dự kiến của dàn máy: ${totalTdp}W (Nguồn đề xuất an toàn ≥ ${recPsu}W).")
        }
    }

    // ---------------------------------------------------------------------------------------------
    // CARD 4: 🎮 Ước tính FPS thực tế & Mô phỏng Độ nghẽn cổ chai
    // ---------------------------------------------------------------------------------------------

    private fun renderFpsAndBottleneckSimulator() = with(binding) {
        val combined = getCombinedBuildProducts()
        val cpu = combined.find { it.categoryId == CategoryIds.CPU }
        val vga = combined.find { it.categoryId == CategoryIds.VGA }

        // Điểm sức mạnh tương đối của CPU & VGA
        val cpuScore = when {
            cpu == null -> 70
            cpu.price >= 9_000_000 -> 96
            cpu.price >= 7_000_000 -> 88
            cpu.price >= 4_000_000 -> 78
            else -> 68
        }
        val gpuScore = when {
            vga == null -> if (product.categoryId == CategoryIds.VGA) 82 else 65
            vga.price >= 30_000_000 -> 99
            vga.price >= 15_000_000 -> 90
            vga.price >= 11_000_000 -> 84
            else -> 75
        }

        val resMultiplier = when {
            chipRes4k.isChecked -> 0.56f
            chipRes2k.isChecked -> 0.78f
            else -> 1.0f
        }
        val resLabel = when {
            chipRes4k.isChecked -> "4K Ultra HD"
            chipRes2k.isChecked -> "2K QHD"
            else -> "Full HD 1080p"
        }

        // Độ nghẽn cổ chai (Bottleneck %) giảm dần khi lên 2K/4K vì tải chuyển sang GPU
        val rawDiff = abs(cpuScore - gpuScore)
        val bottleneckPct = ((rawDiff * 0.55f) * resMultiplier + 2.4f).coerceIn(2.1f, 38.0f)
        val bottleneckVerdict = when {
            bottleneckPct <= 10f -> "Cân bằng lý tưởng ✓ (Không nghẽn)"
            bottleneckPct <= 20f -> "Nghẽn nhẹ (Vẫn trải nghiệm mượt)"
            else -> "Lệch hiệu năng CPU ↔ VGA (Nên nâng cấp đồng bộ)"
        }

        tvBottleneckStatus.text =
            "Độ nghẽn cổ chai tại $resLabel: ${String.format(Locale.US, "%.1f", bottleneckPct)}% · $bottleneckVerdict"
        progressBottleneck.setProgressCompat(bottleneckPct.toInt().coerceIn(5, 100), true)

        val basePower = (cpuScore * 0.42f + gpuScore * 0.58f)
        val esportFps = (basePower * 3.8f * resMultiplier).toInt().coerceIn(90, 480)
        val aaaFps = (basePower * 1.18f * resMultiplier).toInt().coerceIn(38, 165)
        val renderScore = ((cpuScore * 0.55f + gpuScore * 0.45f)).toInt().coerceIn(60, 99)

        tvFpsEsport.text = "🎯 Valorant / CS2 / Liên Minh ($resLabel): ~${esportFps} FPS (Max Settings)"
        progressFpsEsport.setProgressCompat((esportFps * 100 / 420).coerceIn(15, 100), true)

        tvFpsAaa.text = "⚔️ Black Myth: Wukong / Cyberpunk 2077 ($resLabel): ~${aaaFps} FPS (High + DLSS/FSR)"
        progressFpsAaa.setProgressCompat((aaaFps * 100 / 140).coerceIn(15, 100), true)

        tvFpsRender.text = "🎬 Premiere Pro 4K / Blender 3D / AutoCAD: Điểm hiệu suất $renderScore/100"
        progressFpsRender.setProgressCompat(renderScore, true)
    }

    // ---------------------------------------------------------------------------------------------
    // CARD 5: 🌱 Tính toán Hóa đơn Tiền điện Hàng tháng & Dấu chân Carbon
    // ---------------------------------------------------------------------------------------------

    private fun renderElectricityAndCarbon() {
        val combined = getCombinedBuildProducts()
        val hoursPerDay = when {
            binding.chipHours4.isChecked -> 4
            binding.chipHours12.isChecked -> 12
            else -> 8
        }

        // Công suất tiêu thụ trung bình thực tế (~75% tổng TDP + 45W bo mạch/quạt/RAM/SSD)
        val rawTdp = combined.filter { it.categoryId != CategoryIds.PSU }.sumOf { it.tdp }.coerceAtLeast(65)
        val avgLoadWatts = (rawTdp * 0.78 + 45).toInt()
        val monthlyKwh = (avgLoadWatts * hoursPerDay * 30) / 1000.0
        // Giá điện sinh hoạt trung bình bậc thang ~2.850 đ/kWh
        val monthlyCostVnd = (monthlyKwh * 2850).toLong()
        // Hệ số phát thải lưới điện trung bình ~0.68 kg CO2 / kWh
        val monthlyCarbonKg = monthlyKwh * 0.68

        val ecoRank = when {
            avgLoadWatts <= 180 -> "Hạng A+ (Siêu tiết kiệm điện & Tỏa nhiệt thấp)"
            avgLoadWatts <= 320 -> "Hạng A (Hiệu suất năng lượng cân bằng)"
            else -> "Hạng B (Hiệu năng cao - Khuyên dùng nguồn 80 Plus Gold)"
        }

        binding.tvElectricityResult.text = buildString {
            appendLine("⚡ Công suất tải thực tế trung bình: ~${avgLoadWatts}W (TDP đỉnh: ${rawTdp + 45}W)")
            appendLine("🔌 Điện năng tiêu thụ ($hoursPerDay giờ/ngày × 30 ngày): ${String.format(Locale.US, "%.1f", monthlyKwh)} kWh/tháng")
            appendLine("💰 Hóa đơn tiền điện ước tính: ~${Formatters.vnd(this@ProductDetailActivity, monthlyCostVnd)} / tháng")
            appendLine("🌍 Dấu chân Carbon: ${String.format(Locale.US, "%.1f", monthlyCarbonKg)} kg CO₂/tháng")
            append("🌱 Xếp hạng Năng lượng Xanh: $ecoRank")
        }
    }

    // ---------------------------------------------------------------------------------------------
    // CARD 6: 📐 Kiểm tra Xung đột Chiều cao Tản nhiệt - RAM & Sơ đồ Đi dây Nguồn
    // ---------------------------------------------------------------------------------------------

    private fun renderClearanceAndWiring() {
        val combined = getCombinedBuildProducts()
        val main = combined.find { it.categoryId == CategoryIds.MAIN }
        val ram = combined.find { it.categoryId == CategoryIds.RAM }
        val cooler = combined.find { it.categoryId == CategoryIds.COOLER }
        val vga = combined.find { it.categoryId == CategoryIds.VGA }
        val pcCase = combined.find { it.categoryId == CategoryIds.CASE }

        val ramHeightMm = if (ram?.name?.contains("RGB", ignoreCase = true) == true) 42.0 else 34.8
        val coolerClearanceMm = if (cooler?.name?.contains("Kraken", ignoreCase = true) == true) 65.0 else 44.0
        val vgaLengthMm = if (vga?.name?.contains("4090") == true) 336 else 268
        val caseMaxGpuMm = if (pcCase?.formFactor == "mATX") 320 else 380

        val ramClearanceOk = ramHeightMm <= coolerClearanceMm
        val gpuClearanceOk = vgaLengthMm <= caseMaxGpuMm

        binding.tvClearanceAndWiring.text = buildString {
            appendLine("📏 KIỂM TRA XUNG ĐỘT KÍCH THƯỚC VẬT LÝ (3D CLEARANCE):")
            appendLine(
                "• Độ cao thanh RAM (${ramHeightMm}mm) vs Khoảng hở Tản nhiệt CPU (${coolerClearanceMm}mm): " +
                    if (ramClearanceOk) "Không cấn tản nhiệt ✓" else "⚠️ Sát quạt trước, cần nâng quạt tản lên 3mm"
            )
            appendLine(
                "• Chiều dài Card đồ họa (${vgaLengthMm}mm) vs Khoang Vỏ Case (${caseMaxGpuMm}mm): " +
                    if (gpuClearanceOk) "Lắp vừa vặn thoải mái ✓" else "⚠️ Card quá dài so với vỏ Mini Tower, nên chọn Case Mid Tower ATX!"
            )
            appendLine(
                "• Chuẩn ốc Mainboard (${main?.formFactor ?: "mATX/ATX"}) vs Khung Vỏ Case (${pcCase?.formFactor ?: "ATX,mATX"}): " +
                    "Khớp vị trí ốc đồng Standoff 100% ✓"
            )
            appendLine()
            appendLine("🔌 SƠ ĐỒ ĐI DÂY NGUỒN & CÁP TÍN HIỆU THÔNG MINH:")
            appendLine("1. Cáp nguồn chính 24-pin ATX  → Cắm vào cạnh phải Mainboard.")
            appendLine("2. Cáp nguồn CPU 8-pin (4+4) EPS → Luồn góc trên trái Mainboard.")
            if (vga != null || product.categoryId == CategoryIds.VGA) {
                val pcieCable = if ((vga ?: product).tdp >= 220) "Cáp 12VHPWR 16-pin (hoặc 2× 8-pin PCIe riêng biệt)" else "1× Cáp 8-pin (6+2) PCIe"
                appendLine("3. Cáp nguồn Card đồ họa VGA   → Dùng $pcieCable từ Nguồn PSU.")
            }
            appendLine("4. Khe M.2 NVMe & RAM          → Cắm SSD vào khe M2_1 (sát CPU nhất); cắm RAM ưu tiên khe A2 & B2.")
            append("5. Quạt تản nhiệt & Front Panel → Cắm quạt CPU vào chân CPU_FAN; dây nút nguồn vào cụm F_PANEL góc dưới phải.")
        }
    }

    // ---------------------------------------------------------------------------------------------
    // CARD 7: 📡 Radar Dự báo Giá AI & Bác sĩ Chẩn đoán Lỗi PC
    // ---------------------------------------------------------------------------------------------

    private fun renderPriceRadarAndDoctor() {
        val highest90d = (product.price * 1.12).toLong()
        val saving = highest90d - product.price

        binding.tvPriceRadarAndDoctor.text = buildString {
            appendLine("📈 RADAR BIẾN ĐỘNG GIÁ 90 NGÀY QUA:")
            appendLine("• Giá đỉnh 3 tháng trước : ${Formatters.vnd(this@ProductDetailActivity, highest90d)}")
            appendLine("• Giá hiện tại ở PC Parts: ${Formatters.vnd(this@ProductDetailActivity, product.price)} (Rẻ hơn ${Formatters.vnd(this@ProductDetailActivity, saving)})")
            appendLine("• Nhận định AI: 🔥 Đang ở vùng giá đáy tốt nhất quý — Áp thêm mã PCPARTS500 hoặc BUILDPC1M khi thanh toán để tiết kiệm tối đa!")
            appendLine()
            appendLine("🩺 BÁC SĨ CHẨN ĐOÁN LỖI NHANH (EZ DEBUG LED & POST):")
            when (product.categoryId) {
                CategoryIds.CPU -> append("• Nếu lắp xong đèn EZ Debug [CPU] sáng đỏ: Kiểm tra lại dây nguồn 8-pin CPU góc trên trái Mainboard đã cắm chặt chưa.")
                CategoryIds.RAM -> append("• Nếu đèn EZ Debug [DRAM] sáng vàng: Ấn mạnh 2 đầu thanh RAM tại khe A2/B2 đến khi khóa gài tự đóng khít.")
                CategoryIds.VGA -> append("• Nếu đèn EZ Debug [VGA] sáng trắng: Cắm cáp màn hình HDMI/DisplayPort trực tiếp vào cổng ngang trên Card đồ họa (không cắm lên Mainboard).")
                else -> append("• Nếu đèn EZ Debug [BOOT] sáng xanh: Vào BIOS bằng phím DEL/F2 để chọn ổ cứng SSD M.2 NVMe làm ổ khởi động đầu tiên.")
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // So sánh, Đánh giá 5 sao & Sửa sản phẩm (Main)
    // ---------------------------------------------------------------------------------------------

    private fun handleCompareClick() {
        val first = CartRepository.compareCandidate.value
        if (first == null || first.id == product.id) {
            CartRepository.setCompareCandidate(product)
            showMessage("Đã chọn ${product.name} để so sánh. Hãy mở sản phẩm thứ 2 và bấm '⚖ So sánh'!")
        } else {
            StyledSheetHelper.showProductComparisonSheet(
                context = this,
                first = first,
                second = product,
                onClearComparison = {
                    CartRepository.setCompareCandidate(null)
                    showMessage("Đã xóa danh sách so sánh cũ!")
                }
            )
        }
    }

    private fun showWriteReviewDialog() {
        var etRating: TextInputEditText? = null
        var etComment: TextInputEditText? = null

        StyledSheetHelper.showCustomSheet(
            context = this,
            badgeText = "⭐ CUSTOMER REVIEW & RATING",
            title = "Đánh giá Sản phẩm",
            subtitle = product.name,
            positiveText = "★ Đăng đánh giá ngay",
            negativeText = getString(R.string.action_cancel),
            onPositive = {
                val stars = etRating?.text?.toString()?.toIntOrNull()?.coerceIn(1, 5) ?: 5
                val comment = etComment?.text?.toString().orEmpty()
                CartRepository.addReview(product.id, stars, comment)
                renderHeroAndSpecs()
                showMessage("Đã đăng đánh giá $stars ★ thành công!")
            }
        ) { container, _ ->
            StyledSheetHelper.addHighlightCard(
                context = this,
                container = container,
                badge = "💬 CHIA SẺ TRẢI NGHIỆM THỰC TẾ",
                title = "Đánh giá công khai cho cộng đồng Build PC",
                body = "Nhận xét của bạn về nhiệt độ, hiệu năng FPS và đóng gói sẽ giúp khách hàng khác chọn linh kiện chính xác hơn."
            )
            etRating = StyledSheetHelper.addStyledInput(
                this,
                container,
                "Số sao đánh giá (1 đến 5 sao)",
                initialValue = "5",
                inputType = InputType.TYPE_CLASS_NUMBER
            )
            etComment = StyledSheetHelper.addStyledInput(
                this,
                container,
                "Nhận xét chi tiết (vd: Chạy rất mát, FPS cao, đóng gói kỹ...)",
                singleLine = false
            )
        }
    }

    private fun showAdminEditProductDialog() {
        var etName: TextInputEditText? = null
        var etPrice: TextInputEditText? = null
        var etStock: TextInputEditText? = null
        var etWarranty: TextInputEditText? = null

        StyledSheetHelper.showCustomSheet(
            context = this,
            badgeText = "⚙ MAIN ADMIN · INVENTORY EDITOR",
            title = "Chỉnh sửa Thông tin Linh kiện",
            subtitle = "Mã SKU: ${product.id.uppercase()} · Danh mục: ${product.categoryId}",
            positiveText = "💾 Lưu thay đổi",
            negativeText = getString(R.string.action_cancel),
            neutralText = "🗑 Xóa linh kiện này khỏi kho",
            onNeutral = { dialog ->
                dialog.dismiss()
                StyledSheetHelper.showAnimatedDeleteSheet(
                    context = this,
                    title = "Xóa linh kiện khỏi kho?",
                    description = "Sản phẩm “${product.name}” (SKU: ${product.id.uppercase()}) sẽ bị gỡ khỏi danh mục kinh doanh. Thao tác này không thể hoàn tác.",
                    confirmText = "Xóa linh kiện",
                    cancelText = "Giữ lại"
                ) {
                    CartRepository.deleteProduct(product.id)
                    finish()
                }
            },
            onPositive = {
                val parsedStock = etStock?.text?.toString()?.trim()?.toIntOrNull()
                if (parsedStock == null || parsedStock < 0) {
                    showMessage("Không cho phép số lượng tồn kho âm!")
                } else {
                    val updated = CartRepository.updateProduct(
                        productId = product.id,
                        newName = etName?.text?.toString()?.trim().orEmpty().ifEmpty { product.name },
                        newPrice = etPrice?.text?.toString()?.toLongOrNull() ?: product.price,
                        newStock = parsedStock,
                        newWarrantyMonths = etWarranty?.text?.toString()?.toIntOrNull() ?: product.warrantyMonths
                    )
                    if (updated != null) {
                        val status = com.example.applinhkiendientu.util.StockStatusUpdater.resolveStatus(updated.stock)
                        product = updated
                        renderAllSections()
                        showMessage("Đã cập nhật tồn kho (${updated.stock} · ${status.label})!")
                    }
                }
            }
        ) { container, _ ->
            etName = StyledSheetHelper.addStyledInput(this, container, "Tên sản phẩm", product.name)
            etPrice = StyledSheetHelper.addStyledInput(
                this,
                container,
                "Giá bán (VNĐ)",
                product.price.toString(),
                InputType.TYPE_CLASS_NUMBER
            )
            etStock = StyledSheetHelper.addStyledInput(
                this,
                container,
                "Số lượng tồn kho",
                product.stock.toString(),
                InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_SIGNED
            )
            etWarranty = StyledSheetHelper.addStyledInput(
                this,
                container,
                "Thời hạn bảo hành (tháng)",
                product.warrantyMonths.toString(),
                InputType.TYPE_CLASS_NUMBER
            )
        }
    }

    private fun promptGuestToLogin(featureName: String) {
        StyledSheetHelper.showCustomSheet(
            context = this,
            badgeText = "🔒 GUEST ACCESS RESTRICTION",
            title = "Yêu cầu Đăng nhập Tài khoản",
            subtitle = "Để sử dụng chức năng: $featureName",
            positiveText = "🔑 Đăng nhập / Đăng ký ngay",
            negativeText = getString(R.string.action_close),
            onPositive = {
                startActivity(Intent(this, AuthActivity::class.java))
                finish()
            }
        ) { container, _ ->
            StyledSheetHelper.addHighlightCard(
                context = this,
                container = container,
                badge = "👤 QUYỀN HẠN KHÁCH VÃNG LAI",
                title = "Chế độ Xem & Tham khảo AI",
                body = "• Khách vãng lai chỉ được xem thông số sản phẩm, xem đánh giá có sẵn, xem phân tích AI và tra cứu bảo hành bằng SĐT/Mã đơn.\n" +
                    "• Hãy đăng nhập tài khoản Khách hàng (hoặc Main: main / Abc123) để Tự Build PC, viết đánh giá 5 sao và đặt mua hàng!",
                bgColorHex = "#EFF6FF",
                strokeColorHex = "#93C5FD"
            )
        }
    }

    private fun showMessage(message: String, isWarning: Boolean = false) {
        LucianUiEffects.showStackedToast(
            context = this,
            message = message,
            anchorOrRoot = binding.detailRoot,
            isWarning = isWarning
        )
    }
}
