package com.inducement.signals.data

import com.inducement.signals.model.Candle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Free, no-API-key Binance public REST client.
 * https://api.binance.com/api/v3/klines
 *
 * NOTE: Binance only has crypto pairs (BTCUSDT, ETHUSDT, ...). For forex/XAUUSD,
 * swap this class for a broker feed (e.g. OANDA) — same Candle model, different fetch.
 */
class BinanceClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    /**
     * @param symbol e.g. "BTCUSDT"
     * @param interval e.g. "1m","5m","15m","1h","4h","1d"
     * @param limit number of candles, max 1000
     */
    suspend fun getKlines(symbol: String, interval: String, limit: Int = 200): List<Candle> =
        withContext(Dispatchers.IO) {
            val url = "https://api.binance.com/api/v3/klines" +
                "?symbol=$symbol&interval=$interval&limit=$limit"
            val request = Request.Builder().url(url).get().build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Binance API error: ${response.code} ${response.message}")
                }
                val body = response.body?.string() ?: throw IOException("Empty response body")
                parseKlines(body)
            }
        }

    private fun parseKlines(json: String): List<Candle> {
        val arr = JSONArray(json)
        val result = ArrayList<Candle>(arr.length())
        for (i in 0 until arr.length()) {
            val k = arr.getJSONArray(i)
            // Binance kline array indices:
            // 0 openTime, 1 open, 2 high, 3 low, 4 close, 5 volume, 6 closeTime
            result.add(
                Candle(
                    openTime = k.getLong(0),
                    open = k.getString(1).toDouble(),
                    high = k.getString(2).toDouble(),
                    low = k.getString(3).toDouble(),
                    close = k.getString(4).toDouble(),
                    volume = k.getString(5).toDouble(),
                    closeTime = k.getLong(6)
                )
            )
        }
        return result
    }
}
