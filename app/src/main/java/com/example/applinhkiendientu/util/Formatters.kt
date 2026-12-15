@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.util

import android.content.Context
import com.example.applinhkiendientu.R
import com.example.applinhkiendientu.data.model.CategoryIds
import com.example.applinhkiendientu.data.model.Product
import java.text.NumberFormat
import java.util.Locale

/** Các hàm định dạng hiển thị dùng chung. */
object Formatters {

    private val vndFormat: NumberFormat = NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN"))

    /** 12990000 -> "12.990.000 đ" */
    fun vnd(context: Context, amount: Long): String =
        context.getString(R.string.currency_format, vndFormat.format(amount))

    /**
     * Dòng thông số tương thích ngắn gọn của sản phẩm, vd:
     * - CPU   : "Socket LGA1700 · TDP 65W"
     * - MAIN  : "Socket AM5 · DDR5"
     * - PSU   : "Công suất 750W"
     */
    fun specLine(context: Context, product: Product): String {
        val parts = mutableListOf<String>()
        when (product.categoryId) {
            CategoryIds.CPU -> {
                product.socket?.let { parts += context.getString(R.string.spec_socket, it) }
                if (product.tdp > 0) parts += context.getString(R.string.spec_tdp, product.tdp)
            }
            CategoryIds.MAIN -> {
                product.socket?.let { parts += context.getString(R.string.spec_socket, it) }
                product.ramType?.let { parts += context.getString(R.string.spec_ram_type, it) }
            }
            CategoryIds.RAM -> {
                product.ramType?.let { parts += context.getString(R.string.spec_ram_type, it) }
            }
            CategoryIds.VGA -> {
                if (product.tdp > 0) parts += context.getString(R.string.spec_tdp, product.tdp)
            }
            CategoryIds.PSU -> {
                parts += context.getString(R.string.spec_wattage, product.wattage)
            }
            CategoryIds.COOLER -> {
                if (product.supportedSockets.isNotEmpty()) {
                    parts += context.getString(
                        R.string.spec_cooler_sockets,
                        product.supportedSockets.joinToString(", ")
                    )
                }
            }
        }
        if (product.description.isNotBlank()) parts += product.description
        return parts.joinToString(context.getString(R.string.spec_separator))
    }
}
