@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.data.repository

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import com.example.applinhkiendientu.data.local.AppDatabaseHelper
import com.example.applinhkiendientu.data.model.AdminNotification
import com.example.applinhkiendientu.data.model.AssemblyOption
import com.example.applinhkiendientu.data.model.CartItem
import com.example.applinhkiendientu.data.model.CategoryIds
import com.example.applinhkiendientu.data.model.Order
import com.example.applinhkiendientu.data.model.OrderStatus
import com.example.applinhkiendientu.data.model.Product
import com.example.applinhkiendientu.data.model.ProductReview
import com.example.applinhkiendientu.data.model.SavedBuild
import com.example.applinhkiendientu.data.model.SecurityHash
import com.example.applinhkiendientu.data.model.StockInReceipt
import com.example.applinhkiendientu.data.model.UserAccount
import com.example.applinhkiendientu.data.model.UserRole
import com.example.applinhkiendientu.data.model.WarrantyRecord
import com.example.applinhkiendientu.ui.buildpc.BuildPcViewModel
import com.example.applinhkiendientu.util.SystemNotifier
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Kho lưu trữ dữ liệu trung tâm của ứng dụng:
 * - Lưu trữ bền vững toàn bộ Sản phẩm, Đơn hàng, Tài khoản (mật khẩu băm SHA-256), Bảo hành,
 *   Đánh giá 5 sao, Phiếu nhập kho Nhà cung cấp xuống cơ sở dữ liệu SQLite (`AppDatabaseHelper`).
 * - Hỗ trợ đầy đủ 4 vai trò: Main (`main` / `Abc123`), Nhân viên (`nhanvien` / `Nv1234`),
 *   Khách hàng (tự đăng ký), Khách vãng lai (chỉ xem).
 * - Phân tách đơn hàng theo từng Khách hàng, Hồ sơ cá nhân, Quản lý khóa/mở tài khoản,
 *   Giỏ hàng chọn mua lẻ từng món, Giỏ hàng POS đa sản phẩm, Phiếu nhập kho Nhà cung cấp & Thông báo đẩy.
 */
object CartRepository {

    const val SHIPPING_FEE = 30_000L
    const val DEFAULT_MAIN_USER = "main"
    const val DEFAULT_MAIN_PASS = "Abc123"
    const val DEFAULT_STAFF_USER = "nhanvien"
    const val DEFAULT_STAFF_PASS = "Nv1234"
    const val PROMO_CODE_500K = "PCPARTS500"
    const val PROMO_CODE_1M = "BUILDPC1M"
    const val PROMO_CODE_FREESHIP = "FREESHIP"

    private const val PREFS_NAME = "pc_parts_prefs"
    private const val KEY_DARK_MODE = "dark_mode"
    private const val KEY_FAVORITES = "favorite_product_ids_v1"
    private const val KEY_SAVED_BUILDS = "saved_pc_builds_v1"
    private const val KEY_ADDRESSES = "shipping_addresses_v1"

    private var appCtx: Context? = null
    private var dbHelper: AppDatabaseHelper? = null

    // Danh sách tài khoản mặc định (mật khẩu đã băm SHA-256)
    private val accounts = mutableMapOf(
        DEFAULT_MAIN_USER.lowercase() to UserAccount(
            username = DEFAULT_MAIN_USER,
            passwordHash = SecurityHash.sha256(DEFAULT_MAIN_PASS),
            fullName = "Quản trị viên (Main)",
            phone = "0900 000 001",
            role = UserRole.MAIN,
            email = "admin@pcparts.vn"
        ),
        DEFAULT_STAFF_USER.lowercase() to UserAccount(
            username = DEFAULT_STAFF_USER,
            passwordHash = SecurityHash.sha256(DEFAULT_STAFF_PASS),
            fullName = "Trần Minh Khoa (Nhân viên KT)",
            phone = "0905 888 686",
            role = UserRole.STAFF,
            email = "khoa.staff@pcparts.vn"
        ),
        "minhanh" to UserAccount(
            username = "minhanh",
            passwordHash = SecurityHash.sha256("1234"),
            fullName = "Nguyễn Minh Anh",
            phone = "0901 234 567",
            role = UserRole.CUSTOMER,
            email = "minhanh@gmail.com"
        )
    )

    private val _currentUser = MutableStateFlow<UserAccount?>(null)
    val currentUser: StateFlow<UserAccount?> = _currentUser.asStateFlow()

    private val _userRole = MutableStateFlow(UserRole.GUEST)
    val userRole: StateFlow<UserRole> = _userRole.asStateFlow()

    private val _isDarkMode = MutableStateFlow(false)
    val isDarkMode: StateFlow<Boolean> = _isDarkMode.asStateFlow()

    private val _products = MutableStateFlow(BuildPcViewModel.getMockProducts())
    val products: StateFlow<List<Product>> = _products.asStateFlow()

    private val _favoriteIds = MutableStateFlow<Set<String>>(setOf("cpu_00", "vga_02"))
    val favoriteIds: StateFlow<Set<String>> = _favoriteIds.asStateFlow()

    private val _compareCandidate = MutableStateFlow<Product?>(null)
    val compareCandidate: StateFlow<Product?> = _compareCandidate.asStateFlow()

    private val _activeBuildProducts = MutableStateFlow<List<Product>>(emptyList())
    val activeBuildProducts: StateFlow<List<Product>> = _activeBuildProducts.asStateFlow()

    private val _pendingBuildProduct = MutableStateFlow<Product?>(null)
    val pendingBuildProduct: StateFlow<Product?> = _pendingBuildProduct.asStateFlow()

    private val _assemblyOption = MutableStateFlow(AssemblyOption.UNBOXED_SELF_BUILD)
    val assemblyOption: StateFlow<AssemblyOption> = _assemblyOption.asStateFlow()

    private val _savedBuilds = MutableStateFlow(createInitialSavedBuilds())
    val savedBuilds: StateFlow<List<SavedBuild>> = _savedBuilds.asStateFlow()

    private val _savedAddresses = MutableStateFlow(
        listOf(
            "Nhà riêng: 25 Nguyễn Văn Cừ, P. Chợ Quán, TP. Hồ Chí Minh",
            "Văn phòng: 48 Cao Thắng, Q. Hải Châu, TP. Đà Nẵng",
            "Ký túc xá: Khu Đô thị Đại học Đà Nẵng, Q. Ngũ Hành Sơn"
        )
    )
    val savedAddresses: StateFlow<List<String>> = _savedAddresses.asStateFlow()

    // Đánh giá 5 sao theo productId
    private val reviewsMap = mutableMapOf<String, MutableList<ProductReview>>(
        "cpu_00" to mutableListOf(
            ProductReview("cpu_00", "Nguyễn Minh Anh", 5, "CPU chạy cực mát, chiến mượt mọi tựa game Esport và làm đồ họa nhẹ!", "18/10/2026"),
            ProductReview("cpu_00", "Trần Quốc Bảo", 5, "Hiệu năng trên giá thành tốt nhất tầm 4 triệu, FPS CS2 luôn trên 260.", "16/10/2026"),
            ProductReview("cpu_00", "Phạm Gia Huy", 4, "Đóng gói nguyên seal cực kỹ, lắp với B760M nhận ngay.", "12/10/2026")
        ),
        "ram_00" to mutableListOf(
            ProductReview("ram_00", "Lê Hoàng Nam", 5, "Cắm nhận XMP 3200MHz ngay lập tức, tản thép cứng cáp.", "17/10/2026")
        ),
        "ssd_00" to mutableListOf(
            ProductReview("ssd_00", "Phan Minh Tuấn", 5, "Tốc độ khởi động Windows chỉ mất 7 giây, giá hợp lý.", "15/10/2026")
        )
    )

    private val _items = MutableStateFlow<List<CartItem>>(emptyList())
    val items: StateFlow<List<CartItem>> = _items.asStateFlow()

    private val _discountAmount = MutableStateFlow(0L)
    val discountAmount: StateFlow<Long> = _discountAmount.asStateFlow()

    private val _appliedPromoCode = MutableStateFlow("")
    val appliedPromoCode: StateFlow<String> = _appliedPromoCode.asStateFlow()

    private val _orders = MutableStateFlow(createInitialOrders())
    val orders: StateFlow<List<Order>> = _orders.asStateFlow()

    private val _stockInReceipts = MutableStateFlow(
        listOf(
            StockInReceipt(
                id = "NK-181026-01",
                createdAt = "18/10/2026 · 09:15",
                supplierName = "Nhà phân phối Synnex FPT",
                productId = "cpu_00",
                productName = "Intel Core i5-13400F",
                quantity = 20,
                unitCostPrice = 3_750_000L,
                createdBy = "main"
            )
        )
    )
    val stockInReceipts: StateFlow<List<StockInReceipt>> = _stockInReceipts.asStateFlow()

    private val _adminNotifications = MutableStateFlow(
        listOf(
            AdminNotification(
                id = "NOTIF_INIT_1",
                title = "🔔 Hệ thống SQLite & Phân quyền 4 vai trò sẵn sàng",
                message = "Chào mừng Quản trị viên Main / Nhân viên. Mọi yêu cầu trả hàng, đơn mới và cảnh báo tồn kho thấp sẽ báo tại đây.",
                createdAt = "20/10/2026 · 08:00",
                isRead = false
            )
        )
    )
    val adminNotifications: StateFlow<List<AdminNotification>> = _adminNotifications.asStateFlow()

    private val warrantyList = mutableListOf(
        WarrantyRecord(
            serialNumber = "NV2500-26101508",
            productName = "Kingston NV2 500GB NVMe",
            orderId = "#PC15102608",
            customerPhone = "0901234567",
            purchaseDate = "15/10/2026",
            expiryDate = "15/10/2029",
            isActive = true,
            issueDescription = "Bảo hành chính hãng 36 tháng",
            deviceCondition = "Hoạt động bình thường"
        ),
        WarrantyRecord(
            serialNumber = "CPU13400F-26102001",
            productName = "Intel Core i5-13400F",
            orderId = "#PC20102601",
            customerPhone = "0901234567",
            purchaseDate = "20/10/2026",
            expiryDate = "20/10/2029",
            isActive = true,
            issueDescription = "Bảo hành điện tử 36 tháng",
            deviceCondition = "Nguyên hộp"
        )
    )

    private var prefsLoaded = false

    /** Khởi tạo SQLite Database & SharedPreferences bền vững. */
    fun initPreferences(context: Context) {
        if (prefsLoaded) return
        prefsLoaded = true
        appCtx = context.applicationContext

        val db = AppDatabaseHelper.getInstance(context)
        dbHelper = db

        // 1. Nạp danh mục sản phẩm từ SQLite, tự động bổ sung mã mới & nâng cấp URL ảnh thật đa góc chụp
        val defaultCatalog = BuildPcViewModel.getMockProducts()
        val defaultById = defaultCatalog.associateBy { it.id.lowercase() }
        val defaultByName = defaultCatalog.associateBy { it.name.trim().lowercase() }
        val dbProducts = db.loadProducts()
        if (dbProducts.isNotEmpty()) {
            var needsResave = false
            val upgraded = dbProducts.map { existing ->
                val ref = defaultById[existing.id.lowercase()] ?: defaultByName[existing.name.trim().lowercase()]
                val hasOldPlaceholder = existing.image.contains("placehold.co", ignoreCase = true) ||
                    existing.imageUrls.size < 2 ||
                    existing.imageUrls.any { it.contains("placehold.co", ignoreCase = true) }
                if (ref != null && hasOldPlaceholder) {
                    needsResave = true
                    existing.copy(
                        image = ref.image,
                        imageUrls = ref.imageUrls
                    )
                } else {
                    existing
                }
            }
            val existingIds = upgraded.map { it.id }.toSet()
            val newlyAddedDefaults = defaultCatalog.filter { it.id !in existingIds }
            val finalProducts = if (newlyAddedDefaults.isNotEmpty()) {
                needsResave = true
                upgraded + newlyAddedDefaults
            } else {
                upgraded
            }
            _products.value = finalProducts
            if (needsResave) {
                db.saveProducts(finalProducts)
            }
        } else {
            db.saveProducts(_products.value)
        }

        // 2. Nạp tài khoản từ SQLite (đảm bảo luôn có tài khoản mặc định main & nhanvien)
        val dbAccounts = db.loadAccounts()
        if (dbAccounts.isNotEmpty()) {
            dbAccounts.forEach { acc ->
                accounts[acc.username.lowercase()] = acc
            }
        }
        db.saveAccounts(accounts.values)

        // 3. Nạp đơn hàng từ SQLite (đồng bộ luôn ảnh thật cho các đơn hàng cũ nếu còn link placeholder)
        val dbOrders = db.loadOrders()
        if (dbOrders.isNotEmpty()) {
            var orderImagesUpgraded = false
            val freshById = _products.value.associateBy { it.id.lowercase() }
            val upgradedOrders = dbOrders.map { ord ->
                var itemChanged = false
                val newItems = ord.items.map { ci ->
                    val ref = freshById[ci.product.id.lowercase()]
                    if (ref != null && (ci.product.image.contains("placehold.co", ignoreCase = true) || ci.product.imageUrls.isEmpty())) {
                        itemChanged = true
                        ci.copy(product = ci.product.copy(image = ref.image, imageUrls = ref.imageUrls))
                    } else {
                        ci
                    }
                }
                if (itemChanged) {
                    orderImagesUpgraded = true
                    ord.copy(items = newItems)
                } else {
                    ord
                }
            }
            _orders.value = upgradedOrders
            if (orderImagesUpgraded) {
                db.saveOrders(upgradedOrders)
            }
        } else {
            db.saveOrders(_orders.value)
        }

        // 4. Nạp phiếu bảo hành từ SQLite
        val dbWarranties = db.loadWarranties()
        if (dbWarranties.isNotEmpty()) {
            warrantyList.clear()
            warrantyList.addAll(dbWarranties)
        } else {
            db.saveWarranties(warrantyList)
        }

        // 5. Nạp đánh giá 5 sao từ SQLite
        val dbReviews = db.loadReviews()
        if (dbReviews.isNotEmpty()) {
            reviewsMap.clear()
            reviewsMap.putAll(dbReviews)
        } else {
            db.saveReviews(reviewsMap)
        }

        // 6. Nạp phiếu nhập kho Nhà cung cấp từ SQLite
        val dbReceipts = db.loadStockInReceipts()
        if (dbReceipts.isNotEmpty()) {
            _stockInReceipts.value = dbReceipts
        } else {
            db.saveStockInReceipts(_stockInReceipts.value)
        }

        // 7. Nạp thông báo Quản trị từ SQLite
        val dbNotifs = db.loadNotifications()
        if (dbNotifs.isNotEmpty()) {
            _adminNotifications.value = dbNotifs
        } else {
            db.saveNotifications(_adminNotifications.value)
        }

        // 8. Nạp cấu hình cá nhân từ SharedPreferences
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.getStringSet(KEY_FAVORITES, null)?.let { favs ->
            _favoriteIds.value = favs.toSet()
        }
        prefs.getStringSet(KEY_ADDRESSES, null)?.takeIf { it.isNotEmpty() }?.let { addrs ->
            _savedAddresses.value = addrs.toList()
        }
        prefs.getStringSet(KEY_SAVED_BUILDS, null)?.takeIf { it.isNotEmpty() }?.let { rawBuilds ->
            val parsed = rawBuilds.mapNotNull { line ->
                val p = line.split("|")
                if (p.size >= 6) {
                    SavedBuild(
                        id = p[0],
                        name = p[1],
                        createdAt = p[2],
                        productIds = p[3].split(",").filter { it.isNotBlank() },
                        totalPrice = p[4].toLongOrNull() ?: 0L,
                        totalTdp = p[5].toIntOrNull() ?: 0
                    )
                } else null
            }
            if (parsed.isNotEmpty()) _savedBuilds.value = parsed
        }

        val dark = prefs.getBoolean(KEY_DARK_MODE, false)
        _isDarkMode.value = dark
        applyNightMode(dark)
    }

    private fun syncProductsDb() {
        dbHelper?.saveProducts(_products.value)
    }

    private fun syncAccountsDb() {
        dbHelper?.saveAccounts(accounts.values)
    }

    private fun syncOrdersDb() {
        dbHelper?.saveOrders(_orders.value)
    }

    private fun syncWarrantiesDb() {
        dbHelper?.saveWarranties(warrantyList)
    }

    private fun syncReviewsDb() {
        dbHelper?.saveReviews(reviewsMap)
    }

    private fun syncReceiptsDb() {
        dbHelper?.saveStockInReceipts(_stockInReceipts.value)
    }

    private fun syncNotifsDb() {
        dbHelper?.saveNotifications(_adminNotifications.value)
    }

    private fun saveBuildsToPrefs(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = _savedBuilds.value.map {
            "${it.id}|${it.name.replace("|", " ")}|${it.createdAt}|${it.productIds.joinToString(",")}|${it.totalPrice}|${it.totalTdp}"
        }.toSet()
        prefs.edit().putStringSet(KEY_SAVED_BUILDS, raw).apply()
    }

    /** Chuyển đổi giao diện Sáng / Tối (Light / Dark Mode). */
    fun toggleThemeMode(context: Context): Boolean {
        val newDark = !_isDarkMode.value
        _isDarkMode.value = newDark
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_DARK_MODE, newDark)
            .apply()
        applyNightMode(newDark)
        return newDark
    }

    private fun applyNightMode(dark: Boolean) {
        AppCompatDelegate.setDefaultNightMode(
            if (dark) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
        )
    }

    // ---------------------------------------------------------------------------------------------
    // Đăng nhập / Đăng ký / Quên mật khẩu / Phân quyền 4 vai trò / Quản lý tài khoản
    // ---------------------------------------------------------------------------------------------

    val isLoggedIn: Boolean
        get() = _userRole.value != UserRole.GUEST

    val isStaffOrMain: Boolean
        get() = _userRole.value == UserRole.MAIN || _userRole.value == UserRole.STAFF

    fun registerCustomer(
        @Suppress("UNUSED_PARAMETER") context: Context? = null,
        fullName: String,
        username: String,
        phone: String,
        password: String,
        email: String = "",
        acceptedTerms: Boolean = true
    ): String? {
        val cleanUser = username.trim()
        if (fullName.isBlank()) return "Vui lòng nhập họ và tên."
        if (cleanUser.length < 3) return "Tên đăng nhập phải có ít nhất 3 ký tự."
        if (cleanUser.equals(DEFAULT_MAIN_USER, ignoreCase = true) ||
            cleanUser.equals(DEFAULT_STAFF_USER, ignoreCase = true)
        ) {
            return "Tên '$cleanUser' thuộc nhóm tài khoản hệ thống, vui lòng chọn tên khác."
        }
        if (accounts.containsKey(cleanUser.lowercase())) {
            return "Tên đăng nhập '$cleanUser' đã tồn tại."
        }
        if (phone.isBlank()) return "Vui lòng nhập số điện thoại."
        if (password.length < 4) return "Mật khẩu phải có ít nhất 4 ký tự."
        if (!acceptedTerms) return "Vui lòng đồng ý với Điều khoản dịch vụ & Bảo hành điện tử."

        val newAccount = UserAccount(
            username = cleanUser,
            passwordHash = SecurityHash.sha256(password),
            fullName = fullName.trim(),
            phone = phone.trim(),
            role = UserRole.CUSTOMER,
            email = email.trim().ifEmpty { "$cleanUser@gmail.com" },
            isLocked = false
        )
        accounts[cleanUser.lowercase()] = newAccount
        syncAccountsDb()

        _currentUser.value = newAccount
        _userRole.value = UserRole.CUSTOMER
        return null
    }

    fun login(username: String, password: String, expectedRole: UserRole? = null): Result<UserAccount> {
        val key = username.trim().lowercase()
        val account = accounts[key]
            ?: return Result.failure(
                IllegalArgumentException(
                    when (expectedRole) {
                        UserRole.MAIN -> "Sai tên tài khoản Main (mặc định: main / Abc123)."
                        UserRole.STAFF -> "Sai tài khoản Nhân viên (mặc định: nhanvien / Nv1234)."
                        else -> "Tài khoản '$username' chưa tồn tại. Vui lòng tạo tài khoản ở tab Đăng ký!"
                    }
                )
            )

        if (account.isLocked) {
            return Result.failure(
                IllegalArgumentException("Tài khoản '${account.username}' đang tạm khóa bởi Quản trị viên Main.")
            )
        }

        if (expectedRole != null && account.role != expectedRole) {
            return Result.failure(
                IllegalArgumentException("Tài khoản '${account.username}' thuộc vai trò ${account.role.displayName}, vui lòng chọn đúng vai trò.")
            )
        }

        if (!account.matchesPassword(password)) {
            return Result.failure(IllegalArgumentException("Mật khẩu không chính xác."))
        }

        _currentUser.value = account
        _userRole.value = account.role
        return Result.success(account)
    }

    /** Khôi phục mật khẩu bằng Tên đăng nhập + Số điện thoại đã đăng ký (Mục 10.3 báo cáo). */
    fun resetPasswordByPhone(
        @Suppress("UNUSED_PARAMETER") context: Context,
        username: String,
        phone: String,
        newPass: String
    ): String? {
        val key = username.trim().lowercase()
        val acc = accounts[key] ?: return "Không tìm thấy tài khoản '$username'."
        val cleanInputPhone = phone.replace(" ", "").trim()
        val cleanAccPhone = acc.phone.replace(" ", "").trim()
        if (cleanInputPhone.isEmpty() || cleanInputPhone != cleanAccPhone) {
            return "Số điện thoại xác thực không khớp với tài khoản '$username'."
        }
        if (newPass.length < 4) {
            return "Mật khẩu mới phải có ít nhất 4 ký tự."
        }
        val updated = acc.copy(passwordHash = SecurityHash.sha256(newPass))
        accounts[key] = updated
        syncAccountsDb()
        return null
    }

    fun enterAsGuest() {
        _currentUser.value = null
        _userRole.value = UserRole.GUEST
        clear()
    }

    fun logout() {
        _currentUser.value = null
        _userRole.value = UserRole.GUEST
        clear()
    }

    fun changePassword(
        @Suppress("UNUSED_PARAMETER") context: Context,
        oldPass: String,
        newPass: String
    ): String? {
        val user = _currentUser.value ?: return "Bạn chưa đăng nhập."
        if (!user.matchesPassword(oldPass)) return "Mật khẩu hiện tại không đúng."
        if (newPass.length < 4) return "Mật khẩu mới phải từ 4 ký tự trở lên."
        val updated = user.copy(passwordHash = SecurityHash.sha256(newPass))
        accounts[user.username.lowercase()] = updated
        _currentUser.value = updated
        syncAccountsDb()
        return null
    }

    /** Cập nhật thông tin Hồ sơ cá nhân (Mục 10.12 Báo cáo). */
    fun updateCurrentUserProfile(fullName: String, phone: String, email: String): String? {
        val user = _currentUser.value ?: return "Bạn chưa đăng nhập."
        if (fullName.isBlank()) return "Họ tên không được để trống."
        if (phone.isBlank()) return "Số điện thoại không được để trống."
        val updated = user.copy(
            fullName = fullName.trim(),
            phone = phone.trim(),
            email = email.trim()
        )
        accounts[user.username.lowercase()] = updated
        _currentUser.value = updated
        syncAccountsDb()
        return null
    }

    /** Quản lý tài khoản dành riêng cho Main: lấy danh sách, cấp tài khoản Nhân viên, Khóa/Mở khóa. */
    fun getAllAccounts(): List<UserAccount> =
        accounts.values.sortedBy { it.role.ordinal }

    fun createStaffAccount(
        username: String,
        fullName: String,
        phone: String,
        password: String
    ): String? {
        val clean = username.trim()
        if (clean.length < 3) return "Tên đăng nhập Nhân viên cần ít nhất 3 ký tự."
        if (accounts.containsKey(clean.lowercase())) return "Tên đăng nhập '$clean' đã tồn tại."
        if (password.length < 4) return "Mật khẩu cần ít nhất 4 ký tự."
        val staff = UserAccount(
            username = clean,
            passwordHash = SecurityHash.sha256(password),
            fullName = fullName.ifBlank { "Nhân viên $clean" },
            phone = phone.ifBlank { "0905 000 111" },
            role = UserRole.STAFF,
            email = "$clean@pcparts.vn"
        )
        accounts[clean.lowercase()] = staff
        syncAccountsDb()
        return null
    }

    fun toggleAccountLock(username: String): UserAccount? {
        val key = username.trim().lowercase()
        if (key == DEFAULT_MAIN_USER) return null
        val cur = accounts[key] ?: return null
        val updated = cur.copy(isLocked = !cur.isLocked)
        accounts[key] = updated
        syncAccountsDb()
        return updated
    }

    // ---------------------------------------------------------------------------------------------
    // Yêu thích (Wishlist ♥), So sánh linh kiện & Đánh giá 5 sao (kèm phân bổ Histogram #446)
    // ---------------------------------------------------------------------------------------------

    fun isFavorite(productId: String): Boolean = productId in _favoriteIds.value

    fun toggleFavorite(context: Context, productId: String): Boolean {
        val current = _favoriteIds.value.toMutableSet()
        val added = if (productId in current) {
            current.remove(productId)
            false
        } else {
            current.add(productId)
            true
        }
        _favoriteIds.value = current
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_FAVORITES, current)
            .apply()
        return added
    }

    fun setCompareCandidate(product: Product?) {
        _compareCandidate.value = product
    }

    fun updateActiveBuildProducts(products: List<Product>) {
        _activeBuildProducts.value = products
    }

    fun setPendingBuildProduct(product: Product?) {
        _pendingBuildProduct.value = product
    }

    fun setAssemblyOption(option: AssemblyOption) {
        _assemblyOption.value = option
    }

    fun getReviews(productId: String): List<ProductReview> =
        reviewsMap[productId]?.toList().orEmpty()

    fun getAverageRating(productId: String): Pair<Double, Int> {
        val list = reviewsMap[productId]
        if (list.isNullOrEmpty()) return 4.9 to 18
        return list.map { it.rating }.average() to list.size
    }

    /** Trả về mảng 5 phần tử [count5Star, count4Star, count3Star, count2Star, count1Star] cho biểu đồ #446. */
    fun getRatingDistribution(productId: String): IntArray {
        val list = reviewsMap[productId]
        if (list.isNullOrEmpty()) {
            return intArrayOf(15, 2, 1, 0, 0)
        }
        val dist = IntArray(5)
        list.forEach { r ->
            val idx = (5 - r.rating.coerceIn(1, 5)).coerceIn(0, 4)
            dist[idx]++
        }
        return dist
    }

    fun addReview(productId: String, rating: Int, comment: String): ProductReview {
        val author = _currentUser.value?.fullName ?: "Khách hàng"
        val dateStr = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date())
        val review = ProductReview(
            productId = productId,
            authorName = author,
            rating = rating.coerceIn(1, 5),
            comment = comment.trim().ifEmpty { "Sản phẩm chất lượng tốt, đóng gói cẩn thận!" },
            createdAt = dateStr
        )
        val list = reviewsMap.getOrPut(productId) { mutableListOf() }
        list.add(0, review)
        syncReviewsDb()
        return review
    }

    // ---------------------------------------------------------------------------------------------
    // Lưu & Tải cấu hình Tự Build PC (Saved Builds)
    // ---------------------------------------------------------------------------------------------

    fun savePcBuild(
        context: Context,
        name: String,
        products: List<Product>,
        totalPrice: Long,
        totalTdp: Int
    ): SavedBuild {
        val dateStr = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())
        val build = SavedBuild(
            id = "BUILD_${System.currentTimeMillis() % 100000}",
            name = name.trim().ifEmpty { "Cấu hình PC ($dateStr)" },
            createdAt = dateStr,
            productIds = products.map { it.id },
            totalPrice = totalPrice,
            totalTdp = totalTdp
        )
        _savedBuilds.update { listOf(build) + it }
        saveBuildsToPrefs(context)
        return build
    }

    fun deleteSavedBuild(context: Context, buildId: String) {
        _savedBuilds.update { list -> list.filterNot { it.id == buildId } }
        saveBuildsToPrefs(context)
    }

    // ---------------------------------------------------------------------------------------------
    // Quản lý kho, Phiếu Nhập kho Nhà cung cấp (10.20), POS Đa sản phẩm (10.15)
    // ---------------------------------------------------------------------------------------------

    fun addNewProduct(
        name: String,
        categoryId: String,
        price: Long,
        stock: Int,
        brand: String,
        socket: String?,
        ramType: String?,
        tdp: Int,
        wattage: Int
    ): Product {
        val id = "${categoryId.lowercase()}_${System.currentTimeMillis() % 10000}"
        val label = name.take(12).replace(" ", "+")
        val newProduct = Product(
            id = id,
            name = name,
            categoryId = categoryId,
            price = price,
            image = "https://placehold.co/400x300/png?text=$label",
            stock = stock,
            socket = socket?.takeIf { it.isNotBlank() },
            ramType = ramType?.takeIf { it.isNotBlank() },
            tdp = tdp,
            wattage = wattage,
            brand = brand,
            description = "Mới nhập kho"
        )
        _products.update { listOf(newProduct) + it }
        syncProductsDb()
        return newProduct
    }

    fun updateProduct(
        productId: String,
        newName: String,
        newPrice: Long,
        newStock: Int,
        newWarrantyMonths: Int
    ): Product? {
        var updatedProduct: Product? = null
        _products.update { list ->
            list.map { p ->
                if (p.id == productId) {
                    val u = p.copy(
                        name = newName.ifBlank { p.name },
                        price = newPrice.coerceAtLeast(1_000L),
                        stock = newStock.coerceAtLeast(0),
                        warrantyMonths = newWarrantyMonths.coerceAtLeast(1)
                    )
                    updatedProduct = u
                    u
                } else p
            }
        }
        syncProductsDb()
        return updatedProduct
    }

    fun deleteProduct(productId: String) {
        _products.update { list -> list.filterNot { it.id == productId } }
        syncProductsDb()
        remove(productId)
    }

    fun restockLowInventory(): Int {
        var count = 0
        _products.update { list ->
            list.map { p ->
                if (p.stock < 10) {
                    count++
                    p.copy(stock = p.stock + 20)
                } else {
                    p
                }
            }
        }
        syncProductsDb()
        return count
    }

    /** Lập Phiếu Nhập Kho chi tiết theo Nhà cung cấp & Giá vốn (Mục 10.20 Báo cáo). */
    fun createSupplierStockInReceipt(
        supplierName: String,
        product: Product,
        quantity: Int,
        unitCostPrice: Long
    ): StockInReceipt {
        val qty = quantity.coerceAtLeast(1)
        val cost = unitCostPrice.coerceAtLeast(1_000L)
        val now = Date()
        val timeFmt = SimpleDateFormat("dd/MM/yyyy · HH:mm", Locale.getDefault())
        val codeFmt = SimpleDateFormat("ddMMyyHHmm", Locale.getDefault())

        val receipt = StockInReceipt(
            id = "NK-${codeFmt.format(now)}",
            createdAt = timeFmt.format(now),
            supplierName = supplierName.ifBlank { "Nhà phân phối chính hãng" },
            productId = product.id,
            productName = product.name,
            quantity = qty,
            unitCostPrice = cost,
            createdBy = _currentUser.value?.username ?: "main"
        )

        _products.update { list ->
            list.map { p ->
                if (p.id == product.id) p.copy(stock = p.stock + qty) else p
            }
        }
        _stockInReceipts.update { listOf(receipt) + it }
        syncProductsDb()
        syncReceiptsDb()
        return receipt
    }

    /** Lập hóa đơn POS 1 sản phẩm nhanh (tương thích ngược). */
    fun createPosCounterOrder(
        customerName: String,
        customerPhone: String,
        paymentMethod: String,
        product: Product,
        quantity: Int = 1
    ): Order = createMultiItemPosOrder(
        customerName = customerName,
        customerPhone = customerPhone,
        paymentMethod = paymentMethod,
        posItems = listOf(CartItem(product, quantity, isSelected = true))
    )

    /** Lập hóa đơn POS đa sản phẩm tại quầy (Mục 10.15 Báo cáo). */
    fun createMultiItemPosOrder(
        customerName: String,
        customerPhone: String,
        paymentMethod: String,
        posItems: List<CartItem>,
        directDiscount: Long = 0L
    ): Order {
        val now = Date()
        val timeFmt = SimpleDateFormat("dd/MM/yyyy · HH:mm", Locale.getDefault())
        val dateFmt = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
        val codeFmt = SimpleDateFormat("ddMMyyHHmm", Locale.getDefault())
        val orderId = "#POS${codeFmt.format(now)}"

        val order = Order(
            id = orderId,
            createdAt = timeFmt.format(now),
            customerName = customerName.ifBlank { "Khách lẻ tại quầy" },
            customerPhone = customerPhone.ifBlank { "0900 111 222" },
            address = "Mua trực tiếp tại quầy cửa hàng PC Parts",
            paymentMethod = paymentMethod,
            items = posItems,
            discountAmount = directDiscount.coerceAtLeast(0L),
            shippingFee = 0L,
            status = OrderStatus.COMPLETED,
            customerUsername = _currentUser.value?.username.orEmpty(),
            isPaidOnline = true
        )

        _products.update { catalog ->
            catalog.map { p ->
                val soldQty = posItems.find { it.product.id == p.id }?.quantity ?: 0
                if (soldQty > 0) p.copy(stock = (p.stock - soldQty).coerceAtLeast(0)) else p
            }
        }
        _orders.update { listOf(order) + it }

        val cleanPhone = order.customerPhone.replace(" ", "")
        posItems.forEachIndexed { idx, ci ->
            val serial = "${ci.product.categoryId}-POS${codeFmt.format(now)}${idx + 1}"
            warrantyList.add(
                0,
                WarrantyRecord(
                    serialNumber = serial,
                    productName = ci.product.name,
                    orderId = orderId,
                    customerPhone = cleanPhone,
                    purchaseDate = dateFmt.format(now),
                    expiryDate = "${ci.product.warrantyMonths} tháng (từ ${dateFmt.format(now)})",
                    isActive = true,
                    issueDescription = "Kích hoạt bảo hành tại quầy POS",
                    deviceCondition = "Mới 100%"
                )
            )
        }

        syncProductsDb()
        syncOrdersDb()
        syncWarrantiesDb()
        checkAndAlertLowStock(posItems.map { it.product.id }.toSet())
        return order
    }

    fun createWarrantyIntakeTicket(
        customerName: String,
        customerPhone: String,
        serialNumber: String,
        productName: String,
        issueDescription: String,
        deviceCondition: String
    ): WarrantyRecord {
        val now = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date())
        val record = WarrantyRecord(
            serialNumber = serialNumber.trim().uppercase().ifEmpty { "BH-${System.currentTimeMillis() % 10000}" },
            productName = "$productName (KH: ${customerName.ifBlank { "Khách lẻ" }})",
            orderId = "#TIEPNHAN-$now",
            customerPhone = customerPhone.trim().ifEmpty { "0901234567" },
            purchaseDate = "Tiếp nhận: $now",
            expiryDate = "Hẹn trả: +3 ngày · Lỗi: ${issueDescription.ifBlank { "Kiểm tra định kỳ" }}",
            isActive = true,
            issueDescription = issueDescription,
            deviceCondition = deviceCondition
        )
        warrantyList.add(0, record)
        syncWarrantiesDb()
        return record
    }

    // ---------------------------------------------------------------------------------------------
    // Quét mã QR / Barcode (Tìm nhanh Sản phẩm theo SKU, Đơn hàng hoặc Serial Bảo hành)
    // ---------------------------------------------------------------------------------------------

    sealed interface QrLookupResult {
        data class FoundProduct(val product: Product) : QrLookupResult
        data class FoundOrder(val order: Order) : QrLookupResult
        data class FoundWarranty(val record: WarrantyRecord) : QrLookupResult
        data object NotFound : QrLookupResult
    }

    fun resolveBarcodeOrQr(rawCode: String): QrLookupResult {
        var code = rawCode.trim()
        if (code.isEmpty()) return QrLookupResult.NotFound

        // Nếu là URL QR truy xuất (https://pcparts.vn/verify?sku=...&sn=...&ean=...)
        if (code.contains("ean=")) {
            code = code.substringAfter("ean=").substringBefore("&").trim()
        } else if (code.contains("sku=")) {
            code = code.substringAfter("sku=").substringBefore("&").trim()
        }
        val cleanSerialCandidate = code.removePrefix("SN:").removePrefix("sn:").trim()

        // 1. Khớp theo ID, tên hoặc mã EAN-13 chuẩn của từng sản phẩm trong kho
        val prod = _products.value.firstOrNull { p ->
            val ean = if (p.id == "vga_05") {
                "4711081000001"
            } else {
                com.example.applinhkiendientu.util.HardwareLensKnowledgeBase.generateValidEan13(p.brand, p.id)
            }
            p.id.equals(code, ignoreCase = true) ||
                p.name.equals(code, ignoreCase = true) ||
                ean == code ||
                (p.id == "vga_05" && code.equals("ASUS-ROG-RTX4060TI-O8G", ignoreCase = true)) ||
                p.id.replace("_", "").equals(code.replace("_", "").replace("-", ""), ignoreCase = true)
        }
        if (prod != null) return QrLookupResult.FoundProduct(prod)

        // 2. Khớp theo Mã đơn hàng (#PC..., #POS...)
        val ord = _orders.value.firstOrNull {
            it.id.equals(code, ignoreCase = true) ||
                it.id.removePrefix("#").equals(code.removePrefix("#"), ignoreCase = true)
        }
        if (ord != null) return QrLookupResult.FoundOrder(ord)

        // 3. Khớp theo Số Sê-ri bảo hành
        val war = warrantyList.firstOrNull {
            it.serialNumber.equals(cleanSerialCandidate, ignoreCase = true) ||
                it.serialNumber.equals(code, ignoreCase = true)
        }
        if (war != null) return QrLookupResult.FoundWarranty(war)

        // 4. Khớp thông minh theo model phần cứng (vd đọc được "RTX 5090", "i5-13400F"...)
        val (smartMatched, _) = com.example.applinhkiendientu.util.HardwareLensKnowledgeBase
            .matchProductFromVisualOrText(
                bitmap = null,
                fileHint = code,
                ocrOrUserHint = code,
                catalog = _products.value
            )
        if (smartMatched != null) return QrLookupResult.FoundProduct(smartMatched)

        val fuzzyProd = _products.value.firstOrNull { it.name.contains(code, ignoreCase = true) }
        if (fuzzyProd != null) return QrLookupResult.FoundProduct(fuzzyProd)

        return QrLookupResult.NotFound
    }

    /** Lấy danh sách phiếu bảo hành gắn với tài khoản đang đăng nhập (hỗ trợ tra cứu 1 chạm). */
    fun getWarrantiesForCurrentUser(): List<WarrantyRecord> {
        val role = _userRole.value
        if (role == UserRole.MAIN || role == UserRole.STAFF) {
            return warrantyList.toList()
        }
        val phone = _currentUser.value?.phone?.replace(" ", "")?.trim().orEmpty()
        if (phone.isEmpty()) return emptyList()
        return warrantyList.filter { it.customerPhone.replace(" ", "") == phone }
    }

    // ---------------------------------------------------------------------------------------------
    // Giỏ hàng (Hỗ trợ Checkbox chọn mua lẻ từng sản phẩm), Sổ địa chỉ, Voucher & Đặt hàng
    // ---------------------------------------------------------------------------------------------

    fun addShippingAddress(context: Context, address: String) {
        val clean = address.trim()
        if (clean.isEmpty()) return
        _savedAddresses.update { current -> (listOf(clean) + current).distinct() }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_ADDRESSES, _savedAddresses.value.toSet())
            .apply()
    }

    fun add(product: Product, quantity: Int = 1) {
        _items.update { current ->
            val existing = current.find { it.product.id == product.id }
            if (existing == null) {
                current + CartItem(product, quantity, isSelected = true)
            } else {
                current.map {
                    if (it.product.id == product.id) {
                        it.copy(
                            quantity = (it.quantity + quantity).coerceAtMost(product.stock.coerceAtLeast(1)),
                            isSelected = true
                        )
                    } else {
                        it
                    }
                }
            }
        }
    }

    fun addAll(products: List<Product>) = products.forEach { add(it) }

    fun toggleCartItemSelection(productId: String) {
        _items.update { current ->
            current.map { item ->
                if (item.product.id == productId) item.copy(isSelected = !item.isSelected) else item
            }
        }
        revalidatePromoCode()
    }

    fun selectAllCartItems(selected: Boolean) {
        _items.update { current ->
            current.map { it.copy(isSelected = selected) }
        }
        revalidatePromoCode()
    }

    fun changeQuantity(productId: String, delta: Int) {
        _items.update { current ->
            current.mapNotNull { item ->
                if (item.product.id != productId) {
                    item
                } else {
                    val newQty = (item.quantity + delta).coerceAtMost(item.product.stock.coerceAtLeast(1))
                    if (newQty <= 0) null else item.copy(quantity = newQty)
                }
            }
        }
        revalidatePromoCode()
    }

    fun remove(productId: String) {
        _items.update { list -> list.filterNot { it.product.id == productId } }
        revalidatePromoCode()
    }

    fun clear() {
        _items.value = emptyList()
        _discountAmount.value = 0L
        _appliedPromoCode.value = ""
    }

    private fun revalidatePromoCode() {
        val code = _appliedPromoCode.value
        if (code.isNotBlank()) {
            applyPromoCode(code)
        }
    }

    fun applyPromoCode(code: String): Boolean {
        val clean = code.trim().uppercase()
        val currentSub = subtotal
        return when {
            clean == PROMO_CODE_500K && currentSub >= 1_000_000L -> {
                _discountAmount.value = 500_000L
                _appliedPromoCode.value = PROMO_CODE_500K
                true
            }
            clean == PROMO_CODE_1M && currentSub >= 15_000_000L -> {
                _discountAmount.value = 1_000_000L
                _appliedPromoCode.value = PROMO_CODE_1M
                true
            }
            clean == PROMO_CODE_FREESHIP && currentSub > 0L -> {
                _discountAmount.value = SHIPPING_FEE
                _appliedPromoCode.value = PROMO_CODE_FREESHIP
                true
            }
            else -> {
                _discountAmount.value = 0L
                _appliedPromoCode.value = ""
                false
            }
        }
    }

    val selectedCartItems: List<CartItem>
        get() = _items.value.filter { it.isSelected }

    val totalQuantity: Int
        get() = selectedCartItems.sumOf { it.quantity }

    val subtotal: Long
        get() = selectedCartItems.sumOf { it.lineTotal }

    fun placeOrder(
        address: String = "25 Nguyễn Văn Cừ, P. Chợ Quán, TP. Hồ Chí Minh",
        paymentMethod: String = "COD",
        assemblyOption: AssemblyOption = _assemblyOption.value,
        isPaidOnline: Boolean = false,
        scheduledDate: String = ""
    ): Order? {
        if (!isLoggedIn) return null
        val checkoutItems = selectedCartItems
        if (checkoutItems.isEmpty()) return null

        val user = _currentUser.value
        val customerName = user?.fullName ?: "Khách hàng"
        val customerPhone = user?.phone ?: "0901 234 567"
        val customerUsername = user?.username.orEmpty()

        val now = Date()
        val timeFmt = SimpleDateFormat("dd/MM/yyyy · HH:mm", Locale.getDefault())
        val dateFmt = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
        val codeFmt = SimpleDateFormat("ddMMyyHHmm", Locale.getDefault())
        val orderId = "#PC${codeFmt.format(now)}"

        val newOrder = Order(
            id = orderId,
            createdAt = timeFmt.format(now),
            customerName = customerName,
            customerPhone = customerPhone,
            address = address.ifBlank { "25 Nguyễn Văn Cừ, P. Chợ Quán, TP. Hồ Chí Minh" },
            paymentMethod = paymentMethod,
            items = checkoutItems,
            discountAmount = _discountAmount.value,
            shippingFee = SHIPPING_FEE,
            status = OrderStatus.PENDING,
            assemblyOption = assemblyOption,
            customerUsername = customerUsername,
            isPaidOnline = isPaidOnline,
            scheduledDate = scheduledDate
        )

        _products.update { catalog ->
            catalog.map { prod ->
                val bought = checkoutItems.find { it.product.id == prod.id }?.quantity ?: 0
                if (bought > 0) prod.copy(stock = (prod.stock - bought).coerceAtLeast(0)) else prod
            }
        }

        _orders.update { listOf(newOrder) + it }

        val paidLabel = if (isPaidOnline) " [ĐÃ THANH TOÁN QR]" else ""
        pushAdminNotification(
            title = "🛒 Đơn hàng mới $orderId$paidLabel",
            message = "Khách hàng $customerName ($customerPhone) vừa đặt đơn trị giá ${newOrder.totalAmount} đ.",
            orderId = orderId
        )

        val cleanPhone = customerPhone.replace(" ", "")
        val purchaseDate = dateFmt.format(now)
        checkoutItems.forEachIndexed { index, cartItem ->
            val serial = "${cartItem.product.categoryId}-${codeFmt.format(now)}0${index + 1}"
            warrantyList.add(
                0,
                WarrantyRecord(
                    serialNumber = serial,
                    productName = cartItem.product.name,
                    orderId = orderId,
                    customerPhone = cleanPhone,
                    purchaseDate = purchaseDate,
                    expiryDate = "${cartItem.product.warrantyMonths} tháng (từ $purchaseDate)",
                    isActive = true
                )
            )
        }

        // Giữ lại các sản phẩm chưa tick chọn trong giỏ hàng (nếu có)
        val remaining = _items.value.filterNot { it.isSelected }
        _items.value = remaining
        _discountAmount.value = 0L
        _appliedPromoCode.value = ""

        syncProductsDb()
        syncOrdersDb()
        syncWarrantiesDb()

        SystemNotifier.notify(
            appCtx,
            "🎉 Đặt hàng thành công mã $orderId",
            "Tổng thanh toán: ${newOrder.totalAmount} đ · ${assemblyOption.label}"
        )
        checkAndAlertLowStock(checkoutItems.map { it.product.id }.toSet())
        return newOrder
    }

    private fun checkAndAlertLowStock(affectedProductIds: Set<String>) {
        val lowItems = _products.value.filter { it.id in affectedProductIds && it.stock < 5 }
        if (lowItems.isNotEmpty()) {
            val names = lowItems.joinToString(", ") { "${it.name} (còn ${it.stock})" }
            pushAdminNotification(
                title = "⚠️ Cảnh báo tồn kho thấp",
                message = "Các mã linh kiện sắp hết cần nhập bổ sung: $names"
            )
            SystemNotifier.notify(
                appCtx,
                "⚠️ Cảnh báo kho PC Parts sắp hết hàng",
                names
            )
        }
    }

    /**
     * Trả về danh sách đơn hàng đúng theo phân quyền:
     * - Main & Nhân viên: thấy toàn bộ đơn hàng của hệ thống.
     * - Khách hàng: chỉ thấy đơn hàng thuộc tài khoản hoặc SĐT của chính mình!
     */
    fun getVisibleOrdersForCurrentUser(): List<Order> {
        val all = _orders.value
        val role = _userRole.value
        if (role == UserRole.MAIN || role == UserRole.STAFF) return all
        val user = _currentUser.value ?: return emptyList()
        val myPhone = user.phone.replace(" ", "")
        return all.filter { o ->
            (o.customerUsername.isNotBlank() && o.customerUsername.equals(user.username, ignoreCase = true)) ||
                o.customerPhone.replace(" ", "") == myPhone
        }
    }

    fun cancelOrder(orderId: String): Boolean {
        val target = _orders.value.find { it.id == orderId } ?: return false
        if (target.status != OrderStatus.PENDING) return false
        _products.update { catalog ->
            catalog.map { prod ->
                val restoreQty = target.items.find { it.product.id == prod.id }?.quantity ?: 0
                if (restoreQty > 0) prod.copy(stock = prod.stock + restoreQty) else prod
            }
        }
        _orders.update { list ->
            list.map { if (it.id == orderId) it.copy(status = OrderStatus.CANCELLED) else it }
        }
        syncProductsDb()
        syncOrdersDb()
        return true
    }

    fun advanceOrderStatus(orderId: String): OrderStatus? {
        val target = _orders.value.find { it.id == orderId } ?: return null
        val nextStatus = when (target.status) {
            OrderStatus.PENDING -> OrderStatus.SHIPPING
            OrderStatus.SHIPPING -> OrderStatus.COMPLETED
            OrderStatus.RETURN_REQUESTED -> OrderStatus.RETURNED
            else -> return null
        }
        if (target.status == OrderStatus.RETURN_REQUESTED && nextStatus == OrderStatus.RETURNED) {
            _products.update { catalog ->
                catalog.map { prod ->
                    val returnedQty = target.items.find { it.product.id == prod.id }?.quantity ?: 0
                    if (returnedQty > 0) prod.copy(stock = prod.stock + returnedQty) else prod
                }
            }
            syncProductsDb()
        }
        _orders.update { list ->
            list.map { if (it.id == orderId) it.copy(status = nextStatus) else it }
        }
        syncOrdersDb()
        SystemNotifier.notify(
            appCtx,
            "📦 Cập nhật đơn hàng $orderId",
            "Đơn hàng $orderId đã chuyển sang trạng thái: ${nextStatus.label}"
        )
        return nextStatus
    }

    fun requestOrderReturn(orderId: String, reason: String): Boolean {
        val target = _orders.value.find { it.id == orderId } ?: return false
        if (target.status == OrderStatus.CANCELLED ||
            target.status == OrderStatus.RETURN_REQUESTED ||
            target.status == OrderStatus.RETURNED
        ) {
            return false
        }
        val cleanReason = reason.trim().ifEmpty { "Sản phẩm lỗi kỹ thuật / Muốn đổi sang sản phẩm khác" }
        _orders.update { list ->
            list.map {
                if (it.id == orderId) {
                    it.copy(status = OrderStatus.RETURN_REQUESTED, returnReason = cleanReason)
                } else it
            }
        }
        syncOrdersDb()
        pushAdminNotification(
            title = "⚠️ Yêu cầu trả hàng đơn $orderId",
            message = "Khách hàng ${target.customerName} (${target.customerPhone}) yêu cầu trả hàng đơn $orderId.\nLý do: \"$cleanReason\"",
            orderId = orderId
        )
        return true
    }

    private fun pushAdminNotification(title: String, message: String, orderId: String? = null) {
        val now = SimpleDateFormat("dd/MM/yyyy · HH:mm", Locale.getDefault()).format(Date())
        val notif = AdminNotification(
            id = "NOTIF_${System.currentTimeMillis()}",
            title = title,
            message = message,
            createdAt = now,
            orderId = orderId,
            isRead = false
        )
        _adminNotifications.update { listOf(notif) + it }
        syncNotifsDb()
    }

    fun markAllNotificationsRead() {
        _adminNotifications.update { list -> list.map { it.copy(isRead = true) } }
        syncNotifsDb()
    }

    val unreadNotificationCount: Int
        get() = _adminNotifications.value.count { !it.isRead }

    fun lookupWarranty(query: String): List<WarrantyRecord> {
        val normalized = query.trim().replace(" ", "")
        if (normalized.length < 3) return emptyList()
        return warrantyList.filter { record ->
            record.serialNumber.contains(normalized, ignoreCase = true) ||
                record.customerPhone.replace(" ", "").contains(normalized, ignoreCase = true) ||
                record.orderId.contains(normalized, ignoreCase = true)
        }
    }

    private fun createInitialSavedBuilds(): List<SavedBuild> = listOf(
        SavedBuild(
            id = "PRESET_ESPORT",
            name = "Cấu hình Gaming i5-13400F + RTX 4060",
            createdAt = "20/10/2026",
            productIds = listOf("cpu_00", "main_02", "ram_03", "vga_01", "ssd_02", "psu_03", "case_02", "cooler_02"),
            totalPrice = 21_520_000L,
            totalTdp = 180
        )
    )

    private fun createInitialOrders(): List<Order> {
        val i5 = Product(
            id = "cpu_00",
            name = "Intel Core i5-13400F",
            categoryId = CategoryIds.CPU,
            price = 4_290_000,
            image = "https://placehold.co/400x300/png?text=i5-13400F",
            stock = 24,
            socket = "LGA1700",
            tdp = 65,
            brand = "Intel",
            description = "10 nhân 16 luồng"
        )
        val ram16 = Product(
            id = "ram_00",
            name = "Kingston Fury Beast 16GB DDR4 3200MHz",
            categoryId = CategoryIds.RAM,
            price = 890_000,
            image = "https://placehold.co/400x300/png?text=Fury+16GB",
            stock = 8,
            ramType = "DDR4",
            brand = "Kingston",
            description = "1x16GB 3200MHz"
        )
        val ssd500 = Product(
            id = "ssd_00",
            name = "Kingston NV2 500GB NVMe",
            categoryId = CategoryIds.SSD,
            price = 1_090_000,
            image = "https://placehold.co/400x300/png?text=NV2+500GB",
            stock = 5,
            brand = "Kingston",
            description = "NVMe PCIe 4.0"
        )
        return listOf(
            Order(
                id = "#PC20102601",
                createdAt = "20/10/2026 · 10:24",
                customerName = "Nguyễn Minh Anh",
                customerPhone = "0901 234 567",
                address = "25 Nguyễn Văn Cừ, P. Chợ Quán, TP. Hồ Chí Minh",
                paymentMethod = "COD",
                items = listOf(CartItem(i5, 1), CartItem(ram16, 1)),
                shippingFee = SHIPPING_FEE,
                status = OrderStatus.PENDING,
                customerUsername = "minhanh"
            ),
            Order(
                id = "#PC15102608",
                createdAt = "15/10/2026 · 14:30",
                customerName = "Nguyễn Minh Anh",
                customerPhone = "0901 234 567",
                address = "25 Nguyễn Văn Cừ, P. Chợ Quán, TP. Hồ Chí Minh",
                paymentMethod = "VNPay",
                items = listOf(CartItem(ssd500, 1)),
                shippingFee = SHIPPING_FEE,
                status = OrderStatus.COMPLETED,
                customerUsername = "minhanh",
                isPaidOnline = true
            )
        )
    }
}
