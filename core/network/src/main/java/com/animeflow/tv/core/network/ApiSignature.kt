package com.animeflow.tv.core.network

import android.util.Base64
import com.animeflow.tv.core.model.FlowToken
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicLong

data class AnimeFlowCredentials(
    val appId: String,
    val secret: String,
)

/**
 * Exact port of lib/core/network/core/api_signature.dart:
 * `X-Signature = Base64(SHA-256(appId + timestampSeconds + normalizedPath + secret))`.
 */
object ApiSignature {
    fun normalizePath(path: String): String {
        if (path.isEmpty()) return "/"
        return if (path.startsWith("/")) path else "/$path"
    }

    fun generateSignature(
        appId: String,
        secret: String,
        path: String,
        timestampSeconds: Long,
        base64Encoder: (ByteArray) -> String = { bytes ->
            Base64.encodeToString(bytes, Base64.NO_WRAP)
        },
    ): String {
        val signPath = normalizePath(path)
        val raw = "$appId$timestampSeconds$signPath$secret"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return base64Encoder(digest)
    }

    fun buildHeaders(
        credentials: AnimeFlowCredentials,
        path: String,
        timestampSeconds: Long = System.currentTimeMillis() / 1000L,
        base64Encoder: (ByteArray) -> String = { bytes ->
            Base64.encodeToString(bytes, Base64.NO_WRAP)
        },
    ): Map<String, String> {
        val signPath = normalizePath(path)
        return mapOf(
            "X-Auth" to "1",
            "X-AppId" to credentials.appId,
            "X-Timestamp" to timestampSeconds.toString(),
            "X-Signature" to generateSignature(
                appId = credentials.appId,
                secret = credentials.secret,
                path = signPath,
                timestampSeconds = timestampSeconds,
                base64Encoder = base64Encoder,
            ),
        )
    }
}

interface FlowTokenStore {
    suspend fun getToken(): FlowToken?
    suspend fun saveToken(token: FlowToken)
    suspend fun clearToken()
}

/**
 * Signs every AnimeFlow API request and attaches Authorization when logged in.
 */
class FlowSignatureInterceptor(
    private val credentials: AnimeFlowCredentials,
    private val tokenStore: FlowTokenStore,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val path = original.url.encodedPath
        val skipSign = original.header(HEADER_SKIP_SIGN) == "1" || path == "/api/oauth/callback"
        val skipToken = original.header(HEADER_SKIP_TOKEN) == "1"

        val builder = original.newBuilder()
            .removeHeader(HEADER_SKIP_SIGN)
            .removeHeader(HEADER_SKIP_TOKEN)

        if (!skipSign) {
            ApiSignature.buildHeaders(credentials, path).forEach { (k, v) ->
                builder.header(k, v)
            }
        }

        if (!skipToken && original.header("Authorization").isNullOrEmpty()) {
            val token = runBlocking { tokenStore.getToken() }
            if (token != null && token.accessToken.isNotBlank()) {
                builder.header("Authorization", "${token.tokenType} ${token.accessToken}")
            }
        }

        return chain.proceed(builder.build())
    }

    companion object {
        const val HEADER_SKIP_SIGN = "X-Internal-Skip-Sign"
        const val HEADER_SKIP_TOKEN = "X-Internal-Skip-Token"
    }
}

/**
 * Single-flight FlowToken refresh interceptor matching flow_refresh_token_interceptor.dart:
 * - Refreshes on HTTP 401 or business code 401 with `authReason == "access_token_expired"`.
 * - Shares one refresh across concurrent requests and protects against logout races via generation.
 * - Retries `/api/v1/presence/` endpoints anonymously if refresh fails.
 */
class FlowTokenRefreshInterceptor(
    private val credentials: AnimeFlowCredentials,
    private val tokenStore: FlowTokenStore,
    private val refreshClient: OkHttpClient,
    private val json: Json,
    private val baseUrl: String = NetworkEndpoints.ANIME_FLOW_BASE_URL,
    private val onSessionExpired: () -> Unit = {},
) : Interceptor {

    private val mutex = Mutex()
    private val generation = AtomicLong(0L)

    fun invalidatePendingRefresh() {
        generation.incrementAndGet()
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val response = chain.proceed(request)

        val path = request.url.encodedPath
        if (shouldSkip(request, path) || request.header("Authorization").isNullOrEmpty()) {
            return response
        }

        val contentType = response.header("Content-Type").orEmpty()
        if (!contentType.contains("application/json", ignoreCase = true) && response.code != 401) {
            return response
        }

        val bodyPeek = runCatching { response.peekBody(64 * 1024).string() }.getOrNull()
        val (businessCode, authReason) = parseAuthFailure(bodyPeek)
        val isAccessExpired = (response.code == 401 || businessCode == 401) &&
            authReason == "access_token_expired"
        if (!isAccessExpired) {
            return response
        }

        val refreshed = runBlocking { refreshTokenSingleFlight(request) }
        if (refreshed) {
            val newToken = runBlocking { tokenStore.getToken() }
            if (newToken != null && newToken.accessToken.isNotBlank()) {
                response.close()
                return chain.proceed(resignRequest(request, "${newToken.tokenType} ${newToken.accessToken}"))
            }
        }

        if (path.startsWith("/api/v1/presence/")) {
            response.close()
            return chain.proceed(resignRequest(request, authorization = null))
        }

        return response
    }

    private fun shouldSkip(request: Request, path: String): Boolean {
        if (request.header(HEADER_RETRIED) == "1") return true
        return path.contains("/account/refresh") ||
            path.contains("/account/email/login") ||
            path.contains("/account/oauth/bangumi/login") ||
            path.contains("/account/logout") ||
            path.contains("/account/register")
    }

    private fun parseAuthFailure(body: String?): Pair<Int?, String?> {
        if (body.isNullOrBlank()) return null to null
        return runCatching {
            val obj = json.parseToJsonElement(body).jsonObject
            val code = obj["code"]?.jsonPrimitive?.intOrNull
            val reason = obj["authReason"]?.jsonPrimitive?.content
            code to reason
        }.getOrDefault(null to null)
    }

    private suspend fun refreshTokenSingleFlight(failedRequest: Request): Boolean = mutex.withLock {
        val gen = generation.get()
        val current = tokenStore.getToken() ?: return false
        val failedAuth = failedRequest.header("Authorization")
        if (failedAuth != "${current.tokenType} ${current.accessToken}") {
            return true
        }
        if (current.refreshToken.isBlank()) {
            clearIfCurrent(current, gen)
            return false
        }

        val refreshPath = "/api/v1/account/refresh"
        val payload = """{"refreshToken":"${current.refreshToken}"}"""
        val reqBuilder = Request.Builder()
            .url(baseUrl.trimEnd('/') + refreshPath)
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
        ApiSignature.buildHeaders(credentials, refreshPath).forEach { (k, v) ->
            reqBuilder.header(k, v)
        }

        return runCatching {
            refreshClient.newCall(reqBuilder.build()).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val root = json.parseToJsonElement(raw).jsonObject
                val code = root["code"]?.jsonPrimitive?.intOrNull ?: resp.code
                val reason = root["authReason"]?.jsonPrimitive?.content
                if (code == 401 && reason == "refresh_token_invalid") {
                    clearIfCurrent(current, gen)
                    return false
                }
                if (code != 200) return false
                val dataElem = root["data"] ?: return false
                val newToken = json.decodeFromJsonElement(FlowToken.serializer(), dataElem)
                if (generation.get() != gen) return false
                tokenStore.saveToken(newToken)
                true
            }
        }.getOrDefault(false)
    }

    private suspend fun clearIfCurrent(old: FlowToken, gen: Long) {
        val now = tokenStore.getToken()
        if (generation.get() == gen &&
            now?.sessionId == old.sessionId &&
            now?.refreshToken == old.refreshToken
        ) {
            tokenStore.clearToken()
            onSessionExpired()
        }
    }

    private fun resignRequest(original: Request, authorization: String?): Request {
        val builder = original.newBuilder()
            .header(HEADER_RETRIED, "1")
        if (original.header("X-Signature") != null) {
            ApiSignature.buildHeaders(credentials, original.url.encodedPath).forEach { (k, v) ->
                builder.header(k, v)
            }
        }
        if (authorization != null) {
            builder.header("Authorization", authorization)
        } else {
            builder.removeHeader("Authorization")
        }
        return builder.build()
    }

    companion object {
        private const val HEADER_RETRIED = "X-Internal-Flow-Retried"
    }
}
