package com.example.applinhkiendientu.util

import java.util.Locale

/**
 * Tien ich chuan hoa nguong canh bao ton kho va dinh dang chi so KPI cho Bang Quan Tri Main.
 */
object DashboardMetricsFormatter {
    const val LOW_STOCK_THRESHOLD = 10
    const val QUICK_RESTOCK_QUANTITY = 20

    enum class StockHealth {
        OUT_OF_STOCK,
        LOW_STOCK,
        HEALTHY
    }

    fun classifyStock(quantity: Int): StockHealth {
        return when {
            quantity <= 0 -> StockHealth.OUT_OF_STOCK
            quantity < LOW_STOCK_THRESHOLD -> StockHealth.LOW_STOCK
            else -> StockHealth.HEALTHY
        }
    }

    fun formatCompactRevenue(revenueVnd: Long): String {
        return when {
            revenueVnd >= 1_000_000L -> {
                val millions = revenueVnd / 1_000_000.0
                String.format(Locale.US, "%.1f tr", millions)
            }
            revenueVnd >= 1_000L -> "${revenueVnd / 1_000L}k"
            else -> "$revenueVnd d"
        }
    }

    fun calculateGrowthPercent(currentRevenue: Long, previousRevenue: Long): Double {
        if (previousRevenue <= 0L) return if (currentRevenue > 0L) 100.0 else 0.0
        return ((currentRevenue - previousRevenue).toDouble() / previousRevenue.toDouble()) * 100.0
    }

    fun calculateRestockTarget(currentQuantity: Int): Int {
        return currentQuantity.coerceAtLeast(0) + QUICK_RESTOCK_QUANTITY
    }
}