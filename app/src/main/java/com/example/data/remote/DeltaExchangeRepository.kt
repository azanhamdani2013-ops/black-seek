package com.example.data.remote

import com.example.BuildConfig
import com.example.domain.model.Candle
import com.example.domain.model.ChartTimeframe
import com.example.security.CredentialVault
import com.example.security.DeltaAuthSigner
import com.example.security.DeltaRegion
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

data class LiveMarketBundle(
    val product: DeltaProductDto,
    val ticker: DeltaTickerDto,
    val currentPrice: Double,
    val candles: List<Candle>,
    val dailyCandles: List<Candle>,
    val h4Candles: List<Candle>,
    val orderBook: DeltaOrderBookDto?,
    val bestBid: Double?,
    val bestAsk: Double?,
    val spreadPct: Double?,
    val takerFeeRate: Double,
    val makerFeeRate: Double,
    val fetchedAtEpochMs: Long
)

sealed interface ConnectionTestResult {
    data class AuthenticatedSuccess(
        val region: DeltaRegion,
        val productCount: Int,
        val balanceSummary: String
    ) : ConnectionTestResult

    data class PublicFeedSuccess(
        val region: DeltaRegion,
        val productCount: Int
    ) : ConnectionTestResult

    data class Failure(val reason: String) : ConnectionTestResult
}

class DeltaExchangeRepository(
    private val vault: CredentialVault
) {
    private val moshi: Moshi = Moshi.Builder()
        .add(FlexibleNumberAdapter())
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val req = chain.request().newBuilder()
                .header("User-Agent", "BlackSeekerAI-Android/1.0")
                .header("Accept", "application/json")
                .build()
            chain.proceed(req)
        }
        .apply {
            if (BuildConfig.DEBUG) {
                val logger = HttpLoggingInterceptor().apply {
                    // NEVER log headers or bodies in a way that could expose secrets
                    level = HttpLoggingInterceptor.Level.BASIC
                }
                addInterceptor(logger)
            }
        }
        .build()

    private fun apiFor(region: DeltaRegion): DeltaApiService {
        return Retrofit.Builder()
            .baseUrl(region.baseUrl)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(DeltaApiService::class.java)
    }

    private val cacheMutex = Mutex()
    private var cachedProductsRegion: DeltaRegion? = null
    private var cachedProducts: List<DeltaProductDto> = emptyList()
    private var productsCachedAtMs: Long = 0L

    private data class CandleCacheEntry(val fetchedAtMs: Long, val candles: List<Candle>)
    private val candleCache = mutableMapOf<String, CandleCacheEntry>()

    suspend fun testAuthenticatedConnection(
        apiKey: String,
        apiSecret: String,
        region: DeltaRegion
    ): ConnectionTestResult = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        val cleanSecret = apiSecret.trim()
        if (cleanKey.isBlank() || cleanSecret.isBlank()) {
            return@withContext ConnectionTestResult.Failure("Please enter both your Delta Exchange API Key and API Secret.")
        }

        try {
            val api = apiFor(region)
            val productsResp = api.getProducts(pageSize = 200)
            if (!productsResp.isSuccessful || productsResp.body()?.success != true) {
                val msg = "Delta Exchange market endpoint returned HTTP ${productsResp.code()}"
                vault.markDisconnected(msg)
                return@withContext ConnectionTestResult.Failure(msg)
            }
            val products = productsResp.body()?.result.orEmpty()
            cacheMutex.withLock {
                cachedProductsRegion = region
                cachedProducts = products
                productsCachedAtMs = System.currentTimeMillis()
            }

            val timestamp = DeltaAuthSigner.currentTimestampSeconds()
            val signature = DeltaAuthSigner.signRequest(
                secret = cleanSecret,
                method = "GET",
                timestamp = timestamp,
                path = "/v2/wallet/balances",
                queryString = "",
                body = ""
            )

            val walletResp = api.getWalletBalances(
                apiKey = cleanKey,
                timestamp = timestamp,
                signature = signature
            )

            if (walletResp.isSuccessful && walletResp.body()?.success == true) {
                val nonZeroAssets = walletResp.body()?.result.orEmpty()
                    .count { (it.balance ?: 0.0) > 0.0 }
                val detail = "${region.label} • Authenticated Read-Only (${products.size} live pairs)"
                vault.saveAuthenticatedConnection(cleanKey, cleanSecret, region, detail)
                ConnectionTestResult.AuthenticatedSuccess(
                    region = region,
                    productCount = products.size,
                    balanceSummary = if (nonZeroAssets > 0) {
                        "Verified ($nonZeroAssets funded wallet asset(s))"
                    } else {
                        "Verified read-only API permissions"
                    }
                )
            } else {
                val errBody = walletResp.errorBody()?.string().orEmpty()
                val reason = when (walletResp.code()) {
                    401 -> "Authentication failed (401): Check API Key, API Secret, or device clock."
                    403 -> "Access denied (403): Ensure Read-Only permissions & IP access allowlist on Delta Exchange."
                    else -> "Delta Exchange auth returned HTTP ${walletResp.code()}: ${errBody.take(140)}"
                }
                vault.markDisconnected(reason)
                ConnectionTestResult.Failure(reason)
            }
        } catch (e: Exception) {
            val reason = "Network error reaching ${region.label}: ${e.localizedMessage ?: "Unknown error"}"
            vault.markDisconnected(reason)
            ConnectionTestResult.Failure(reason)
        }
    }

    suspend fun connectPublicMarketFeed(region: DeltaRegion): ConnectionTestResult =
        withContext(Dispatchers.IO) {
            try {
                val api = apiFor(region)
                val productsResp = api.getProducts(pageSize = 200)
                if (!productsResp.isSuccessful || productsResp.body()?.success != true) {
                    val msg = "Unable to reach ${region.label} API (HTTP ${productsResp.code()})."
                    vault.markDisconnected(msg)
                    return@withContext ConnectionTestResult.Failure(msg)
                }
                val products = productsResp.body()?.result.orEmpty()
                cacheMutex.withLock {
                    cachedProductsRegion = region
                    cachedProducts = products
                    productsCachedAtMs = System.currentTimeMillis()
                }
                val detail = "${region.label} • Public Market Feed (${products.size} live pairs)"
                vault.savePublicFeedConnection(region, detail)
                ConnectionTestResult.PublicFeedSuccess(region, products.size)
            } catch (e: Exception) {
                val reason = "Unable to connect to ${region.label}: ${e.localizedMessage ?: "Network error"}"
                vault.markDisconnected(reason)
                ConnectionTestResult.Failure(reason)
            }
        }

    suspend fun getLiveProducts(forceRefresh: Boolean = false): Result<List<DeltaProductDto>> =
        withContext(Dispatchers.IO) {
            val region = vault.connectionState.value.region
            val now = System.currentTimeMillis()
            cacheMutex.withLock {
                if (!forceRefresh &&
                    cachedProductsRegion == region &&
                    cachedProducts.isNotEmpty() &&
                    now - productsCachedAtMs < 5 * 60_000L
                ) {
                    return@withContext Result.success(cachedProducts)
                }
            }

            return@withContext try {
                val resp = apiFor(region).getProducts(pageSize = 250)
                if (resp.isSuccessful && resp.body()?.success == true) {
                    val list = resp.body()?.result.orEmpty()
                        .filter { it.symbol.isNotBlank() }
                    cacheMutex.withLock {
                        cachedProductsRegion = region
                        cachedProducts = list
                        productsCachedAtMs = System.currentTimeMillis()
                    }
                    Result.success(list)
                } else {
                    Result.failure(IllegalStateException("Delta products API error: HTTP ${resp.code()}"))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun resolveTradingPair(query: String): Result<DeltaProductDto> {
        val productsResult = getLiveProducts()
        val products = productsResult.getOrElse { return Result.failure(it) }
        if (products.isEmpty()) {
            return Result.failure(IllegalStateException("No live trading pairs returned by Delta Exchange."))
        }

        val cleanedTokens = query.uppercase()
            .replace(Regex("[^A-Z0-9\\-_ ]"), " ")
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }

        val stopWords = setOf(
            "ANALYZE", "ANALYSIS", "CHECK", "CHART", "PRICE", "WHAT", "ABOUT",
            "ON", "FOR", "THE", "PLEASE", "ME", "GIVE", "SHOW", "TRADE", "SETUP",
            "PAIR", "COIN", "MARKET", "ICT", "SMC", "TELL", "IS", "LOOKING", "HOW"
        )
        val candidates = cleanedTokens.filterNot { it in stopWords }

        // 1. Exact symbol match
        for (token in candidates) {
            products.firstOrNull { it.symbol.equals(token, ignoreCase = true) }?.let {
                return Result.success(it)
            }
        }

        // 2. Base symbol match like "BTC" -> "BTCUSD" or "BTCUSDT"
        for (token in candidates) {
            val usdMatch = products.firstOrNull {
                it.symbol.equals("${token}USD", ignoreCase = true) ||
                    it.symbol.equals("${token}USDT", ignoreCase = true)
            }
            if (usdMatch != null) return Result.success(usdMatch)

            val prefixMatch = products.firstOrNull {
                it.symbol.startsWith(token, ignoreCase = true) &&
                    (it.contractType == "perpetual_futures" || it.contractType == "spot")
            }
            if (prefixMatch != null) return Result.success(prefixMatch)
        }

        return Result.failure(
            IllegalArgumentException(
                "No matching live trading pair found on Delta Exchange for \"$query\". Try BTCUSD, ETHUSD, SOLUSD, XRPUSD, or DOGEUSD."
            )
        )
    }

    suspend fun fetchCandles(
        symbol: String,
        timeframe: ChartTimeframe
    ): Result<List<Candle>> = withContext(Dispatchers.IO) {
        val region = vault.connectionState.value.region
        val cacheKey = "${region.name}_${symbol}_${timeframe.apiCode}"
        val nowMs = System.currentTimeMillis()
        cacheMutex.withLock {
            val existing = candleCache[cacheKey]
            if (existing != null && nowMs - existing.fetchedAtMs < 20_000L) {
                return@withContext Result.success(existing.candles)
            }
        }

        return@withContext try {
            val endSec = nowMs / 1000L
            val startSec = endSec - (timeframe.durationSeconds * timeframe.lookbackCandles)
            val resp = apiFor(region).getHistoricalCandles(
                resolution = timeframe.apiCode,
                symbol = symbol,
                startEpochSec = startSec,
                endEpochSec = endSec
            )
            if (!resp.isSuccessful || resp.body()?.success != true) {
                return@withContext Result.failure(
                    IllegalStateException("Candle history error for $symbol (${timeframe.apiCode}): HTTP ${resp.code()}")
                )
            }

            val candles = resp.body()?.result.orEmpty()
                .mapNotNull { dto ->
                    val o = dto.open ?: return@mapNotNull null
                    val h = dto.high ?: return@mapNotNull null
                    val l = dto.low ?: return@mapNotNull null
                    val c = dto.close ?: return@mapNotNull null
                    Candle(
                        timeSec = dto.time,
                        open = o,
                        high = h,
                        low = l,
                        close = c,
                        volume = dto.volume ?: 0.0
                    )
                }
                .sortedBy { it.timeSec }

            if (candles.isEmpty()) {
                return@withContext Result.failure(
                    IllegalStateException("Delta Exchange returned zero candles for $symbol on ${timeframe.apiCode}.")
                )
            }

            cacheMutex.withLock {
                candleCache[cacheKey] = CandleCacheEntry(System.currentTimeMillis(), candles)
            }
            Result.success(candles)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchCompleteMarketBundle(
        product: DeltaProductDto,
        timeframe: ChartTimeframe
    ): Result<LiveMarketBundle> = withContext(Dispatchers.IO) {
        val region = vault.connectionState.value.region
        val api = apiFor(region)
        val symbol = product.symbol

        try {
            val tickerResp = api.getTicker(symbol)
            if (!tickerResp.isSuccessful || tickerResp.body()?.success != true || tickerResp.body()?.result == null) {
                return@withContext Result.failure(
                    IllegalStateException("Failed to fetch live ticker for $symbol (HTTP ${tickerResp.code()}).")
                )
            }
            val ticker = tickerResp.body()!!.result!!

            val primaryCandles = fetchCandles(symbol, timeframe)
                .getOrElse { return@withContext Result.failure(it) }

            val dailyCandles = if (timeframe == ChartTimeframe.D1) {
                primaryCandles
            } else {
                fetchCandles(symbol, ChartTimeframe.D1).getOrElse { emptyList() }
            }

            val h4Candles = if (timeframe == ChartTimeframe.H4) {
                primaryCandles
            } else {
                fetchCandles(symbol, ChartTimeframe.H4).getOrElse { emptyList() }
            }

            val orderBook = try {
                val obResp = api.getOrderBook(symbol)
                if (obResp.isSuccessful && obResp.body()?.success == true) obResp.body()?.result else null
            } catch (_: Exception) {
                null
            }

            val currentPrice = ticker.markPrice
                ?: ticker.close
                ?: ticker.spotPrice
                ?: primaryCandles.last().close

            val bestBid = ticker.quotes?.bestBid ?: orderBook?.buy?.firstOrNull()?.price
            val bestAsk = ticker.quotes?.bestAsk ?: orderBook?.sell?.firstOrNull()?.price
            val spreadPct = if (bestBid != null && bestAsk != null && currentPrice > 0.0) {
                ((bestAsk - bestBid) / currentPrice) * 100.0
            } else null

            val takerFee = product.takerCommissionRate ?: 0.0005
            val makerFee = product.makerCommissionRate ?: 0.0002

            Result.success(
                LiveMarketBundle(
                    product = product,
                    ticker = ticker,
                    currentPrice = currentPrice,
                    candles = primaryCandles,
                    dailyCandles = dailyCandles,
                    h4Candles = h4Candles,
                    orderBook = orderBook,
                    bestBid = bestBid,
                    bestAsk = bestAsk,
                    spreadPct = spreadPct,
                    takerFeeRate = takerFee,
                    makerFeeRate = makerFee,
                    fetchedAtEpochMs = System.currentTimeMillis()
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
