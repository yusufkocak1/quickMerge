package com.quickmerge.app.data.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.Credentials
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

class ApiException(val code: Int, message: String) : IOException(message)

val json = Json { ignoreUnknownKeys = true; isLenient = true; explicitNulls = false }

class HttpClient(baseUrl: String, username: String, token: String, options: ConnectionOptions = ConnectionOptions()) {

    val base: HttpUrl = baseUrl.trimEnd('/').toHttpUrl()

    private val authHeader: String =
        if (username.isBlank()) "Bearer $token" else Credentials.basic(username, token)

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .applyClientCertificate(options)
        .addInterceptor { chain ->
            val builder = chain.request().newBuilder()
            options.extraHeaders.forEach { (name, value) -> builder.header(name, value) }
            builder
                .header("Authorization", authHeader)
                .header("Accept", "application/json")
                .header("X-Atlassian-Token", "no-check")
            chain.proceed(builder.build())
        }
        .build()

    fun url(path: String, query: Map<String, Any?> = emptyMap()): HttpUrl {
        val builder = base.newBuilder()
        path.trim('/').split('/').filter { it.isNotEmpty() }.forEach { builder.addPathSegment(it) }
        query.forEach { (k, v) -> if (v != null) builder.addQueryParameter(k, v.toString()) }
        return builder.build()
    }

    suspend fun get(url: HttpUrl): JsonElement = execute(Request.Builder().url(url).get().build()) { parse(it) }

    suspend fun getText(url: HttpUrl): String = execute(Request.Builder().url(url).get().build()) { it.body?.string().orEmpty() }

    suspend fun getRaw(url: HttpUrl): Response = withContext(Dispatchers.IO) {
        client.newCall(Request.Builder().url(url).get().build()).execute()
    }

    suspend fun send(method: String, url: HttpUrl, body: JsonElement? = null): JsonElement {
        val requestBody = (body ?: JsonObject(emptyMap())).toString().toRequestBody(JSON_TYPE)
        val request = Request.Builder().url(url).method(
            method,
            if (method == "DELETE" && body == null) null else requestBody
        ).build()
        return execute(request) { parse(it) }
    }

    private fun parse(response: Response): JsonElement {
        val text = response.body?.string().orEmpty()
        return if (text.isBlank()) JsonObject(emptyMap()) else json.parseToJsonElement(text)
    }

    private suspend fun <T> execute(request: Request, block: (Response) -> T): T = withContext(Dispatchers.IO) {
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw ApiException(response.code, errorMessage(response))
            }
            block(response)
        }
    }

    private fun errorMessage(response: Response): String {
        val text = runCatching { response.body?.string() }.getOrNull().orEmpty()
        val parsed = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
        val message = parsed?.let { obj ->
            obj["errors"]?.let { it as? JsonArray }?.firstOrNull()?.obj?.str("message")
                ?: obj["error"]?.obj?.str("message")
                ?: obj.str("message")
        }
        return when {
            message != null -> message
            response.code == 401 -> "Kimlik doğrulama başarısız (401). Token'ı kontrol edin."
            response.code == 403 -> "Bu işlem için yetkiniz yok (403)."
            response.code == 404 -> "Bulunamadı (404)."
            else -> "Sunucu hatası: HTTP ${response.code}"
        }
    }

    companion object {
        private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}

val JsonElement?.obj: JsonObject? get() = this as? JsonObject
val JsonElement?.arr: List<JsonElement> get() = (this as? JsonArray) ?: emptyList()

fun JsonObject?.o(key: String): JsonObject? = this?.get(key) as? JsonObject
fun JsonObject?.a(key: String): List<JsonElement> = (this?.get(key) as? JsonArray) ?: emptyList()
fun JsonObject?.str(key: String): String? = (this?.get(key) as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull
fun JsonObject?.long(key: String): Long? = (this?.get(key) as? JsonPrimitive)?.longOrNull
fun JsonObject?.int(key: String): Int? = (this?.get(key) as? JsonPrimitive)?.intOrNull
fun JsonObject?.bool(key: String): Boolean? = (this?.get(key) as? JsonPrimitive)?.booleanOrNull
