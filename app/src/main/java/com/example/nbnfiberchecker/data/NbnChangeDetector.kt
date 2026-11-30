package com.example.nbnfiberchecker.data

import kotlinx.serialization.Serializable

@Serializable
data class AddressSnapshot(
    val id: String,
    val formattedAddress: String? = null,
    val techType: String? = null,
    val techChangeStatus: String? = null,
    val reasonCode: String? = null,
    val altReasonCode: String? = null,
    val targetEligibilityQuarter: String? = null,
    val techFlip: String? = null,
    val programType: String? = null
) {
    companion object {
        fun fromDetail(detail: AddressDetail): AddressSnapshot? {
            val id = detail.id?.takeIf { it.isNotBlank() } ?: return null
            return AddressSnapshot(
                id = id,
                formattedAddress = detail.formattedAddress,
                techType = detail.techType,
                techChangeStatus = detail.techChangeStatus,
                reasonCode = detail.reasonCode,
                altReasonCode = detail.altReasonCode,
                targetEligibilityQuarter = detail.targetEligibilityQuarter,
                techFlip = detail.techFlip,
                programType = detail.programType
            )
        }
    }
}

@Serializable
data class AddressChange(
    val id: String,
    val formattedAddress: String,
    val statusChanged: Boolean,
    val previousStatus: String,
    val newStatus: String,
    val dateChanged: Boolean,
    val previousDate: String,
    val newDate: String,
    val timestamp: Long = System.currentTimeMillis()
) {
    fun formatSummary(): String {
        val parts = mutableListOf<String>()
        if (statusChanged) {
            parts.add("Status: $previousStatus \u2192 $newStatus")
        }
        if (dateChanged) {
            parts.add("Target date: $previousDate \u2192 $newDate")
        }
        return parts.joinToString(" \u00B7 ")
    }
}

object NbnChangeDetector {

    private fun String?.normalized(): String? = this?.trim()?.takeIf { it.isNotEmpty() }

    private fun equalsNormalized(a: String?, b: String?): Boolean {
        val normA = a.normalized()
        val normB = b.normalized()
        if (normA == null && normB == null) return true
        if (normA == null || normB == null) return false
        return normA.equals(normB, ignoreCase = true)
    }

    fun deriveStatusLabel(
        techType: String?,
        techChangeStatus: String?,
        techFlip: String?,
        reasonCode: String?,
        targetEligibilityQuarter: String?
    ): String {
        val isFttpReady = techType?.equals("FTTP", ignoreCase = true) == true ||
            techChangeStatus?.contains("ELIGIBLE", ignoreCase = true) == true ||
            techFlip?.contains("Eligible", ignoreCase = true) == true

        val isCommenced = reasonCode?.contains("COMMENCED", ignoreCase = true) == true ||
            techChangeStatus?.contains("COMMENCED", ignoreCase = true) == true ||
            techChangeStatus?.contains("BUILD", ignoreCase = true) == true

        val isPlanned = targetEligibilityQuarter.normalized() != null ||
            techChangeStatus?.contains("PLAN", ignoreCase = true) == true

        return when {
            isFttpReady -> "Upgrade Available (Eligible)"
            isCommenced -> "Civil Works In Progress"
            isPlanned -> "Planned Upgrade"
            else -> techChangeStatus.normalized() ?: techType.normalized() ?: "Current Technology"
        }
    }

    fun detectChange(
        previous: AddressSnapshot,
        current: AddressDetail,
        timestamp: Long = System.currentTimeMillis()
    ): AddressChange? {
        val techTypeChanged = !equalsNormalized(previous.techType, current.techType)
        val techChangeStatusChanged = !equalsNormalized(previous.techChangeStatus, current.techChangeStatus)
        val techFlipChanged = !equalsNormalized(previous.techFlip, current.techFlip)
        val reasonCodeChanged = !equalsNormalized(previous.reasonCode, current.reasonCode)

        val dateChanged = !equalsNormalized(
            previous.targetEligibilityQuarter,
            current.targetEligibilityQuarter
        )

        val prevDerivedStatus = deriveStatusLabel(
            techType = previous.techType,
            techChangeStatus = previous.techChangeStatus,
            techFlip = previous.techFlip,
            reasonCode = previous.reasonCode,
            targetEligibilityQuarter = previous.targetEligibilityQuarter
        )
        val newDerivedStatus = deriveStatusLabel(
            techType = current.techType,
            techChangeStatus = current.techChangeStatus,
            techFlip = current.techFlip,
            reasonCode = current.reasonCode,
            targetEligibilityQuarter = current.targetEligibilityQuarter
        )

        val derivedStatusChanged = !equalsNormalized(prevDerivedStatus, newDerivedStatus)
        val rawStatusChanged = techTypeChanged || techChangeStatusChanged || techFlipChanged || reasonCodeChanged

        // If only the target date changed and shifted derived status between "Current Technology" and
        // "Planned Upgrade", count both status and date. If raw status fields changed within the same
        // derived bucket, surface the specific underlying status value so the alert stays meaningful.
        val statusChanged = derivedStatusChanged || rawStatusChanged

        if (!statusChanged && !dateChanged) {
            return null
        }

        val (prevStatusDisplay, newStatusDisplay) = when {
            derivedStatusChanged -> prevDerivedStatus to newDerivedStatus
            techChangeStatusChanged -> (previous.techChangeStatus.normalized() ?: prevDerivedStatus) to
                (current.techChangeStatus.normalized() ?: newDerivedStatus)
            techTypeChanged -> (previous.techType.normalized() ?: prevDerivedStatus) to
                (current.techType.normalized() ?: newDerivedStatus)
            techFlipChanged -> (previous.techFlip.normalized() ?: prevDerivedStatus) to
                (current.techFlip.normalized() ?: newDerivedStatus)
            reasonCodeChanged -> (previous.reasonCode.normalized() ?: prevDerivedStatus) to
                (current.reasonCode.normalized() ?: newDerivedStatus)
            else -> prevDerivedStatus to newDerivedStatus
        }

        val prevDateDisplay = previous.targetEligibilityQuarter.normalized() ?: "None"
        val newDateDisplay = current.targetEligibilityQuarter.normalized() ?: "None"

        val addressLabel = current.formattedAddress.normalized()
            ?: previous.formattedAddress.normalized()
            ?: current.id.normalized()
            ?: previous.id

        return AddressChange(
            id = current.id ?: previous.id,
            formattedAddress = addressLabel,
            statusChanged = statusChanged,
            previousStatus = prevStatusDisplay,
            newStatus = newStatusDisplay,
            dateChanged = dateChanged,
            previousDate = prevDateDisplay,
            newDate = newDateDisplay,
            timestamp = timestamp
        )
    }
}
