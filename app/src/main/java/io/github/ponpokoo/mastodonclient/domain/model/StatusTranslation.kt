package io.github.ponpokoo.mastodonclient.domain.model

data class StatusTranslation(
    val contentHtml: String,
    val language: String?,
    val detectedSourceLanguage: String?,
    val provider: String?,
)
