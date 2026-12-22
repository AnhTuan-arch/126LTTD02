package com.example.applinhkiendientu.ui.scanner

object BarcodeValidationRules {
    const val EAN13_LENGTH = 13
    const val MIN_CODE_LENGTH = 4
    const val ORDER_CODE_PREFIX = "ORD-"

    enum class ScanCodeType {
        EAN_13,
        ORDER_QR,
        PRODUCT_SKU,
        INVALID
    }

    fun normalizeCode(rawText: String?): String {
        return rawText?.trim()?.uppercase().orEmpty()
    }

    fun classifyCode(rawText: String?): ScanCodeType {
        val value = normalizeCode(rawText)
        return when {
            value.length < MIN_CODE_LENGTH -> ScanCodeType.INVALID
            value.length == EAN13_LENGTH && value.all { it.isDigit() } -> ScanCodeType.EAN_13
            value.startsWith(ORDER_CODE_PREFIX) -> ScanCodeType.ORDER_QR
            value.all { it.isLetterOrDigit() || it == '-' || it == '_' } -> ScanCodeType.PRODUCT_SKU
            else -> ScanCodeType.INVALID
        }
    }

    fun isValidEan13Checksum(code: String): Boolean {
        if (code.length != EAN13_LENGTH || !code.all { it.isDigit() }) return false
        val sum = code.take(12).mapIndexed { i, ch -> (ch - '0') * if (i % 2 == 0) 1 else 3 }.sum()
        val checkDigit = (10 - (sum % 10)) % 10
        return checkDigit == (code[12] - '0')
    }
}
