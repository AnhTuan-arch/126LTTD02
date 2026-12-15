@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.data.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.example.applinhkiendientu.data.model.AdminNotification
import com.example.applinhkiendientu.data.model.AssemblyOption
import com.example.applinhkiendientu.data.model.CartItem
import com.example.applinhkiendientu.data.model.Order
import com.example.applinhkiendientu.data.model.OrderStatus
import com.example.applinhkiendientu.data.model.Product
import com.example.applinhkiendientu.data.model.ProductReview
import com.example.applinhkiendientu.data.model.StockInReceipt
import com.example.applinhkiendientu.data.model.UserAccount
import com.example.applinhkiendientu.data.model.UserRole
import com.example.applinhkiendientu.data.model.WarrantyRecord
import com.example.applinhkiendientu.ui.buildpc.BuildPcViewModel
import org.json.JSONArray
import org.json.JSONObject

/**
 * Cơ sở dữ liệu cục bộ SQLite (pc_parts_store.db - đáp ứng Mục 9 Báo cáo Đợt 2):
 * Lưu trữ bền vững toàn bộ Sản phẩm, Tài khoản (mật khẩu đã băm SHA-256), Đơn hàng,
 * Phiếu bảo hành, Đánh giá 5 sao, Phiếu nhập kho Nhà cung cấp và Thông báo Quản trị.
 * Có thể kiểm tra trực tiếp trong Android Studio -> App Inspection -> Database Inspector.
 */
class AppDatabaseHelper private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE products_table (
                id TEXT PRIMARY KEY,
                sort_order INTEGER NOT NULL,
                name TEXT NOT NULL,
                category_id TEXT NOT NULL,
                price INTEGER NOT NULL,
                stock INTEGER NOT NULL,
                image_urls TEXT NOT NULL DEFAULT '',
                json_data TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE accounts_table (
                username_key TEXT PRIMARY KEY,
                role TEXT NOT NULL,
                password_hash TEXT NOT NULL,
                is_locked INTEGER NOT NULL,
                json_data TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE orders_table (
                id TEXT PRIMARY KEY,
                sort_order INTEGER NOT NULL,
                customer_name TEXT NOT NULL,
                status TEXT NOT NULL,
                total_amount INTEGER NOT NULL,
                json_data TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE warranties_table (
                idx INTEGER PRIMARY KEY AUTOINCREMENT,
                serial_number TEXT NOT NULL,
                order_id TEXT NOT NULL,
                customer_phone TEXT NOT NULL,
                json_data TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE reviews_table (
                idx INTEGER PRIMARY KEY AUTOINCREMENT,
                product_id TEXT NOT NULL,
                rating INTEGER NOT NULL,
                json_data TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE stock_in_table (
                id TEXT PRIMARY KEY,
                sort_order INTEGER NOT NULL,
                supplier_name TEXT NOT NULL,
                total_cost INTEGER NOT NULL,
                json_data TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE notifications_table (
                id TEXT PRIMARY KEY,
                sort_order INTEGER NOT NULL,
                json_data TEXT NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            listOf(
                "products_table",
                "accounts_table",
                "orders_table",
                "warranties_table",
                "reviews_table",
                "stock_in_table",
                "notifications_table"
            ).forEach { db.execSQL("DROP TABLE IF EXISTS $it") }
            onCreate(db)
            return
        }
        if (oldVersion < 3) {
            runCatching {
                db.execSQL("ALTER TABLE products_table ADD COLUMN image_urls TEXT NOT NULL DEFAULT ''")
            }
            syncRealProductImages(db)
        }
    }

    /**
     * Tự động đối chiếu mã/tên sản phẩm trong SQLite hiện có với bộ URL ảnh thật đa góc chụp
     * để ghi đè URL ảnh mới mà không làm mất tài khoản, đơn hàng hay phiếu bảo hành cũ.
     */
    fun syncRealProductImages(db: SQLiteDatabase = writableDatabase) {
        val mockCatalog = BuildPcViewModel.getMockProducts()
        val byId = mockCatalog.associateBy { it.id.lowercase() }
        val byName = mockCatalog.associateBy { it.name.trim().lowercase() }

        db.beginTransaction()
        try {
            val updates = mutableListOf<Triple<String, String, String>>()
            db.rawQuery("SELECT id, name, json_data FROM products_table", null).use { c ->
                while (c.moveToNext()) {
                    val rowId = c.getString(0)
                    val rowName = c.getString(1)
                    val rawJson = c.getString(2)
                    val matched = byId[rowId.lowercase()] ?: byName[rowName.trim().lowercase()]
                    if (matched != null && matched.galleryImages.isNotEmpty()) {
                        val urlsJoined = matched.galleryImages.joinToString("|")
                        val updatedJson = runCatching {
                            val obj = JSONObject(rawJson)
                            obj.put("image", matched.galleryImages.first())
                            val arr = JSONArray()
                            matched.galleryImages.forEach { arr.put(it) }
                            obj.put("imageUrls", arr)
                            obj.toString()
                        }.getOrElse { productToJson(matched).toString() }
                        updates += Triple(rowId, urlsJoined, updatedJson)
                    }
                }
            }

            updates.forEach { (id, urlsJoined, updatedJson) ->
                val cv = ContentValues().apply {
                    put("image_urls", urlsJoined)
                    put("json_data", updatedJson)
                }
                db.update("products_table", cv, "id = ?", arrayOf(id))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    // ===================== PRODUCTS =====================

    fun saveProducts(products: List<Product>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("products_table", null, null)
            products.forEachIndexed { idx, p ->
                val cv = ContentValues().apply {
                    put("id", p.id)
                    put("sort_order", idx)
                    put("name", p.name)
                    put("category_id", p.categoryId)
                    put("price", p.price)
                    put("stock", p.stock)
                    put("image_urls", p.galleryImages.joinToString("|"))
                    put("json_data", productToJson(p).toString())
                }
                db.insert("products_table", null, cv)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun loadProducts(): List<Product> {
        val result = mutableListOf<Product>()
        readableDatabase.rawQuery(
            "SELECT json_data, image_urls FROM products_table ORDER BY sort_order ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val jsonObj = JSONObject(c.getString(0))
                val pipeUrls = if (c.columnCount > 1) c.getString(1).orEmpty() else ""
                result += jsonToProduct(jsonObj, pipeUrls)
            }
        }
        return result
    }

    // ===================== ACCOUNTS =====================

    fun saveAccounts(accounts: Collection<UserAccount>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("accounts_table", null, null)
            accounts.forEach { acc ->
                val obj = JSONObject().apply {
                    put("username", acc.username)
                    put("passwordHash", acc.passwordHash)
                    put("fullName", acc.fullName)
                    put("phone", acc.phone)
                    put("role", acc.role.name)
                    put("email", acc.email)
                    put("isLocked", acc.isLocked)
                }
                val cv = ContentValues().apply {
                    put("username_key", acc.username.lowercase())
                    put("role", acc.role.name)
                    put("password_hash", acc.passwordHash)
                    put("is_locked", if (acc.isLocked) 1 else 0)
                    put("json_data", obj.toString())
                }
                db.insert("accounts_table", null, cv)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun loadAccounts(): List<UserAccount> {
        val list = mutableListOf<UserAccount>()
        readableDatabase.rawQuery("SELECT json_data FROM accounts_table", null).use { c ->
            while (c.moveToNext()) {
                val o = JSONObject(c.getString(0))
                val role = runCatching { UserRole.valueOf(o.optString("role", "CUSTOMER")) }
                    .getOrDefault(UserRole.CUSTOMER)
                list += UserAccount(
                    username = o.getString("username"),
                    passwordHash = o.getString("passwordHash"),
                    fullName = o.optString("fullName", ""),
                    phone = o.optString("phone", ""),
                    role = role,
                    email = o.optString("email", ""),
                    isLocked = o.optBoolean("isLocked", false)
                )
            }
        }
        return list
    }

    // ===================== ORDERS =====================

    fun saveOrders(orders: List<Order>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("orders_table", null, null)
            orders.forEachIndexed { idx, o ->
                val itemsArr = JSONArray()
                o.items.forEach { item ->
                    itemsArr.put(
                        JSONObject().apply {
                            put("product", productToJson(item.product))
                            put("quantity", item.quantity)
                            put("isSelected", item.isSelected)
                        }
                    )
                }
                val obj = JSONObject().apply {
                    put("id", o.id)
                    put("createdAt", o.createdAt)
                    put("customerName", o.customerName)
                    put("customerPhone", o.customerPhone)
                    put("address", o.address)
                    put("paymentMethod", o.paymentMethod)
                    put("items", itemsArr)
                    put("discountAmount", o.discountAmount)
                    put("shippingFee", o.shippingFee)
                    put("status", o.status.name)
                    put("returnReason", o.returnReason)
                    put("assemblyOption", o.assemblyOption.name)
                    put("customerUsername", o.customerUsername)
                    put("isPaidOnline", o.isPaidOnline)
                    put("scheduledDate", o.scheduledDate)
                }
                val cv = ContentValues().apply {
                    put("id", o.id)
                    put("sort_order", idx)
                    put("customer_name", o.customerName)
                    put("status", o.status.name)
                    put("total_amount", o.totalAmount)
                    put("json_data", obj.toString())
                }
                db.insert("orders_table", null, cv)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun loadOrders(): List<Order> {
        val list = mutableListOf<Order>()
        readableDatabase.rawQuery(
            "SELECT json_data FROM orders_table ORDER BY sort_order ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val o = JSONObject(c.getString(0))
                val itemsArr = o.getJSONArray("items")
                val items = mutableListOf<CartItem>()
                for (i in 0 until itemsArr.length()) {
                    val io = itemsArr.getJSONObject(i)
                    items += CartItem(
                        product = jsonToProduct(io.getJSONObject("product")),
                        quantity = io.optInt("quantity", 1),
                        isSelected = io.optBoolean("isSelected", true)
                    )
                }
                val status = runCatching { OrderStatus.valueOf(o.optString("status", "PENDING")) }
                    .getOrDefault(OrderStatus.PENDING)
                val assembly = runCatching {
                    AssemblyOption.valueOf(o.optString("assemblyOption", "UNBOXED_SELF_BUILD"))
                }.getOrDefault(AssemblyOption.UNBOXED_SELF_BUILD)

                list += Order(
                    id = o.getString("id"),
                    createdAt = o.optString("createdAt", ""),
                    customerName = o.optString("customerName", ""),
                    customerPhone = o.optString("customerPhone", ""),
                    address = o.optString("address", ""),
                    paymentMethod = o.optString("paymentMethod", "COD"),
                    items = items,
                    discountAmount = o.optLong("discountAmount", 0L),
                    shippingFee = o.optLong("shippingFee", 30_000L),
                    status = status,
                    returnReason = o.optString("returnReason", ""),
                    assemblyOption = assembly,
                    customerUsername = o.optString("customerUsername", ""),
                    isPaidOnline = o.optBoolean("isPaidOnline", false),
                    scheduledDate = o.optString("scheduledDate", "")
                )
            }
        }
        return list
    }

    // ===================== WARRANTIES =====================

    fun saveWarranties(records: List<WarrantyRecord>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("warranties_table", null, null)
            records.forEach { r ->
                val obj = JSONObject().apply {
                    put("serialNumber", r.serialNumber)
                    put("productName", r.productName)
                    put("orderId", r.orderId)
                    put("customerPhone", r.customerPhone)
                    put("purchaseDate", r.purchaseDate)
                    put("expiryDate", r.expiryDate)
                    put("isActive", r.isActive)
                    put("issueDescription", r.issueDescription)
                    put("deviceCondition", r.deviceCondition)
                }
                val cv = ContentValues().apply {
                    put("serial_number", r.serialNumber)
                    put("order_id", r.orderId)
                    put("customer_phone", r.customerPhone)
                    put("json_data", obj.toString())
                }
                db.insert("warranties_table", null, cv)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun loadWarranties(): List<WarrantyRecord> {
        val list = mutableListOf<WarrantyRecord>()
        readableDatabase.rawQuery(
            "SELECT json_data FROM warranties_table ORDER BY idx ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val o = JSONObject(c.getString(0))
                list += WarrantyRecord(
                    serialNumber = o.getString("serialNumber"),
                    productName = o.optString("productName", ""),
                    orderId = o.optString("orderId", ""),
                    customerPhone = o.optString("customerPhone", ""),
                    purchaseDate = o.optString("purchaseDate", ""),
                    expiryDate = o.optString("expiryDate", ""),
                    isActive = o.optBoolean("isActive", true),
                    issueDescription = o.optString("issueDescription", ""),
                    deviceCondition = o.optString("deviceCondition", "")
                )
            }
        }
        return list
    }

    // ===================== REVIEWS =====================

    fun saveReviews(map: Map<String, List<ProductReview>>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("reviews_table", null, null)
            map.forEach { (pid, reviews) ->
                reviews.forEach { r ->
                    val obj = JSONObject().apply {
                        put("productId", r.productId)
                        put("authorName", r.authorName)
                        put("rating", r.rating)
                        put("comment", r.comment)
                        put("createdAt", r.createdAt)
                    }
                    val cv = ContentValues().apply {
                        put("product_id", pid)
                        put("rating", r.rating)
                        put("json_data", obj.toString())
                    }
                    db.insert("reviews_table", null, cv)
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun loadReviews(): Map<String, MutableList<ProductReview>> {
        val map = mutableMapOf<String, MutableList<ProductReview>>()
        readableDatabase.rawQuery(
            "SELECT json_data FROM reviews_table ORDER BY idx ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val o = JSONObject(c.getString(0))
                val r = ProductReview(
                    productId = o.getString("productId"),
                    authorName = o.optString("authorName", "Khách hàng"),
                    rating = o.optInt("rating", 5),
                    comment = o.optString("comment", ""),
                    createdAt = o.optString("createdAt", "")
                )
                map.getOrPut(r.productId) { mutableListOf() }.add(r)
            }
        }
        return map
    }

    // ===================== STOCK-IN RECEIPTS =====================

    fun saveStockInReceipts(receipts: List<StockInReceipt>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("stock_in_table", null, null)
            receipts.forEachIndexed { idx, s ->
                val obj = JSONObject().apply {
                    put("id", s.id)
                    put("createdAt", s.createdAt)
                    put("supplierName", s.supplierName)
                    put("productId", s.productId)
                    put("productName", s.productName)
                    put("quantity", s.quantity)
                    put("unitCostPrice", s.unitCostPrice)
                    put("createdBy", s.createdBy)
                }
                val cv = ContentValues().apply {
                    put("id", s.id)
                    put("sort_order", idx)
                    put("supplier_name", s.supplierName)
                    put("total_cost", s.totalCost)
                    put("json_data", obj.toString())
                }
                db.insert("stock_in_table", null, cv)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun loadStockInReceipts(): List<StockInReceipt> {
        val list = mutableListOf<StockInReceipt>()
        readableDatabase.rawQuery(
            "SELECT json_data FROM stock_in_table ORDER BY sort_order ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val o = JSONObject(c.getString(0))
                list += StockInReceipt(
                    id = o.getString("id"),
                    createdAt = o.optString("createdAt", ""),
                    supplierName = o.optString("supplierName", ""),
                    productId = o.optString("productId", ""),
                    productName = o.optString("productName", ""),
                    quantity = o.optInt("quantity", 1),
                    unitCostPrice = o.optLong("unitCostPrice", 0L),
                    createdBy = o.optString("createdBy", "main")
                )
            }
        }
        return list
    }

    // ===================== NOTIFICATIONS =====================

    fun saveNotifications(list: List<AdminNotification>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("notifications_table", null, null)
            list.forEachIndexed { idx, n ->
                val obj = JSONObject().apply {
                    put("id", n.id)
                    put("title", n.title)
                    put("message", n.message)
                    put("createdAt", n.createdAt)
                    put("orderId", n.orderId ?: "")
                    put("isRead", n.isRead)
                }
                val cv = ContentValues().apply {
                    put("id", n.id)
                    put("sort_order", idx)
                    put("json_data", obj.toString())
                }
                db.insert("notifications_table", null, cv)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun loadNotifications(): List<AdminNotification> {
        val list = mutableListOf<AdminNotification>()
        readableDatabase.rawQuery(
            "SELECT json_data FROM notifications_table ORDER BY sort_order ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val o = JSONObject(c.getString(0))
                list += AdminNotification(
                    id = o.getString("id"),
                    title = o.optString("title", ""),
                    message = o.optString("message", ""),
                    createdAt = o.optString("createdAt", ""),
                    orderId = o.optString("orderId", "").takeIf { it.isNotBlank() },
                    isRead = o.optBoolean("isRead", false)
                )
            }
        }
        return list
    }

    // ===================== HELPERS =====================

    private fun productToJson(p: Product): JSONObject = JSONObject().apply {
        val gallery = p.galleryImages
        put("id", p.id)
        put("name", p.name)
        put("categoryId", p.categoryId)
        put("price", p.price)
        put("image", gallery.firstOrNull() ?: p.image)
        val urlsArr = JSONArray()
        gallery.forEach { urlsArr.put(it) }
        put("imageUrls", urlsArr)
        put("stock", p.stock)
        put("socket", p.socket ?: "")
        put("ramType", p.ramType ?: "")
        put("tdp", p.tdp)
        put("wattage", p.wattage)
        put("brand", p.brand)
        put("description", p.description)
        put("warrantyMonths", p.warrantyMonths)
        put("formFactor", p.formFactor ?: "")
        put("discountPercent", p.discountPercent)
    }

    private fun jsonToProduct(o: JSONObject, columnImageUrls: String = ""): Product {
        val parsedUrls = mutableListOf<String>()
        if (columnImageUrls.isNotBlank()) {
            columnImageUrls.split("|").map { it.trim() }.filter { it.isNotBlank() }.forEach { u ->
                if (u !in parsedUrls) parsedUrls += u
            }
        }
        o.optJSONArray("imageUrls")?.let { arr ->
            for (i in 0 until arr.length()) {
                val u = arr.optString(i).trim()
                if (u.isNotBlank() && u !in parsedUrls) parsedUrls += u
            }
        }
        val rawImage = o.optString("image", "").trim()
        if (parsedUrls.isEmpty() && rawImage.isNotBlank()) {
            parsedUrls += rawImage
        }
        val primaryImage = parsedUrls.firstOrNull() ?: rawImage

        return Product(
            id = o.getString("id"),
            name = o.getString("name"),
            categoryId = o.getString("categoryId"),
            price = o.getLong("price"),
            image = primaryImage,
            imageUrls = parsedUrls,
            stock = o.optInt("stock", 0),
            socket = o.optString("socket", "").takeIf { it.isNotBlank() },
            ramType = o.optString("ramType", "").takeIf { it.isNotBlank() },
            tdp = o.optInt("tdp", 0),
            wattage = o.optInt("wattage", 0),
            brand = o.optString("brand", ""),
            description = o.optString("description", ""),
            warrantyMonths = o.optInt("warrantyMonths", 36),
            formFactor = o.optString("formFactor", "").takeIf { it.isNotBlank() },
            discountPercent = o.optInt("discountPercent", 15)
        )
    }

    companion object {
        private const val DB_NAME = "pc_parts_store.db"
        private const val DB_VERSION = 3

        @Volatile
        private var instance: AppDatabaseHelper? = null

        fun getInstance(context: Context): AppDatabaseHelper {
            return instance ?: synchronized(this) {
                instance ?: AppDatabaseHelper(context).also { instance = it }
            }
        }
    }
}
