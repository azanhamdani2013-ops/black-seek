package com.example.data.remote

import com.squareup.moshi.FromJson
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.JsonReader
import com.squareup.moshi.ToJson

/**
 * Delta Exchange v2 responses sometimes return numeric fields as JSON strings or numbers.
 * This Moshi adapter parses both cleanly without throwing JsonDataException.
 */
@Retention(AnnotationRetention.RUNTIME)
annotation class FlexibleNumber

class FlexibleNumberAdapter {
    @FromJson
    @FlexibleNumber
    fun fromJson(reader: JsonReader): Double? {
        return when (reader.peek()) {
            JsonReader.Token.NULL -> {
                reader.nextNull<Unit>()
                null
            }
            JsonReader.Token.NUMBER -> reader.nextDouble()
            JsonReader.Token.STRING -> reader.nextString().trim().toDoubleOrNull()
            else -> {
                reader.skipValue()
                null
            }
        }
    }

    @ToJson
    fun toJson(@FlexibleNumber value: Double?): Double? = value
}

@JsonClass(generateAdapter = true)
data class DeltaProductsResponse(
    val success: Boolean = false,
    val result: List<DeltaProductDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class DeltaProductDto(
    val id: Long = 0L,
    val symbol: String = "",
    val description: String? = null,
    @Json(name = "contract_type") val contractType: String? = null,
    @Json(name = "tick_size") @FlexibleNumber val tickSize: Double? = null,
    @Json(name = "maker_commission_rate") @FlexibleNumber val makerCommissionRate: Double? = null,
    @Json(name = "taker_commission_rate") @FlexibleNumber val takerCommissionRate: Double? = null,
    val state: String? = null,
    @Json(name = "settling_asset") val settlingAsset: DeltaAssetRefDto? = null,
    @Json(name = "quoting_asset") val quotingAsset: DeltaAssetRefDto? = null,
    @Json(name = "underlying_asset") val underlyingAsset: DeltaAssetRefDto? = null
)

@JsonClass(generateAdapter = true)
data class DeltaAssetRefDto(
    val id: Long? = null,
    val symbol: String? = null
)

@JsonClass(generateAdapter = true)
data class DeltaTickerResponse(
    val success: Boolean = false,
    val result: DeltaTickerDto? = null
)

@JsonClass(generateAdapter = true)
data class DeltaTickerDto(
    val symbol: String? = null,
    @Json(name = "mark_price") @FlexibleNumber val markPrice: Double? = null,
    @Json(name = "spot_price") @FlexibleNumber val spotPrice: Double? = null,
    @FlexibleNumber val close: Double? = null,
    @FlexibleNumber val open: Double? = null,
    @FlexibleNumber val high: Double? = null,
    @FlexibleNumber val low: Double? = null,
    @FlexibleNumber val volume: Double? = null,
    @Json(name = "turnover_usd") @FlexibleNumber val turnoverUsd: Double? = null,
    @FlexibleNumber val oi: Double? = null,
    @Json(name = "funding_rate") @FlexibleNumber val fundingRate: Double? = null,
    @Json(name = "mark_change_24h") @FlexibleNumber val markChange24h: Double? = null,
    val quotes: DeltaQuotesDto? = null
)

@JsonClass(generateAdapter = true)
data class DeltaQuotesDto(
    @Json(name = "best_bid") @FlexibleNumber val bestBid: Double? = null,
    @Json(name = "best_ask") @FlexibleNumber val bestAsk: Double? = null,
    @Json(name = "bid_size") @FlexibleNumber val bidSize: Double? = null,
    @Json(name = "ask_size") @FlexibleNumber val askSize: Double? = null
)

@JsonClass(generateAdapter = true)
data class DeltaCandlesResponse(
    val success: Boolean = false,
    val result: List<DeltaCandleDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class DeltaCandleDto(
    val time: Long = 0L,
    @FlexibleNumber val open: Double? = null,
    @FlexibleNumber val high: Double? = null,
    @FlexibleNumber val low: Double? = null,
    @FlexibleNumber val close: Double? = null,
    @FlexibleNumber val volume: Double? = null
)

@JsonClass(generateAdapter = true)
data class DeltaOrderBookResponse(
    val success: Boolean = false,
    val result: DeltaOrderBookDto? = null
)

@JsonClass(generateAdapter = true)
data class DeltaOrderBookDto(
    val buy: List<DeltaOrderBookLevelDto> = emptyList(),
    val sell: List<DeltaOrderBookLevelDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class DeltaOrderBookLevelDto(
    @FlexibleNumber val price: Double? = null,
    @FlexibleNumber val size: Double? = null,
    @FlexibleNumber val depth: Double? = null
)

@JsonClass(generateAdapter = true)
data class DeltaWalletBalanceResponse(
    val success: Boolean = false,
    val result: List<DeltaWalletBalanceDto>? = null
)

@JsonClass(generateAdapter = true)
data class DeltaWalletBalanceDto(
    @Json(name = "asset_symbol") val assetSymbol: String? = null,
    @FlexibleNumber val balance: Double? = null,
    @Json(name = "available_balance") @FlexibleNumber val availableBalance: Double? = null
)
