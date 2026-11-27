package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "analyses")
data class AnalysisEntity(
    @PrimaryKey val id: String,
    val symbol: String,
    val timeframeCode: String,
    val currentPrice: Double,
    val marketBias: String,
    val verdict: String,
    val createdAtEpochMs: Long,
    val reportJson: String,
    val candlesJson: String,
    val annotationsJson: String,
    val chatMessagesJson: String
)
