@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.ui.home

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Paint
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
import com.example.applinhkiendientu.data.repository.CartRepository
import com.example.applinhkiendientu.databinding.ItemHomeProductBinding
import com.example.applinhkiendientu.util.CategoryUi
import com.example.applinhkiendientu.util.Formatters
import com.example.applinhkiendientu.util.LucianUiEffects

/**
 * Adapter hiển thị thẻ sản phẩm Lưới 2 Cột theo phong cách Light Pastel Modern UI:
 * - Ảnh bo góc kèm nhãn % giảm giá / trạng thái nền tối trong suốt chữ trắng ở góc trên trái.
 * - Nút thả tim Yêu thích tròn nền trắng mờ ở góc trên phải.
 * - Nút giỏ hàng hình tròn màu đen than #111827 có icon trắng đặt gọn ở góc dưới phải.
 */
class HomeProductAdapter(
    private val onProductClick: (Product) -> Unit,
    private val onAddCartClick: (Product) -> Unit,
    private val onWishlistToggle: ((Product, Boolean) -> Unit)? = null
) : ListAdapter<Product, HomeProductAdapter.ViewHolder>(DIFF) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemHomeProductBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ViewHolder(
        private val binding: ItemHomeProductBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        init {
            LucianUiEffects.attachSpringPress(binding.cardHomeProduct)
            binding.tvOriginalPrice.paintFlags =
                binding.tvOriginalPrice.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG

            binding.cardHomeProduct.setOnClickListener {
                bindingAdapterPosition.takeIf { it != RecyclerView.NO_POSITION }
                    ?.let { onProductClick(getItem(it)) }
            }
            binding.btnAddCart.setOnClickListener {
                bindingAdapterPosition.takeIf { it != RecyclerView.NO_POSITION }
                    ?.let { pos ->
                        val prod = getItem(pos)
                        if (CartRepository.isLoggedIn && prod.inStock) {
                            LucianUiEffects.morphAddCartButton(binding.btnAddCart)
                        }
                        onAddCartClick(prod)
                    }
            }
            binding.btnWishlist.setOnClickListener {
                bindingAdapterPosition.takeIf { it != RecyclerView.NO_POSITION }
                    ?.let { pos ->
                        val prod = getItem(pos)
                        val isNowFav = CartRepository.toggleFavorite(binding.root.context, prod.id)
                        renderWishlistIcon(isNowFav)
                        if (isNowFav) {
                            LucianUiEffects.burstHeart(binding.btnWishlist)
                        }
                        onWishlistToggle?.invoke(prod, isNowFav)
                    }
            }
        }

        private fun renderWishlistIcon(isFav: Boolean) {
            binding.btnWishlist.setImageResource(
                if (isFav) R.drawable.ic_heart_filled else R.drawable.ic_heart_outline
            )
        }

        fun bind(product: Product) = with(binding) {
            val context = root.context
            val icon = CategoryUi.iconRes(product.categoryId)

            val brandPrefix = if (product.brand.isNotBlank()) "${product.brand.uppercase()} · " else ""
            tvCategoryBadge.text = "$brandPrefix${product.categoryId}"
            tvName.text = product.name
            tvSpec.text = Formatters.specLine(context, product)
            tvPrice.text = Formatters.vnd(context, product.price)

            if (product.discountPercent > 0) {
                tvDiscountPercent.visibility = View.VISIBLE
                tvOriginalPrice.visibility = View.VISIBLE
                tvDiscountPercent.text = "-${product.discountPercent}%"
                tvOriginalPrice.text = Formatters.vnd(context, product.originalPrice)
            } else if (!product.inStock) {
                tvDiscountPercent.visibility = View.VISIBLE
                tvDiscountPercent.text = "Hết hàng"
                tvOriginalPrice.visibility = View.GONE
            } else {
                tvDiscountPercent.visibility = View.VISIBLE
                tvDiscountPercent.text = product.categoryId
                tvOriginalPrice.visibility = View.GONE
            }

            renderWishlistIcon(CartRepository.isFavorite(product.id))

            val ctaBg = ContextCompat.getColor(context, R.color.cta_bg)
            val ctaText = ContextCompat.getColor(context, R.color.cta_text)
            val disabledBg = ContextCompat.getColor(context, R.color.outline_strong)

            when {
                !product.inStock -> {
                    tvStockBadge.setText(R.string.stock_out)
                    tvStockBadge.setTextColor(ContextCompat.getColor(context, R.color.required_badge_text))
                    btnAddCart.isEnabled = false
                    btnAddCart.text = ""
                    btnAddCart.setIconResource(R.drawable.ic_close)
                    btnAddCart.backgroundTintList = ColorStateList.valueOf(disabledBg)
                    btnAddCart.iconTint = ColorStateList.valueOf(Color.WHITE)
                    root.alpha = 0.68f
                }
                product.stock < 10 -> {
                    tvStockBadge.text = "Còn ${product.stock}"
                    tvStockBadge.setTextColor(ContextCompat.getColor(context, R.color.warning))
                    btnAddCart.isEnabled = true
                    btnAddCart.text = ""
                    btnAddCart.setIconResource(R.drawable.ic_cart)
                    btnAddCart.backgroundTintList = ColorStateList.valueOf(ctaBg)
                    btnAddCart.iconTint = ColorStateList.valueOf(ctaText)
                    root.alpha = 1f
                }
                else -> {
                    tvStockBadge.text = "Còn ${product.stock}"
                    tvStockBadge.setTextColor(ContextCompat.getColor(context, R.color.success))
                    btnAddCart.isEnabled = true
                    btnAddCart.text = ""
                    btnAddCart.setIconResource(R.drawable.ic_cart)
                    btnAddCart.backgroundTintList = ColorStateList.valueOf(ctaBg)
                    btnAddCart.iconTint = ColorStateList.valueOf(ctaText)
                    root.alpha = 1f
                }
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
