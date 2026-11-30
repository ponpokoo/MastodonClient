package io.github.ponpokoo.mastodonclient.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class InstanceDto(
    val domain: String? = null,
    val title: String? = null,
    val version: String? = null,
    @SerialName("api_versions") val apiVersions: Map<String, Int>? = null,
    val configuration: InstanceConfigurationDto? = null,
    val urls: InstanceUrlsDto? = null,
    @SerialName("fedibird_capabilities") val fedibirdCapabilities: List<String>? = null,
)

@Serializable
data class InstanceUrlsDto(
    val streaming: String? = null,
)

@Serializable
data class InstanceConfigurationDto(
    val vapid: VapidConfigurationDto? = null,
    val statuses: StatusConfigurationDto? = null,
    val polls: PollConfigurationDto? = null,
    @SerialName("media_attachments") val mediaAttachments: MediaConfigurationDto? = null,
    val urls: InstanceUrlsDto? = null,
    val translation: TranslationConfigurationDto? = null,
)

@Serializable
data class TranslationConfigurationDto(val enabled: Boolean? = null)

@Serializable
data class VapidConfigurationDto(
    @SerialName("public_key") val publicKey: String? = null,
)

@Serializable
data class PollConfigurationDto(
    @SerialName("max_options") val maxOptions: Int? = null,
    @SerialName("max_characters_per_option") val maxCharactersPerOption: Int? = null,
    @SerialName("min_expiration") val minExpiration: Long? = null,
    @SerialName("max_expiration") val maxExpiration: Long? = null,
)

@Serializable
data class StatusConfigurationDto(
    @SerialName("max_characters") val maxCharacters: Int? = null,
    @SerialName("max_media_attachments") val maxMediaAttachments: Int? = null,
)

@Serializable
data class MediaConfigurationDto(
    @SerialName("max_attachments") val maxAttachments: Int? = null,
    @SerialName("description_limit") val descriptionLimit: Int? = null,
    @SerialName("supported_mime_types") val supportedMimeTypes: List<String>? = null,
)
