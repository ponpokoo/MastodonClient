package io.github.ponpokoo.mastodonclient.data.repository

import io.github.ponpokoo.mastodonclient.data.local.decodeHomeStatus
import io.github.ponpokoo.mastodonclient.data.remote.dto.StatusDto
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StatusLanguageMappingTest {
    private val original = Json.decodeFromString<StatusDto>(
        """{"id":"original","created_at":"now","account":{"id":"author","username":"author","acct":"author"}}""",
    )

    @Test fun boostedStatusUsesTheOriginalLanguageAndRetainsItInTheHomeCache() {
        val boost = original.copy(id = "boost", language = "ja", reblog = original.copy(language = "zh-Hant"))
        val mapped = boost.toDomain()

        assertEquals("zh-Hant", mapped.language)
        assertEquals(mapped, decodeHomeStatus(Json.encodeToString(mapped)))
        assertNull(boost.copy(reblog = original).toDomain().language)
    }

    @Test fun homeCacheFromBeforeLanguageWasStoredDecodesWithoutALanguage() {
        val payload = Json.encodeToString(original.toDomain())
        assertEquals(original.toDomain(), decodeHomeStatus(payload))
    }
}
