@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.ui.detail

import android.graphics.Bitmap
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.ImageView
import androidx.annotation.DrawableRes
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.example.applinhkiendientu.R

/**
 * Adapter trượt ngang nhiều ảnh thật (2 - 4 góc chụp) bằng `ViewPager2`
 * cho màn hình Chi tiết Sản phẩm & Truy xuất.
 * Hỗ trợ cả danh sách URL ảnh thật từ mạng lẫn ảnh Bitmap vừa chụp từ Camera AI.
 */
class ProductImagePagerAdapter(
    @param:DrawableRes private val fallbackDrawableRes: Int = R.drawable.ic_cpu,
    private val onPhotoClick: ((position: Int) -> Unit)? = null
) : RecyclerView.Adapter<ProductImagePagerAdapter.PhotoViewHolder>() {

    sealed interface SlideItem {
        data class RemoteUrl(val url: String) : SlideItem
        data class CapturedBitmap(val bitmap: Bitmap) : SlideItem
    }

    private val items = mutableListOf<SlideItem>()

    fun submitUrls(urls: List<String>, leadingBitmap: Bitmap? = null) {
        items.clear()
        if (leadingBitmap != null && !leadingBitmap.isRecycled) {
            items += SlideItem.CapturedBitmap(leadingBitmap)
        }
        urls.filter { it.isNotBlank() }.forEach { u ->
            items += SlideItem.RemoteUrl(u)
        }
        if (items.isEmpty()) {
            items += SlideItem.RemoteUrl("")
        }
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PhotoViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_product_pager_image, parent, false)
        return PhotoViewHolder(view.findViewById(R.id.ivPagerPhoto))
    }

    override fun onBindViewHolder(holder: PhotoViewHolder, position: Int) {
        val slide = items[position]
        when (slide) {
            is SlideItem.CapturedBitmap -> {
                Glide.with(holder.imageView).clear(holder.imageView)
                holder.imageView.scaleType = ImageView.ScaleType.FIT_CENTER
                holder.imageView.setImageBitmap(slide.bitmap)
            }
            is SlideItem.RemoteUrl -> {
                holder.imageView.scaleType = ImageView.ScaleType.FIT_CENTER
                Glide.with(holder.imageView)
                    .load(slide.url)
                    .placeholder(fallbackDrawableRes)
                    .error(fallbackDrawableRes)
                    .into(holder.imageView)
            }
        }
        holder.itemView.setOnClickListener {
            onPhotoClick?.invoke(position)
        }
    }

    class PhotoViewHolder(val imageView: ImageView) : RecyclerView.ViewHolder(imageView.rootView)
}
