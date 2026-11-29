package io.github.ponpokoo.mastodonclient.domain.model

/** Conservative defaults when an instance does not publish its poll limits. */
data class PollConfiguration(
    val maxOptions: Int = 4,
    val maxCharactersPerOption: Int = 50,
    val minExpiration: Long = 300,
    val maxExpiration: Long = 604_800,
    val confirmed: Boolean = false,
)

fun String.pollCharacterCount(): Int = codePointCount(0, length)

enum class PollValidationError { OptionCount, BlankOption, OptionTooLong, Duration }

fun PollConfiguration.validationError(options: List<String>, duration: Long): PollValidationError? = when {
    options.isEmpty() -> null
    options.size !in 2..maxOptions -> PollValidationError.OptionCount
    options.any(String::isBlank) -> PollValidationError.BlankOption
    options.any { it.trim().pollCharacterCount() > maxCharactersPerOption } -> PollValidationError.OptionTooLong
    duration !in minExpiration..maxExpiration -> PollValidationError.Duration
    else -> null
}
