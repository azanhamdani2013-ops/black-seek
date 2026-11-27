package com.example.data.remote

import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Path
import retrofit2.http.Query

interface DeltaApiService {

    @GET("v2/products")
    suspend fun getProducts(
        @Query("contract_types") contractTypes: String? = null,
        @Query("states") states: String? = "live",
        @Query("page_size") pageSize: Int? = 200
    ): Response<DeltaProductsResponse>

    @GET("v2/tickers/{symbol}")
    suspend fun getTicker(
        @Path("symbol") symbol: String
    ): Response<DeltaTickerResponse>

    @GET("v2/history/candles")
    suspend fun getHistoricalCandles(
        @Query("resolution") resolution: String,
        @Query("symbol") symbol: String,
        @Query("start") startEpochSec: Long,
        @Query("end") endEpochSec: Long
    ): Response<DeltaCandlesResponse>

    @GET("v2/l2orderbook/{symbol}")
    suspend fun getOrderBook(
        @Path("symbol") symbol: String
    ): Response<DeltaOrderBookResponse>

    @GET("v2/wallet/balances")
    suspend fun getWalletBalances(
        @Header("api-key") apiKey: String,
        @Header("timestamp") timestamp: String,
        @Header("signature") signature: String
    ): Response<DeltaWalletBalanceResponse>
}
