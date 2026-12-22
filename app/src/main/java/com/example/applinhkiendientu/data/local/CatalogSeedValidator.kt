package com.example.applinhkiendientu.data.local

object CatalogSeedValidator {
    const val EXPECTED_CATEGORY_COUNT = 8
    const val MIN_IMAGES_PER_PRODUCT = 2
    const val MAX_IMAGES_PER_PRODUCT = 4
    const val SCHEMA_VERSION = 3

    private val validExtensions = listOf(".jpg", ".jpeg", ".png", ".webp")

    fun isDirectHttpsImageUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val normalized = url.trim().lowercase()
        if (!normalized.startsWith("https://")) return false
        return validExtensions.any { normalized.contains(it) }
    }

    fun parseImageUrls(rawPipeSeparated: String?): List<String> {
        if (rawPipeSeparated.isNullOrBlank()) return emptyList()
        return rawPipeSeparated.split("|")
            .map { it.trim() }
            .filter { isDirectHttpsImageUrl(it) }
    }

    fun hasValidGalleryCount(urls: List<String>): Boolean {
        return urls.size in MIN_IMAGES_PER_PRODUCT..MAX_IMAGES_PER_PRODUCT
    }

    fun isCatalogSeedComplete(categoryCount: Int, totalProducts: Int): Boolean {
        return categoryCount >= EXPECTED_CATEGORY_COUNT && totalProducts >= 49
    }

    fun requiresImageSync(oldVersion: Int, newVersion: Int): Boolean {
        return oldVersion < SCHEMA_VERSION && newVersion >= SCHEMA_VERSION
    }
}
