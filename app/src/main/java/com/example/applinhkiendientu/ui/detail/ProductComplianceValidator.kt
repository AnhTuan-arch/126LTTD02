package com.example.applinhkiendientu.ui.detail

object ProductComplianceValidator {
    const val MIN_WARRANTY_MONTHS = 6
    const val MAX_WARRANTY_MONTHS = 60
    const val MIN_TECHNICAL_SPEC_COUNT = 2

    fun hasRequiredOriginInfo(originCountry: String?, manufacturer: String?): Boolean {
        return !originCountry.isNullOrBlank() && !manufacturer.isNullOrBlank()
    }

    fun isValidWarrantyPeriod(months: Int): Boolean {
        return months in MIN_WARRANTY_MONTHS..MAX_WARRANTY_MONTHS
    }

    fun formatWarrantyLabel(months: Int): String {
        if (!isValidWarrantyPeriod(months)) return "Chua cap nhat bao hanh"
        return if (months % 12 == 0) {
            "${months / 12} nam chinh hang"
        } else {
            "$months thang chinh hang"
        }
    }

    fun hasValidComplianceSummary(
        originCountry: String?,
        manufacturer: String?,
        warrantyMonths: Int,
        specCount: Int
    ): Boolean {
        return hasRequiredOriginInfo(originCountry, manufacturer) &&
            isValidWarrantyPeriod(warrantyMonths) &&
            specCount >= MIN_TECHNICAL_SPEC_COUNT
    }

    fun normalizeWarningNote(note: String?): String {
        val cleaned = note?.trim().orEmpty()
        return cleaned.ifEmpty { "Khong co canh bao an toan dac biet" }
    }

    fun computeAverageRating(ratings: List<Int>): Double {
        val valid = ratings.filter { it in 1..5 }
        if (valid.isEmpty()) return 0.0
        return valid.average()
    }
}
