@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu

import com.example.applinhkiendientu.data.model.CategoryIds
import com.example.applinhkiendientu.data.model.ConsultProfile
import com.example.applinhkiendientu.data.model.ConsultPurpose
import com.example.applinhkiendientu.ui.buildpc.BuildPcViewModel
import com.example.applinhkiendientu.util.AiBuildAdvisorEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Kiểm thử đơn vị độc lập cho tính năng mới "AI Tư vấn & Chat Build PC" (Bước 1 Chat -> Bước 2 Phân tích).
 */
class AiConsultUnitTest {

    @Test
    fun chatConversationFlow_extractsPurposeBudgetAndSpecialNotes() {
        val initial = ConsultProfile()

        // Lượt 1: Khách nói nhu cầu chơi game AAA + Edit video 2K nhưng chưa nói ngân sách
        val turn1 = AiBuildAdvisorEngine.analyzeConversationStep(
            previous = initial,
            userMessage = "Mình muốn build máy chơi game AAA như Cyberpunk, Elden Ring và thỉnh thoảng edit video ngắn 2K."
        )
        assertFalse(turn1.shouldBuildRecommendation)
        assertTrue(ConsultPurpose.GAMING_AAA in turn1.updatedProfile.purposes)
        assertTrue(ConsultPurpose.RENDER_VIDEO in turn1.updatedProfile.purposes)
        assertEquals("2K", turn1.updatedProfile.resolution)
        assertTrue(turn1.followUpChips.isNotEmpty())

        // Lượt 2: Khách bổ sung ngân sách 18 - 20 triệu + case màu trắng + Wi-Fi
        val turn2 = AiBuildAdvisorEngine.analyzeConversationStep(
            previous = turn1.updatedProfile,
            userMessage = "Tầm 18 - 20 triệu nha, ưu tiên case màu trắng và có sẵn Wi-Fi."
        )
        assertTrue(turn2.shouldBuildRecommendation)
        assertTrue(turn2.updatedProfile.hasExplicitBudget)
        assertEquals(19.0f, turn2.updatedProfile.budgetMillion, 0.1f)
        assertTrue(turn2.updatedProfile.extraNote.contains("Wi-Fi", ignoreCase = true))
        assertTrue(turn2.updatedProfile.extraNote.contains("trắng", ignoreCase = true))
    }

    @Test
    fun offlineAdvisor_selects8RealInStockCompatiblePartsForGaming() {
        val catalog = BuildPcViewModel.getMockProducts()
        val catalogIds = catalog.map { it.id }.toSet()

        val profile = ConsultProfile(
            purposes = setOf(ConsultPurpose.GAMING_AAA, ConsultPurpose.RENDER_VIDEO),
            budgetMillion = 20.5f,
            hasExplicitBudget = true,
            extraNote = "Ưu tiên case màu trắng, có sẵn Wi-Fi",
            resolution = "2K"
        )

        val rec = AiBuildAdvisorEngine.buildOfflineCompatibleRecommendation(profile, catalog)

        // 1. Đủ 8/8 linh kiện và 100% có thật trong kho SQLite & còn hàng
        assertEquals(8, rec.selectedProducts.size)
        assertTrue(rec.selectedProducts.all { it.id in catalogIds && it.inStock })

        val byCat = rec.selectedProducts.associateBy { it.categoryId }
        val cpu = byCat[CategoryIds.CPU]
        val main = byCat[CategoryIds.MAIN]
        val vga = byCat[CategoryIds.VGA]
        val ram = byCat[CategoryIds.RAM]
        val psu = byCat[CategoryIds.PSU]
        val pcCase = byCat[CategoryIds.CASE]
        val cooler = byCat[CategoryIds.COOLER]

        assertNotNull(cpu)
        assertNotNull(main)
        assertNotNull(vga)
        assertNotNull(ram)
        assertNotNull(psu)
        assertNotNull(pcCase)
        assertNotNull(cooler)

        // 2. Kiểm chứng 100% luật tương thích cứng
        assertEquals(cpu!!.socket, main!!.socket)
        assertEquals(main.ramType, ram!!.ramType)
        assertTrue(psu!!.psuWattage >= cpu.tdp + vga!!.tdp + 100)
        assertTrue(pcCase!!.supportsFormFactor(main.formFactor ?: "mATX"))
        assertTrue(cooler!!.supportsSocket(cpu.socket ?: ""))

        // 3. Ưu tiên Mainboard có Wi-Fi theo ghi chú của khách
        assertTrue(
            main.name.contains("WIFI", ignoreCase = true) ||
                main.name.contains("AX", ignoreCase = true)
        )
    }

    @Test
    fun offlineAdvisor_officeLowBudget_staysWithin10MillionWithoutFakeParts() {
        val catalog = BuildPcViewModel.getMockProducts()
        val profile = ConsultProfile(
            purposes = setOf(ConsultPurpose.OFFICE),
            budgetMillion = 10.0f,
            hasExplicitBudget = true
        )

        val rec = AiBuildAdvisorEngine.buildOfflineCompatibleRecommendation(profile, catalog)
        assertTrue(rec.selectedProducts.size >= 7)
        assertTrue(rec.totalPrice <= 10_500_000L)
        assertTrue(rec.selectedProducts.all { it.inStock })
    }
}
