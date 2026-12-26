package com.example.applinhkiendientu.util

import com.example.applinhkiendientu.data.model.Product
import com.example.applinhkiendientu.data.repository.CartRepository

object StockStatusUpdater {
    enum class StockStatus(val label: String) {
        OUT_OF_STOCK("Hết hàng"),
        LOW_STOCK("Sắp hết hàng"),
        IN_STOCK("Còn hàng")
    }

    data class StockUpdateResult(val product: Product, val status: StockStatus)

    fun resolveStatus(quantity: Int): StockStatus {
        require(quantity >= 0) { "Không cho phép số lượng tồn kho âm: $quantity" }
        return when {
            quantity == 0 -> StockStatus.OUT_OF_STOCK
            quantity < 10 -> StockStatus.LOW_STOCK
            else -> StockStatus.IN_STOCK
        }
    }

    fun updateStock(product: Product, newQuantity: Int): Result<StockUpdateResult> {
        if (newQuantity < 0) {
            return Result.failure(IllegalArgumentException("Số lượng tồn kho không được âm"))
        }
        val updated = product.copy(stock = newQuantity)
        return Result.success(StockUpdateResult(updated, resolveStatus(newQuantity)))
    }

    fun updateInRepository(productId: String, newQuantity: Int): Result<StockUpdateResult> {
        if (newQuantity < 0) {
            return Result.failure(IllegalArgumentException("Số lượng tồn kho không được âm"))
        }
        val current = CartRepository.products.value.firstOrNull { it.id == productId }
            ?: return Result.failure(NoSuchElementException("Không tìm thấy linh kiện"))
        val saved = CartRepository.updateProduct(
            productId = current.id,
            newName = current.name,
            newPrice = current.price,
            newStock = newQuantity,
            newWarrantyMonths = current.warrantyMonths
        ) ?: return Result.failure(IllegalStateException("Cập nhật thất bại"))
        return Result.success(StockUpdateResult(saved, resolveStatus(saved.stock)))
    }
}