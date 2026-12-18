package io.github.ponpokoo.mastodonclient.data.repository

import io.github.ponpokoo.mastodonclient.core.network.ApiClientFactory
import io.github.ponpokoo.mastodonclient.data.remote.dto.toDomain
import io.github.ponpokoo.mastodonclient.domain.model.AccountSession
import io.github.ponpokoo.mastodonclient.domain.model.ComposerConfiguration
import io.github.ponpokoo.mastodonclient.domain.model.CustomEmoji
import io.github.ponpokoo.mastodonclient.domain.model.MediaUpload
import io.github.ponpokoo.mastodonclient.domain.model.MediaValidator
import io.github.ponpokoo.mastodonclient.domain.model.UploadedMedia
import java.io.File
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.buffer
import retrofit2.HttpException

internal class TimelineComposerResources(
    private val apiClientFactory: ApiClientFactory,
    private val json: Json,
    private val configurationClock: () -> Long,
) {
    private data class CachedConfiguration(val value: ComposerConfiguration, val fetchedAt: Long)
    private val configurationMutex = Mutex()
    private val configurations = object : LinkedHashMap<String, CachedConfiguration>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedConfiguration>?) = size > 8
    }

    suspend fun getComposerConfiguration(session: AccountSession): Result<ComposerConfiguration> = requestResult {
        configurationMutex.withLock {
            val key = session.instanceUrl.trimEnd('/')
            configurations[key]?.takeIf { configurationClock() - it.fetchedAt < 5 * 60_000 }
                ?.let { return@withLock it.value }
            val api = apiClientFactory.create(session.instanceUrl)
            val configuration = try { api.getInstance() } catch (error: HttpException) {
                if (error.code() != 404) throw error
                api.getLegacyInstance()
            }.configuration
            val result = ComposerConfiguration(
                polls = configuration?.polls.toDomain(),
                maxCharacters = configuration?.statuses?.maxCharacters ?: 500,
                maxMediaAttachments = configuration?.statuses?.maxMediaAttachments
                    ?: configuration?.mediaAttachments?.maxAttachments ?: 4,
                mediaDescriptionLimit = configuration?.mediaAttachments?.descriptionLimit ?: 1_500,
                supportedMimeTypes = configuration?.mediaAttachments?.supportedMimeTypes
                    ?.mapNotNull(MediaValidator::normalizeMimeType)?.toSet(),
            )
            // Missing capabilities and failed requests must remain retryable.
            if (result.supportedMimeTypes != null) configurations[key] = CachedConfiguration(result, configurationClock())
            result
        }
    }

    suspend fun getCustomEmojis(session: AccountSession): Result<List<CustomEmoji>> = requestResult {
        apiClientFactory.create(session.instanceUrl, session.accessToken).getCustomEmojis().map {
            CustomEmoji(it.shortcode, it.url, it.staticUrl, it.category)
        }
    }

    suspend fun uploadMedia(session: AccountSession, upload: MediaUpload): Result<UploadedMedia> = mediaResult {
        val api = apiClientFactory.createForMedia(session.instanceUrl, session.accessToken)
        val source = File(upload.filePath).asRequestBody(upload.mimeType.toMediaType())
        val body = object : okhttp3.RequestBody() {
            override fun contentType() = source.contentType()
            override fun contentLength() = source.contentLength()
            override fun writeTo(sink: okio.BufferedSink) {
                var sent = 0L
                var lastPercent = -1
                val counter = object : okio.ForwardingSink(sink) {
                    override fun write(source: okio.Buffer, byteCount: Long) {
                        super.write(source, byteCount)
                        sent += byteCount
                        val progress = (sent.toFloat() / contentLength().coerceAtLeast(1)).coerceIn(0f, 1f)
                        val percent = (progress * 100).toInt()
                        if (percent != lastPercent) { lastPercent = percent; upload.onProgress(progress) }
                    }
                }
                val buffered = counter.buffer()
                source.writeTo(buffered)
                buffered.flush()
            }
        }
        val file = MultipartBody.Part.createFormData("file", upload.fileName, body)
        val description = upload.description?.takeIf(String::isNotBlank)
            ?.toRequestBody("text/plain".toMediaType())
        val media = api.uploadMedia(file, description)
        UploadedMedia(media.id, media.type, media.previewUrl ?: media.url, media.description, !media.url.isNullOrBlank())
    }

    suspend fun checkMedia(session: AccountSession, id: String): Result<UploadedMedia> = mediaResult {
        val response = apiClientFactory.createForMedia(session.instanceUrl, session.accessToken).getMedia(id)
        if (!response.isSuccessful) throw retrofit2.HttpException(response)
        if (response.code() == 206) {
            response.body()?.close()
            UploadedMedia(id, "", null, null, false)
        }
        else {
            val body = response.body()?.use { it.string() } ?: error("Missing media response")
            val media = json.decodeFromString<io.github.ponpokoo.mastodonclient.data.remote.dto.MediaAttachmentDto>(body)
            UploadedMedia(media.id, media.type, media.previewUrl, media.description, !media.url.isNullOrBlank())
        }
    }

    suspend fun updateMediaDescription(session: AccountSession, id: String, description: String): Result<Unit> = mediaResult {
        apiClientFactory.createForMedia(session.instanceUrl, session.accessToken).updateMediaDescription(id, description)
        Unit
    }

    private suspend fun <T> mediaResult(block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (error: kotlinx.coroutines.CancellationException) {
        throw error
    } catch (error: Exception) {
        Result.failure(error.toRequestException())
    }
}
