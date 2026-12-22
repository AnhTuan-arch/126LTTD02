package com.example.applinhkiendientu.ui.buildpc

object BuildPcCompatibilityRules {
    const val PSU_SAFETY_HEADROOM_WATTS = 100
    const val MINIMUM_ESSENTIAL_PARTS = 5
    const val TOTAL_BUILD_SLOTS = 8

    fun isSocketCompatible(cpuSocket: String?, targetSocket: String?): Boolean {
        if (cpuSocket.isNullOrBlank() || targetSocket.isNullOrBlank()) return true
        return cpuSocket.trim().equals(targetSocket.trim(), ignoreCase = true)
    }

    fun isRamTypeCompatible(boardRamType: String?, ramType: String?): Boolean {
        if (boardRamType.isNullOrBlank() || ramType.isNullOrBlank()) return true
        return boardRamType.trim().equals(ramType.trim(), ignoreCase = true)
    }

    fun isFormFactorCompatible(boardFormFactor: String?, caseFormFactor: String?): Boolean {
        if (boardFormFactor.isNullOrBlank() || caseFormFactor.isNullOrBlank()) return true
        val board = boardFormFactor.trim().uppercase()
        val pcCase = caseFormFactor.trim().uppercase()
        if (pcCase.contains("ATX") && !pcCase.contains("MATX") && !pcCase.contains("MINI")) {
            return true
        }
        return board == pcCase || (pcCase.contains("MATX") && board.contains("MATX"))
    }

    fun recommendedPsuWattage(totalTdpWatts: Int): Int {
        return totalTdpWatts.coerceAtLeast(0) + PSU_SAFETY_HEADROOM_WATTS
    }

    fun isPsuSufficient(psuWattage: Int, totalTdpWatts: Int): Boolean {
        return psuWattage >= recommendedPsuWattage(totalTdpWatts)
    }

    fun hasAllEssentialParts(selectedEssentialCount: Int): Boolean {
        return selectedEssentialCount >= MINIMUM_ESSENTIAL_PARTS
    }
}