package com.example.applinhkiendientu
import com.example.applinhkiendientu.util.StockStatusUpdater.StockStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.example.applinhkiendientu.data.model.CategoryIds
import com.example.applinhkiendientu.data.model.Product
import com.example.applinhkiendientu.data.repository.CartRepository
import com.example.applinhkiendientu.util.StockStatusUpdater

class StockStatusUpdaterTest {

    private fun sampleProduct(stock: Int = 10) = Product(
        id = "cpu_test",
        name = "Intel Core i5-12400F",
        categoryId = CategoryIds.CPU,
        price = 2_890_000L,
        image = "",
        stock = stock
    )

    @Test
    fun updateStock_rejectsNegativeQuantity() {
        val result = StockStatusUpdater.updateStock(sampleProduct(10), -5)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
    }

    @Test
    fun updateStock_classifiesStockStatusCorrectly() {
        val out = StockStatusUpdater.updateStock(sampleProduct(10), 0).getOrThrow()
        assertEquals(0, out.product.stock)
        assertFalse(out.product.inStock)
        assertEquals(StockStatusUpdater.StockStatus.OUT_OF_STOCK, out.status)

        val low = StockStatusUpdater.updateStock(sampleProduct(0), 5).getOrThrow()
        assertEquals(5, low.product.stock)
        assertTrue(low.product.inStock)
        assertEquals(StockStatusUpdater.StockStatus.LOW_STOCK, low.status)

        val ok = StockStatusUpdater.updateStock(sampleProduct(5), 25).getOrThrow()
        assertEquals(25, ok.product.stock)
        assertTrue(ok.product.inStock)
        assertEquals(StockStatusUpdater.StockStatus.IN_STOCK, ok.status)
    }

    @Test
    fun updateInRepository_persistsValidStockAndRejectsNegative() {
        val target = CartRepository.products.value.first { it.id == "cpu_01" }
        val originalStock = target.stock
        try {
            val neg = StockStatusUpdater.updateInRepository(target.id, -1)
            assertTrue(neg.isFailure)
            assertEquals(originalStock, CartRepository.products.value.first { it.id == target.id }.stock)

            val updated = StockStatusUpdater.updateInRepository(target.id, 7).getOrThrow()
            assertEquals(7, updated.product.stock)
            assertEquals(StockStatusUpdater.StockStatus.LOW_STOCK, updated.status)
        } finally {
            StockStatusUpdater.updateInRepository(target.id, originalStock)
        }
    }
}