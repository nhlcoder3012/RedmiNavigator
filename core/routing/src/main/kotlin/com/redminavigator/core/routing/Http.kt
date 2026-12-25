package com.redminavigator.core.routing

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.logging.Logger
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal val json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    explicitNulls = false
    coerceInputValues = true
}

fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(10, TimeUnit.SECONDS)
    .readTimeout(20, TimeUnit.SECONDS)
    .callTimeout(30, TimeUnit.SECONDS)
    .retryOnConnectionFailure(true)
    .build()

internal class HttpResult(val code: Int, val body: String)

private val log: Logger = Logger.getLogger("RedmiNavigator.Http")

/**
 * Runs a request with retry for network errors, 429 and 5xx (exponential backoff).
 * Never logs the full URL, which contains the API key.
 */
internal suspend fun OkHttpClient.executeWithRetry(
    request: Request,
    attempts: Int = 3,
    baseDelayMillis: Long = 800,
): HttpResult {
    var last: Throwable? = null
    for (i in 0 until attempts) {
        try {
            val result = withContext(Dispatchers.IO) { newCall(request).await() }
            if (result.code == 429 || result.code >= 500) {
                last = RoutingException("Máy chủ bận (HTTP ${result.code})")
                log.warning("HTTP ${result.code} from ${request.url.host}${request.url.encodedPath}, attempt ${i + 1}")
            } else {
                return result
            }
        } catch (c: CancellationException) {
            throw c
        } catch (e: IOException) {
            last = RoutingException("Không kết nối được máy chủ. Kiểm tra mạng.", e)
            log.warning("Network error ${request.url.host}: ${e.javaClass.simpleName}, attempt ${i + 1}")
        }
        if (i < attempts - 1) delay(baseDelayMillis shl i)
    }
    throw last ?: RoutingException("Lỗi không xác định")
}

private suspend fun Call.await(): HttpResult = suspendCancellableCoroutine { cont ->
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (!cont.isCancelled) cont.resumeWithException(e)
        }

        override fun onResponse(call: Call, response: Response) {
            val result = response.use { HttpResult(it.code, it.body.string()) }
            cont.resume(result)
        }
    })
    cont.invokeOnCancellation { runCatching { cancel() } }
}
