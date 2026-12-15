@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.util

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.example.applinhkiendientu.R
import com.example.applinhkiendientu.data.model.CategoryIds

/** Ánh xạ mã danh mục -> tên/icon hiển thị. */
object CategoryUi {

    @StringRes
    fun nameRes(categoryId: String): Int = when (categoryId) {
        CategoryIds.CPU -> R.string.category_cpu
        CategoryIds.MAIN -> R.string.category_main
        CategoryIds.RAM -> R.string.category_ram
        CategoryIds.VGA -> R.string.category_vga
        CategoryIds.SSD -> R.string.category_ssd
        CategoryIds.PSU -> R.string.category_psu
        CategoryIds.CASE -> R.string.category_case
        CategoryIds.COOLER -> R.string.category_cooler
        else -> R.string.build_pc_section_components
    }

    @DrawableRes
    fun iconRes(categoryId: String): Int = when (categoryId) {
        CategoryIds.CPU -> R.drawable.ic_cpu
        CategoryIds.MAIN -> R.drawable.ic_mainboard
        CategoryIds.RAM -> R.drawable.ic_ram
        CategoryIds.VGA -> R.drawable.ic_vga
        CategoryIds.SSD -> R.drawable.ic_ssd
        CategoryIds.PSU -> R.drawable.ic_psu
        CategoryIds.CASE -> R.drawable.ic_case
        CategoryIds.COOLER -> R.drawable.ic_cooler
        else -> R.drawable.ic_cpu
    }
}
