@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.ui.home

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.applinhkiendientu.R
import com.example.applinhkiendientu.data.model.CategoryIds
import com.example.applinhkiendientu.util.LucianUiEffects

/**
 * Adapter hiển thị Danh mục linh kiện cuộn ngang (Categories Horizontal RecyclerView)
 * với thẻ trắng bo tròn 16dp, ô icon pastel bên trái & tên danh mục bên phải theo ảnh thiết kế mẫu.
 */
class HomeCategoryAdapter(
    private val onCategorySelected: (categoryId: String?, isFavoritesOnly: Boolean) -> Unit
) : RecyclerView.Adapter<HomeCategoryAdapter.CatViewHolder>() {

    data class CategoryPillItem(
        val key: String,
        val categoryId: String?,
        val isFavoritesOnly: Boolean,
        val title: String,
        val iconRes: Int,
        val boxBgHex: String,
        val iconTintHex: String
    )

    private val items = listOf(
        CategoryPillItem("ALL", null, false, "Tất cả", R.drawable.ic_home, "#DCF5F2", "#008999"),
        CategoryPillItem("FAV", null, true, "Yêu thích", R.drawable.ic_heart_filled, "#FFE4E6", "#E11D48"),
        CategoryPillItem("CPU", CategoryIds.CPU, false, "CPU", R.drawable.ic_cpu, "#E0F2FE", "#0284C7"),
        CategoryPillItem("VGA", CategoryIds.VGA, false, "VGA", R.drawable.ic_vga, "#EDE9FE", "#7C3AED"),
        CategoryPillItem("MAIN", CategoryIds.MAIN, false, "Mainboard", R.drawable.ic_mainboard, "#DCF5F2", "#0F766E"),
        CategoryPillItem("RAM", CategoryIds.RAM, false, "RAM", R.drawable.ic_ram, "#FDE6D2", "#D97706"),
        CategoryPillItem("SSD", CategoryIds.SSD, false, "SSD", R.drawable.ic_ssd, "#E0E7FF", "#4F46E5"),
        CategoryPillItem("PSU", CategoryIds.PSU, false, "Nguồn PSU", R.drawable.ic_psu, "#FEF3C7", "#B45309"),
        CategoryPillItem("CASE", CategoryIds.CASE, false, "Vỏ Case", R.drawable.ic_case, "#F3E8FF", "#9333EA"),
        CategoryPillItem("COOLER", CategoryIds.COOLER, false, "Tản nhiệt", R.drawable.ic_cooler, "#CCFBF1", "#0D9488")
    )

    private var selectedKey: String = "ALL"

    fun selectCategory(categoryId: String?, isFavoritesOnly: Boolean = false) {
        val newKey = when {
            isFavoritesOnly -> "FAV"
            categoryId == null -> "ALL"
            else -> categoryId
        }
        if (selectedKey != newKey) {
            selectedKey = newKey
            notifyDataSetChanged()
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CatViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_home_category_pill, parent, false)
        return CatViewHolder(view)
    }

    override fun onBindViewHolder(holder: CatViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class CatViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val rootPill: LinearLayout = itemView.findViewById(R.id.cardCategoryPill)
        private val boxIcon: FrameLayout = itemView.findViewById(R.id.boxCatIcon)
        private val ivIcon: ImageView = itemView.findViewById(R.id.ivCatIcon)
        private val tvTitle: TextView = itemView.findViewById(R.id.tvCatTitle)

        init {
            LucianUiEffects.attachSpringPress(rootPill)
        }

        fun bind(item: CategoryPillItem) {
            val d = itemView.resources.displayMetrics.density
            val isSelected = item.key == selectedKey

            tvTitle.text = item.title
            tvTitle.setTextColor(
                androidx.core.content.ContextCompat.getColor(
                    itemView.context,
                    if (isSelected) R.color.brand_primary else R.color.text_primary
                )
            )

            rootPill.setBackgroundResource(
                if (isSelected) R.drawable.bg_category_pill_selected
                else R.drawable.bg_category_pill_unselected
            )

            val tintColor = Color.parseColor(item.iconTintHex)
            boxIcon.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 11 * d
                setColor(Color.argb(38, Color.red(tintColor), Color.green(tintColor), Color.blue(tintColor)))
            }
            ivIcon.setImageResource(item.iconRes)
            ivIcon.setColorFilter(tintColor)

            rootPill.setOnClickListener {
                selectedKey = item.key
                notifyDataSetChanged()
                onCategorySelected(item.categoryId, item.isFavoritesOnly)
            }
        }
    }
}
