package ph.sabai.marketplace

import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class GuestOfferSearchTest {
    @Test
    fun trimsKeywordAndEncodesReservedCharacters() {
        val query = checkNotNull(OfferQuery.fromInput("  bamboo & rattan + café  "))
        assertEquals("bamboo & rattan + café", query.keyword)
        assertEquals(
            "https://example.test/api/offers?page=1&pageSize=20&q=bamboo+%26+rattan+%2B+caf%C3%A9",
            query.url("https://example.test").toASCIIString(),
        )
    }

    @Test
    fun allowsEmptyKeywordAndCountsUnicodeCodePointsAtTheLimit() {
        assertEquals("", OfferQuery.fromInput("   ")?.keyword)
        assertNotNull(OfferQuery.fromInput("🌴".repeat(MAX_QUERY_LENGTH)))
        assertNull(OfferQuery.fromInput("🌴".repeat(MAX_QUERY_LENGTH + 1)))
    }

    @Test
    fun mapsPublicFieldsFromASuccessfulResponse() {
        assertEquals(
            listOf(Offer("offer-1", "Bamboo basket", "Handwoven basket", "Fixture Maker", "Fixture Pilot")),
            parseOffers(
                """
                {
                  "feedback": {"opCode": "MG-000"},
                  "data": {"items": [{
                    "uuid": "offer-1", "title": "Bamboo basket", "description": "Handwoven basket",
                    "owner": {"displayName": "Fixture Maker"}, "pilotArea": {"name": "Fixture Pilot"}
                  }]}
                }
                """.trimIndent(),
            ),
        )
    }

    @Test
    fun treatsAValidEmptyResponseAsNoMatches() {
        assertEquals(
            emptyList<Offer>(),
            parseOffers("""{"feedback":{"opCode":"MG-000"},"data":{"items":[]}}"""),
        )
    }

    @Test
    fun rejectsMalformedAndUnsuccessfulResponses() {
        assertThrows(JSONException::class.java) {
            parseOffers("""{"feedback":{"opCode":"MG-502"},"data":null}""")
        }
        assertThrows(JSONException::class.java) {
            parseOffers("""{"feedback":{"opCode":"MG-000"},"data":{"items":[{"uuid":17}]}}""")
        }
    }
}
