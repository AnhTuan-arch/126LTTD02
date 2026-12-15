@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.ui.buildpc.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.example.applinhkiendientu.R
import com.example.applinhkiendientu.data.model.Product
import com.example.applinhkiendientu.databinding.ItemProductSelectBinding
import com.example.applinhkiendientu.util.CategoryUi
import com.example.applinhkiendientu.util.Formatters
import com.google.android.material.color.MaterialColors
import com.google.android.material.R as MR

/**
 * Adapter danh sách sản phẩm trong bottom sheet "Chọn linh kiện".
 * Danh sách truyền vào đã được ViewModel lọc tương thích (Rule 2).
 *
 * @param selectedProductId sản phẩm đang được chọn ở danh mục này (đánh dấu ✓).
 */
class ProductPickerAdapter(
    private val selectedProductId: String?,
    private val onProductClick: (Product) -> Unit
) : ListAdapter<Product, ProductPickerAdapter.ViewHolder>(DIFF) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemProductSelectBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ViewHolder(
        private val binding: ItemProductSelectBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        init {
            binding.cardProduct.setOnClickListener {
                bindingAdapterPosition.takeIf { it != RecyclerView.NO_POSITION }
                    ?.let { onProductClick(getItem(it)) }
            }
        }

        fun bind(product: Product) = with(binding) {
            val context = root.context
            val isSelected = product.id == selectedProductId
            val icon = CategoryUi.iconRes(product.categoryId)

            tvName.text = product.name
            tvSpec.text = Formatters.specLine(context, product)
            tvPrice.text = Formatters.vnd(context, product.price)
            ivSelected.visibility = if (isSelected) View.VISIBLE else View.GONE

            if (product.inStock) {
                tvStock.text = context.getString(R.string.stock_in, product.stock)
                tvStock.setTextColor(ContextCompat.getColor(context, R.color.success))
                root.alpha = 1f
            } else {
                // Hết hàng: vẫn hiển thị để khách biết, nhưng làm mờ (ViewModel sẽ chặn khi chọn)
                tvStock.setText(R.string.stock_out)
                tvStock.setTextColor(ContextCompat.getColor(context, R.color.required_badge_text))
                root.alpha = 0.5f
            }

            cardProduct.strokeColor = if (isSelected) {
                ContextCompat.getColor(context, R.color.brand_primary)
            } else {
                MaterialColors.getColor(cardProduct, MR.attr.colorOutlineVariant)
            }

            Glide.with(ivProduct)
                .load(product.image)
                .placeholder(icon)
                .error(icon)
                .centerCrop()
                .into(ivProduct)
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<Product>() {
            override fun areItemsTheSame(old: Product, new: Product) = old.id == new.id
            override fun areContentsTheSame(old: Product, new: Product) = old == new
        }
    }
}
