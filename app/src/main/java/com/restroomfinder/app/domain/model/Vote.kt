package com.restroomfinder.app.domain.model

enum class VoteDecision(val wireValue: String) {
    APPROVE("approve"),
    REJECT("reject");

    companion object {
        fun fromWire(value: String?): VoteDecision =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: APPROVE
    }
}

enum class RejectReason(val wireValue: String) {
    DUPLICATE("duplicate"),
    WRONG_LOCATION("wrong_location"),
    FAKE_SPAM("fake_spam"),
    POOR_INFO("poor_info"),
    OTHER("other");

    companion object {
        fun fromWire(value: String?): RejectReason? =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) }
    }
}

data class Vote(
    val locationId: String = "",
    val reviewerId: String = "",
    val reviewerName: String = "",
    val decision: VoteDecision = VoteDecision.APPROVE,
    val reason: RejectReason? = null,
    val explanation: String = "",
    val createdAt: Long = 0L
)
