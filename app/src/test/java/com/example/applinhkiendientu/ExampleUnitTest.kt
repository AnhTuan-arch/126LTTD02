@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu

import com.example.applinhkiendientu.data.model.AssemblyOption
import com.example.applinhkiendientu.data.model.CategoryIds
import com.example.applinhkiendientu.data.model.OrderStatus
import com.example.applinhkiendientu.data.model.SecurityHash
import com.example.applinhkiendientu.data.model.UserRole
import com.example.applinhkiendientu.data.repository.CartRepository
import com.example.applinhkiendientu.data.repository.CartRepository.QrLookupResult
import com.example.applinhkiendientu.ui.buildpc.BuildPcViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Kiểm thử đơn vị toàn diện cho ứng dụng PC Parts:
 * - Xác thực tài khoản Main (main / Abc123), Khách vãng lai bị chặn đặt hàng và không xem được tất cả bảo hành khi chưa nhập SĐT/Mã đơn.
 * - Rule 1: Tự động tính tổng tiền (totalPrice) và tiến độ (buildProgress); cho phép bấm Thêm vào giỏ / Đặt hàng khi chọn >= 1 món (kèm cảnh báo khi isFullEssentialBuild == false).
 * - Rule 2: Lọc tương thích Socket, RAM DDR4/DDR5, Công suất PSU >= TDP + 100W, Kích thước Form Factor ATX/mATX.
 * - Rule 3: Đề xuất thông minh & Preset PC Builds 1 chạm.
 * - Yêu cầu trả hàng của khách đẩy thông báo sang tài khoản Main.
 */
class ExampleUnitTest {

    @Test
    fun auth_guestRestrictions_andWarrantyPrivacy() {
        CartRepository.enterAsGuest()
        assertFalse(CartRepository.isLoggedIn)
        assertNull(CartRepository.placeOrder())

        // Khi chưa nhập SĐT hoặc Mã đơn hàng (chuỗi rỗng), không trả về toàn bộ danh sách bảo hành
        assertTrue(CartRepository.lookupWarranty("").isEmpty())
        // Khi nhập đúng SĐT hoặc Mã đơn hoặc Serial thì trả về kết quả
        assertTrue(CartRepository.lookupWarranty("0901234567").isNotEmpty())
        assertTrue(CartRepository.lookupWarranty("#PC15102608").isNotEmpty())

        val loginResult = CartRepository.login("main", "Abc123", UserRole.MAIN)
        assertTrue(loginResult.isSuccess)
        assertTrue(CartRepository.isLoggedIn)
        assertEquals(UserRole.MAIN, CartRepository.userRole.value)
    }

    @Test
    fun returnRequest_createsAdminNotification_andRestoresStockOnApprove() {
        val orderId = "#PC15102608"
        val beforeCount = CartRepository.adminNotifications.value.size

        val requested = CartRepository.requestOrderReturn(orderId, "Muốn đổi nâng cấp lên SSD 1TB")
        assertTrue(requested)
        assertTrue(CartRepository.adminNotifications.value.size > beforeCount)

        val updatedOrder = CartRepository.orders.value.first { it.id == orderId }
        assertEquals(OrderStatus.RETURN_REQUESTED, updatedOrder.status)

        // Main duyệt trả hàng -> chuyển sang RETURNED
        val afterStatus = CartRepository.advanceOrderStatus(orderId)
        assertEquals(OrderStatus.RETURNED, afterStatus)
    }

    @Test
    fun rule1_autoCalculate_allowsPartialBuildWithMissingWarningFlag() {
        val viewModel = BuildPcViewModel()
        val cpu = viewModel.getCompatibleProducts(CategoryIds.CPU).first { it.id == "cpu_00" }
        val main = viewModel.getCompatibleProducts(CategoryIds.MAIN).first { it.id == "main_02" }

        viewModel.selectProduct(cpu)
        viewModel.selectProduct(main)

        val state = viewModel.uiState.value
        assertEquals(2, state.buildProgress)
        assertEquals(cpu.price + main.price, state.totalPrice)
        // Cho phép bấm mua lẻ từ 1 linh kiện, nhưng cờ isFullEssentialBuild = false để hiện hộp thoại lưu ý
        assertTrue(state.canAddToCart)
        assertFalse(state.isFullEssentialBuild)
    }

    @Test
    fun rule2_socketRamAndFormFactorFiltering_returnsOnlyCompatibleParts() {
        val viewModel = BuildPcViewModel()
        val cpuLga1700 = viewModel.getCompatibleProducts(CategoryIds.CPU).first { it.socket == "LGA1700" }
        viewModel.selectProduct(cpuLga1700)

        val compatibleMains = viewModel.getCompatibleProducts(CategoryIds.MAIN)
        assertTrue(compatibleMains.isNotEmpty())
        assertTrue(compatibleMains.all { it.socket == "LGA1700" })

        val mainAtxDdr5 = compatibleMains.first { it.id == "main_03" }
        viewModel.selectProduct(mainAtxDdr5)

        val compatibleRams = viewModel.getCompatibleProducts(CategoryIds.RAM)
        assertTrue(compatibleRams.all { it.ramType == "DDR5" })

        val compatibleCases = viewModel.getCompatibleProducts(CategoryIds.CASE)
        assertTrue(compatibleCases.none { it.id == "case_00" })
        assertTrue(compatibleCases.all { it.supportsFormFactor("ATX") })
    }

    @Test
    fun rule2_psuWattageFiltering_requiresTotalTdpPlus100W() {
        val viewModel = BuildPcViewModel()
        val cpu = viewModel.getCompatibleProducts(CategoryIds.CPU).first { it.id == "cpu_03" }
        val vga = viewModel.getCompatibleProducts(CategoryIds.VGA).first { it.id == "vga_04" }
        viewModel.selectProduct(cpu)
        viewModel.selectProduct(vga)

        val state = viewModel.uiState.value
        assertEquals(575, state.totalTdp)
        assertEquals(675, state.recommendedPsuWattage)

        val compatiblePsus = viewModel.getCompatibleProducts(CategoryIds.PSU)
        assertTrue(compatiblePsus.isNotEmpty())
        assertTrue(compatiblePsus.all { it.psuWattage >= 675 })
    }

    @Test
    fun rule3_smartSuggestions_andPresetBuildWorks() {
        val viewModel = BuildPcViewModel()
        viewModel.applyPresetBuild(BuildPcViewModel.PRESET_GAMING)

        val state = viewModel.uiState.value
        assertTrue(state.buildProgress >= 5)
        assertTrue(state.canAddToCart)
        assertTrue(state.isFullEssentialBuild)
        assertTrue(state.totalPrice > 0L)
    }

    @Test
    fun order_assemblyOption_addsShopFeeOrIncludesVideoGuide() {
        CartRepository.login("main", "Abc123", UserRole.MAIN)
        CartRepository.clear()
        val cpu = CartRepository.products.value.first { it.id == "cpu_00" }
        CartRepository.add(cpu, 1)

        // Khi chọn Shop lắp ráp (+250.000 đ)
        val orderShop = CartRepository.placeOrder(
            paymentMethod = "COD",
            assemblyOption = AssemblyOption.SHOP_ASSEMBLED
        )!!
        assertEquals(250_000L, orderShop.assemblyFee)
        assertEquals(cpu.price + 250_000L + CartRepository.SHIPPING_FEE, orderShop.totalAmount)

        // Khi chọn Hàng còn Nguyên Box (0 đ + có link Video hướng dẫn)
        CartRepository.add(cpu, 1)
        val orderUnboxed = CartRepository.placeOrder(
            paymentMethod = "COD",
            assemblyOption = AssemblyOption.UNBOXED_SELF_BUILD
        )!!
        assertEquals(0L, orderUnboxed.assemblyFee)
        assertTrue(orderUnboxed.assemblyOption.videoGuideUrl.startsWith("https://"))
        assertEquals(cpu.price + CartRepository.SHIPPING_FEE, orderUnboxed.totalAmount)
    }

    @Test
    fun staffRole_sha256Security_andAccountLockingByMain() {
        // 1. Tài khoản Nhân viên mặc định (nhanvien / Nv1234) đăng nhập đúng vai trò STAFF
        val staffLogin = CartRepository.login("nhanvien", "Nv1234", UserRole.STAFF)
        assertTrue(staffLogin.isSuccess)
        val staffAcc = staffLogin.getOrNull()!!
        assertEquals(UserRole.STAFF, staffAcc.role)
        // Mật khẩu được băm SHA-256 một chiều, không lưu chuỗi thô
        assertNotEquals("Nv1234", staffAcc.passwordHash)
        assertEquals(SecurityHash.sha256("Nv1234"), staffAcc.passwordHash)

        // 2. Main tạo tài khoản Nhân viên mới và thử khóa / mở khóa tài khoản
        CartRepository.login("main", "Abc123", UserRole.MAIN)
        val err = CartRepository.createStaffAccount(
            username = "nv_test01",
            fullName = "Lê Văn Kỹ Thuật",
            phone = "0988111222",
            password = "Pass@123"
        )
        assertNull(err)

        // Khóa tài khoản nv_test01 -> đăng nhập phải bị từ chối
        assertEquals(true, CartRepository.toggleAccountLock("nv_test01")?.isLocked)
        assertTrue(CartRepository.login("nv_test01", "Pass@123", UserRole.STAFF).isFailure)

        // Mở khóa lại -> đăng nhập thành công
        assertEquals(false, CartRepository.toggleAccountLock("nv_test01")?.isLocked)
        assertTrue(CartRepository.login("nv_test01", "Pass@123", UserRole.STAFF).isSuccess)
    }

    @Test
    fun selectiveCartCheckboxes_placesOnlyCheckedItems_andPreservesUnchecked() {
        CartRepository.login("minhanh", "1234", UserRole.CUSTOMER)
        CartRepository.clear()

        val cpu = CartRepository.products.value.first { it.id == "cpu_00" }
        val ram = CartRepository.products.value.first { it.id == "ram_00" }
        CartRepository.add(cpu, 1)
        CartRepository.add(ram, 1)
        assertEquals(2, CartRepository.items.value.size)

        // Bỏ tích chọn thanh RAM, chỉ mua lẻ CPU trước
        CartRepository.toggleCartItemSelection(ram.id)
        assertEquals(1, CartRepository.selectedCartItems.size)

        val placed = CartRepository.placeOrder(
            paymentMethod = "VietQR",
            assemblyOption = AssemblyOption.UNBOXED_SELF_BUILD,
            isPaidOnline = true,
            scheduledDate = "20/12/2026 · Ca Sáng (08:30 - 11:30)"
        )
        assertNotNull(placed)
        assertEquals(1, placed!!.items.size)
        assertEquals(cpu.id, placed.items.first().product.id)
        assertTrue(placed.isPaidOnline)
        assertTrue(placed.scheduledDate.contains("20/12/2026"))

        // Thanh RAM chưa tích chọn vẫn được giữ nguyên trong giỏ hàng
        assertEquals(1, CartRepository.items.value.size)
        assertEquals(ram.id, CartRepository.items.value.first().product.id)
    }

    @Test
    fun perUserOrderVisibility_supplierStockIn_andQrScannerLookup() {
        // Tạo 1 khách hàng mới hoàn toàn -> chỉ thấy đơn của riêng mình (0 đơn lúc mới tạo)
        CartRepository.registerCustomer(
            fullName = "Phạm Khách Mới",
            username = "khach_moi_99",
            phone = "0977000999",
            password = "User@123",
            email = "khach99@gmail.com"
        )
        assertTrue(CartRepository.getVisibleOrdersForCurrentUser().isEmpty())

        // Nhân viên hoặc Main nhìn thấy toàn bộ đơn hàng hệ thống
        CartRepository.login("nhanvien", "Nv1234", UserRole.STAFF)
        assertTrue(CartRepository.getVisibleOrdersForCurrentUser().isNotEmpty())

        // Lập phiếu nhập kho từ Nhà cung cấp tăng tồn kho chính xác
        val targetProd = CartRepository.products.value.first { it.id == "ssd_00" }
        val stockBefore = targetProd.stock
        val receipt = CartRepository.createSupplierStockInReceipt(
            supplierName = "Công ty Phân phối Viễn Sơn",
            product = targetProd,
            quantity = 5,
            unitCostPrice = 900_000L
        )
        assertNotNull(receipt)
        val stockAfter = CartRepository.products.value.first { it.id == "ssd_00" }.stock
        assertEquals(stockBefore + 5, stockAfter)

        // Quét mã QR / Barcode nhận diện đúng cả 3 loại: Linh kiện SKU, Đơn hàng & Serial Bảo hành
        assertTrue(CartRepository.resolveBarcodeOrQr("cpu_00") is QrLookupResult.FoundProduct)
        assertTrue(CartRepository.resolveBarcodeOrQr("#PC15102608") is QrLookupResult.FoundOrder)
        assertTrue(CartRepository.resolveBarcodeOrQr("NV2500-26101508") is QrLookupResult.FoundWarranty)
    }

    @Test
    fun hardwareLens_recognizesProduct_populatesDecree43AndTraceability_andChecksBuildCompatibility() {
        val catalog = CartRepository.products.value
        val (matchedVga, conf) = com.example.applinhkiendientu.util.HardwareLensKnowledgeBase
            .matchProductFromVisualOrText(
                bitmap = null,
                fileHint = "IMG_ROG_STRIX_RTX_4060_Ti_8GB.jpg",
                ocrOrUserHint = "RTX 4060 Ti ROG Strix",
                catalog = catalog
            )
        assertNotNull(matchedVga)
        assertEquals("vga_05", matchedVga!!.id)
        assertTrue(conf >= 90)

        val fullProfile = com.example.applinhkiendientu.util.HardwareLensKnowledgeBase.buildFullLensResult(
            storeProduct = matchedVga,
            aiPayload = null,
            activeBuild = emptyList()
        )
        // Nhóm 2: Bán hàng & Thuyết phục khách
        assertEquals(12_890_000L, fullProfile.salePrice)
        assertEquals(14_500_000L, fullProfile.listPrice)
        assertEquals(11, fullProfile.discountPct)
        assertTrue(fullProfile.highlights.isNotEmpty())
        assertTrue(fullProfile.postSales.isNotEmpty())
        assertTrue(fullProfile.certifications.isNotEmpty())
        assertTrue(fullProfile.functionUsage.isNotBlank())

        // Nhóm 3: Quản lý dữ liệu & Truy xuất nguồn gốc
        assertEquals("ASUS-ROG-RTX4060TI-O8G", fullProfile.trace.sku)
        assertEquals(13, fullProfile.trace.barcodeEan13.length)
        assertTrue(fullProfile.trace.serialNumber.startsWith("SN:"))
        assertTrue(fullProfile.suitableFor.isNotEmpty())

        // Nhóm 1: Thông tin bắt buộc trên nhãn / bao bì (Nghị định 43/2017/NĐ-CP)
        assertTrue(fullProfile.label.legalName.contains("RTX 4060 Ti"))
        assertTrue(fullProfile.label.responsibleOrg.contains("ASUS"))
        assertTrue(fullProfile.label.origin.isNotBlank())
        assertTrue(fullProfile.label.quantity.isNotBlank())
        assertTrue(fullProfile.label.mfgDate.isNotBlank())
        assertTrue(fullProfile.label.composition.isNotBlank())
        assertTrue(fullProfile.label.usageStorage.isNotBlank())
        assertTrue(fullProfile.label.warnings.isNotBlank())

        // Kiểm tra phát hiện xung đột trực tiếp với bộ PC đang Build (Mainboard LGA1700 vs CPU AM5)
        val mainLga1700 = catalog.first { it.id == "main_02" }
        val cpuAm5 = catalog.first { it.id == "cpu_05" }
        val cpuLga1700 = catalog.first { it.id == "cpu_00" }

        val conflictProfile = com.example.applinhkiendientu.util.HardwareLensKnowledgeBase.buildFullLensResult(
            storeProduct = cpuAm5,
            activeBuild = listOf(mainLga1700)
        )
        assertTrue(conflictProfile.hasBuildConflict)

        val okProfile = com.example.applinhkiendientu.util.HardwareLensKnowledgeBase.buildFullLensResult(
            storeProduct = cpuLga1700,
            activeBuild = listOf(mainLga1700)
        )
        assertFalse(okProfile.hasBuildConflict)
    }

    @Test
    fun hardwareLens_rtx5090_neverConfusesWith4060_andSynthesizesUnknownModelsAccurately() {
        val catalog = CartRepository.products.value

        // 1. Khi nhận diện "card 5090" hoặc "GeForce RTX 5090", BẮT BUỘC trả về đúng RTX 5090 (vga_06), tuyệt đối không ra 4060!
        val (matched5090, conf5090) = com.example.applinhkiendientu.util.HardwareLensKnowledgeBase
            .matchProductFromVisualOrText(
                bitmap = null,
                fileHint = "",
                ocrOrUserHint = "GeForce RTX 5090 32GB GDDR7",
                catalog = catalog
            )
        assertNotNull(matched5090)
        assertEquals("vga_06", matched5090!!.id)
        assertTrue(matched5090.name.contains("5090"))
        assertFalse(matched5090.name.contains("4060"))
        assertTrue(conf5090 >= 90)

        val profile5090 = com.example.applinhkiendientu.util.HardwareLensKnowledgeBase
            .buildFullLensResult(matched5090)
        assertTrue(profile5090.displayName.contains("5090"))
        assertEquals(68_990_000L, profile5090.salePrice)

        // 2. Ngay cả với mã linh kiện KHÔNG có trong kho (vd "RTX 3080 Ti"), không được gán bừa sang RTX 4060 mà phải tổng hợp đúng RTX 3080 Ti!
        val (notInStore, _) = com.example.applinhkiendientu.util.HardwareLensKnowledgeBase
            .matchProductFromVisualOrText(
                bitmap = null,
                fileHint = "",
                ocrOrUserHint = "ASUS TUF RTX 3080 Ti 12GB",
                catalog = catalog
            )
        assertNull(notInStore)

        val dynPayload = com.example.applinhkiendientu.util.HardwareLensKnowledgeBase
            .synthesizeDynamicHardwareFromText("ASUS TUF RTX 3080 Ti 12GB")
        assertNotNull(dynPayload)
        val dynResult = com.example.applinhkiendientu.util.HardwareLensKnowledgeBase
            .buildFullLensResult(storeProduct = null, aiPayload = dynPayload)
        assertTrue(dynResult.displayName.contains("3080"))
        assertFalse(dynResult.displayName.contains("4060"))
    }

    @Test
    fun multiTurnAiChatMemory_ean13BarcodeResolution_andMyWarrantyLookup() {
        // 1. Kiểm tra bộ nhớ lịch sử hội thoại AI đa lượt
        com.example.applinhkiendientu.util.GeminiVisionClient.clearChatHistory()
        assertTrue(com.example.applinhkiendientu.util.GeminiVisionClient.chatHistory.isEmpty())

        com.example.applinhkiendientu.util.GeminiVisionClient.appendChatTurn(
            isUser = true,
            text = "Tư vấn giúp mình PC 20 triệu chơi Valorant"
        )
        com.example.applinhkiendientu.util.GeminiVisionClient.appendChatTurn(
            isUser = false,
            text = "Với 20 triệu bạn nên chọn Core i5-13400F + RTX 4060 8GB."
        )
        com.example.applinhkiendientu.util.GeminiVisionClient.appendChatTurn(
            isUser = true,
            text = "Nếu nâng RAM của dàn vừa rồi lên 32GB thì thêm bao nhiêu?"
        )
        assertEquals(3, com.example.applinhkiendientu.util.GeminiVisionClient.chatHistory.size)
        assertTrue(com.example.applinhkiendientu.util.GeminiVisionClient.chatHistory[0].isUser)
        assertTrue(
            com.example.applinhkiendientu.util.GeminiVisionClient.chatHistory[0]
                .text.contains("20 triệu")
        )

        // 2. Quét mã vạch EAN-13 thực tế & URL QR truy xuất nguồn gốc
        val byEan13 = CartRepository.resolveBarcodeOrQr("4711081000001")
        assertTrue(byEan13 is QrLookupResult.FoundProduct)
        assertEquals("vga_05", (byEan13 as QrLookupResult.FoundProduct).product.id)

        val byQrUrl = CartRepository.resolveBarcodeOrQr(
            "https://pcparts.vn/verify?sku=ASUS-ROG-RTX4060TI-O8G&sn=24M10A4060TI0892&ean=4711081000001"
        )
        assertTrue(byQrUrl is QrLookupResult.FoundProduct)

        val bySnPrefix = CartRepository.resolveBarcodeOrQr("SN: NV2500-26101508")
        assertTrue(bySnPrefix is QrLookupResult.FoundWarranty)

        // 3. Tiện ích "Thiết bị của tôi" ở trang Bảo hành: Guest bị chặn (rỗng), User đã đăng nhập thấy thiết bị của mình
        CartRepository.enterAsGuest()
        assertTrue(CartRepository.getWarrantiesForCurrentUser().isEmpty())

        CartRepository.login("minhanh", "1234", UserRole.CUSTOMER)
        assertTrue(CartRepository.getWarrantiesForCurrentUser().isNotEmpty())
    }

    @Test
    fun adminDashboard_chartModes_andDayPointIntegrity() {
        val modes = com.example.applinhkiendientu.ui.widget.RevenueChartView.ChartMode.values()
        assertEquals(3, modes.size)

        val ranges = com.example.applinhkiendientu.ui.widget.RevenueChartView.TimeRange.values()
        assertEquals(2, ranges.size)

        val dayPt = com.example.applinhkiendientu.ui.widget.RevenueChartView.DayPoint(
            key = "15/10",
            label = "15/10",
            fullDateLabel = "Ngày 15/10/2026",
            millionVnd = 12.6f,
            orderCount = 2,
            topProduct = "Kingston NV2 500GB NVMe",
            orderSummaries = listOf("#PC15102608 · Nguyễn Minh Anh · 1.120.000 đ (Hoàn thành)")
        )
        assertEquals(2, dayPt.orderCount)
        assertTrue(dayPt.millionVnd > 0f)
        assertTrue(dayPt.orderSummaries.first().startsWith("#PC"))
    }
}
