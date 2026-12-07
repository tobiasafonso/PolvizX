package com.example.stancetrees.data.repository

import com.example.stancetrees.data.model.OEmbedResponse
import com.example.stancetrees.data.model.OEmbedResult
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

//------------------------------------------------------------------#
//                       TweetOEmbedService                         #
//----Responsabilidad:----------------------------------------------#
//    - Consultar el endpoint publico oEmbed de X/Twitter de forma  #
//      aislada y controlada para verificar tweets activos          #
//------------------------------------------------------------------#

interface TweetOEmbedService {
    suspend fun fetchOEmbed(tweetId: String): OEmbedResult
}

class HttpTweetOEmbedService(
    private val client: HttpClient,
    private val maxConcurrentRequests: Int = 3
) : TweetOEmbedService {

    private val semaphore = Semaphore(permits = maxConcurrentRequests)

    // Consulta oEmbed con reintentos exponenciales ante errores transitorios o rate limit
    override suspend fun fetchOEmbed(tweetId: String): OEmbedResult {
        val maxAttempts = 3
        var backoffMs = 500L
        var lastResult: OEmbedResult = OEmbedResult.TransientError("No response from X oEmbed")

        for (attempt in 1..maxAttempts) {
            lastResult = executeSingleAttempt(tweetId, backoffMs)
            if (lastResult is OEmbedResult.Success || lastResult is OEmbedResult.Deleted) {
                return lastResult
            }
            if (attempt < maxAttempts) {
                backoffMs *= 2
            }
        }
        return lastResult
    }

    private suspend fun executeSingleAttempt(tweetId: String, backoffMs: Long): OEmbedResult {
        return try {
            semaphore.withPermit {
                val response = client.get("https://publish.twitter.com/oembed") {
                    parameter("url", "https://twitter.com/i/status/$tweetId")
                    parameter("omit_script", "true")
                }
                mapResponse(response.status, response.headers["Retry-After"], backoffMs) {
                    response.body<OEmbedResponse>()
                }
            }
        } catch (e: Exception) {
            delay(backoffMs)
            OEmbedResult.TransientError(e.message ?: "Network error")
        }
    }

    private suspend inline fun mapResponse(
        status: HttpStatusCode,
        retryAfterHeader: String?,
        backoffMs: Long,
        parseBody: () -> OEmbedResponse
    ): OEmbedResult = when (status) {
        HttpStatusCode.OK -> OEmbedResult.Success(parseBody())
        HttpStatusCode.NotFound, HttpStatusCode.Forbidden, HttpStatusCode.BadRequest -> OEmbedResult.Deleted
        HttpStatusCode.TooManyRequests -> {
            val waitTime = retryAfterHeader?.toLongOrNull()?.times(1000L) ?: backoffMs
            delay(waitTime)
            OEmbedResult.TransientError("Rate limit (HTTP 429)")
        }
        else -> {
            delay(backoffMs)
            OEmbedResult.TransientError("Server error (${status.value})")
        }
    }
}
