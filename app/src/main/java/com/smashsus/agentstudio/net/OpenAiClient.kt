package com.smashsus.agentstudio.net

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class ChatMessage(val role: String, val content: String)

data class AgentConfig(
    val baseUrl: String = "",
    val model: String = "",
    val apiKey: String = ""
) {
    val isComplete: Boolean
        get() = baseUrl.isNotBlank() && model.isNotBlank() &&
            (apiKey.isNotBlank() || EndpointUrls.isLocalEndpoint(baseUrl))
}

/** Config for the optional embedding model. Falls back to the chat endpoint and key when unset. */
data class EmbeddingConfig(
    val baseUrl: String = "",
    val model: String = "",
    val apiKey: String = ""
) {
    val isComplete: Boolean
        get() = baseUrl.isNotBlank() && model.isNotBlank() &&
            (apiKey.isNotBlank() || EndpointUrls.isLocalEndpoint(baseUrl))
}

class AgentApiException(message: String) : Exception(message)

object EndpointUrls {
    fun chatCompletions(baseUrl: String): String {
        val trimmed = baseUrl.trim().trimEnd('/')
        if (trimmed.isEmpty()) throw AgentApiException("Add an API endpoint first.")
        val uri = trimmed.toHttpUrlOrNull()
            ?: throw AgentApiException("The API endpoint must start with http:// or https://.")
        if (uri.scheme != "https" && !isLocalHost(uri.host)) {
            throw AgentApiException("Use https:// for remote endpoints. Plain http:// is only allowed for localhost or your local network.")
        }
        val path = uri.encodedPath.trimEnd('/')
        val fullPath = if (path.endsWith("/chat/completions")) path else "$path/chat/completions"
        return uri.newBuilder().encodedPath(fullPath).build().toString()
    }

    /**
     * Resolves the OpenAI-compatible /embeddings URL. Accepts a base URL, a full
     * /chat/completions URL (the chat sibling) or an /embeddings URL.
     */
    fun embeddings(baseUrl: String): String {
        val trimmed = baseUrl.trim().trimEnd('/')
        if (trimmed.isEmpty()) throw AgentApiException("Add an API endpoint first.")
        val uri = trimmed.toHttpUrlOrNull()
            ?: throw AgentApiException("The API endpoint must start with http:// or https://.")
        if (uri.scheme != "https" && !isLocalHost(uri.host)) {
            throw AgentApiException("Use https:// for remote endpoints. Plain http:// is only allowed for localhost or your local network.")
        }
        var path = uri.encodedPath.trimEnd('/')
        if (path.endsWith("/chat/completions")) path = path.removeSuffix("/chat/completions")
        val fullPath = when {
            path.endsWith("/embeddings") -> path
            path.isEmpty() -> "/embeddings"
            else -> "$path/embeddings"
        }
        return uri.newBuilder().encodedPath(fullPath).build().toString()
    }

    fun isLocalEndpoint(baseUrl: String): Boolean {
        val uri = baseUrl.trim().toHttpUrlOrNull() ?: return false
        return uri.scheme == "http" && isLocalHost(uri.host)
    }

    fun isLocalHost(host: String): Boolean {
        val h = host.trim().lowercase().trim('[', ']')
        return h == "localhost" || h == "127.0.0.1" || h == "::1" || h == "10.0.2.2" ||
            h == "host.docker.internal" || h.endsWith(".local") ||
            h.startsWith("192.168.") || h.startsWith("10.") ||
            Regex("^172\\.(1[6-9]|2\\d|3[01])\\.").containsMatchIn(h)
    }

    fun isRemoteHttp(baseUrl: String): Boolean {
        val uri = baseUrl.trim().toHttpUrlOrNull() ?: return false
        return uri.scheme == "http" && !isLocalHost(uri.host)
    }
}

/** Minimal streaming-free client for OpenAI-compatible /chat/completions endpoints. */
class OpenAiClient {
    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .readTimeout(100, TimeUnit.SECONDS)
        .callTimeout(120, TimeUnit.SECONDS)
        .build()

    private val activeCall = AtomicReference<Call?>(null)

    fun cancel() {
        activeCall.getAndSet(null)?.cancel()
    }

    suspend fun complete(config: AgentConfig, messages: List<ChatMessage>): String {
        val url = EndpointUrls.chatCompletions(config.baseUrl)
        val payload = JSONObject()
            .put("model", config.model.trim())
            .put("messages", JSONArray().apply {
                messages.forEach { message ->
                    put(JSONObject().put("role", message.role).put("content", message.content))
                }
            })
            .put("temperature", 0.1)
            .put("stream", false)

        val requestBuilder = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
        if (config.apiKey.isNotBlank()) {
            requestBuilder.header("Authorization", "Bearer ${config.apiKey.trim()}")
        }

        return suspendCancellableCoroutine { continuation ->
            val call = http.newCall(requestBuilder.build())
            activeCall.set(call)
            continuation.invokeOnCancellation {
                call.cancel()
                activeCall.compareAndSet(call, null)
            }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (!continuation.isActive) return
                    val message = if (call.isCanceled()) {
                        "Request cancelled."
                    } else {
                        "Could not reach the model endpoint: ${e.message ?: e.javaClass.simpleName}"
                    }
                    continuation.resumeWithException(AgentApiException(message))
                }

                override fun onResponse(call: Call, response: Response) {
                    try {
                        val raw = response.use { it.body?.string().orEmpty() }
                        if (!response.isSuccessful) {
                            throw AgentApiException(httpErrorMessage(response.code, raw))
                        }
                        val content = parseChatContent(raw)
                        if (content.isBlank()) {
                            throw AgentApiException("The model returned an empty reply.")
                        }
                        if (continuation.isActive) continuation.resume(content)
                    } catch (e: Exception) {
                        if (continuation.isActive) {
                            continuation.resumeWithException(
                                if (e is AgentApiException) e
                                else AgentApiException("Could not read the model reply: ${e.message ?: "unknown error"}")
                            )
                        }
                    }
                }
            })
        }
    }

    /**
     * Embeds one piece of text through POST {baseUrl}/embeddings. Used for loop detection and
     * routine recall; failures are handled by the caller so the agent can run without it.
     */
    suspend fun embed(config: EmbeddingConfig, input: String): FloatArray {
        val url = EndpointUrls.embeddings(config.baseUrl)
        val payload = JSONObject()
            .put("model", config.model.trim())
            .put("input", input)
        val requestBuilder = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
        if (config.apiKey.isNotBlank()) {
            requestBuilder.header("Authorization", "Bearer ${config.apiKey.trim()}")
        }

        return suspendCancellableCoroutine { continuation ->
            val call = http.newCall(requestBuilder.build())
            activeCall.set(call)
            continuation.invokeOnCancellation {
                call.cancel()
                activeCall.compareAndSet(call, null)
            }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (!continuation.isActive) return
                    val message = if (call.isCanceled()) {
                        "Request cancelled."
                    } else {
                        "Could not reach the embedding endpoint: ${e.message ?: e.javaClass.simpleName}"
                    }
                    continuation.resumeWithException(AgentApiException(message))
                }

                override fun onResponse(call: Call, response: Response) {
                    try {
                        val raw = response.use { it.body?.string().orEmpty() }
                        if (!response.isSuccessful) {
                            throw AgentApiException(httpErrorMessage(response.code, raw))
                        }
                        val vector = parseEmbeddings(raw, expected = 1).first()
                        if (continuation.isActive) continuation.resume(vector)
                    } catch (e: Exception) {
                        if (continuation.isActive) {
                            continuation.resumeWithException(
                                if (e is AgentApiException) e
                                else AgentApiException("Could not read the embedding reply: ${e.message ?: "unknown error"}")
                            )
                        }
                    }
                }
            })
        }
    }

    private fun httpErrorMessage(code: Int, raw: String): String {
        val detail = runCatching {
            val json = JSONObject(raw)
            val error = json.opt("error")
            when (error) {
                is JSONObject -> error.optString("message", "")
                is String -> error
                else -> json.optString("message", "")
            }
        }.getOrDefault("").trim().take(280)
        val hint = when (code) {
            401, 403 -> "Check the API key."
            404 -> "Check the endpoint URL and model ID."
            429 -> "Rate limit or quota reached. Try again shortly."
            else -> ""
        }
        return buildString {
            append("Model endpoint returned HTTP ")
            append(code)
            if (detail.isNotEmpty()) append(": ").append(detail)
            if (hint.isNotEmpty()) append(" — ").append(hint)
        }
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        /** Parses OpenAI-compatible embedding vectors from `data[i].embedding`. */
        internal fun parseEmbeddings(raw: String, expected: Int = 1): List<FloatArray> {
            val root = try {
                JSONObject(raw)
            } catch (e: JSONException) {
                throw AgentApiException("The embedding endpoint returned a non-JSON response. Check that the URL points to an OpenAI-compatible API.")
            }
            val data = root.optJSONArray("data")
                ?: throw AgentApiException("The embedding response has no data. Check that the endpoint supports /embeddings and the model ID.")
            if (data.length() < expected) {
                throw AgentApiException("The embedding response returned ${data.length()} vectors, expected $expected.")
            }
            val result = ArrayList<FloatArray>(expected)
            for (i in 0 until expected) {
                val item = data.optJSONObject(i)
                    ?: throw AgentApiException("The embedding response has a malformed data[$i] entry.")
                val arr = item.optJSONArray("embedding")
                    ?: throw AgentApiException("The embedding response is missing data[$i].embedding.")
                if (arr.length() == 0) throw AgentApiException("The embedding response returned an empty vector.")
                val vector = FloatArray(arr.length())
                for (j in 0 until arr.length()) {
                    val value = arr.optDouble(j, Double.NaN)
                    if (value.isNaN() || value.isInfinite()) {
                        throw AgentApiException("The embedding response contains a non-numeric value.")
                    }
                    vector[j] = value.toFloat()
                }
                if (result.isNotEmpty() && vector.size != result[0].size) {
                    throw AgentApiException("The embedding response returned vectors of different sizes.")
                }
                result.add(vector)
            }
            return result
        }

        internal fun parseChatContent(raw: String): String {
            val root = try {
                JSONObject(raw)
            } catch (e: JSONException) {
                throw AgentApiException("The endpoint returned a non-JSON response. Check that the URL points to an OpenAI-compatible API.")
            }
            val choices = root.optJSONArray("choices")
                ?: throw AgentApiException("The response has no choices. Check the endpoint and model ID.")
            if (choices.length() == 0) throw AgentApiException("The response has no choices.")
            val message = choices.optJSONObject(0)?.optJSONObject("message")
                ?: throw AgentApiException("The response is missing choices[0].message.")
            return when (val content = message.opt("content")) {
                is String -> content
                is JSONArray -> buildString {
                    for (i in 0 until content.length()) {
                        val part = content.opt(i)
                        when (part) {
                            is String -> append(part)
                            is JSONObject -> append(part.optString("text", ""))
                        }
                    }
                }
                else -> ""
            }
        }
    }
}
