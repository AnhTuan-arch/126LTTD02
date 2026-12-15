@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.ui.auth

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.core.widget.TextViewCompat
import androidx.core.widget.doAfterTextChanged
import com.example.applinhkiendientu.MainActivity
import com.example.applinhkiendientu.R
import com.example.applinhkiendientu.data.model.UserRole
import com.example.applinhkiendientu.data.repository.CartRepository
import com.example.applinhkiendientu.databinding.ActivityAuthBinding
import com.example.applinhkiendientu.util.LucianUiEffects
import com.example.applinhkiendientu.util.StyledSheetHelper
import com.google.android.material.textfield.TextInputEditText

/**
 * Màn hình Đăng nhập & Đăng ký tối giản, sáng thoáng (Mint-Cyan Pastel & Crisp White Card):
 * - Giữ trọn vẹn toàn bộ logic xác thực Khách hàng / Nhân viên / Quản trị, Quên mật khẩu & Khách vãng lai.
 */
class AuthActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAuthBinding
    private var selectedRole: UserRole = UserRole.CUSTOMER
    private var isRegisterTab: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        CartRepository.initPreferences(this)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityAuthBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupWindowInsets()
        setupModeTabs()
        setupRoleChips()
        setupActions()
    }

    private fun setupWindowInsets() {
        val baseTop = binding.authRoot.paddingTop
        val baseBottom = binding.authRoot.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(binding.authRoot) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            v.updatePadding(top = baseTop + bars.top, bottom = baseBottom + bars.bottom)
            insets
        }
    }

    private fun setupModeTabs() {
        val applyTabState: (Boolean) -> Unit = { registerMode ->
            isRegisterTab = registerMode
            if (registerMode) {
                binding.tabAuthRegister.setBackgroundResource(R.drawable.bg_auth_tab_selected)
                binding.tabAuthRegister.setTextColor(ContextCompat.getColor(this, R.color.brand_on_primary))
                binding.tabAuthLogin.setBackgroundResource(R.drawable.bg_auth_tab_unselected)
                binding.tabAuthLogin.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
            } else {
                binding.tabAuthLogin.setBackgroundResource(R.drawable.bg_auth_tab_selected)
                binding.tabAuthLogin.setTextColor(ContextCompat.getColor(this, R.color.brand_on_primary))
                binding.tabAuthRegister.setBackgroundResource(R.drawable.bg_auth_tab_unselected)
                binding.tabAuthRegister.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
            }
            binding.layoutLoginForm.visibility = if (registerMode) View.GONE else View.VISIBLE
            binding.layoutFooterLogin.visibility = if (registerMode) View.GONE else View.VISIBLE
            binding.layoutRegisterForm.visibility = if (registerMode) View.VISIBLE else View.GONE
            binding.layoutFooterRegister.visibility = if (registerMode) View.VISIBLE else View.GONE
            binding.tvLoginErrorMsg.visibility = View.GONE
        }

        binding.tabAuthLogin.setOnClickListener { applyTabState(false) }
        binding.tabAuthRegister.setOnClickListener { applyTabState(true) }
        binding.btnSwitchToRegister.setOnClickListener { applyTabState(true) }
        binding.btnSwitchToLogin.setOnClickListener { applyTabState(false) }
    }

    private fun setupRoleChips() {
        val roleViews by lazy {
            listOf(
                UserRole.CUSTOMER to binding.chipRoleCustomer,
                UserRole.STAFF to binding.chipRoleStaff,
                UserRole.MAIN to binding.chipRoleMain
            )
        }

        fun renderRoles() {
            roleViews.forEach { (role, tv) ->
                val active = role == selectedRole
                styleRolePill(tv, active)
            }
        }

        roleViews.forEach { (role, tv) ->
            tv.setOnClickListener {
                selectedRole = role
                binding.tvLoginErrorMsg.visibility = View.GONE
                renderRoles()
            }
        }
        renderRoles()
    }

    private fun styleRolePill(tv: TextView, selected: Boolean) {
        if (selected) {
            tv.setBackgroundResource(R.drawable.bg_auth_role_selected)
            tv.setTextColor(ContextCompat.getColor(this, R.color.brand_on_primary_container))
            tv.setTypeface(null, Typeface.BOLD)
            tv.setCompoundDrawablesRelativeWithIntrinsicBounds(
                R.drawable.ic_check_small,
                0,
                0,
                0
            )
            TextViewCompat.setCompoundDrawableTintList(
                tv,
                ColorStateList.valueOf(ContextCompat.getColor(this, R.color.brand_on_primary_container))
            )
        } else {
            tv.setBackgroundResource(R.drawable.bg_auth_role_unselected)
            tv.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
            tv.setTypeface(null, Typeface.NORMAL)
            tv.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, 0, 0)
        }
    }

    private fun setupActions() {
        LucianUiEffects.attachSpringPress(binding.btnLoginSubmit)
        LucianUiEffects.attachSpringPress(binding.btnRegisterSubmit)

        binding.etLoginUsername.doAfterTextChanged { binding.tvLoginErrorMsg.visibility = View.GONE }
        binding.etLoginPassword.doAfterTextChanged { binding.tvLoginErrorMsg.visibility = View.GONE }

        val enterGuestAction: (View) -> Unit = {
            CartRepository.enterAsGuest()
            openMainScreen()
        }
        binding.btnAuthBack.setOnClickListener(enterGuestAction)
        binding.btnContinueGuest.setOnClickListener(enterGuestAction)

        binding.btnLoginSubmit.setOnClickListener {
            val username = binding.etLoginUsername.text?.toString()?.trim().orEmpty()
            val password = binding.etLoginPassword.text?.toString().orEmpty()

            if (username.isEmpty() || password.isEmpty()) {
                showInlineLoginError(
                    "Vui lòng nhập tên đăng nhập và mật khẩu.",
                    if (username.isEmpty()) binding.tilLoginUsername else binding.tilLoginPassword
                )
                return@setOnClickListener
            }

            val result = CartRepository.login(username, password, selectedRole)
            result.onSuccess { acc ->
                binding.tvLoginErrorMsg.visibility = View.GONE
                binding.btnLoginSubmit.isEnabled = false
                binding.btnLoginSubmit.text = "✓ Xin chào ${acc.fullName}"
                binding.btnLoginSubmit.backgroundTintList =
                    ColorStateList.valueOf(Color.parseColor("#0F766E"))
                binding.btnLoginSubmit.postDelayed({ openMainScreen() }, 300L)
            }.onFailure { err ->
                val msg = err.message ?: "Đăng nhập thất bại."
                val targetField = if (msg.contains("Mật khẩu", ignoreCase = true)) {
                    binding.tilLoginPassword
                } else {
                    binding.tilLoginUsername
                }
                showInlineLoginError(msg, targetField)
            }
        }

        binding.btnRegisterSubmit.setOnClickListener {
            val fullName = binding.etRegFullName.text?.toString()?.trim().orEmpty()
            val phone = binding.etRegPhone.text?.toString()?.trim().orEmpty()
            val username = binding.etRegUsername.text?.toString()?.trim().orEmpty()
            val password = binding.etRegPassword.text?.toString().orEmpty()
            val confirmPassword = binding.etRegConfirmPassword.text?.toString().orEmpty()

            if (password != confirmPassword) {
                LucianUiEffects.shakeError(binding.etRegConfirmPassword)
                showMessage("Mật khẩu xác nhận không khớp!", isWarning = true)
                return@setOnClickListener
            }

            val error = CartRepository.registerCustomer(
                context = this,
                fullName = fullName,
                username = username,
                phone = phone,
                password = password
            )
            if (error != null) {
                LucianUiEffects.shakeError(binding.cardAuthContainer)
                showMessage(error, isWarning = true)
            } else {
                binding.btnRegisterSubmit.isEnabled = false
                binding.btnRegisterSubmit.text = "✓ Đăng ký thành công"
                binding.btnRegisterSubmit.backgroundTintList =
                    ColorStateList.valueOf(Color.parseColor("#0F766E"))
                binding.btnRegisterSubmit.postDelayed({ openMainScreen() }, 300L)
            }
        }

        binding.btnForgotPassword.setOnClickListener {
            showForgotPasswordDialog()
        }
    }

    private fun showInlineLoginError(errorText: String, fieldToShake: View) {
        binding.tvLoginErrorMsg.text = errorText
        binding.tvLoginErrorMsg.visibility = View.VISIBLE
        LucianUiEffects.shakeError(fieldToShake)
    }

    private fun showForgotPasswordDialog() {
        var etUser: TextInputEditText? = null
        var etPhone: TextInputEditText? = null
        var etNewPass: TextInputEditText? = null

        StyledSheetHelper.showCustomSheet(
            context = this,
            badgeText = "🔐 KHÔI PHỤC MẬT KHẨU",
            title = "Đặt lại mật khẩu mới",
            subtitle = "Xác thực bằng Tên đăng nhập & Số điện thoại đã đăng ký",
            positiveText = "Đặt lại mật khẩu",
            negativeText = "Hủy",
            onPositive = {
                val err = CartRepository.resetPasswordByPhone(
                    context = this,
                    username = etUser?.text?.toString().orEmpty(),
                    phone = etPhone?.text?.toString().orEmpty(),
                    newPass = etNewPass?.text?.toString().orEmpty()
                )
                if (err != null) {
                    showMessage(err, isWarning = true)
                } else {
                    showMessage("Đã cập nhật mật khẩu mới thành công!")
                }
            }
        ) { container, _ ->
            etUser = StyledSheetHelper.addStyledInput(this, container, "Tên đăng nhập")
            etPhone = StyledSheetHelper.addStyledInput(
                this,
                container,
                "Số điện thoại đã đăng ký",
                inputType = InputType.TYPE_CLASS_PHONE
            )
            etNewPass = StyledSheetHelper.addStyledInput(
                this,
                container,
                "Mật khẩu mới (tối thiểu 4 ký tự)",
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            )
        }
    }

    private fun openMainScreen() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    private fun showMessage(message: String, isWarning: Boolean = false) {
        LucianUiEffects.showStackedToast(
            context = this,
            message = message,
            anchorOrRoot = binding.authRoot,
            isWarning = isWarning
        )
    }
}
