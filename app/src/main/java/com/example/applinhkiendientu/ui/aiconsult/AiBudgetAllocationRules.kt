package com.example.applinhkiendientu.ui.aiconsult

object AiBudgetAllocationRules {
    const val MIN_BUDGET_VND = 7_000_000L
    const val MAX_BUDGET_VND = 50_000_000L
    const val FULL_BUILD_SLOT_COUNT = 8

    enum class UsageProfile {
        OFFICE,
        GAMING_AAA,
        GRAPHIC_RENDER,
        PROGRAMMING
    }

    fun clampBudget(requestedVnd: Long): Long {
        return requestedVnd.coerceIn(MIN_BUDGET_VND, MAX_BUDGET_VND)
    }

    fun cpuBudgetRatio(profile: UsageProfile): Double {
        return when (profile) {
            UsageProfile.OFFICE -> 0.28
            UsageProfile.GAMING_AAA -> 0.22
            UsageProfile.GRAPHIC_RENDER -> 0.26
            UsageProfile.PROGRAMMING -> 0.30
        }
    }

    fun gpuBudgetRatio(profile: UsageProfile): Double {
        return when (profile) {
            UsageProfile.OFFICE -> 0.0
            UsageProfile.GAMING_AAA -> 0.38
            UsageProfile.GRAPHIC_RENDER -> 0.34
            UsageProfile.PROGRAMMING -> 0.18
        }
    }

    fun targetComponentBudget(totalBudgetVnd: Long, ratio: Double): Long {
        val safeBudget = clampBudget(totalBudgetVnd)
        return (safeBudget * ratio.coerceIn(0.0, 1.0)).toLong()
    }

    fun isWithinBudgetTolerance(actualTotalVnd: Long, targetBudgetVnd: Long): Boolean {
        val maxAllowed = (clampBudget(targetBudgetVnd) * 1.08).toLong()
        return actualTotalVnd in 1L..maxAllowed
    }
}
