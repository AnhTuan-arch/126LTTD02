@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.ui.home

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.example.applinhkiendientu.data.model.CartItem
import com.example.applinhkiendientu.databinding.ItemCartProductBinding
import com.example.applinhkiendientu.util.CategoryUi
import com.example.applinhkiendientu.util.Formatters

/**
 * Adapter hiển thị danh sách sản phẩm trong Giỏ hàng (hỗ trợ Checkbox chọn mua từng món lẻ).
 */
class CartAdapter(
    private val onToggleSelectClick: (CartItem) -> Unit = {},
    private val onPlusClick: (CartItem) -> Unit,
    private val onMinusClick: (CartItem) -> Unit,
    private val onRemoveClick: (CartItem) -> Unit
) : ListAdapter<CartItem, CartAdapter.ViewHolder>(DIFF) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemCartProductBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ViewHolder(
        private val binding: ItemCartProductBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        init {
            binding.cbCartSelect.setOnClickListener {
                bindingAdapterPosition.takeIf { it != RecyclerView.NO_POSITION }
                    ?.let { onToggleSelectClick(getItem(it)) }
            }
            binding.btnQtyPlus.setOnClickListener {
                bindingAdapterPosition.takeIf { it != RecyclerView.NO_POSITION }
                    ?.let { onPlusClick(getItem(it)) }
            }
            binding.btnQtyMinus.setOnClickListener {
                bindingAdapterPosition.takeIf { it != RecyclerView.NO_POSITION }
                    ?.let { onMinusClick(getItem(it)) }
            }
            binding.btnCartRemove.setOnClickListener {
                bindingAdapterPosition.takeIf { it != RecyclerView.NO_POSITION }
                    ?.let { onRemoveClick(getItem(it)) }
            }
        }

        fun bind(item: CartItem) = with(binding) {
            val context = root.context
            val product = item.product
            val icon = CategoryUi.iconRes(product.categoryId)

            cbCartSelect.isChecked = item.isSelected
            root.alpha = if (item.isSelected) 1f else 0.58f
            tvCartName.text = product.name
            tvCartSpec.text = Formatters.specLine(context, product)
            tvCartQuantity.text = item.quantity.toString()
            tvCartLinePrice.text = Formatters.vnd(context, item.lineTotal)

            Glide.with(ivCartProduct)
                .load(product.image)
                .placeholder(icon)
                .error(icon)
                .centerCrop()
                .into(ivCartProduct)
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<CartItem>() {
            override fun areItemsTheSame(old: CartItem, new: CartItem) = old.product.id == new.product.id
            override fun areContentsTheSame(old: CartItem, new: CartItem) = old == new
        }
    }
}
