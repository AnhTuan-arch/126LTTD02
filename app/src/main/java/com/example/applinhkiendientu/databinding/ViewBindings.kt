@file:Suppress("SpellCheckingInspection", "unused")

package com.example.applinhkiendientu.databinding

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.widget.NestedScrollView
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.example.applinhkiendientu.R
import com.google.android.material.appbar.AppBarLayout
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.imageview.ShapeableImageView
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout

/**
 * Các lớp ViewBinding định nghĩa trực tiếp trong source tree giúp:
 * 1. Truy cập View an toàn kiểu (type-safe) theo đúng mẫu `Binding.inflate(layoutInflater)`.
 * 2. Không bao giờ xảy ra lỗi `Unresolved reference 'databinding'` trên Android Studio
 *    ngay cả khi chưa bấm Sync Gradle thủ công.
 */

class ActivityAuthBinding private constructor(val root: NestedScrollView) {
    val authRoot: NestedScrollView = root
    val btnAuthBack: FrameLayout = root.findViewById(R.id.btnAuthBack)
    val tabAuthLogin: TextView = root.findViewById(R.id.tabAuthLogin)
    val tabAuthRegister: TextView = root.findViewById(R.id.tabAuthRegister)
    val cardAuthContainer: MaterialCardView = root.findViewById(R.id.cardAuthContainer)

    val layoutLoginForm: LinearLayout = root.findViewById(R.id.layoutLoginForm)
    val chipRoleCustomer: TextView = root.findViewById(R.id.chipRoleCustomer)
    val chipRoleStaff: TextView = root.findViewById(R.id.chipRoleStaff)
    val chipRoleMain: TextView = root.findViewById(R.id.chipRoleMain)
    val tilLoginUsername: TextInputLayout = root.findViewById(R.id.tilLoginUsername)
    val etLoginUsername: TextInputEditText = root.findViewById(R.id.etLoginUsername)
    val tilLoginPassword: TextInputLayout = root.findViewById(R.id.tilLoginPassword)
    val etLoginPassword: TextInputEditText = root.findViewById(R.id.etLoginPassword)
    val tvLoginErrorMsg: TextView = root.findViewById(R.id.tvLoginErrorMsg)
    val btnForgotPassword: TextView = root.findViewById(R.id.btnForgotPassword)
    val btnLoginSubmit: MaterialButton = root.findViewById(R.id.btnLoginSubmit)

    val layoutRegisterForm: LinearLayout = root.findViewById(R.id.layoutRegisterForm)
    val etRegFullName: TextInputEditText = root.findViewById(R.id.etRegFullName)
    val etRegPhone: TextInputEditText = root.findViewById(R.id.etRegPhone)
    val etRegUsername: TextInputEditText = root.findViewById(R.id.etRegUsername)
    val etRegPassword: TextInputEditText = root.findViewById(R.id.etRegPassword)
    val etRegConfirmPassword: TextInputEditText = root.findViewById(R.id.etRegConfirmPassword)
    val btnRegisterSubmit: MaterialButton = root.findViewById(R.id.btnRegisterSubmit)

    val layoutFooterLogin: LinearLayout = root.findViewById(R.id.layoutFooterLogin)
    val btnSwitchToRegister: TextView = root.findViewById(R.id.btnSwitchToRegister)
    val layoutFooterRegister: LinearLayout = root.findViewById(R.id.layoutFooterRegister)
    val btnSwitchToLogin: TextView = root.findViewById(R.id.btnSwitchToLogin)
    val btnContinueGuest: TextView = root.findViewById(R.id.btnContinueGuest)

    companion object {
        fun inflate(inflater: LayoutInflater): ActivityAuthBinding {
            val view = inflater.inflate(R.layout.activity_auth, null, false) as NestedScrollView
            return ActivityAuthBinding(view)
        }
    }
}

class ActivityMainBinding private constructor(val root: CoordinatorLayout) {
    val main: CoordinatorLayout = root
    val appBarMain: AppBarLayout = root.findViewById(R.id.appBarMain)
    val tvBrandTitle: TextView = root.findViewById(R.id.tvBrandTitle)
    val tvGreeting: TextView = root.findViewById(R.id.tvGreeting)
    val btnRoleSwitch: MaterialButton = root.findViewById(R.id.btnRoleSwitch)
    val btnAiAssistantQuick: MaterialButton = root.findViewById(R.id.btnAiAssistantQuick)
    val btnHeaderNotifyCircle: FrameLayout = root.findViewById(R.id.btnHeaderNotifyCircle)
    val btnSettingsQuick: MaterialButton = root.findViewById(R.id.btnSettingsQuick)
    val scrollMain: NestedScrollView = root.findViewById(R.id.scrollMain)

    // Section 1: Home
    val sectionHome: LinearLayout = root.findViewById(R.id.sectionHome)
    val tilSearch: TextInputLayout = root.findViewById(R.id.tilSearch)
    val etSearch: TextInputEditText = root.findViewById(R.id.etSearch)
    val btnQrScanner: MaterialButton = root.findViewById(R.id.btnQrScanner)
    val btnAiCameraLens: MaterialButton = root.findViewById(R.id.btnAiCameraLens)
    val btnFilterCircle: FrameLayout = root.findViewById(R.id.btnFilterCircle)
    val tabModeShop: TextView = root.findViewById(R.id.tabModeShop)
    val tabModeBuildPc: TextView = root.findViewById(R.id.tabModeBuildPc)
    val cardGuestNotice: MaterialCardView = root.findViewById(R.id.cardGuestNotice)
    val btnGuestGoLogin: MaterialButton = root.findViewById(R.id.btnGuestGoLogin)
    val cardAdminPanel: MaterialCardView = root.findViewById(R.id.cardAdminPanel)
    val tvAdminPanelTitle: TextView = root.findViewById(R.id.tvAdminPanelTitle)
    val btnAdminNotifications: MaterialButton = root.findViewById(R.id.btnAdminNotifications)
    val tvAdminStats: TextView = root.findViewById(R.id.tvAdminStats)
    val tvAdminKpiRevenue: TextView = root.findViewById(R.id.tvAdminKpiRevenue)
    val tvAdminKpiToday: TextView = root.findViewById(R.id.tvAdminKpiToday)
    val tileAdminKpiStock: LinearLayout = root.findViewById(R.id.tileAdminKpiStock)
    val tvAdminKpiStock: TextView = root.findViewById(R.id.tvAdminKpiStock)
    val tileAdminKpiPending: LinearLayout = root.findViewById(R.id.tileAdminKpiPending)
    val tvAdminKpiPending: TextView = root.findViewById(R.id.tvAdminKpiPending)
    val btnChartModeBar: TextView = root.findViewById(R.id.btnChartModeBar)
    val btnChartModeLine: TextView = root.findViewById(R.id.btnChartModeLine)
    val btnChartModeDonut: TextView = root.findViewById(R.id.btnChartModeDonut)
    val btnChartRange7d: TextView = root.findViewById(R.id.btnChartRange7d)
    val btnChartRange30d: TextView = root.findViewById(R.id.btnChartRange30d)
    val chartAdminRevenue: com.example.applinhkiendientu.ui.widget.RevenueChartView = root.findViewById(R.id.chartAdminRevenue)
    val cardAdminDayDetail: LinearLayout = root.findViewById(R.id.cardAdminDayDetail)
    val tvAdminDayTitle: TextView = root.findViewById(R.id.tvAdminDayTitle)
    val btnAdminDayMore: TextView = root.findViewById(R.id.btnAdminDayMore)
    val tvAdminDaySub: TextView = root.findViewById(R.id.tvAdminDaySub)
    val tvAdminDayOrders: TextView = root.findViewById(R.id.tvAdminDayOrders)
    val layoutAdminTopSellingRows: LinearLayout = root.findViewById(R.id.layoutAdminTopSellingRows)
    val tvAdminTopSelling: TextView = root.findViewById(R.id.tvAdminTopSelling)
    val btnAdminAddProduct: MaterialButton = root.findViewById(R.id.btnAdminAddProduct)
    val btnAdminRestock: MaterialButton = root.findViewById(R.id.btnAdminRestock)
    val btnAdminPosCounter: MaterialButton = root.findViewById(R.id.btnAdminPosCounter)
    val btnAdminOrdersQuick: MaterialButton = root.findViewById(R.id.btnAdminOrdersQuick)
    val btnAdminStockQuick: MaterialButton = root.findViewById(R.id.btnAdminStockQuick)
    val btnAdminManageUsers: MaterialButton = root.findViewById(R.id.btnAdminManageUsers)
    val btnAdminSoldOrdersStats: MaterialButton = root.findViewById(R.id.btnAdminSoldOrdersStats)
    val btnAdminWarrantyQuick: MaterialButton = root.findViewById(R.id.btnAdminWarrantyQuick)
    val cardBuildPcBanner: MaterialCardView = root.findViewById(R.id.cardBuildPcBanner)
    val layoutBannerBg: ConstraintLayout = root.findViewById(R.id.layoutBannerBg)
    val tvBannerBadge: TextView = root.findViewById(R.id.tvBannerBadge)
    val tvBannerTitle: TextView = root.findViewById(R.id.tvBannerTitle)
    val tvBannerDesc: TextView = root.findViewById(R.id.tvBannerDesc)
    val ivBannerIcon: ImageView = root.findViewById(R.id.ivBannerIcon)
    val btnStartBuildPc: MaterialButton = root.findViewById(R.id.btnStartBuildPc)
    val dotSlide1: View = root.findViewById(R.id.dotSlide1)
    val dotSlide2: View = root.findViewById(R.id.dotSlide2)
    val dotSlide3: View = root.findViewById(R.id.dotSlide3)
    val tvStatProducts: TextView = root.findViewById(R.id.tvStatProducts)
    val tvStatCompatibility: TextView = root.findViewById(R.id.tvStatCompatibility)
    val tvStatAvgRating: TextView = root.findViewById(R.id.tvStatAvgRating)
    val brandMarquee: com.example.applinhkiendientu.ui.widget.BrandMarqueeView = root.findViewById(R.id.brandMarquee)
    val cardFeatFlashCombo: MaterialCardView = root.findViewById(R.id.cardFeatFlashCombo)
    val cardFeatInstallment: MaterialCardView = root.findViewById(R.id.cardFeatInstallment)
    val btnCategoriesViewAll: TextView = root.findViewById(R.id.btnCategoriesViewAll)
    val rvHomeCategories: RecyclerView = root.findViewById(R.id.rvHomeCategories)
    val chipGroupCategory: ChipGroup = root.findViewById(R.id.chipGroupCategory)
    val btnSortPrice: MaterialButton = root.findViewById(R.id.btnSortPrice)
    val tvProductCount: TextView = root.findViewById(R.id.tvProductCount)
    val rvHomeProducts: RecyclerView = root.findViewById(R.id.rvHomeProducts)

    // Section 2: Cart
    val sectionCart: LinearLayout = root.findViewById(R.id.sectionCart)
    val tvCartSubtitle: TextView = root.findViewById(R.id.tvCartSubtitle)
    val btnCartSelectAll: MaterialButton = root.findViewById(R.id.btnCartSelectAll)
    val cardCartEmpty: MaterialCardView = root.findViewById(R.id.cardCartEmpty)
    val btnCartGoBuild: MaterialButton = root.findViewById(R.id.btnCartGoBuild)
    val rvCartItems: RecyclerView = root.findViewById(R.id.rvCartItems)
    val cardCartCheckout: MaterialCardView = root.findViewById(R.id.cardCartCheckout)
    val btnSelectAddressBook: MaterialButton = root.findViewById(R.id.btnSelectAddressBook)
    val btnSelectVoucher: MaterialButton = root.findViewById(R.id.btnSelectVoucher)
    val etShippingAddress: TextInputEditText = root.findViewById(R.id.etShippingAddress)
    val etPromoCode: TextInputEditText = root.findViewById(R.id.etPromoCode)
    val btnApplyPromo: MaterialButton = root.findViewById(R.id.btnApplyPromo)
    val chipGroupAssembly: ChipGroup = root.findViewById(R.id.chipGroupAssembly)
    val chipAssemblyUnboxed: Chip = root.findViewById(R.id.chipAssemblyUnboxed)
    val chipAssemblyShop: Chip = root.findViewById(R.id.chipAssemblyShop)
    val btnWatchAssemblyVideo: MaterialButton = root.findViewById(R.id.btnWatchAssemblyVideo)
    val chipGroupPayment: ChipGroup = root.findViewById(R.id.chipGroupPayment)
    val chipPayCod: Chip = root.findViewById(R.id.chipPayCod)
    val chipPayMomo: Chip = root.findViewById(R.id.chipPayMomo)
    val chipPayVnpay: Chip = root.findViewById(R.id.chipPayVnpay)
    val tvCartSummaryLines: TextView = root.findViewById(R.id.tvCartSummaryLines)
    val tvCartFinalTotal: TextView = root.findViewById(R.id.tvCartFinalTotal)
    val btnClearCart: MaterialButton = root.findViewById(R.id.btnClearCart)
    val btnPlaceOrder: MaterialButton = root.findViewById(R.id.btnPlaceOrder)

    // Section 3: Orders
    val sectionOrders: LinearLayout = root.findViewById(R.id.sectionOrders)
    val tvOrdersTitle: TextView = root.findViewById(R.id.tvOrdersTitle)
    val tvOrdersSubtitle: TextView = root.findViewById(R.id.tvOrdersSubtitle)
    val cardOrdersOverview: MaterialCardView = root.findViewById(R.id.cardOrdersOverview)
    val tvOrderKpiPending: TextView = root.findViewById(R.id.tvOrderKpiPending)
    val tvOrderKpiCompleted: TextView = root.findViewById(R.id.tvOrderKpiCompleted)
    val tvOrderKpiTotalSpent: TextView = root.findViewById(R.id.tvOrderKpiTotalSpent)
    val btnOrderReorderLatest: MaterialButton = root.findViewById(R.id.btnOrderReorderLatest)
    val btnOrderExportReport: MaterialButton = root.findViewById(R.id.btnOrderExportReport)
    val btnOrderZaloShop: MaterialButton = root.findViewById(R.id.btnOrderZaloShop)
    val etOrderSearch: TextInputEditText = root.findViewById(R.id.etOrderSearch)
    val btnOrderQrScan: MaterialButton = root.findViewById(R.id.btnOrderQrScan)
    val chipGroupOrderStatus: ChipGroup = root.findViewById(R.id.chipGroupOrderStatus)
    val rvOrders: RecyclerView = root.findViewById(R.id.rvOrders)

    // Section 4: Warranty & Settings
    val sectionWarranty: LinearLayout = root.findViewById(R.id.sectionWarranty)
    val cardUserProfile: MaterialCardView = root.findViewById(R.id.cardUserProfile)
    val tvProfileAvatarInitials: TextView = root.findViewById(R.id.tvProfileAvatarInitials)
    val tvProfileFullName: TextView = root.findViewById(R.id.tvProfileFullName)
    val tvProfileEmailRole: TextView = root.findViewById(R.id.tvProfileEmailRole)
    val btnEditProfile: MaterialButton = root.findViewById(R.id.btnEditProfile)
    val etWarrantySearch: TextInputEditText = root.findViewById(R.id.etWarrantySearch)
    val btnWarrantySearch: MaterialButton = root.findViewById(R.id.btnWarrantySearch)
    val btnWarrantyScanCamera: MaterialButton = root.findViewById(R.id.btnWarrantyScanCamera)
    val btnWarrantyMyDevices: MaterialButton = root.findViewById(R.id.btnWarrantyMyDevices)
    val btnCreateWarrantyTicket: MaterialButton = root.findViewById(R.id.btnCreateWarrantyTicket)
    val tvWarrantyInstruction: TextView = root.findViewById(R.id.tvWarrantyInstruction)
    val rvWarrantyResults: RecyclerView = root.findViewById(R.id.rvWarrantyResults)
    val tvSettingsAccountInfo: TextView = root.findViewById(R.id.tvSettingsAccountInfo)
    val btnSettingsZaloShop: MaterialButton = root.findViewById(R.id.btnSettingsZaloShop)
    val btnToggleThemeMode: MaterialButton = root.findViewById(R.id.btnToggleThemeMode)
    val btnChangePassword: MaterialButton = root.findViewById(R.id.btnChangePassword)
    val btnSwitchAccount: MaterialButton = root.findViewById(R.id.btnSwitchAccount)
    val btnLogout: MaterialButton = root.findViewById(R.id.btnLogout)

    // Bottom Navigation (Floating Pill Bar + Legacy BottomNav)
    val cardFloatingBottomNav: LinearLayout = root.findViewById(R.id.cardFloatingBottomNav)
    val navSlotHome: FrameLayout = root.findViewById(R.id.navSlotHome)
    val glowNavHome: View = root.findViewById(R.id.glowNavHome)
    val ivNavHome: ImageView = root.findViewById(R.id.ivNavHome)
    val navSlotBuild: FrameLayout = root.findViewById(R.id.navSlotBuild)
    val glowNavBuild: View = root.findViewById(R.id.glowNavBuild)
    val ivNavBuild: ImageView = root.findViewById(R.id.ivNavBuild)
    val navSlotCart: FrameLayout = root.findViewById(R.id.navSlotCart)
    val glowNavCart: View = root.findViewById(R.id.glowNavCart)
    val ivNavCart: ImageView = root.findViewById(R.id.ivNavCart)
    val tvFloatingCartBadge: TextView = root.findViewById(R.id.tvFloatingCartBadge)
    val navSlotOrders: FrameLayout = root.findViewById(R.id.navSlotOrders)
    val glowNavOrders: View = root.findViewById(R.id.glowNavOrders)
    val ivNavOrders: ImageView = root.findViewById(R.id.ivNavOrders)
    val navSlotWarranty: FrameLayout = root.findViewById(R.id.navSlotWarranty)
    val glowNavWarranty: View = root.findViewById(R.id.glowNavWarranty)
    val ivNavWarranty: ImageView = root.findViewById(R.id.ivNavWarranty)
    val bottomNav: BottomNavigationView = root.findViewById(R.id.bottomNav)

    companion object {
        fun inflate(inflater: LayoutInflater): ActivityMainBinding {
            val view = inflater.inflate(R.layout.activity_main, null, false) as CoordinatorLayout
            return ActivityMainBinding(view)
        }
    }
}

class ActivityBuildPcBinding private constructor(val root: CoordinatorLayout) {
    val appBar: AppBarLayout = root.findViewById(R.id.appBar)
    val toolbar: MaterialToolbar = root.findViewById(R.id.toolbar)
    val headerProgress: LinearLayout = root.findViewById(R.id.headerProgress)
    val tvProgress: TextView = root.findViewById(R.id.tvProgress)
    val tvRequiredProgress: TextView = root.findViewById(R.id.tvRequiredProgress)
    val progressBuild: LinearProgressIndicator = root.findViewById(R.id.progressBuild)
    val tvPowerInfo: TextView = root.findViewById(R.id.tvPowerInfo)
    val scrollContent: NestedScrollView = root.findViewById(R.id.scrollContent)
    val btnPresetOffice: MaterialButton = root.findViewById(R.id.btnPresetOffice)
    val btnPresetGaming: MaterialButton = root.findViewById(R.id.btnPresetGaming)
    val btnPresetWorkstation: MaterialButton = root.findViewById(R.id.btnPresetWorkstation)
    val btnSaveBuild: MaterialButton = root.findViewById(R.id.btnSaveBuild)
    val btnExportQuote: MaterialButton = root.findViewById(R.id.btnExportQuote)
    val btnBuildInstallment: MaterialButton = root.findViewById(R.id.btnBuildInstallment)
    val btnBuildCameraLens: MaterialButton = root.findViewById(R.id.btnBuildCameraLens)
    val btnBuildAiAdvisor: MaterialButton = root.findViewById(R.id.btnBuildAiAdvisor)
    val rvCategories: RecyclerView = root.findViewById(R.id.rvCategories)
    val tvSuggestSubtitle: TextView = root.findViewById(R.id.tvSuggestSubtitle)
    val rvSuggestions: RecyclerView = root.findViewById(R.id.rvSuggestions)
    val tvSuggestEmpty: TextView = root.findViewById(R.id.tvSuggestEmpty)
    val bottomBar: MaterialCardView = root.findViewById(R.id.bottomBar)
    val bottomBarContent: ConstraintLayout = root.findViewById(R.id.bottomBarContent)
    val tvTotalLabel: TextView = root.findViewById(R.id.tvTotalLabel)
    val tvTotalPrice: TextView = root.findViewById(R.id.tvTotalPrice)
    val tvCartHint: TextView = root.findViewById(R.id.tvCartHint)
    val btnAddToCart: MaterialButton = root.findViewById(R.id.btnAddToCart)
    val btnOrderNow: MaterialButton = root.findViewById(R.id.btnOrderNow)

    companion object {
        fun inflate(inflater: LayoutInflater): ActivityBuildPcBinding {
            val view = inflater.inflate(R.layout.activity_build_pc, null, false) as CoordinatorLayout
            return ActivityBuildPcBinding(view)
        }
    }
}

class BottomSheetProductPickerBinding private constructor(val root: LinearLayout) {
    val tvPickerTitle: TextView = root.findViewById(R.id.tvPickerTitle)
    val tvPickerCount: TextView = root.findViewById(R.id.tvPickerCount)
    val layoutFilterHint: LinearLayout = root.findViewById(R.id.layoutFilterHint)
    val tvFilterHints: TextView = root.findViewById(R.id.tvFilterHints)
    val rvPickerProducts: RecyclerView = root.findViewById(R.id.rvPickerProducts)
    val tvPickerEmpty: TextView = root.findViewById(R.id.tvPickerEmpty)

    companion object {
        fun inflate(inflater: LayoutInflater): BottomSheetProductPickerBinding {
            val view = inflater.inflate(R.layout.bottom_sheet_product_picker, null, false) as LinearLayout
            return BottomSheetProductPickerBinding(view)
        }
    }
}

class ItemBuildCategoryBinding private constructor(val root: MaterialCardView) {
    val cardCategory: MaterialCardView = root
    val iconContainer: FrameLayout = root.findViewById(R.id.iconContainer)
    val ivCategoryIcon: ShapeableImageView = root.findViewById(R.id.ivCategoryIcon)
    val btnRemove: MaterialButton = root.findViewById(R.id.btnRemove)
    val tvCategoryName: TextView = root.findViewById(R.id.tvCategoryName)
    val tvRequiredBadge: TextView = root.findViewById(R.id.tvRequiredBadge)
    val tvProductName: TextView = root.findViewById(R.id.tvProductName)
    val tvProductSpec: TextView = root.findViewById(R.id.tvProductSpec)
    val tvProductPrice: TextView = root.findViewById(R.id.tvProductPrice)
    val btnChoose: MaterialButton = root.findViewById(R.id.btnChoose)

    companion object {
        fun inflate(inflater: LayoutInflater, parent: ViewGroup, attachToParent: Boolean): ItemBuildCategoryBinding {
            val view = inflater.inflate(R.layout.item_build_category, parent, attachToParent) as MaterialCardView
            return ItemBuildCategoryBinding(view)
        }
    }
}

class ItemProductSuggestBinding private constructor(val root: MaterialCardView) {
    val cardSuggest: MaterialCardView = root
    val ivProduct: ImageView = root.findViewById(R.id.ivProduct)
    val tvCategory: TextView = root.findViewById(R.id.tvCategory)
    val tvName: TextView = root.findViewById(R.id.tvName)
    val tvSpec: TextView = root.findViewById(R.id.tvSpec)
    val tvPrice: TextView = root.findViewById(R.id.tvPrice)
    val btnAdd: MaterialButton = root.findViewById(R.id.btnAdd)

    companion object {
        fun inflate(inflater: LayoutInflater, parent: ViewGroup, attachToParent: Boolean): ItemProductSuggestBinding {
            val view = inflater.inflate(R.layout.item_product_suggest, parent, attachToParent) as MaterialCardView
            return ItemProductSuggestBinding(view)
        }
    }
}

class ItemProductSelectBinding private constructor(val root: MaterialCardView) {
    val cardProduct: MaterialCardView = root
    val ivProduct: ShapeableImageView = root.findViewById(R.id.ivProduct)
    val tvName: TextView = root.findViewById(R.id.tvName)
    val ivSelected: ImageView = root.findViewById(R.id.ivSelected)
    val tvSpec: TextView = root.findViewById(R.id.tvSpec)
    val tvPrice: TextView = root.findViewById(R.id.tvPrice)
    val tvStock: TextView = root.findViewById(R.id.tvStock)

    companion object {
        fun inflate(inflater: LayoutInflater, parent: ViewGroup, attachToParent: Boolean): ItemProductSelectBinding {
            val view = inflater.inflate(R.layout.item_product_select, parent, attachToParent) as MaterialCardView
            return ItemProductSelectBinding(view)
        }
    }
}

class ItemHomeProductBinding private constructor(val root: MaterialCardView) {
    val cardHomeProduct: MaterialCardView = root
    val ivProduct: ShapeableImageView = root.findViewById(R.id.ivProduct)
    val tvCategoryBadge: TextView = root.findViewById(R.id.tvCategoryBadge)
    val tvStockBadge: TextView = root.findViewById(R.id.tvStockBadge)
    val btnWishlist: ImageButton = root.findViewById(R.id.btnWishlist)
    val tvName: TextView = root.findViewById(R.id.tvName)
    val tvSpec: TextView = root.findViewById(R.id.tvSpec)
    val tvDiscountPercent: TextView = root.findViewById(R.id.tvDiscountPercent)
    val tvPrice: TextView = root.findViewById(R.id.tvPrice)
    val tvOriginalPrice: TextView = root.findViewById(R.id.tvOriginalPrice)
    val btnAddCart: MaterialButton = root.findViewById(R.id.btnAddCart)

    companion object {
        fun inflate(inflater: LayoutInflater, parent: ViewGroup, attachToParent: Boolean): ItemHomeProductBinding {
            val view = inflater.inflate(R.layout.item_home_product, parent, attachToParent) as MaterialCardView
            return ItemHomeProductBinding(view)
        }
    }
}

class ItemCartProductBinding private constructor(val root: MaterialCardView) {
    val cardCartItem: MaterialCardView = root
    val cbCartSelect: CheckBox = root.findViewById(R.id.cbCartSelect)
    val ivCartProduct: ShapeableImageView = root.findViewById(R.id.ivCartProduct)
    val tvCartName: TextView = root.findViewById(R.id.tvCartName)
    val btnCartRemove: MaterialButton = root.findViewById(R.id.btnCartRemove)
    val tvCartSpec: TextView = root.findViewById(R.id.tvCartSpec)
    val tvCartLinePrice: TextView = root.findViewById(R.id.tvCartLinePrice)
    val btnQtyMinus: MaterialButton = root.findViewById(R.id.btnQtyMinus)
    val tvCartQuantity: TextView = root.findViewById(R.id.tvCartQuantity)
    val btnQtyPlus: MaterialButton = root.findViewById(R.id.btnQtyPlus)

    companion object {
        fun inflate(inflater: LayoutInflater, parent: ViewGroup, attachToParent: Boolean): ItemCartProductBinding {
            val view = inflater.inflate(R.layout.item_cart_product, parent, attachToParent) as MaterialCardView
            return ItemCartProductBinding(view)
        }
    }
}

class ItemOrderCardBinding private constructor(val root: MaterialCardView) {
    val cardOrder: MaterialCardView = root
    val tvOrderId: TextView = root.findViewById(R.id.tvOrderId)
    val tvOrderStatus: TextView = root.findViewById(R.id.tvOrderStatus)
    val tvOrderDateCustomer: TextView = root.findViewById(R.id.tvOrderDateCustomer)
    val tvOrderTimeline: TextView = root.findViewById(R.id.tvOrderTimeline)
    val tvOrderAddress: TextView = root.findViewById(R.id.tvOrderAddress)
    val tvOrderItems: TextView = root.findViewById(R.id.tvOrderItems)
    val tvOrderPaymentMethod: TextView = root.findViewById(R.id.tvOrderPaymentMethod)
    val tvOrderTotal: TextView = root.findViewById(R.id.tvOrderTotal)
    val btnOrderCancel: MaterialButton = root.findViewById(R.id.btnOrderCancel)
    val btnOrderReturn: MaterialButton = root.findViewById(R.id.btnOrderReturn)
    val btnOrderAdvance: MaterialButton = root.findViewById(R.id.btnOrderAdvance)

    companion object {
        fun inflate(inflater: LayoutInflater, parent: ViewGroup, attachToParent: Boolean): ItemOrderCardBinding {
            val view = inflater.inflate(R.layout.item_order_card, parent, attachToParent) as MaterialCardView
            return ItemOrderCardBinding(view)
        }
    }
}

class ItemWarrantyCardBinding private constructor(val root: MaterialCardView) {
    val tvWarrantyProduct: TextView = root.findViewById(R.id.tvWarrantyProduct)
    val tvWarrantyBadge: TextView = root.findViewById(R.id.tvWarrantyBadge)
    val tvWarrantySerial: TextView = root.findViewById(R.id.tvWarrantySerial)
    val tvWarrantyMeta: TextView = root.findViewById(R.id.tvWarrantyMeta)
    val tvWarrantyDates: TextView = root.findViewById(R.id.tvWarrantyDates)

    companion object {
        fun inflate(inflater: LayoutInflater, parent: ViewGroup, attachToParent: Boolean): ItemWarrantyCardBinding {
            val view = inflater.inflate(R.layout.item_warranty_card, parent, attachToParent) as MaterialCardView
            return ItemWarrantyCardBinding(view)
        }
    }
}

class ActivityProductDetailBinding private constructor(val root: CoordinatorLayout) {
    val detailRoot: CoordinatorLayout = root
    val appBarDetail: AppBarLayout = root.findViewById(R.id.appBarDetail)
    val btnDetailBack: MaterialButton = root.findViewById(R.id.btnDetailBack)
    val btnDetailFavorite: MaterialButton = root.findViewById(R.id.btnDetailFavorite)
    val btnDetailCompare: MaterialButton = root.findViewById(R.id.btnDetailCompare)
    val scrollDetail: NestedScrollView = root.findViewById(R.id.scrollDetail)

    val vpDetailGallery: ViewPager2 = root.findViewById(R.id.vpDetailGallery)
    val ivDetailHero: ImageView = root.findViewById(R.id.ivDetailHero)
    val tvDetailPhotoCounter: TextView = root.findViewById(R.id.tvDetailPhotoCounter)
    val layoutDetailGalleryDots: LinearLayout = root.findViewById(R.id.layoutDetailGalleryDots)
    val tvDetailBrandCategory: TextView = root.findViewById(R.id.tvDetailBrandCategory)
    val tvDetailStock: TextView = root.findViewById(R.id.tvDetailStock)
    val tvDetailName: TextView = root.findViewById(R.id.tvDetailName)
    val tvDetailOriginalPrice: TextView = root.findViewById(R.id.tvDetailOriginalPrice)
    val tvDetailPrice: TextView = root.findViewById(R.id.tvDetailPrice)
    val tvDetailRatingBadge: TextView = root.findViewById(R.id.tvDetailRatingBadge)
    val tvDetailWarranty: TextView = root.findViewById(R.id.tvDetailWarranty)
    val cardDetailOpenCompliance: MaterialCardView = root.findViewById(R.id.cardDetailOpenCompliance)
    val btnDetailComplianceLens: MaterialButton = root.findViewById(R.id.btnDetailComplianceLens)
    val btnDetailWriteReview: MaterialButton = root.findViewById(R.id.btnDetailWriteReview)
    val btnDetailInstallment: MaterialButton = root.findViewById(R.id.btnDetailInstallment)
    val btnDetailVideoGuide: MaterialButton = root.findViewById(R.id.btnDetailVideoGuide)
    val btnDetailAdminEdit: MaterialButton = root.findViewById(R.id.btnDetailAdminEdit)

    val tvDetailSpecsTable: TextView = root.findViewById(R.id.tvDetailSpecsTable)
    val ratingHistogram: com.example.applinhkiendientu.ui.widget.RatingHistogramView = root.findViewById(R.id.ratingHistogram)
    val cardStackedReview: MaterialCardView = root.findViewById(R.id.cardStackedReview)
    val tvReviewCounter: TextView = root.findViewById(R.id.tvReviewCounter)
    val tvStackedReviewQuote: TextView = root.findViewById(R.id.tvStackedReviewQuote)
    val tvStackedReviewAuthor: TextView = root.findViewById(R.id.tvStackedReviewAuthor)
    val btnNextReview: MaterialButton = root.findViewById(R.id.btnNextReview)

    val tvAiBuildScore: TextView = root.findViewById(R.id.tvAiBuildScore)
    val tvAiBuildEvaluation: TextView = root.findViewById(R.id.tvAiBuildEvaluation)
    val btnDetailAskAi: MaterialButton = root.findViewById(R.id.btnDetailAskAi)

    val chipGroupResolution: ChipGroup = root.findViewById(R.id.chipGroupResolution)
    val chipRes1080p: Chip = root.findViewById(R.id.chipRes1080p)
    val chipRes2k: Chip = root.findViewById(R.id.chipRes2k)
    val chipRes4k: Chip = root.findViewById(R.id.chipRes4k)
    val tvBottleneckStatus: TextView = root.findViewById(R.id.tvBottleneckStatus)
    val progressBottleneck: LinearProgressIndicator = root.findViewById(R.id.progressBottleneck)
    val tvFpsEsport: TextView = root.findViewById(R.id.tvFpsEsport)
    val progressFpsEsport: LinearProgressIndicator = root.findViewById(R.id.progressFpsEsport)
    val tvFpsAaa: TextView = root.findViewById(R.id.tvFpsAaa)
    val progressFpsAaa: LinearProgressIndicator = root.findViewById(R.id.progressFpsAaa)
    val tvFpsRender: TextView = root.findViewById(R.id.tvFpsRender)
    val progressFpsRender: LinearProgressIndicator = root.findViewById(R.id.progressFpsRender)

    val chipGroupUsageHours: ChipGroup = root.findViewById(R.id.chipGroupUsageHours)
    val chipHours4: Chip = root.findViewById(R.id.chipHours4)
    val chipHours8: Chip = root.findViewById(R.id.chipHours8)
    val chipHours12: Chip = root.findViewById(R.id.chipHours12)
    val tvElectricityResult: TextView = root.findViewById(R.id.tvElectricityResult)

    val tvClearanceAndWiring: TextView = root.findViewById(R.id.tvClearanceAndWiring)
    val tvPriceRadarAndDoctor: TextView = root.findViewById(R.id.tvPriceRadarAndDoctor)

    val detailBottomBar: MaterialCardView = root.findViewById(R.id.detailBottomBar)
    val detailBottomContent: LinearLayout = root.findViewById(R.id.detailBottomContent)
    val btnDetailConsultZalo: LinearLayout = root.findViewById(R.id.btnDetailConsultZalo)
    val btnDetailSelectForBuild: MaterialButton = root.findViewById(R.id.btnDetailSelectForBuild)
    val btnDetailAddToCart: MaterialButton = root.findViewById(R.id.btnDetailAddToCart)
    val btnDetailBuyNow: MaterialButton = root.findViewById(R.id.btnDetailBuyNow)

    companion object {
        fun inflate(inflater: LayoutInflater): ActivityProductDetailBinding {
            val view = inflater.inflate(R.layout.activity_product_detail, null, false) as CoordinatorLayout
            return ActivityProductDetailBinding(view)
        }
    }
}

class ActivityAiChatBinding private constructor(val root: CoordinatorLayout) {
    val aiChatRoot: CoordinatorLayout = root
    val appBarAiChat: AppBarLayout = root.findViewById(R.id.appBarAiChat)
    val btnAiBack: MaterialButton = root.findViewById(R.id.btnAiBack)
    val btnAiClearHistory: MaterialButton = root.findViewById(R.id.btnAiClearHistory)
    val btnTopicAnalyzeBuild: MaterialButton = root.findViewById(R.id.btnTopicAnalyzeBuild)
    val btnTopicRecommend: MaterialButton = root.findViewById(R.id.btnTopicRecommend)
    val btnTopicFpsPower: MaterialButton = root.findViewById(R.id.btnTopicFpsPower)
    val btnTopicGuide: MaterialButton = root.findViewById(R.id.btnTopicGuide)
    val btnTopicWarrantyReturn: MaterialButton = root.findViewById(R.id.btnTopicWarrantyReturn)
    val btnTopicVoucher: MaterialButton = root.findViewById(R.id.btnTopicVoucher)
    val scrollAiMessages: NestedScrollView = root.findViewById(R.id.scrollAiMessages)
    val layoutMessagesContainer: LinearLayout = root.findViewById(R.id.layoutMessagesContainer)
    val aiBottomInputCard: MaterialCardView = root.findViewById(R.id.aiBottomInputCard)
    val aiBottomInputContent: LinearLayout = root.findViewById(R.id.aiBottomInputContent)
    val etAiQuestion: TextInputEditText = root.findViewById(R.id.etAiQuestion)
    val btnSendAiQuestion: MaterialButton = root.findViewById(R.id.btnSendAiQuestion)

    companion object {
        fun inflate(inflater: LayoutInflater): ActivityAiChatBinding {
            val view = inflater.inflate(R.layout.activity_ai_chat, null, false) as CoordinatorLayout
            return ActivityAiChatBinding(view)
        }
    }
}

class ActivityOrderPortalBinding private constructor(val root: CoordinatorLayout) {
    val portalRoot: CoordinatorLayout = root
    val appBarPortal: AppBarLayout = root.findViewById(R.id.appBarPortal)
    val btnPortalBack: MaterialButton = root.findViewById(R.id.btnPortalBack)
    val tvPortalTitle: TextView = root.findViewById(R.id.tvPortalTitle)
    val tvPortalSubtitle: TextView = root.findViewById(R.id.tvPortalSubtitle)
    val scrollPortal: NestedScrollView = root.findViewById(R.id.scrollPortal)
    val layoutPortalContent: LinearLayout = root.findViewById(R.id.layoutPortalContent)
    val portalBottomBar: MaterialCardView = root.findViewById(R.id.portalBottomBar)
    val portalBottomContent: LinearLayout = root.findViewById(R.id.portalBottomContent)
    val btnPortalSecondary: MaterialButton = root.findViewById(R.id.btnPortalSecondary)
    val btnPortalPrimary: MaterialButton = root.findViewById(R.id.btnPortalPrimary)

    companion object {
        fun inflate(inflater: LayoutInflater): ActivityOrderPortalBinding {
            val view = inflater.inflate(R.layout.activity_order_portal, null, false) as CoordinatorLayout
            return ActivityOrderPortalBinding(view)
        }
    }
}

class ActivityHardwareLensBinding private constructor(val root: CoordinatorLayout) {
    val lensRoot: CoordinatorLayout = root
    val appBarLens: AppBarLayout = root.findViewById(R.id.appBarLens)
    val btnLensBack: MaterialButton = root.findViewById(R.id.btnLensBack)
    val tvLensToolbarTitle: TextView = root.findViewById(R.id.tvLensToolbarTitle)
    val btnLensSearchHint: MaterialButton = root.findViewById(R.id.btnLensSearchHint)
    val btnLensShare: MaterialButton = root.findViewById(R.id.btnLensShare)
    val scrollLens: NestedScrollView = root.findViewById(R.id.scrollLens)

    val tvAiEngineMode: TextView = root.findViewById(R.id.tvAiEngineMode)
    val btnTakeCameraPhoto: MaterialButton = root.findViewById(R.id.btnTakeCameraPhoto)
    val btnPickGalleryImage: MaterialButton = root.findViewById(R.id.btnPickGalleryImage)
    val btnAiConfigAndOcr: MaterialButton = root.findViewById(R.id.btnAiConfigAndOcr)
    val layoutAiScanningBar: LinearLayout = root.findViewById(R.id.layoutAiScanningBar)
    val tvAiScanningStatus: TextView = root.findViewById(R.id.tvAiScanningStatus)
    val progressAiScan: LinearProgressIndicator = root.findViewById(R.id.progressAiScan)
    val layoutSampleChips: LinearLayout = root.findViewById(R.id.layoutSampleChips)

    val vpLensGallery: ViewPager2 = root.findViewById(R.id.vpLensGallery)
    val showcaseView: com.example.applinhkiendientu.ui.widget.HardwareShowcaseCanvasView =
        root.findViewById(R.id.showcaseView)
    val layoutLensGalleryDots: LinearLayout = root.findViewById(R.id.layoutLensGalleryDots)
    val tvAiScannerBadge: TextView = root.findViewById(R.id.tvAiScannerBadge)
    val btnLensRealVideo: TextView = root.findViewById(R.id.btnLensRealVideo)
    val btnLens360View: TextView = root.findViewById(R.id.btnLens360View)
    val tvLensAngleIndex: TextView = root.findViewById(R.id.tvLensAngleIndex)
    val tvLensScoreNum: TextView = root.findViewById(R.id.tvLensScoreNum)
    val tvLensStars: TextView = root.findViewById(R.id.tvLensStars)
    val tvLensReviewAndSold: TextView = root.findViewById(R.id.tvLensReviewAndSold)
    val tvLensProductTitle: TextView = root.findViewById(R.id.tvLensProductTitle)

    val tvLensSalePrice: TextView = root.findViewById(R.id.tvLensSalePrice)
    val tvLensListPrice: TextView = root.findViewById(R.id.tvLensListPrice)
    val tvLensDiscountPct: TextView = root.findViewById(R.id.tvLensDiscountPct)
    val tvTagInstallment: TextView = root.findViewById(R.id.tvTagInstallment)
    val tvTagFreeship: TextView = root.findViewById(R.id.tvTagFreeship)
    val tvTagGift: TextView = root.findViewById(R.id.tvTagGift)
    val tvLensShippingNote: TextView = root.findViewById(R.id.tvLensShippingNote)
    val tvLensFunctionUsage: TextView = root.findViewById(R.id.tvLensFunctionUsage)
    val tvLensHighlights: TextView = root.findViewById(R.id.tvLensHighlights)
    val tvLensPostSales: TextView = root.findViewById(R.id.tvLensPostSales)
    val tvLensCertifications: TextView = root.findViewById(R.id.tvLensCertifications)

    val tvLensTraceLeftColumn: TextView = root.findViewById(R.id.tvLensTraceLeftColumn)
    val layoutBarcodeAndQr: LinearLayout = root.findViewById(R.id.layoutBarcodeAndQr)
    val barcode1dView: com.example.applinhkiendientu.ui.widget.Barcode1DView =
        root.findViewById(R.id.barcode1dView)
    val qrTraceView: com.example.applinhkiendientu.ui.widget.QrCodeCanvasView =
        root.findViewById(R.id.qrTraceView)
    val tvLensBuildCheckStrip: TextView = root.findViewById(R.id.tvLensBuildCheckStrip)
    val cardOpenComplianceDetail: MaterialCardView = root.findViewById(R.id.cardOpenComplianceDetail)
    val tvLensDecree43Content: TextView = root.findViewById(R.id.tvLensDecree43Content)

    val lensBottomBar: MaterialCardView = root.findViewById(R.id.lensBottomBar)
    val lensBottomContent: LinearLayout = root.findViewById(R.id.lensBottomContent)
    val btnLensConsultAi: LinearLayout = root.findViewById(R.id.btnLensConsultAi)
    val btnLensAddToBuild: MaterialButton = root.findViewById(R.id.btnLensAddToBuild)
    val btnLensBuyNow: MaterialButton = root.findViewById(R.id.btnLensBuyNow)

    companion object {
        fun inflate(inflater: LayoutInflater): ActivityHardwareLensBinding {
            val view = inflater.inflate(R.layout.activity_hardware_lens, null, false) as CoordinatorLayout
            return ActivityHardwareLensBinding(view)
        }
    }
}

class ActivityBarcodeScannerBinding private constructor(val root: CoordinatorLayout) {
    val scannerRoot: CoordinatorLayout = root
    val appBarScanner: AppBarLayout = root.findViewById(R.id.appBarScanner)
    val btnScannerBack: MaterialButton = root.findViewById(R.id.btnScannerBack)
    val btnScannerFlash: MaterialButton = root.findViewById(R.id.btnScannerFlash)
    val textureCameraPreview: android.view.TextureView = root.findViewById(R.id.textureCameraPreview)
    val viewfinderBox: FrameLayout = root.findViewById(R.id.viewfinderBox)
    val viewLaserLine: View = root.findViewById(R.id.viewLaserLine)
    val tvCameraStatusPill: TextView = root.findViewById(R.id.tvCameraStatusPill)
    val btnGrantCameraPermission: MaterialButton = root.findViewById(R.id.btnGrantCameraPermission)
    val btnCaptureAndDecode: MaterialButton = root.findViewById(R.id.btnCaptureAndDecode)
    val btnPickBarcodeImage: MaterialButton = root.findViewById(R.id.btnPickBarcodeImage)
    val etManualBarcode: TextInputEditText = root.findViewById(R.id.etManualBarcode)
    val btnLookupManualCode: MaterialButton = root.findViewById(R.id.btnLookupManualCode)
    val layoutSampleBarcodes: LinearLayout = root.findViewById(R.id.layoutSampleBarcodes)

    companion object {
        fun inflate(inflater: LayoutInflater): ActivityBarcodeScannerBinding {
            val view = inflater.inflate(R.layout.activity_barcode_scanner, null, false) as CoordinatorLayout
            return ActivityBarcodeScannerBinding(view)
        }
    }
}
