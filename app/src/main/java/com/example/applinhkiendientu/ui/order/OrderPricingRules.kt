package com.example.applinhkiendientu.ui.order

/**
 * Quy tac tinh chi phi don hang: 2 hinh thuc lap rap (Nguyen Box / Shop lap),
 * phi giao hang tieu chuan, ma giam gia Voucher va thong tin lien he Zalo Shop.
 */
object OrderPricingRules {
    const val SHOP_ASSEMBLY_FEE_VND = 250_000L
    const val ORIGINAL_BOX_FEE_VND = 0L
    const val STANDARD_SHIPPING_FEE_VND = 30_000L
    const val ZALO_SHOP_HOTLINE = "0796777437"
    const val ZALO_SHOP_URL = "https://zalo.me/0796777437"

    fun calculateVoucherDiscount(subtotalVnd: Long, voucherCode: String?): Long {
        val code = voucherCode?.trim()?.uppercase().orEmpty()
        return when (code) {
            "FREESHIP" -> STANDARD_SHIPPING_FEE_VND
            "PCPARTS500" -> if (subtotalVnd >= 5_000_000L) 500_000L else 0L
            "BUILDPC1M" -> if (subtotalVnd >= 20_000_000L) 1_000_000L else 0L
            else -> 0L
        }
    }

    fun calculateAssemblyFee(isShopAssembled: Boolean): Long {
        return if (isShopAssembled) SHOP_ASSEMBLY_FEE_VND else ORIGINAL_BOX_FEE_VND
    }

    fun calculateFinalTotal(
        subtotalVnd: Long,
        isShopAssembled: Boolean,
        voucherCode: String? = null
    ): Long {
        val assemblyFee = calculateAssemblyFee(isShopAssembled)
        val discount = calculateVoucherDiscount(subtotalVnd, voucherCode)
        val total = subtotalVnd + assemblyFee + STANDARD_SHIPPING_FEE_VND - discount
        return total.coerceAtLeast(0L)
    }

    fun isOrderCancellable(statusName: String): Boolean {
        return statusName.trim().equals("PENDING", ignoreCase = true)
    }
}