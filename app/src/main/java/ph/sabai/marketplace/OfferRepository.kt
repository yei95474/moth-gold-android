package ph.sabai.marketplace

import org.json.JSONException
import org.json.JSONObject


import java.net.URI
import java.net.URLEncoder

internal data class Offer(
    val uuid: String,
    val title: String,
    val description: String,
    val owner: String,
    val area: String,
)

internal const val MAX_QUERY_LENGTH = 100

internal class OfferQuery private constructor(val keyword: String) {
    fun url(origin: String): URI {
        val encoded = URLEncoder.encode(keyword, "UTF-8")
        return URI.create("$origin/api/offers?page=1&pageSize=20&q=$encoded")
    }

    companion object {
        fun fromInput(input: String): OfferQuery? {
            val keyword = input.trim()
            if (keyword.codePointCount(0, keyword.length) > MAX_QUERY_LENGTH) return null
            return OfferQuery(keyword)
        }
    }
}

internal fun parseOffers(body: String): List<Offer> {
    val envelope = JSONObject(body)
    if (envelope.getJSONObject("feedback").getString("opCode") != "MG-000") {
        throw JSONException("Unexpected offer response code")
    }

    return validateListings(envelope.getJSONObject("data"))
}

internal fun validateListings(data: Row): List<Offer> {
    val items = data.getJSONArray("items")
    return List(items.length()) { index ->
        val item = items.getJSONObject(index)
        Offer(
            uuid = item.requiredText("uuid"),
            title = item.requiredText("title"),
            description = item.requiredText("description"),
            owner = item.getJSONObject("owner").requiredText("displayName"),
            area = item.getJSONObject("pilotArea").requiredText("name"),
        )
    }
}

private fun JSONObject.requiredText(key: String): String =
    get(key) as? String ?: throw JSONException("Expected text for $key")
