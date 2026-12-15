@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.ui.home

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.applinhkiendientu.R
import com.example.applinhkiendientu.data.model.AssemblyOption
import com.example.applinhkiendientu.data.model.Order
import com.example.applinhkiendientu.data.model.OrderStatus
import com.example.applinhkiendientu.databinding.ItemOrderCardBinding
import com.example.applinhkiendientu.util.CheckoutFlowHelper
import com.example.applinhkiendientu.util.Formatters
import com.example.applinhkiendientu.util.LucianUiEffects

/**
 * Adapter hiển thị danh sách Đơn hàng kèm Thanh tiến trình 4 bước (Order Stepper Timeline).
 */
class OrderAdapter(
    private val isMainAdminProvider: () -> Boolean,
    private val onCancelClick: (Order) -> Unit,
    private val onReturnClick: (Order) -> Unit,
    private val onAdvanceClick: (Order) -> Unit
) : ListAdapter<Order, OrderAdapter.ViewHolder>(DIFF) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemOrderCardBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ViewHolder(
        private val binding: ItemOrderCardBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        init {
            LucianUiEffects.attachSpringPress(binding.cardOrder)
            binding.cardOrder.setOnClickListener {
                bindingAdapterPosition.takeIf { it != RecyclerView.NO_POSITION }
                    ?.let { pos ->
                        CheckoutFlowHelper.showOrderFullInvoiceDialog(binding.root.context, getItem(pos))
                    }
            }
            binding.btnOrderCancel.setOnClickListener {
                bindingAdapterPosition.takeIf { it != RecyclerView.NO_POSITION }
                    ?.let { onCancelClick(getItem(it)) }
            }
            binding.btnOrderReturn.setOnClickListener {
                bindingAdapterPosition.takeIf { it != RecyclerView.NO_POSITION }
                    ?.let { onReturnClick(getItem(it)) }
            }
            binding.btnOrderAdvance.setOnClickListener {
                bindingAdapterPosition.takeIf { it != RecyclerView.NO_POSITION }
                    ?.let { onAdvanceClick(getItem(it)) }
            }
        }

        fun bind(order: Order) = with(binding) {
            val context = root.context
            tvOrderId.text = order.id
            tvOrderStatus.text = order.status.label
            tvOrderDateCustomer.text = "${order.createdAt} · ${order.customerName} (${order.customerPhone})"

            val schedSuffix = if (order.scheduledDate.isNotBlank()) " · 📅 Hẹn: ${order.scheduledDate}" else ""
            tvOrderAddress.text = "Giao tới: ${order.address}$schedSuffix"

            tvOrderTimeline.text = when (order.status) {
                OrderStatus.PENDING -> "● Đặt đơn ━━ ● Chờ duyệt ━━ ○ Đang giao ━━ ○ Hoàn thành"
                OrderStatus.SHIPPING -> "✓ Đặt đơn ━━ ✓ Đã duyệt ━━ ● Đang giao ━━ ○ Hoàn thành"
                OrderStatus.COMPLETED -> "✓ Đặt đơn ━━ ✓ Đã duyệt ━━ ✓ Đã giao ━━ ★ Hoàn thành"
                OrderStatus.RETURN_REQUESTED -> "✓ Đã giao ━━ ⚠ Khách yêu cầu trả hàng ━━ ○ Chờ duyệt hoàn tiền"
                OrderStatus.RETURNED -> "✓ Đã giao ━━ ✓ Duyệt trả hàng ━━ ★ Đã hoàn tiền & hoàn kho"
                OrderStatus.CANCELLED -> "✕ Đơn hàng đã hủy · Đã hoàn trả tồn kho"
            }

            val itemsText = order.items.joinToString("\n") {
                "• ${it.product.name} × ${it.quantity} (${Formatters.vnd(context, it.lineTotal)})"
            }
            val assemblyLine = if (order.assemblyOption == AssemblyOption.SHOP_ASSEMBLED) {
                "🔧 ${order.assemblyOption.label} (+${Formatters.vnd(context, order.assemblyFee)})"
            } else {
                "📦 ${order.assemblyOption.label} (Kèm Link Video HD lắp)"
            }
            val baseText = "$itemsText\n$assemblyLine"
            tvOrderItems.text = if (order.returnReason.isNotBlank()) {
                "$baseText\n⚠️ Lý do trả hàng: \"${order.returnReason}\""
            } else {
                baseText
            }

            val paidBadge = if (order.isPaidOnline) " · ✓ Đã TT QR" else ""
            tvOrderPaymentMethod.text = "TT: ${order.paymentMethod}$paidBadge"
            tvOrderTotal.text = Formatters.vnd(context, order.totalAmount)

            val statusColor = when (order.status) {
                OrderStatus.PENDING -> R.color.warning
                OrderStatus.SHIPPING -> R.color.brand_primary
                OrderStatus.COMPLETED -> R.color.success
                OrderStatus.RETURN_REQUESTED -> R.color.required_badge_text
                OrderStatus.RETURNED -> R.color.brand_secondary
                OrderStatus.CANCELLED -> R.color.required_badge_text
            }
            tvOrderStatus.setTextColor(ContextCompat.getColor(context, statusColor))

            btnOrderCancel.visibility =
                if (order.status == OrderStatus.PENDING) View.VISIBLE else View.GONE

            val canRequestReturn = !isMainAdminProvider() &&
                (order.status == OrderStatus.COMPLETED || order.status == OrderStatus.SHIPPING)
            btnOrderReturn.visibility = if (canRequestReturn) View.VISIBLE else View.GONE

            val canAdvance = isMainAdminProvider() && (
                order.status == OrderStatus.PENDING ||
                    order.status == OrderStatus.SHIPPING ||
                    order.status == OrderStatus.RETURN_REQUESTED
                )
            btnOrderAdvance.visibility = if (canAdvance) View.VISIBLE else View.GONE
            if (order.status == OrderStatus.RETURN_REQUESTED) {
                btnOrderAdvance.text = "Duyệt trả hàng"
            } else {
                btnOrderAdvance.setText(R.string.order_btn_advance)
            }
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<Order>() {
            override fun areItemsTheSame(old: Order, new: Order) = old.id == new.id
            override fun areContentsTheSame(old: Order, new: Order) = old == new
        }
    }
}
