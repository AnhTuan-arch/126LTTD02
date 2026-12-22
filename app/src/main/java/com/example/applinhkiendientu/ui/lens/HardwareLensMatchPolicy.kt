package com.example.applinhkiendientu.ui.lens

object HardwareLensMatchPolicy {
    const val HIGH_CONFIDENCE_THRESHOLD = 0.85f
    const val MINIMUM_ACCEPTABLE_CONFIDENCE = 0.55f

    enum class RecognitionTier {
        EXACT_MATCH,
        PROBABLE_MATCH,
        NEEDS_MANUAL_CHECK
    }

    fun normalizeModelQuery(rawLabel: String?): String {
        if (rawLabel.isNullOrBlank()) return ""
        return rawLabel.trim()
            .replace(Regex("\\s+"), " ")
            .uppercase()
    }

    fun classifyConfidence(score: Float): RecognitionTier {
        return when {
            score >= HIGH_CONFIDENCE_THRESHOLD -> RecognitionTier.EXACT_MATCH
            score >= MINIMUM_ACCEPTABLE_CONFIDENCE -> RecognitionTier.PROBABLE_MATCH
            else -> RecognitionTier.NEEDS_MANUAL_CHECK
        }
    }

    fun extractGpuSeriesNumber(modelName: String): String? {
        val regex = Regex("\\b(RTX|GTX|RX)\\s*(\\d{4})\\b", RegexOption.IGNORE_CASE)
        val match = regex.find(modelName) ?: return null
        return "${match.groupValues[1].uppercase()} ${match.groupValues[2]}"
    }

    fun isSameGpuSeries(detectedName: String, catalogName: String): Boolean {
        val detected = extractGpuSeriesNumber(detectedName) ?: return true
        val catalog = extractGpuSeriesNumber(catalogName) ?: return true
        return detected == catalog
    }

    fun isValidEan13(barcode: String?): Boolean {
        val digits = barcode?.trim().orEmpty()
        return digits.length == 13 && digits.all { it.isDigit() }
    }
}
