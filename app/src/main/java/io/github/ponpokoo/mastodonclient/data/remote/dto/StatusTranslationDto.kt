package io.github.ponpokoo.mastodonclient.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class StatusTranslationDto(
    val content: String,
    val language: String? = null,
    @SerialName("detected_source_language") val detectedSourceLanguage: String? = null,
    val provider: String? = null,
)
