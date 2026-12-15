@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu

import com.example.applinhkiendientu.data.model.CategoryIds
import com.example.applinhkiendientu.ui.buildpc.BuildPcViewModel
import com.example.applinhkiendientu.util.ZaloContactHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RealHardwareGalleryAndZaloUnitTest {

    @Test
    fun allProductsAcrossEightCategoriesHaveTwoToFourRealDirectImageUrls() {
        val products = BuildPcViewModel.getMockProducts()
        assertTrue("Catalog must not be empty", products.isNotEmpty())

        val expectedCategories = setOf(
            CategoryIds.CPU,
            CategoryIds.MAIN,
            CategoryIds.RAM,
            CategoryIds.VGA,
            CategoryIds.SSD,
            CategoryIds.PSU,
            CategoryIds.CASE,
            CategoryIds.COOLER
        )
        val actualCategories = products.map { it.categoryId }.toSet()
        assertEquals("All 8 hardware categories must be present", expectedCategories, actualCategories)

        products.forEach { p ->
            assertTrue(
                "Product ${p.id} (${p.name}) must have 2..4 real image URLs, got ${p.imageUrls.size}",
                p.imageUrls.size in 2..4
            )
            assertEquals(
                "Primary image field must match imageUrls.first() for ${p.id}",
                p.imageUrls.first(),
                p.image
            )
            assertEquals(
                "galleryImages must match imageUrls for ${p.id}",
                p.imageUrls,
                p.galleryImages
            )
            p.imageUrls.forEach { url ->
                assertTrue("URL must use HTTPS for ${p.id}: $url", url.startsWith("https://"))
                assertFalse("URL must not be placehold.co for ${p.id}: $url", url.contains("placehold.co", ignoreCase = true))
                val lower = url.lowercase()
                assertTrue(
                    "URL must end with direct image extension (.jpg/.jpeg/.png/.webp) for ${p.id}: $url",
                    lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") || lower.endsWith(".webp")
                )
            }
        }
    }

    @Test
    fun zaloShopConstantsMatchOfficialPhoneAndUrl() {
        assertEquals("0796777437", ZaloContactHelper.SHOP_ZALO_PHONE)
        assertEquals("https://zalo.me/0796777437", ZaloContactHelper.SHOP_ZALO_URL)
    }
}
