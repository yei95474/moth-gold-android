package ph.sabai.marketplace

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class MarketRulesTest {
    private val now=Instant.parse("2026-01-01T00:00:00Z")
    @Test fun searchScopesAndEncodesEachPage() {
        assertEquals("requests?page=2&pageSize=20&q=book+%26+bag&categoryUuid=abc",
            searchPath(Page("Requests",query=" book & bag ",category="abc",number=2)))
        assertThrows(IllegalArgumentException::class.java) { searchPath(Page(query="q".repeat(101))) }
    }
    @Test fun pkceMatchesRfc7636Vector() {
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM",
            challenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"))
    }
    @Test fun expiryExcludesEqualityAndClosedRows() {
        fun active(status: String, seconds: Long)=row("status" to status,"expires_at" to now.plusSeconds(seconds).toString()).active(now)
        assertTrue(row("status" to "active","expires_at" to "2027-01-27T09:27:01.301660+00:00").active(now))
        assertFalse(row("status" to "active","expires_at" to "bad").active(now))
        assertTrue(active("active",1))
        assertTrue(active("open",1))
        assertFalse(active("active",0))
        assertFalse(active("open",-1))
        assertFalse(active("closed",10))
    }
    @Test fun quoteAndPriceValidation() {
        val f=Form("Offer","offers/batch",listOf(Field("price_amount","Price",optional=true)),row("uuid" to "id"))
        assertTrue(f.payload(emptyMap()).rows().single().isNull("price_amount"))
        fun price(text: String)=f.payload(mapOf("price_amount" to text)).rows().single().s("price_amount")
        assertEquals("0.00",price("0.00"))
        assertEquals("9999999999.99",price("9999999999.99"))
        for(v in listOf("-1","1.234","1e2","10000000000","NaN"))
            assertThrows(IllegalArgumentException::class.java) { price(v) }
    }
    @Test fun clockSkewUsesOnlyTheLastObservedVersion() {
        val edit=Form("","sync/offer",fixed=row("uuid" to "id","action" to "close"),lastSeen="2026-01-01T08:00:01+08:00")
        assertEquals("2026-01-01T00:00:01.001Z",edit.payload(emptyMap(),now).rows().single().s("updated_at"))
        assertEquals(now.plusSeconds(2).toString(),edit.payload(emptyMap(),now.plusSeconds(2)).rows().single().s("updated_at"))
    }
    @Test fun lifecycleCommandsHaveNoUnexpectedColumns() {
        val edit=Form("Edit","sync/offer",listOf(Field("title","Title")),row("uuid" to "x","action" to "edit"))
        val item=edit.payload(mapOf("title" to " Paper ","owner_uuid" to "other"),now).rows().single()
        assertEquals(setOf("title","uuid","action","updated_at"),item.keys().asSequence().toSet())
        assertEquals("Paper",item.s("title"))
        val profile=Form("Name","sync/account",listOf(Field("name","Name")),row("uuid" to "z","target" to "self"),command="profile")
        assertThrows(IllegalArgumentException::class.java) { profile.payload(mapOf("name" to "name@domain")) }
        assertEquals("A",profile.payload(mapOf("name" to "A")).rows().single().getJSONObject("data").s("name"))
    }
    @Test fun ratingsExpiryDaysBackupCountsAndTextAreBounded() {
        for((key,invalid) in mapOf("rating" to "6","days" to "3651","records" to "-1","photos" to "1.1",
            "retentionUntil" to now.toString(),"scheduledAt" to "tomorrow","title" to " ")) {
            assertThrows(IllegalArgumentException::class.java) { Form("","",listOf(Field(key,key))).payload(mapOf(key to invalid),now) }
        }
        val f=Form("","",listOf(Field("body","Body",max=1),choice("active","Active","true","false")))
        assertFalse(f.payload(mapOf("active" to "false","body" to "🌿")).getBoolean("active"))
        assertThrows(IllegalArgumentException::class.java) { f.payload(mapOf("active" to "yes","body" to "x")) }
    }
    @Test fun syncConflictsAndOlderRowsNeverReportSuccess() {
        fun result(code: String,data: Any)=decodeResponse(row("feedback" to row("opCode" to code),"data" to data))
        for(code in listOf("MG-601","MG-403","MG-503"))
            assertThrows(Failure::class.java) { result(code,row()) }
        assertThrows(Failure::class.java) { result("MG-600",row("older" to org.json.JSONArray().put(row()))) }
        assertEquals("reply",result("MG-000",org.json.JSONArray().put(row("uuid" to "reply"))).rows().single().id)
    }
}
