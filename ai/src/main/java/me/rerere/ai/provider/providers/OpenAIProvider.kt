/*
 * Emyth
 * 衍生自 RikkaHub (https://github.com/rikkahub/rikkahub)，原作者 RE
 * 本项目基于 GNU AGPL v3 开源，详见根目录 LICENSE 文件
 */

package me.rerere.ai.provider.providers

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import me.rerere.ai.provider.EmbeddingGenerationParams
import me.rerere.ai.provider.EmbeddingGenerationResult
import me.rerere.ai.provider.ImageEditParams
import me.rerere.ai.provider.ImageGenerationParams
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.Provider
import me.rerere.ai.provider.ProviderSetting
import me.rerere.ai.provider.TextGenerationParams
import me.rerere.ai.provider.providers.openai.ChatCompletionsAPI
import me.rerere.ai.provider.providers.openai.ResponseAPI
import me.rerere.ai.ui.ImageAspectRatio
import me.rerere.ai.ui.ImageGenerationItem
import me.rerere.ai.ui.ImageGenerationResult
import me.rerere.ai.ui.MessageChunk
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.util.KeyRoulette
import me.rerere.ai.util.json
import me.rerere.ai.util.mergeCustomBody
import me.rerere.ai.util.toHeaders
import me.rerere.common.http.await
import me.rerere.common.http.getByKey
import okhttp3.MultipartBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.util.Base64

class OpenAIProvider(
    private val client: OkHttpClient,
    context: Context? = null
) : Provider<ProviderSetting.OpenAI> {
    private val keyRoulette = if (context != null) KeyRoulette.lru(context) else KeyRoulette.default()

    private val chatCompletionsAPI = ChatCompletionsAPI(client = client, keyRoulette = keyRoulette)
    private val responseAPI = ResponseAPI(client = client, keyRoulette = keyRoulette)


    override suspend fun listModels(providerSetting: ProviderSetting.OpenAI): List<Model> =
        withContext(Dispatchers.IO) {
            val key = keyRoulette.next(providerSetting.apiKey, providerSetting.id.toString())
            val request = Request.Builder()
                .url("${providerSetting.baseUrl}/models")
                .addHeader("Authorization", "Bearer $key")
                .get()
                .build()

            val response = client.newCall(request).await()
            if (!response.isSuccessful) {
                error("Failed to get models: ${response.code} ${response.body?.string()}")
            }

            val bodyStr = response.body?.string() ?: ""
            val bodyJson = json.parseToJsonElement(bodyStr).jsonObject
            val data = bodyJson["data"]?.jsonArray ?: return@withContext emptyList()

            data.mapNotNull { modelJson ->
                val modelObj = modelJson.jsonObject
                val id = modelObj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null

                Model(
                    modelId = id,
                    displayName = id,
                )
            }
        }

    override suspend fun getBalance(providerSetting: ProviderSetting.OpenAI): String = withContext(Dispatchers.IO) {
        val key = keyRoulette.next(providerSetting.apiKey, providerSetting.id.toString())
        val url = if (providerSetting.balanceOption.apiPath.startsWith("http")) {
            providerSetting.balanceOption.apiPath
        } else {
            "${providerSetting.baseUrl}${providerSetting.balanceOption.apiPath}"
        }
        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $key")
            .get()
            .build()
        val response = client.newCall(request).await()
        if (!response.isSuccessful) {
            error("Failed to get balance: ${response.code} ${response.body?.string()}")
        }

        val bodyStr = response.body.string()
        val bodyJson = json.parseToJsonElement(bodyStr).jsonObject
        val value = bodyJson.getByKey(providerSetting.balanceOption.resultPath)
        val digitalValue = value.toFloatOrNull()
        if(digitalValue != null) {
            "%.2f".format(digitalValue)
        } else {
            value
        }
    }

    override suspend fun streamText(
        providerSetting: ProviderSetting.OpenAI,
        messages: List<UIMessage>,
        params: TextGenerationParams
    ): Flow<MessageChunk> = if (providerSetting.useResponseApi) {
        responseAPI.streamText(
            providerSetting = providerSetting,
            messages = messages,
            params = params
        )
    } else {
        chatCompletionsAPI.streamText(
            providerSetting = providerSetting,
            messages = messages,
            params = params
        )
    }

    override suspend fun generateText(
        providerSetting: ProviderSetting.OpenAI,
        messages: List<UIMessage>,
        params: TextGenerationParams
    ): MessageChunk = if (providerSetting.useResponseApi) {
        responseAPI.generateText(
            providerSetting = providerSetting,
            messages = messages,
            params = params
        )
    } else {
        chatCompletionsAPI.generateText(
            providerSetting = providerSetting,
            messages = messages,
            params = params
        )
    }

    override suspend fun generateEmbedding(
        providerSetting: ProviderSetting.OpenAI,
        params: EmbeddingGenerationParams
    ): EmbeddingGenerationResult = withContext(Dispatchers.IO) {
        require(params.input.isNotEmpty()) { "Embedding input cannot be empty" }

        val key = keyRoulette.next(providerSetting.apiKey, providerSetting.id.toString())
        val requestBody = json.encodeToString(
            buildJsonObject {
                put("model", params.model.modelId)
                if (params.input.size == 1) {
                    put("input", params.input.first())
                } else {
                    putJsonArray("input") {
                        params.input.forEach { add(JsonPrimitive(it)) }
                    }
                }
                params.dimensions?.let { put("dimensions", it) }
            }.mergeCustomBody(params.customBody)
        )

        val request = Request.Builder()
            .url("${providerSetting.baseUrl}/embeddings")
            .headers(params.customHeaders.toHeaders())
            .addHeader("Authorization", "Bearer $key")
            .addHeader("Content-Type", "application/json")
            .post(requestBody.toRequestBody("application/json".toMediaType()))
            .build()

        val response = client.newCall(request).await()
        if (!response.isSuccessful) {
            error("Failed to generate embedding: ${response.code} ${response.body?.string()}")
        }

        val bodyStr = response.body?.string() ?: ""
        val bodyJson = json.parseToJsonElement(bodyStr).jsonObject
        val data = bodyJson["data"]?.jsonArray ?: error("No data in response")
        val model = bodyJson["model"]?.jsonPrimitive?.contentOrNull ?: params.model.modelId

        val embeddings = data.map { embeddingJson ->
            val embeddingArray = embeddingJson.jsonObject["embedding"]?.jsonArray
                ?: error("No embedding in response")
            embeddingArray.map { it.jsonPrimitive.content.toFloat() }
        }

        EmbeddingGenerationResult(
            model = model,
            embeddings = embeddings
        )
    }

    override suspend fun generateImage(
        providerSetting: ProviderSetting,
        params: ImageGenerationParams
    ): ImageGenerationResult = withContext(Dispatchers.IO) {
        require(providerSetting is ProviderSetting.OpenAI) {
            "Expected OpenAI provider setting"
        }

        val key = keyRoulette.next(providerSetting.apiKey, providerSetting.id.toString())

        fun buildBody(size: String, includeResponseFormat: Boolean): String = json.encodeToString(
            buildJsonObject {
                put("model", params.model.modelId)
                put("prompt", params.prompt)
                put("n", params.numOfImages)
                put("size", size)
                if (includeResponseFormat) {
                    put("response_format", "b64_json")
                }
            }
        )

        fun buildCall(body: String): Request = Request.Builder()
            .url("${providerSetting.baseUrl}/images/generations")
            .headers(params.customHeaders.toHeaders())
            .addHeader("Authorization", "Bearer $key")
            .addHeader("Content-Type", "application/json")
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()

        // 标准尺寸优先，被拒就沿候选链降级；兼容各家(硅基流动/中转站/自建)的尺寸白名单
        // 部分服务不认 response_format，报错后去掉该参数重走一遍
        val sizes = imageSizesFor(params.aspectRatio)
        var lastError = ""
        var bodyStr: String? = null

        attempt@ for (includeFmt in listOf(true, false)) {
            for (size in sizes) {
                val response = client.newCall(buildCall(buildBody(size, includeFmt))).await()
                val body = response.body?.string() ?: ""
                if (response.isSuccessful) {
                    bodyStr = body
                    break@attempt
                }
                lastError = "HTTP ${response.code} $body"
                val hint = body.lowercase()
                val formatIssue = hint.contains("response_format") || hint.contains("b64_json")
                if (formatIssue && includeFmt) {
                    continue@attempt
                }
                val sizeIssue = response.code == 400 || response.code == 422 ||
                    hint.contains("size") || hint.contains("dimension") ||
                    hint.contains("像素") || hint.contains("尺寸")
                if (!sizeIssue) {
                    error("Failed to generate image: HTTP ${response.code} $body")
                }
            }
        }

        val finalBody = bodyStr ?: error("Failed to generate image: $lastError")
        ImageGenerationResult(items = parseImageResponse(finalBody))
    }

    override suspend fun editImage(
        providerSetting: ProviderSetting,
        params: ImageEditParams
    ): ImageGenerationResult = withContext(Dispatchers.IO) {
        require(providerSetting is ProviderSetting.OpenAI) {
            "Expected OpenAI provider setting"
        }
        require(params.images.isNotEmpty()) {
            "At least one image is required"
        }

        val key = keyRoulette.next(providerSetting.apiKey, providerSetting.id.toString())
        val imageFieldName = if (params.images.size == 1) "image" else "image[]"

        fun buildRequest(size: String): Request {
            val bodyBuilder = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("model", params.model.modelId)
                .addFormDataPart("prompt", params.prompt)
                .addFormDataPart("n", params.numOfImages.toString())
                .addFormDataPart("size", size)
            params.images.forEach { path ->
                val imageFile = File(path)
                require(imageFile.exists()) {
                    "Image file does not exist: $path"
                }
                require(imageFile.extension.lowercase() in SUPPORTED_EDIT_IMAGE_EXTENSIONS) {
                    "Unsupported image file type for OpenAI edit: ${imageFile.extension}"
                }
                bodyBuilder.addFormDataPart(
                    imageFieldName,
                    imageFile.name,
                    imageFile.asRequestBody(imageFile.imageMediaType().toMediaType())
                )
            }
            return Request.Builder()
                .url("${providerSetting.baseUrl}/images/edits")
                .headers(params.customHeaders.toHeaders())
                .addHeader("Authorization", "Bearer $key")
                .post(bodyBuilder.build())
                .build()
        }

        // 与生成共用同一条尺寸候选链：不认这个尺寸就换下一个
        var lastError = ""
        var bodyStr: String? = null
        for (size in imageSizesFor(params.aspectRatio)) {
            val response = client.newCall(buildRequest(size)).await()
            val body = response.body?.string() ?: ""
            if (response.isSuccessful) {
                bodyStr = body
                break
            }
            lastError = "HTTP ${response.code} $body"
            val hint = body.lowercase()
            val sizeIssue = response.code == 400 || response.code == 422 ||
                hint.contains("size") || hint.contains("dimension") ||
                hint.contains("像素") || hint.contains("尺寸")
            if (!sizeIssue) {
                error("Failed to edit image: HTTP ${response.code} $body")
            }
        }

        val finalBody = bodyStr ?: error("Failed to edit image: $lastError")
        ImageGenerationResult(items = parseImageResponse(finalBody))
    }

    /**
     * 各家生图接口返回结构不一，这里全部兼容：
     * OpenAI:    {"data":[{"b64_json":...} 或 {"url":...}]}
     * 硅基/中转: {"images":[{"url":...}]} / {"data":[{"url":...}]}
     * 其他变体:  {"output":[...]} / {"results":[...]} / 顶层就是数组
     * 元素字段名还有 b64 / base64 / image / image_base64 等写法，
     * 值可能是裸 base64、data URI 或 http 链接。
     */
    private suspend fun parseImageResponse(bodyStr: String): List<ImageGenerationItem> {
        val root = try {
            json.parseToJsonElement(bodyStr)
        } catch (e: Exception) {
            error("Invalid JSON in image response: ${bodyStr.take(500)}")
        }
        val array: JsonArray = when (root) {
            is JsonArray -> root
            is JsonObject -> root["data"] as? JsonArray
                ?: root["images"] as? JsonArray
                ?: root["output"] as? JsonArray
                ?: root["results"] as? JsonArray
                ?: error("No image array (data/images/output/results) in response: ${bodyStr.take(500)}")
            else -> error("Unexpected image response: ${bodyStr.take(500)}")
        }
        if (array.isEmpty()) {
            error("Empty image array in response: ${bodyStr.take(500)}")
        }
        val items = array.mapNotNull { element -> imageItemOf(element) }
        if (items.isEmpty()) {
            error("No usable image in response: ${bodyStr.take(500)}")
        }
        return items
    }

    private suspend fun imageItemOf(element: JsonElement): ImageGenerationItem? {
        val raw = when (element) {
            is JsonObject -> {
                val base64Keys = listOf("b64_json", "b64", "base64", "image_base64", "image")
                base64Keys.firstNotNullOfOrNull { key ->
                    (element[key] as? JsonPrimitive)?.contentOrNull
                } ?: (element["url"] as? JsonPrimitive)?.contentOrNull
            }
            is JsonPrimitive -> element.contentOrNull
            else -> null
        } ?: return null
        val (data, mime) = resolveImagePayload(raw)
        return ImageGenerationItem(data = data, mimeType = mime)
    }

    private suspend fun resolveImagePayload(raw: String): Pair<String, String> {
        val value = raw.trim()
        // data URI: data:image/png;base64,xxxx
        if (value.startsWith("data:", ignoreCase = true)) {
            val comma = value.indexOf(',')
            if (comma in 1 until value.length - 1) {
                val meta = value.substring(5, comma)
                val mime = meta.substringBefore(';').ifBlank { "image/png" }
                return value.substring(comma + 1) to mime
            }
        }
        if (value.startsWith("http", ignoreCase = true)) {
            return downloadImageToBase64(value)
        }
        return value to "image/png"
    }

    private suspend fun downloadImageToBase64(url: String): Pair<String, String> {
        val request = Request.Builder().url(url).build()
        val response = client.newCall(request).await()
        if (!response.isSuccessful) {
            error("Failed to download image: ${response.code}")
        }
        val bytes = response.body?.bytes() ?: ByteArray(0)
        return Base64.getEncoder().encodeToString(bytes) to sniffImageMime(bytes)
    }

    private fun sniffImageMime(bytes: ByteArray): String = when {
        bytes.size > 3 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() -> "image/jpeg"
        bytes.size > 8 && bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() -> "image/png"
        bytes.size > 12 && bytes[0] == 'R'.code.toByte() && bytes[8] == 'W'.code.toByte() -> "image/webp"
        else -> "image/png"
    }

    private fun imageSizesFor(ratio: ImageAspectRatio): List<String> = when (ratio) {
        ImageAspectRatio.LANDSCAPE -> listOf(
            "1536x1024", "1792x1024", "1344x768", "1216x832", "1024x768"
        )
        ImageAspectRatio.PORTRAIT -> listOf(
            "1024x1536", "1024x1792", "768x1344", "832x1216", "768x1024"
        )
        ImageAspectRatio.SQUARE -> listOf("1024x1024", "768x768", "512x512")
    }

    private fun File.imageMediaType(): String = when (extension.lowercase()) {
        "jpg", "jpeg" -> "image/jpeg"
        "webp" -> "image/webp"
        else -> "image/png"
    }

    companion object {
        private val SUPPORTED_EDIT_IMAGE_EXTENSIONS = setOf("png", "jpg", "jpeg", "webp")
    }
}
