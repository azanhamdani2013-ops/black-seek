package com.example.data.local

import com.example.domain.model.Candle
import com.example.domain.model.ChartAnnotationSet
import com.example.domain.model.ChatMessageItem
import com.example.domain.model.MarketReport
import com.example.domain.model.SavedAnalysis
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class AnalysisRepository(
    private val dao: AnalysisDao
) {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val reportAdapter = moshi.adapter(MarketReport::class.java)
    private val annotationAdapter = moshi.adapter(ChartAnnotationSet::class.java)
    private val candlesAdapter = moshi.adapter<List<Candle>>(
        Types.newParameterizedType(List::class.java, Candle::class.java)
    )
    private val chatAdapter = moshi.adapter<List<ChatMessageItem>>(
        Types.newParameterizedType(List::class.java, ChatMessageItem::class.java)
    )

    val savedAnalyses: Flow<List<SavedAnalysis>> = dao.observeAll().map { entities ->
        entities.mapNotNull { toDomain(it) }
    }

    suspend fun saveAnalysis(analysis: SavedAnalysis) {
        val entity = AnalysisEntity(
            id = analysis.id,
            symbol = analysis.symbol,
            timeframeCode = analysis.timeframeCode,
            currentPrice = analysis.currentPrice,
            marketBias = analysis.marketBias,
            verdict = analysis.verdict,
            createdAtEpochMs = analysis.createdAtEpochMs,
            reportJson = reportAdapter.toJson(analysis.report),
            candlesJson = candlesAdapter.toJson(analysis.candles),
            annotationsJson = annotationAdapter.toJson(analysis.annotations),
            chatMessagesJson = chatAdapter.toJson(analysis.chatMessages)
        )
        dao.upsert(entity)
    }

    suspend fun updateChatMessages(id: String, messages: List<ChatMessageItem>) {
        dao.updateChatMessages(id, chatAdapter.toJson(messages))
    }

    suspend fun getById(id: String): SavedAnalysis? {
        return dao.getById(id)?.let { toDomain(it) }
    }

    suspend fun deleteById(id: String) {
        dao.deleteById(id)
    }

    private fun toDomain(entity: AnalysisEntity): SavedAnalysis? {
        return try {
            val report = reportAdapter.fromJson(entity.reportJson) ?: return null
            val candles = candlesAdapter.fromJson(entity.candlesJson).orEmpty()
            val annotations = annotationAdapter.fromJson(entity.annotationsJson) ?: return null
            val chats = chatAdapter.fromJson(entity.chatMessagesJson).orEmpty()
            SavedAnalysis(
                id = entity.id,
                symbol = entity.symbol,
                timeframeCode = entity.timeframeCode,
                currentPrice = entity.currentPrice,
                marketBias = entity.marketBias,
                verdict = entity.verdict,
                createdAtEpochMs = entity.createdAtEpochMs,
                report = report,
                candles = candles,
                annotations = annotations,
                chatMessages = chats
            )
        } catch (_: Exception) {
            null
        }
    }
}
