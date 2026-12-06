package com.restroomfinder.app.domain.model

data class Rating(
    val locationId: String = "",
    val userId: String = "",
    val stars: Int = 5,
    val comment: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)
