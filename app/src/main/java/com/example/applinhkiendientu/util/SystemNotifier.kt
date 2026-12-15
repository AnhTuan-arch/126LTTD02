@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.util

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.applinhkiendientu.R

/**
 * Hệ thống Thông báo Đẩy Cục bộ (Android System Notification - Mục 9 Báo cáo):
 * - Gửi thông báo lên thanh trạng thái điện thoại khi đặt đơn hàng thành công / đổi trạng thái.
 * - Gửi cảnh báo hàng sắp hết trong kho (stock < 5) cho Nhân viên / Quản trị viên.
 */
object SystemNotifier {

    private const val CHANNEL_ID = "pc_parts_alerts_channel"
    private var channelCreated = false

    fun notify(context: Context?, title: String, body: String) {
        val ctx = context?.applicationContext ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    ctx,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return
            }

            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (!channelCreated && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Thông báo Đơn hàng & Kho PC Parts",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Cập nhật tiến độ đơn hàng và cảnh báo tồn kho thấp"
                }
                nm.createNotificationChannel(channel)
                channelCreated = true
            }

            val notification = NotificationCompat.Builder(ctx, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_cpu)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .build()

            nm.notify((System.currentTimeMillis() % 100000).toInt(), notification)
        } catch (_: Exception) {
            // An toàn tuyệt đối trên mọi môi trường máy ảo / unit test
        }
    }
}
