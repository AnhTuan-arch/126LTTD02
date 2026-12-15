@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.ui.scanner

import android.Manifest
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.SurfaceTexture
import android.graphics.Typeface
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import com.example.applinhkiendientu.data.repository.CartRepository
import com.example.applinhkiendientu.data.repository.CartRepository.QrLookupResult
import com.example.applinhkiendientu.databinding.ActivityBarcodeScannerBinding
import com.example.applinhkiendientu.ui.lens.HardwareLensActivity
import com.example.applinhkiendientu.util.CheckoutFlowHelper
import com.example.applinhkiendientu.util.GeminiVisionClient
import com.example.applinhkiendientu.util.LucianUiEffects
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Màn hình Quét Mã Vạch 1D (EAN-13) & Mã QR bằng Camera thật (Live Camera2 Preview):
 * - Hiển thị luồng hình ảnh Camera trực tiếp trong khung ngắm với tia Laser Cyan và nút Đèn Flash.
 * - Tự động chụp khung hình định kỳ (Auto-Scan) hoặc bấm "📸 Quét mã ngay" để giải mã Barcode/QR/SKU/Sê-ri.
 * - Hỗ trợ tải ảnh mã vạch từ Thư viện hoặc nhập mã thủ công.
 */
class BarcodeScannerActivity : AppCompatActivity() {

    companion object {
        @Volatile
        var pendingWarrantyCallback: ((String) -> Unit)? = null

        fun start(
            context: Context,
            onFoundWarrantySerial: ((String) -> Unit)? = null
        ) {
            pendingWarrantyCallback = onFoundWarrantySerial
            context.startActivity(Intent(context, BarcodeScannerActivity::class.java))
        }
    }

    private lateinit var binding: ActivityBarcodeScannerBinding

    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var previewRequestBuilder: CaptureRequest.Builder? = null
    private var cameraThread: HandlerThread? = null
    private var cameraHandler: Handler? = null
    private var activeCameraId: String? = null
    private var isTorchOn: Boolean = false
    private var isDecodingFrame: Boolean = false
    private var hasResolvedAndNavigating: Boolean = false
    private var laserAnimator: ValueAnimator? = null
    private var autoScanJob: Job? = null

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            binding.btnGrantCameraPermission.visibility = View.GONE
            openLiveCameraIfReady()
        } else {
            binding.btnGrantCameraPermission.visibility = View.VISIBLE
            binding.tvCameraStatusPill.text = "⚠ Chưa cấp quyền Camera — Có thể chọn ảnh hoặc nhập mã"
        }
    }

    private val pickBarcodeImageLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val bmp = decodeUriBitmap(uri)
            if (bmp != null) {
                decodeBitmapAndRoute(bmp, isManualTrigger = true)
            }
        }
    }

    private val surfaceTextureListener = object : TextureView.SurfaceTextureListener {
        override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
            checkPermissionAndStartCamera()
        }

        override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {}

        override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
            closeCamera()
            return true
        }

        override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {}
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        CartRepository.initPreferences(this)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityBarcodeScannerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupWindowInsets()
        setupLaserAnimation()
        setupSampleBarcodes()
        setupActions()
    }

    override fun onResume() {
        super.onResume()
        hasResolvedAndNavigating = false
        startCameraBackgroundThread()
        if (binding.textureCameraPreview.isAvailable) {
            checkPermissionAndStartCamera()
        } else {
            binding.textureCameraPreview.surfaceTextureListener = surfaceTextureListener
        }
    }

    override fun onPause() {
        autoScanJob?.cancel()
        closeCamera()
        stopCameraBackgroundThread()
        super.onPause()
    }

    override fun onDestroy() {
        laserAnimator?.cancel()
        super.onDestroy()
    }

    private fun setupWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.scannerRoot) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.appBarScanner.updatePadding(top = bars.top)
            insets
        }
    }

    private fun setupLaserAnimation() {
        val d = resources.displayMetrics.density
        laserAnimator = ValueAnimator.ofFloat(0f, 130f * d).apply {
            duration = 1450L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            addUpdateListener { va ->
                binding.viewLaserLine.translationY = va.animatedValue as Float
            }
            start()
        }
    }

    private fun setupSampleBarcodes() {
        val d = resources.displayMetrics.density
        val samples = listOf(
            "4711081000001 · RTX 4060 Ti" to "4711081000001",
            "vga_06 · RTX 5090 32GB" to "vga_06",
            "cpu_00 · Core i5-13400F" to "cpu_00",
            "#PC20102601 · Đơn hàng" to "#PC20102601",
            "NV2500-26101508 · Bảo hành" to "NV2500-26101508"
        )
        binding.layoutSampleBarcodes.removeAllViews()
        samples.forEachIndexed { idx, (label, code) ->
            val btn = MaterialButton(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    (34 * d).toInt()
                ).apply {
                    if (idx > 0) marginStart = (6 * d).toInt()
                }
                insetTop = 0
                insetBottom = 0
                minWidth = 0
                setPadding((11 * d).toInt(), 0, (11 * d).toInt(), 0)
                text = label
                textSize = 11f
                setTypeface(typeface, Typeface.BOLD)
                cornerRadius = (17 * d).toInt()
                backgroundTintList = ColorStateList.valueOf(Color.parseColor("#D7F5EE"))
                setTextColor(Color.parseColor("#0F766E"))
                setOnClickListener { routeResolvedCode(code) }
            }
            binding.layoutSampleBarcodes.addView(btn)
        }
    }

    private fun setupActions() {
        binding.btnScannerBack.setOnClickListener { finish() }

        binding.btnGrantCameraPermission.setOnClickListener {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }

        binding.btnScannerFlash.setOnClickListener {
            toggleTorch()
        }

        binding.btnCaptureAndDecode.setOnClickListener {
            val frame = captureCurrentCameraFrame()
            if (frame != null) {
                decodeBitmapAndRoute(frame, isManualTrigger = true)
            } else {
                showToast("Camera chưa sẵn sàng — Bạn có thể chọn Ảnh có sẵn hoặc nhập mã bên dưới", isWarning = true)
            }
        }

        binding.btnPickBarcodeImage.setOnClickListener {
            try {
                pickBarcodeImageLauncher.launch("image/*")
            } catch (_: Exception) {
                showToast("Không thể mở thư viện ảnh", isWarning = true)
            }
        }

        val submitManual: () -> Unit = {
            val raw = binding.etManualBarcode.text?.toString()?.trim().orEmpty()
            if (raw.isNotEmpty()) {
                routeResolvedCode(raw)
            } else {
                showToast("Vui lòng nhập mã cần tra cứu", isWarning = true)
            }
        }
        binding.btnLookupManualCode.setOnClickListener { submitManual() }
        binding.etManualBarcode.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                submitManual()
                true
            } else false
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Điều khiển phần cứng Camera2 trực tiếp trên TextureView
    // ---------------------------------------------------------------------------------------------

    private fun checkPermissionAndStartCamera() {
        val hasPerm = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

        if (hasPerm) {
            binding.btnGrantCameraPermission.visibility = View.GONE
            openLiveCameraIfReady()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    @SuppressLint("MissingPermission")
    private fun openLiveCameraIfReady() {
        if (cameraDevice != null || !binding.textureCameraPreview.isAvailable) return
        val manager = getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return

        try {
            val camIds = manager.cameraIdList
            if (camIds.isEmpty()) {
                binding.tvCameraStatusPill.text = "Máy ảo không có Camera — Hãy chọn ảnh hoặc mã mẫu"
                return
            }

            // Ưu tiên camera sau (LENS_FACING_BACK)
            val chosenId = camIds.firstOrNull { id ->
                val chars = manager.getCameraCharacteristics(id)
                chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            } ?: camIds.first()

            activeCameraId = chosenId
            manager.openCamera(chosenId, object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) {
                    cameraDevice = camera
                    startCameraPreviewSession(camera)
                }

                override fun onDisconnected(camera: CameraDevice) {
                    camera.close()
                    cameraDevice = null
                }

                override fun onError(camera: CameraDevice, error: Int) {
                    camera.close()
                    cameraDevice = null
                    runOnUiThread {
                        binding.tvCameraStatusPill.text = "Không thể mở Camera — Hãy chọn ảnh hoặc nhập mã"
                    }
                }
            }, cameraHandler)
        } catch (_: Exception) {
            binding.tvCameraStatusPill.text = "Thiết bị không hỗ trợ Camera trực tiếp"
        }
    }

    private fun startCameraPreviewSession(camera: CameraDevice) {
        try {
            val texture = binding.textureCameraPreview.surfaceTexture ?: return
            val w = binding.textureCameraPreview.width.coerceAtLeast(640)
            val h = binding.textureCameraPreview.height.coerceAtLeast(480)
            texture.setDefaultBufferSize(1280, 720.coerceAtMost(maxOf(w, h)))
            val surface = Surface(texture)

            val builder = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                addTarget(surface)
                set(
                    CaptureRequest.CONTROL_AF_MODE,
                    CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
                )
            }
            previewRequestBuilder = builder

            @Suppress("DEPRECATION")
            camera.createCaptureSession(
                listOf(surface),
                object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(session: CameraCaptureSession) {
                        if (cameraDevice == null) return
                        captureSession = session
                        try {
                            session.setRepeatingRequest(builder.build(), null, cameraHandler)
                            runOnUiThread {
                                binding.tvCameraStatusPill.text = "● Camera đang quét trực tiếp · Đưa mã vào khung"
                                startPeriodicAutoScan()
                            }
                        } catch (_: Exception) {
                            // Bỏ qua nếu phiên đã đóng
                        }
                    }

                    override fun onConfigureFailed(session: CameraCaptureSession) {}
                },
                cameraHandler
            )
        } catch (_: Exception) {
            // Bỏ qua lỗi khởi tạo trên thiết bị ảo đặc biệt
        }
    }

    private fun toggleTorch() {
        val builder = previewRequestBuilder
        val session = captureSession
        if (builder == null || session == null) {
            showToast("Đèn Flash chỉ hoạt động khi Camera đang mở", isWarning = true)
            return
        }
        try {
            isTorchOn = !isTorchOn
            builder.set(
                CaptureRequest.FLASH_MODE,
                if (isTorchOn) CaptureRequest.FLASH_MODE_TORCH else CaptureRequest.FLASH_MODE_OFF
            )
            session.setRepeatingRequest(builder.build(), null, cameraHandler)
            binding.btnScannerFlash.text = if (isTorchOn) "🔦 Tắt Flash" else "🔦 Đèn Flash"
        } catch (_: Exception) {
            showToast("Thiết bị này không có đèn Flash", isWarning = true)
        }
    }

    private fun startPeriodicAutoScan() {
        autoScanJob?.cancel()
        autoScanJob = lifecycleScope.launch {
            delay(2200L)
            while (isActive && !hasResolvedAndNavigating) {
                if (!isDecodingFrame && cameraDevice != null) {
                    val frame = captureCurrentCameraFrame()
                    if (frame != null) {
                        decodeBitmapAndRoute(frame, isManualTrigger = false)
                    }
                }
                delay(3800L)
            }
        }
    }

    private fun captureCurrentCameraFrame(): Bitmap? {
        if (!binding.textureCameraPreview.isAvailable || cameraDevice == null) return null
        return try {
            val full = binding.textureCameraPreview.getBitmap(960, 720) ?: return null
            // Cắt vùng trung tâm tương ứng khung ngắm để đọc mã vạch sắc nét nhất
            val cw = (full.width * 0.76f).toInt().coerceAtLeast(100)
            val ch = (full.height * 0.66f).toInt().coerceAtLeast(100)
            val cx = ((full.width - cw) / 2).coerceAtLeast(0)
            val cy = ((full.height - ch) / 2).coerceAtLeast(0)
            Bitmap.createBitmap(full, cx, cy, cw, ch)
        } catch (_: Exception) {
            null
        }
    }

    private fun decodeBitmapAndRoute(bitmap: Bitmap, isManualTrigger: Boolean) {
        if (isDecodingFrame || hasResolvedAndNavigating) return
        isDecodingFrame = true
        if (isManualTrigger) {
            binding.tvCameraStatusPill.text = "🔍 Đang giải mã mã vạch / QR trong khung hình..."
            binding.btnCaptureAndDecode.isEnabled = false
        }

        lifecycleScope.launch {
            val decoded = GeminiVisionClient.decodeBarcodeOrQrFromBitmap(
                context = this@BarcodeScannerActivity,
                bitmap = bitmap
            )
            isDecodingFrame = false
            binding.btnCaptureAndDecode.isEnabled = true

            if (decoded.isNotBlank()) {
                binding.tvCameraStatusPill.text = "✓ Đã đọc mã: $decoded"
                routeResolvedCode(decoded)
            } else if (isManualTrigger) {
                binding.tvCameraStatusPill.text = "● Chưa thấy rõ mã — Đưa lại gần hoặc bật Đèn Flash"
                showToast("Chưa đọc được mã vạch trong khung hình, hãy giữ chắc tay gần mã hơn!", isWarning = true)
            }
        }
    }

    private fun routeResolvedCode(rawCode: String) {
        if (hasResolvedAndNavigating) return
        val code = rawCode.trim()
        when (val res = CartRepository.resolveBarcodeOrQr(code)) {
            is QrLookupResult.FoundProduct -> {
                hasResolvedAndNavigating = true
                HardwareLensActivity.start(this, productId = res.product.id)
                finish()
            }
            is QrLookupResult.FoundOrder -> {
                hasResolvedAndNavigating = true
                CheckoutFlowHelper.showOrderFullInvoiceDialog(this, res.order)
                finish()
            }
            is QrLookupResult.FoundWarranty -> {
                hasResolvedAndNavigating = true
                val cb = pendingWarrantyCallback
                pendingWarrantyCallback = null
                cb?.invoke(res.record.serialNumber)
                finish()
            }
            QrLookupResult.NotFound -> {
                // Nếu mã vạch thuộc linh kiện ngoài kho -> mở màn hình AI Lens để tra cứu thông tin sản phẩm đó
                binding.etManualBarcode.setText(code)
                showToast("Không khớp mã đơn/kho nội bộ cho \"$code\" — Đang tra cứu bằng AI Lens...")
                hasResolvedAndNavigating = true
                val intent = Intent(this, HardwareLensActivity::class.java)
                startActivity(intent)
                finish()
            }
        }
    }

    private fun closeCamera() {
        try {
            captureSession?.close()
            captureSession = null
            cameraDevice?.close()
            cameraDevice = null
        } catch (_: Exception) {
        }
    }

    private fun startCameraBackgroundThread() {
        if (cameraThread != null) return
        cameraThread = HandlerThread("BarcodeCamera2Thread").also {
            it.start()
            cameraHandler = Handler(it.looper)
        }
    }

    private fun stopCameraBackgroundThread() {
        cameraThread?.quitSafely()
        try {
            cameraThread?.join(400L)
        } catch (_: Exception) {
        }
        cameraThread = null
        cameraHandler = null
    }

    private fun decodeUriBitmap(uri: Uri): Bitmap? {
        return try {
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
        } catch (_: Exception) {
            null
        }
    }

    private fun showToast(msg: String, isWarning: Boolean = false) {
        LucianUiEffects.showStackedToast(this, msg, binding.scannerRoot, isWarning = isWarning)
    }
}
