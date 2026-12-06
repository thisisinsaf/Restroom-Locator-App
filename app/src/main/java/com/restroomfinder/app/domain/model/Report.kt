package com.restroomfinder.app.domain.model

enum class ReportIssueType(val wireValue: String) {
    DIRTY("dirty"),
    CLOSED("closed"),
    UNSAFE("unsafe"),
    WRONG_INFO("wrong_info"),
    OTHER("other");

    companion object {
        fun fromWire(value: String?): ReportIssueType =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: OTHER
    }
}

data class Report(
    val id: String = "",
    val locationId: String = "",
    val reportedBy: String = "",
    val type: ReportIssueType = ReportIssueType.OTHER,
    val description: String = "",
    val createdAt: Long = 0L
)
