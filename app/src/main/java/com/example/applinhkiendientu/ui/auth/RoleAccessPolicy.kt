package com.example.applinhkiendientu.ui.auth

object RoleAccessPolicy {
    enum class AppRole {
        GUEST,
        CUSTOMER,
        STAFF,
        MAIN
    }

    fun parseRole(rawRole: String?): AppRole {
        return when (rawRole?.trim()?.uppercase()) {
            "CUSTOMER" -> AppRole.CUSTOMER
            "STAFF" -> AppRole.STAFF
            "MAIN", "ADMIN" -> AppRole.MAIN
            else -> AppRole.GUEST
        }
    }

    fun canCheckout(role: AppRole): Boolean {
        return role != AppRole.GUEST
    }

    fun canOperatePos(role: AppRole): Boolean {
        return role == AppRole.STAFF || role == AppRole.MAIN
    }

    fun canAccessDashboard(role: AppRole): Boolean {
        return role == AppRole.MAIN
    }

    fun canManageAccounts(role: AppRole): Boolean {
        return role == AppRole.MAIN
    }

    fun isValidEmailFormat(email: String?): Boolean {
        val value = email?.trim().orEmpty()
        return value.contains("@") && value.contains(".") && value.length >= 6
    }

    fun isStrongPassword(password: String?): Boolean {
        return (password?.length ?: 0) >= 6
    }
}
