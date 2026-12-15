@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.ui.home

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.applinhkiendientu.data.model.WarrantyRecord
import com.example.applinhkiendientu.databinding.ItemWarrantyCardBinding

/**
 * Adapter hiển thị danh sách kết quả Tra cứu Bảo hành Điện tử.
 */
class WarrantyAdapter : ListAdapter<WarrantyRecord, WarrantyAdapter.ViewHolder>(DIFF) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemWarrantyCardBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class ViewHolder(
        private val binding: ItemWarrantyCardBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(record: WarrantyRecord) = with(binding) {
            tvWarrantyProduct.text = record.productName
            tvWarrantySerial.text = "Serial: ${record.serialNumber}"
            tvWarrantyMeta.text = "Đơn hàng: ${record.orderId} · SĐT: ${record.customerPhone}"
            tvWarrantyDates.text = "Ngày mua: ${record.purchaseDate} · Hạn bảo hành: ${record.expiryDate}"
            tvWarrantyBadge.text = if (record.isActive) "Còn bảo hành ✓" else "Hết hạn"
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<WarrantyRecord>() {
            override fun areItemsTheSame(old: WarrantyRecord, new: WarrantyRecord) =
                old.serialNumber == new.serialNumber
            override fun areContentsTheSame(old: WarrantyRecord, new: WarrantyRecord) = old == new
        }
    }
}
