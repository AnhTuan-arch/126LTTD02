package com.example.applinhkiendientu.util

import com.example.applinhkiendientu.data.model.CategoryIds

object ComponentValidator {
    const val MIN_NAME_LENGTH = 2
    const val MAX_NAME_LENGTH = 120
    const val MAX_QUANTITY = 10_000

    private val codeRegex = Regex("^[A-Za-z0-9_-]{2,32}$")

    private val knownCategoryCodes = setOf(
        CategoryIds.CPU,
        CategoryIds.MAIN,
        CategoryIds.RAM,
        CategoryIds.VGA,
        CategoryIds.SSD,
        CategoryIds.PSU,
        CategoryIds.CASE,
        CategoryIds.COOLER
    )

    data class ValidationResult(
        val isValid: Boolean,
        val errorMessage: String? = null
    )

    fun validateName(name: String?): ValidationResult {
        val trimmed = name?.trim().orEmpty()
        return when {
            trimmed.isEmpty() ->
                ValidationResult(false, "Tên linh kiện không được để trống.")
            trimmed.length < MIN_NAME_LENGTH ->
                ValidationResult(false, "Tên linh kiện phải có ít nhất $MIN_NAME_LENGTH ký tự.")
            trimmed.length > MAX_NAME_LENGTH ->
                ValidationResult(false, "Tên linh kiện tối đa $MAX_NAME_LENGTH ký tự.")
            else -> ValidationResult(true)
        }
    }

    fun isValidCategoryCode(categoryCode: String?): Boolean {
        val normalized = categoryCode?.trim()?.uppercase().orEmpty()
        return normalized in knownCategoryCodes
    }

    fun validateCode(code: String?, requireKnownCategory: Boolean = false): ValidationResult {
        val trimmed = code?.trim().orEmpty()
        if (trimmed.isEmpty()) {
            return ValidationResult(false, "Mã linh kiện không được để trống.")
        }
        if (!codeRegex.matches(trimmed)) {
            return ValidationResult(
                false,
                "Mã linh kiện chỉ gồm chữ, số, '-' hoặc '_' (2-32 ký tự, không khoảng trắng)."
            )
        }
        if (requireKnownCategory && !isValidCategoryCode(trimmed)) {
            return ValidationResult(
                false,
                "Mã danh mục phải thuộc: CPU, MAIN, RAM, VGA, SSD, PSU, CASE, COOLER."
            )
        }
        return ValidationResult(true)
    }

    fun validateQuantity(quantity: Int): ValidationResult {
        return when {
            quantity < 0 ->
                ValidationResult(false, "Số lượng linh kiện không được âm.")
            quantity > MAX_QUANTITY ->
                ValidationResult(false, "Số lượng linh kiện tối đa là $MAX_QUANTITY.")
            else -> ValidationResult(true)
        }
    }

    fun validateQuantityInput(rawQuantity: String?): ValidationResult {
        val trimmed = rawQuantity?.trim().orEmpty()
        if (trimmed.isEmpty()) {
            return ValidationResult(false, "Vui lòng nhập số lượng linh kiện.")
        }
        val parsed = trimmed.toIntOrNull()
            ?: return ValidationResult(false, "Số lượng linh kiện phải là số nguyên hợp lệ.")
        return validateQuantity(parsed)
    }

    fun validateComponent(
        name: String?,
        code: String?,
        quantity: Int,
        requireKnownCategory: Boolean = false
    ): ValidationResult {
        val nameCheck = validateName(name)
        if (!nameCheck.isValid) return nameCheck

        val codeCheck = validateCode(code, requireKnownCategory)
        if (!codeCheck.isValid) return codeCheck

        return validateQuantity(quantity)
    }

    fun validateComponentInput(
        name: String?,
        code: String?,
        rawQuantity: String?,
        requireKnownCategory: Boolean = false
    ): ValidationResult {
        val nameCheck = validateName(name)
        if (!nameCheck.isValid) return nameCheck

        val codeCheck = validateCode(code, requireKnownCategory)
        if (!codeCheck.isValid) return codeCheck

        return validateQuantityInput(rawQuantity)
    }
}