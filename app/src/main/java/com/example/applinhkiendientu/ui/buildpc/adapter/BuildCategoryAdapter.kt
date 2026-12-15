@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.ui.buildpc.adapter

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.google.android.material.color.MaterialColors
import com.google.android.material.R as MR
import com.example.applinhkiendientu.R
import com.example.applinhkiendientu.data.model.BuildCategory
import com.example.applinhkiendientu.databinding.ItemBuildCategoryBinding
import com.example.applinhkiendientu.util.Formatters

/**
 * Adapter danh sách danh mục linh kiện (CPU, Mainboard, RAM...).
 *
 * @param onChooseClick bấm "Chọn"/"Đổi" -> mở danh sách sản phẩm đã lọc tương thích.
 * @param onRemoveClick bấm "X" -> bỏ linh kiện khỏi cấu hình.
 */
class BuildCategoryAdapter(
    private val onChooseClick: (BuildCategory) -> Unit,
    private val onRemoveClick: (BuildCategory) -> Unit,
    private val onProductDetailClick: ((BuildCategory) -> Unit)? = null
) : ListAdapter<BuildCategory, BuildCategoryAdapter.ViewHolder>(DIFF) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemBuildCategoryBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ViewHolder(
        private val binding: ItemBuildCategoryBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        init {
            binding.btnChoose.setOnClickListener {
                bindingAdapterPosition.takeIf { it != RecyclerView.NO_POSITION }
                    ?.let { onChooseClick(getItem(it)) }
            }
            binding.btnRemove.setOnClickListener {
                bindingAdapterPosition.takeIf { it != RecyclerView.NO_POSITION }
                    ?.let { onRemoveClick(getItem(it)) }
            }
            binding.cardCategory.setOnClickListener {
                val pos = bindingAdapterPosition
                if (pos != RecyclerView.NO_POSITION) {
                    val item = getItem(pos)
                    if (item.selectedProduct != null && onProductDetailClick != null) {
                        onProductDetailClick.invoke(item)
                    } else {
                        onChooseClick(item)
                    }
                }
            }
        }

        fun bind(item: BuildCategory) = with(binding) {
            val context = root.context
            val product = item.selectedProduct

            if (item.nameRes != 0) {
                tvCategoryName.setText(item.nameRes)
            } else {
                tvCategoryName.text = item.name
            }
            tvRequiredBadge.visibility = if (item.isRequired) View.VISIBLE else View.GONE

            if (product == null) {
                // ----- Chưa chọn -----
                tvProductName.setText(R.string.build_pc_not_selected)
                tvProductName.setTextColor(
                    MaterialColors.getColor(tvProductName, MR.attr.colorOnSurfaceVariant)
                )
                tvProductSpec.visibility = View.GONE
                tvProductPrice.text = null
                btnRemove.visibility = View.GONE
                btnChoose.setText(R.string.build_pc_choose)
                btnChoose.setIconResource(R.drawable.ic_add)

                cardCategory.strokeColor = MaterialColors.getColor(cardCategory, MR.attr.colorOutlineVariant)
                cardCategory.strokeWidth = context.resources.getDimensionPixelSize(R.dimen.stroke_thin)

                Glide.with(ivCategoryIcon).clear(ivCategoryIcon)
                showCategoryIcon(ivCategoryIcon, item.icon)
            } else {
                // ----- Đã chọn -----
                tvProductName.text = product.name
                tvProductName.setTextColor(
                    MaterialColors.getColor(tvProductName, MR.attr.colorOnSurface)
                )
                tvProductSpec.text = Formatters.specLine(context, product)
                tvProductSpec.visibility =
                    if (tvProductSpec.text.isNullOrBlank()) View.GONE else View.VISIBLE
                tvProductPrice.text = Formatters.vnd(context, product.price)
                btnRemove.visibility = View.VISIBLE
                btnChoose.setText(R.string.build_pc_change)
                btnChoose.icon = null

                // Viền xanh nổi bật cho danh mục đã chọn
                cardCategory.strokeColor = ContextCompat.getColor(context, R.color.brand_primary)
                cardCategory.strokeWidth = context.resources.getDimensionPixelSize(R.dimen.stroke_thick)

                // Hiện ảnh sản phẩm (bỏ tint + padding), lỗi/không có mạng thì quay về icon danh mục
                ivCategoryIcon.imageTintList = null
                ivCategoryIcon.setPadding(0, 0, 0, 0)
                ivCategoryIcon.scaleType = ImageView.ScaleType.CENTER_CROP
                Glide.with(ivCategoryIcon)
                    .load(product.image)
                    .placeholder(item.icon)
                    .error(item.icon)
                    .into(ivCategoryIcon)
            }
        }

        private fun showCategoryIcon(imageView: ImageView, iconRes: Int) {
            val context = imageView.context
            val padding = context.resources.getDimensionPixelSize(R.dimen.category_icon_padding)
            imageView.setPadding(padding, padding, padding, padding)
            imageView.scaleType = ImageView.ScaleType.CENTER_INSIDE
            imageView.imageTintList = ColorStateList.valueOf(
                ContextCompat.getColor(context, R.color.brand_primary)
            )
            imageView.setImageResource(iconRes)
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<BuildCategory>() {
            override fun areItemsTheSame(old: BuildCategory, new: BuildCategory) = old.id == new.id
            override fun areContentsTheSame(old: BuildCategory, new: BuildCategory) = old == new
        }
    }
}
