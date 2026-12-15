@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.ui.buildpc.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.example.applinhkiendientu.data.model.Product
import com.example.applinhkiendientu.databinding.ItemProductSuggestBinding
import com.example.applinhkiendientu.util.CategoryUi
import com.example.applinhkiendientu.util.Formatters

/**
 * Adapter danh sách ngang "Linh kiện đề xuất".
 * Bấm vào thẻ hoặc nút "+" sẽ thêm ngay linh kiện vào cấu hình.
 */
class SuggestProductAdapter(
    private val onProductClick: (Product) -> Unit
) : ListAdapter<Product, SuggestProductAdapter.ViewHolder>(DIFF) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemProductSuggestBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ViewHolder(
        private val binding: ItemProductSuggestBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        init {
            val click: (android.view.View) -> Unit = {
                bindingAdapterPosition.takeIf { it != RecyclerView.NO_POSITION }
                    ?.let { onProductClick(getItem(it)) }
            }
            binding.cardSuggest.setOnClickListener(click)
            binding.btnAdd.setOnClickListener(click)
        }

        fun bind(product: Product) = with(binding) {
            val context = root.context
            val icon = CategoryUi.iconRes(product.categoryId)

            tvCategory.setText(CategoryUi.nameRes(product.categoryId))
            tvName.text = product.name
            tvSpec.text = Formatters.specLine(context, product)
            tvPrice.text = Formatters.vnd(context, product.price)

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
