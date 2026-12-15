@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.data.repository

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.example.applinhkiendientu.data.model.AiBuildRecommendation
import com.example.applinhkiendientu.data.model.AiConsultMessage
import com.example.applinhkiendientu.data.model.ConsultProfile
import com.example.applinhkiendientu.data.model.ConsultPurpose
import com.example.applinhkiendientu.data.model.Product
import com.example.applinhkiendientu.util.AiBuildAdvisorEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/**
 * Singleton Repository quản lý đồng bộ 2 chiều giữa Trang `AiConsultActivity` (Bước 1 + Bước 2)
 * và Bong bóng Chat AI nổi trên toàn ứng dụng:
 * - Lưu trữ `messages`, `currentProfile`, `latestRecommendation` trong RAM (`StateFlow`)
 *   và lưu bền vững xuống SQLite (`ai_consult_session.db`) + `SharedPreferences`.
 * - Mọi tin nhắn gửi từ Bong bóng hay từ Trang tư vấn đều tự động cập nhật tức thì ở cả 2 nơi.
 */
object AiChatSessionRepository {

    private const val PREFS_CONSULT = "pc_parts_ai_consult_prefs"
    private const val KEY_PURPOSES = "profile_purposes"
    private const val KEY_BUDGET_MIL = "profile_budget_mil"
    private const val KEY_HAS_BUDGET = "profile_has_budget"
    private const val KEY_EXTRA_NOTE = "profile_extra_note"
    private const val KEY_RESOLUTION = "profile_resolution"

    private const val DB_NAME = "ai_consult_session.db"
    private const val DB_VERSION = 1
    private const val TABLE_MESSAGES = "ai_consult_messages"

    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var dbHelper: SessionDbHelper? = null
    private var initialized = false

    private val _messages = MutableStateFlow<List<AiConsultMessage>>(emptyList())
    val messages: StateFlow<List<AiConsultMessage>> = _messages.asStateFlow()

    private val _currentProfile = MutableStateFlow(ConsultProfile())
    val currentProfile: StateFlow<ConsultProfile> = _currentProfile.asStateFlow()

    private val _latestRecommendation = MutableStateFlow<AiBuildRecommendation?>(null)
    val latestRecommendation: StateFlow<AiBuildRecommendation?> = _latestRecommendation.asStateFlow()

    private val _isThinking = MutableStateFlow(false)
    val isThinking: StateFlow<Boolean> = _isThinking.asStateFlow()

    fun init(context: Context) {
        val appContext = context.applicationContext
        CartRepository.initPreferences(appContext)
        if (initialized) return
        initialized = true

        dbHelper = SessionDbHelper(appContext)
        loadProfileFromPrefs(appContext)

        val catalog = CartRepository.products.value
        val savedMessages = dbHelper?.loadAllMessages(catalog).orEmpty()
        if (savedMessages.isNotEmpty()) {
            _messages.value = savedMessages
            val lastRec = savedMessages.lastOrNull { it.recommendation != null }?.recommendation
            if (lastRec != null) {
                _latestRecommendation.value = lastRec
            }
        } else {
            seedWelcomeGreeting(appContext)
        }
    }

    /**
     * Đảm bảo luôn có một bộ `latestRecommendation` sẵn sàng khi người dùng mở thẳng Bước 2.
     */
    fun ensureRecommendationReady(context: Context?): AiBuildRecommendation {
        val existing = _latestRecommendation.value
        if (existing != null) return existing
        val catalog = CartRepository.products.value
        val fallbackProfile = _currentProfile.value.let { p ->
            if (p.purposes.isEmpty()) p.copy(purposes = setOf(ConsultPurpose.ESPORTS, ConsultPurpose.GAMING_AAA))
            else p
        }
        val built = AiBuildAdvisorEngine.buildOfflineCompatibleRecommendation(fallbackProfile, catalog)
        _latestRecommendation.value = built
        if (context != null) {
            _currentProfile.value = fallbackProfile
            saveProfileToPrefs(context.applicationContext)
        }
        return built
    }

    /**
     * Gửi tin nhắn người dùng (từ ô nhập hoặc từ Chip chọn nhanh ở cả Bong bóng hoặc Trang chính).
     */
    fun sendUserMessage(
        context: Context,
        rawText: String,
        sourceChipMessageId: String? = null
    ) {
        val clean = rawText.trim()
        if (clean.isEmpty()) return
        init(context)
        val appContext = context.applicationContext

        // Đánh dấu chip vừa chọn (hiện dấu tick giống thiết kế mẫu)
        if (sourceChipMessageId != null) {
            _messages.update { list ->
                list.map { msg ->
                    if (msg.id == sourceChipMessageId) msg.copy(selectedChip = clean) else msg
                }
            }
        }

        val userMsg = AiConsultMessage(
            id = "USR_${System.currentTimeMillis()}",
            isUser = true,
            text = clean
        )
        _messages.update { it + userMsg }

        val step = AiBuildAdvisorEngine.analyzeConversationStep(_currentProfile.value, clean)
        _currentProfile.value = step.updatedProfile
        saveProfileToPrefs(appContext)

        if (!step.shouldBuildRecommendation) {
            val aiReply = AiConsultMessage(
                id = "AI_${System.currentTimeMillis() + 1}",
                isUser = false,
                text = step.replyText,
                quickChips = step.followUpChips
            )
            _messages.update { it + aiReply }
            persistMessagesToDb()
            return
        }

        // Đủ nhu cầu & ngân sách -> Gọi AI Gemini + Kiểm chứng tương thích / Fallback Offline
        persistMessagesToDb()
        _isThinking.value = true
        repoScope.launch {
            try {
                val rec = AiBuildAdvisorEngine.generateRecommendation(
                    context = appContext,
                    profile = step.updatedProfile,
                    catalog = CartRepository.products.value
                )
                _latestRecommendation.value = rec
                val aiDoneMsg = AiConsultMessage(
                    id = "AI_REC_${System.currentTimeMillis()}",
                    isUser = false,
                    text = step.replyText,
                    recommendation = rec
                )
                _messages.update { it + aiDoneMsg }
                persistMessagesToDb()
            } finally {
                _isThinking.value = false
            }
        }
    }

    /**
     * Tính lại cấu hình khi người dùng chỉnh Chip mục đích, Slider ngân sách hoặc Ghi chú ở Bước 2
     * và đồng bộ ngược kết quả vào lịch sử Chat để Bong bóng & Bước 1 luôn thấy bản mới nhất.
     */
    suspend fun recalculateFromForm(
        context: Context,
        newProfile: ConsultProfile
    ): AiBuildRecommendation {
        init(context)
        val appContext = context.applicationContext
        val normalized = newProfile.copy(
            purposes = newProfile.purposes.ifEmpty { setOf(ConsultPurpose.GAMING_AAA) },
            hasExplicitBudget = true
        )
        _currentProfile.value = normalized
        saveProfileToPrefs(appContext)
        _isThinking.value = true
        return try {
            val rec = AiBuildAdvisorEngine.generateRecommendation(
                context = appContext,
                profile = normalized,
                catalog = CartRepository.products.value
            )
            _latestRecommendation.value = rec

            val purposeText = normalized.purposes.joinToString(" + ") { it.shortTitle }
            val syncMsg = AiConsultMessage(
                id = "AI_FORM_${System.currentTimeMillis()}",
                isUser = false,
                text = "Đã cập nhật cấu hình mới theo mức ngân sách ${AiBuildAdvisorEngine.formatMillionShort(normalized.budgetMillion)} ($purposeText):",
                recommendation = rec
            )
            _messages.update { list -> (list + syncMsg).takeLast(40) }
            persistMessagesToDb()
            rec
        } finally {
            _isThinking.value = false
        }
    }

    /**
     * Tạo cuộc trò chuyện tư vấn mới hoàn toàn.
     */
    fun resetSession(context: Context) {
        val appContext = context.applicationContext
        _currentProfile.value = ConsultProfile()
        _latestRecommendation.value = null
        saveProfileToPrefs(appContext)
        seedWelcomeGreeting(appContext)
    }

    private fun seedWelcomeGreeting(context: Context) {
        val welcome = AiConsultMessage(
            id = "AI_WELCOME_1",
            isUser = false,
            text = "Chào bạn! Mình là AI tư vấn cấu hình của PC Parts. Để mình đề xuất bộ PC tối ưu nhất từ kho linh kiện sẵn có, bạn định dùng máy vào nhu cầu gì chính nhỉ? (Chơi game, đồ họa, lập trình...)",
            quickChips = listOf(
                ConsultPurpose.GAMING_AAA.chatChipLabel,
                ConsultPurpose.RENDER_VIDEO.chatChipLabel,
                ConsultPurpose.PROGRAMMING.chatChipLabel,
                ConsultPurpose.OFFICE.chatChipLabel
            )
        )
        _messages.value = listOf(welcome)
        saveProfileToPrefs(context)
        persistMessagesToDb()
    }

    private fun saveProfileToPrefs(context: Context) {
        val p = _currentProfile.value
        context.getSharedPreferences(PREFS_CONSULT, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PURPOSES, p.purposes.joinToString(",") { it.code })
            .putFloat(KEY_BUDGET_MIL, p.budgetMillion)
            .putBoolean(KEY_HAS_BUDGET, p.hasExplicitBudget)
            .putString(KEY_EXTRA_NOTE, p.extraNote)
            .putString(KEY_RESOLUTION, p.resolution)
            .apply()
    }

    private fun loadProfileFromPrefs(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_CONSULT, Context.MODE_PRIVATE)
        val rawPurposes = prefs.getString(KEY_PURPOSES, "").orEmpty()
        val purposes = rawPurposes.split(",")
            .mapNotNull { ConsultPurpose.fromCode(it) }
            .toSet()
        _currentProfile.value = ConsultProfile(
            purposes = purposes,
            budgetMillion = prefs.getFloat(KEY_BUDGET_MIL, 18.5f).coerceIn(7f, 50f),
            hasExplicitBudget = prefs.getBoolean(KEY_HAS_BUDGET, false),
            extraNote = prefs.getString(KEY_EXTRA_NOTE, "").orEmpty(),
            resolution = prefs.getString(KEY_RESOLUTION, "1080p").orEmpty().ifBlank { "1080p" }
        )
    }

    private fun persistMessagesToDb() {
        val snapshot = _messages.value
        dbHelper?.saveAllMessages(snapshot)
    }

    // ---------------------------------------------------------------------------------------------
    // SQLite lưu trữ bền vững lịch sử chat & thẻ đề xuất cấu hình (không đụng DB cũ)
    // ---------------------------------------------------------------------------------------------

    private class SessionDbHelper(context: Context) :
        SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS $TABLE_MESSAGES (
                    seq INTEGER PRIMARY KEY AUTOINCREMENT,
                    msg_id TEXT NOT NULL,
                    is_user INTEGER NOT NULL,
                    body_text TEXT NOT NULL,
                    chips_json TEXT NOT NULL,
                    selected_chip TEXT,
                    rec_json TEXT,
                    created_at INTEGER NOT NULL
                )
                """.trimIndent()
            )
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            db.execSQL("DROP TABLE IF EXISTS $TABLE_MESSAGES")
            onCreate(db)
        }

        fun saveAllMessages(messages: List<AiConsultMessage>) {
            try {
                val db = writableDatabase
                db.beginTransaction()
                try {
                    db.delete(TABLE_MESSAGES, null, null)
                    messages.takeLast(40).forEach { msg ->
                        val cv = ContentValues().apply {
                            put("msg_id", msg.id)
                            put("is_user", if (msg.isUser) 1 else 0)
                            put("body_text", msg.text)
                            put("chips_json", JSONArray(msg.quickChips).toString())
                            put("selected_chip", msg.selectedChip)
                            put("rec_json", msg.recommendation?.let { serializeRec(it) })
                            put("created_at", msg.timestampMs)
                        }
                        db.insert(TABLE_MESSAGES, null, cv)
                    }
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
            } catch (_: Exception) {
                // Bỏ qua trong môi trường Unit Test JVM không có Android SQLite driver
            }
        }

        fun loadAllMessages(catalog: List<Product>): List<AiConsultMessage> {
            val out = mutableListOf<AiConsultMessage>()
            val byId = catalog.associateBy { it.id }
            try {
                readableDatabase.query(
                    TABLE_MESSAGES,
                    null,
                    null,
                    null,
                    null,
                    null,
                    "seq ASC"
                ).use { c ->
                    while (c.moveToNext()) {
                        val id = c.getString(c.getColumnIndexOrThrow("msg_id"))
                        val isUser = c.getInt(c.getColumnIndexOrThrow("is_user")) == 1
                        val text = c.getString(c.getColumnIndexOrThrow("body_text"))
                        val chipsRaw = c.getString(c.getColumnIndexOrThrow("chips_json")).orEmpty()
                        val selectedChip = c.getString(c.getColumnIndexOrThrow("selected_chip"))
                        val recRaw = c.getString(c.getColumnIndexOrThrow("rec_json"))
                        val ts = c.getLong(c.getColumnIndexOrThrow("created_at"))

                        val chips = mutableListOf<String>()
                        if (chipsRaw.isNotBlank()) {
                            val arr = JSONArray(chipsRaw)
                            for (i in 0 until arr.length()) {
                                val s = arr.optString(i)
                                if (s.isNotBlank()) chips += s
                            }
                        }

                        val rec = if (!recRaw.isNullOrBlank()) {
                            deserializeRec(recRaw, byId)
                        } else {
                            null
                        }

                        out += AiConsultMessage(
                            id = id,
                            isUser = isUser,
                            text = text,
                            quickChips = chips,
                            selectedChip = selectedChip,
                            recommendation = rec,
                            timestampMs = ts
                        )
                    }
                }
            } catch (_: Exception) {
                return emptyList()
            }
            return out
        }

        private fun serializeRec(rec: AiBuildRecommendation): String {
            return JSONObject().apply {
                put("buildTitle", rec.buildTitle)
                put("productIds", JSONArray(rec.productIds))
                put("targetBudgetVnd", rec.targetBudgetVnd)
                put("matchPercent", rec.matchPercent)
                put("matchBullet", rec.matchBullet)
                put("reasonBullet", rec.reasonBullet)
                put("compatibilityBullet", rec.compatibilityBullet)
                put("fpsBullet", rec.fpsBullet)
                put("engineSourceLabel", rec.engineSourceLabel)
            }.toString()
        }

        private fun deserializeRec(
            json: String,
            byId: Map<String, Product>
        ): AiBuildRecommendation? {
            return try {
                val obj = JSONObject(json)
                val idsArr = obj.optJSONArray("productIds") ?: return null
                val prods = mutableListOf<Product>()
                for (i in 0 until idsArr.length()) {
                    val pid = idsArr.optString(i)
                    byId[pid]?.let { prods += it }
                }
                if (prods.isEmpty()) return null
                AiBuildRecommendation(
                    buildTitle = obj.optString("buildTitle", "Cấu hình AI Đề xuất"),
                    selectedProducts = prods,
                    totalPrice = prods.sumOf { it.price },
                    targetBudgetVnd = obj.optLong("targetBudgetVnd", prods.sumOf { it.price }),
                    matchPercent = obj.optInt("matchPercent", 95),
                    matchBullet = obj.optString("matchBullet"),
                    reasonBullet = obj.optString("reasonBullet"),
                    compatibilityBullet = obj.optString("compatibilityBullet"),
                    fpsBullet = obj.optString("fpsBullet"),
                    engineSourceLabel = obj.optString("engineSourceLabel", "🧮 Tối ưu kho nội bộ")
                )
            } catch (_: Exception) {
                null
            }
        }
    }
}
