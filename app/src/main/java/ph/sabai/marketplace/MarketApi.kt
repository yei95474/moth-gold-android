package ph.sabai.marketplace

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant
import java.util.Base64
import java.util.UUID

internal typealias Row = JSONObject
internal fun row(vararg pairs: Pair<String, Any?>) = Row().apply {
    pairs.forEach { (key,value) -> if (value != null) put(key, value) }
}
internal fun Row.s(key: String) = if (isNull(key)) "" else get(key).toString()
internal val Row.id get() = getString("uuid")
internal fun Row.rows(key: String = "items"): List<Row> {
    val array = getJSONArray(key)
    return List(array.length()) { array.getJSONObject(it) }
}
internal fun fresh() = UUID.randomUUID().toString()
internal fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")
internal fun batch(item: Row) = row("items" to JSONArray().put(item))
internal fun Row.active(now: Instant = Instant.now()) =
    s("status") in listOf("active","open") && runCatching { java.time.OffsetDateTime.parse(getString("expires_at")).toInstant() > now }.getOrDefault(false)

internal class Failure(val status: Int, message: String) : Exception(message)
internal fun decodeResponse(response: Row): Row {
    val code = response.getJSONObject("feedback").getString("opCode")
    val data = when (val raw = response.get("data")) {
        is JSONArray -> row("items" to raw)
        is JSONObject -> raw
        else -> throw Failure(0,"Unexpected server response. Refresh before trying again.")
    }
    if (code == "MG-601" || (data.optJSONArray("older")?.length() ?: 0) > 0)
        throw Failure(409,"A newer change or missing record prevented this update. Refresh and check the latest version.")
    if (code !in setOf("MG-000","MG-001","MG-600")) throw Failure(0,"The server declined this request.")
    return data
}
internal fun http(url: String, body: Row? = null, token: String? = null, key: String? = null): Row {
    val c = URL(url).openConnection() as HttpURLConnection
    try {
        c.connectTimeout = 5000
        c.readTimeout = 10000
        c.instanceFollowRedirects = false
        c.useCaches = false
        c.setRequestProperty("Accept","application/json")
        token?.let { c.setRequestProperty("Authorization","Bearer " + it) }
        key?.let { c.setRequestProperty("apikey",it) }
        if (body != null) {
            c.requestMethod = "POST"
            c.doOutput = true
            c.setRequestProperty("Content-Type","application/json")
            c.outputStream.use { it.write(body.toString().toByteArray()) }
        }
        val status = c.responseCode
        if (status !in 200..299) throw Failure(status,when(status) {
            401 -> "Your session expired. Sign in again."
            403 -> "Access denied. Check your verified account, current agreements and the record’s status."
            404 -> "This item is unavailable."
            400,413,422 -> "Check the details and try again."
            else -> "Service unavailable. Check your connection and retry."
        })
        return Row(c.inputStream.bufferedReader().use { it.readText() })
    } finally { c.disconnect() }
}

internal class MarketApi(private val token: String? = null) {
    fun call(path: String, payload: Row? = null): Row {
        require(!path.contains("..") && !path.contains('#'))
        return decodeResponse(http(BuildConfig.API_ORIGIN + "/api/" + path, payload, token))
    }
    fun sync(table: String): List<Row> {
        val result = mutableListOf<Row>()
        var page = 1
        do {
            val data = call("sync/" + table + "?page=" + page++ + "&pageSize=100")
            result.addAll(data.rows().filter { it.isNull("archived_at") })
        } while (data.getBoolean("hasMore"))
        return result
    }
    fun identity(): Identity {
        fun allowed(path: String) = try { call(path); true } catch(e: Failure) {
            if (e.status != 403) throw e
            false
        }
        if (allowed("auth/contributor")) {
            val self = sync("account").single()
            require(self.s("account_role") == "contributor")
            return Identity("contributor",self.id,self.getString("display_name"),self.s("updated_at"))
        }
        for ((table,role) in listOf("staff_role_assignment" to "system_administrator",
            "setting" to "administrator","moderation_action" to "moderator")) {
            if (allowed("sync/" + table + "?page=1&pageSize=1")) return Identity(role)
        }
        throw Failure(403,"Google connected. A linked, active and verified pilot account is required.")
    }
}
internal data class Identity(val role: String = "guest", val id: String = "",val name: String = "",val updatedAt: String = "")

internal const val CALLBACK = "ph.sabai.marketplace://auth/callback"
private const val AUTH = "https://oqzdbnxdonznktlspfnv.supabase.co/auth/v1/"
private const val PUBLIC_KEY = "sb_publishable_wrSOLjhML_TbSLURaqeluQ_GgVyTFF4"
private fun base64url(bytes: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
internal fun challenge(verifier: String) = base64url(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()))
internal class GoogleFlow {
    private val verifier = base64url(ByteArray(48).also { SecureRandom().nextBytes(it) })
    fun start(): String {
        if (!http(AUTH+"settings",key=PUBLIC_KEY).getJSONObject("external").optBoolean("google"))
            throw Failure(403,"Google sign-in is not enabled for this pilot yet.")
        return AUTH+"authorize?provider=google&redirect_to="+encode(CALLBACK)+
            "&code_challenge_method=s256&code_challenge="+challenge(verifier)
    }
    fun finish(code: String): String {
        require(code.isNotBlank())
        return http(AUTH+"token?grant_type=pkce",row("auth_code" to code,"code_verifier" to verifier),
            key=PUBLIC_KEY).getString("access_token")
    }
}
