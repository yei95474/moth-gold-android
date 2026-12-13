package ph.sabai.marketplace

import org.junit.Assert.*
import org.junit.Test
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.Callable

/** Requires a fresh postgres_fixture.py database mapped to the emulator's test port. */
class DatabaseJourneyTest {
    private fun id(n: Long)=UUID(0,n).toString()
    private val maker=MarketApi("maker")
    private val buyer=MarketApi("buyer")
    private val third=MarketApi("third")
    private val mod=MarketApi("moderator")
    private val admin=MarketApi("administrator")
    private val system=MarketApi("system_administrator")
    private fun denied(block:()->Unit) {
        try { block(); fail("Expected an access denial") }
        catch(e: Failure) { assertEquals(403,e.status) }
    }
    private fun publish(client: MarketApi,kind: String): String {
        val key=fresh()
        val item=row("uuid" to key,"title" to "Bamboo "+kind,"description" to "Campus supply","category_uuid" to id(8))
        if(kind!="request") item.put("kind",kind)
        val result=client.call(if(kind=="request") "requests/batch" else "offers/batch",batch(item))
        assertEquals(1,result.getInt("created"))
        return key
    }
    private fun accept(client: MarketApi) {
        for(type in listOf("terms","community_rules")) {
            val policy=client.fetch(Page("Policy",type),client.identity()).detail
            client.call("policies/"+policy.id+"/accept",row())
        }
    }
    @Test fun pilot() {
        check(BuildConfig.API_ORIGIN=="http://127.0.0.1:19781")
        val me=maker.identity()
        val them=buyer.identity()
        assertEquals(id(1),me.id)
        assertEquals("moderator",mod.identity().role)
        assertEquals("administrator",admin.identity().role)
        assertEquals("system_administrator",system.identity().role)
        denied { publish(maker,"good") }
        listOf(maker,buyer,third).forEach { accept(it) }
        val name=Form("Edit","sync/account",listOf(Field("name","Display name")),row("uuid" to fresh(),"target" to me.id),command="profile",lastSeen=me.updatedAt)
        maker.call(name.path,name.payload(mapOf("name" to "Campus maker")))
        assertEquals("Campus maker",maker.identity().name)
        val expired=maker.sync("offer").single { it.id==id(14) }
        assertFalse(expired.active())
        val renew=row("available" to true,"expectedExpiry" to expired.s("expires_at"))
        maker.call("offers/"+expired.id+"/renew",renew)
        denied { maker.call("offers/"+expired.id+"/renew",renew) }
        val image=android.graphics.Bitmap.createBitmap(24,24,android.graphics.Bitmap.Config.ARGB_8888)
        val out=java.io.ByteArrayOutputStream()
        image.compress(android.graphics.Bitmap.CompressFormat.JPEG,85,out)
        val photo="offers/"+expired.id+"/photo"
        val jpeg=row("jpeg" to java.util.Base64.getEncoder().encodeToString(out.toByteArray()))
        denied { buyer.call(photo,jpeg) }
        assertEquals(maker.call(photo,jpeg).id,MarketApi().call(photo).id)
        assertTrue(MarketApi().fetch(Page(),Identity()).items.none { it.s("title").startsWith("Bamboo") })
        assertEquals("Books", MarketApi().call("categories").rows().single().s("name"))
        val good=publish(maker,"good")
        val service=publish(maker,"service")
        val request=publish(buyer,"request")
        val editable=publish(maker,"service")
        val change=Form("Edit","sync/offer",listOf(Field("title","Title")),row("uuid" to editable,"action" to "edit"),lastSeen=maker.sync("offer").single { it.id==editable }.s("updated_at"))
        val update=change.payload(mapOf("title" to "Edited"))
        denied { buyer.call(change.path,update) }
        maker.call(change.path,update)
        assertEquals("Edited",maker.sync("offer").single { it.id==editable }.s("title"))
        val close=Form("Close","sync/offer",fixed=row("uuid" to editable,"action" to "close"),lastSeen=maker.sync("offer").single { it.id==editable }.s("updated_at"))
        maker.call(close.path,close.payload(emptyMap()))
        assertEquals("closed",maker.sync("offer").single { it.id==editable }.s("status"))
        val search=Page(query="Bamboo",category=id(8))
        assertTrue(MarketApi().fetch(search,Identity()).items.any { it.id==good })
        maker.call("requests/"+request+"/replies",row("offerUuid" to good))
        assertEquals(good,buyer.fetch(Page("Replies",request),them)["offers"].first().id)
        assertEquals(good,MarketApi().call("offers/"+good).id)
        val categoryPath="actions/category/"+id(8)
        admin.call(categoryPath,row("name" to "Books","active" to false))
        assertFalse(MarketApi().call("categories").rows().single().getBoolean("is_active"))
        assertTrue(buyer.fetch(Page("Replies",request),them).items.single().getBoolean("available"))
        assertTrue(MarketApi().fetch(search,Identity()).items.any { it.id==good })
        admin.call(categoryPath,row("name" to "Books","active" to true))
        denied { third.call("actions/replies/"+request) }
        val thread=buyer.call("offers/"+good+"/conversation",row()).id
        assertEquals(thread,buyer.call("offers/"+good+"/conversation",row()).id)
        val key=fresh()
        buyer.call("conversations/"+thread+"/messages",row("uuid" to key,"body" to "Meet on campus"))
        assertTrue(third.sync("message").isEmpty())
        assertEquals(1,maker.fetch(Page("Inbox"),me).detail.getInt("unread"))
        maker.call("messages/"+key+"/read",row())
        assertEquals(0,maker.fetch(Page("Inbox"),me).detail.getInt("unread"))
        fun open(t: String): String {
            val xid=fresh()
            buyer.call("conversations/"+t+"/exchanges",row("uuid" to xid))
            return xid
        }
        fun confirm(client: MarketApi,x: String) = client.call("exchanges/"+x+"/confirm",row())
        val exchange=open(thread)
        confirm(buyer,exchange)
        val chat=Page("Conversation",thread)
        assertEquals("pending",maker.fetch(chat,me)["exchange"].single().s("status"))
        denied { buyer.call("exchanges/"+exchange+"/review",row("rating" to 4)) }
        confirm(maker,exchange)
        assertEquals("completed",maker.fetch(chat,me)["exchange"].single().s("status"))
        val submitted=buyer.call("exchanges/"+exchange+"/review",row("rating" to 5,"body" to "Helpful"))
        assertEquals(5,buyer.fetch(Page("Reviews",me.id),them).items.single().getInt("rating"))
        assertEquals(submitted.id,buyer.call("exchanges/"+exchange+"/review",row("rating" to 1)).id)
        assertEquals(5,buyer.fetch(Page("Reviews",me.id),them).items.single().getInt("rating"))
        assertFalse(MarketApi().fetch(search,Identity()).items.any { it.id==good })
        try {
            MarketApi().call("offers/"+good)
            fail("Closed offer must be hidden from direct lookup")
        } catch (e: Failure) { assertEquals(404,e.status) }
        admin.call(categoryPath,row("name" to "Books","active" to false))
        assertFalse(buyer.fetch(Page("Replies",request),them).items.single().getBoolean("available"))
        admin.call(categoryPath,row("name" to "Books","active" to true))
        val second=buyer.call("offers/"+service+"/conversation",row()).id
        val cancelled=open(second)
        maker.call("exchanges/"+cancelled+"/cancel",row())
        val concurrent=open(second)
        val pool=Executors.newFixedThreadPool(2)
        try { pool.invokeAll(listOf(buyer,maker).map { client -> Callable { confirm(client,concurrent) } }).forEach { it.get() } }
        finally { pool.shutdownNow() }
        assertEquals("completed",buyer.sync("exchange").single { it.id==concurrent }.s("status"))
        assertTrue(maker.sync("offer").single { it.id==service }.active())
        val closed=Form("Close","sync/request",fixed=row("uuid" to request,"action" to "close"),lastSeen=buyer.sync("request").single { it.id==request }.s("updated_at"))
        buyer.call(closed.path,closed.payload(emptyMap()))
        assertEquals("closed",buyer.sync("request").single { it.id==request }.s("status"))
        val pending=open(second)
        maker.call("actions/block/"+them.id,row())
        assertEquals("cancelled",buyer.sync("exchange").single { it.id==pending }.s("status"))
        denied { open(second) }
        maker.call("actions/unblock/"+them.id,row())
        val report=fresh()
        maker.call("actions/report/"+key,row("type" to "message","reason" to "spam","uuid" to report))
        denied { mod.call("actions/evidence/"+report) }
        mod.call("actions/claim/"+report,row())
        assertEquals("Meet on campus",mod.call("actions/evidence/"+report).s("body"))
        mod.call("actions/remove/"+report,row("reason" to "Fixture violation"))
        assertFalse(maker.sync("message").any { it.id==key })
        val case=fresh()
        maker.call("actions/report/"+them.id,row("type" to "account","reason" to "scam","uuid" to case))
        mod.call("actions/claim/"+case,row())
        mod.call("actions/suspend/"+case,row("reason" to "Fixture"))
        denied { buyer.sync("account") }
        mod.call("actions/reinstate/"+them.id,row("reason" to "Resolved"))
        assertEquals(them.id,buyer.identity().id)
        system.call("actions/support/"+id(5),row())
        admin.call("actions/category/"+fresh(),row("name" to "Tools","active" to true))
        assertTrue(maker.sync("category").any { it.s("name")=="Tools" })
        admin.call("actions/expiry/"+fresh(),row("days" to 15))
        assertTrue(admin.sync("setting").any { it.s("value")=="15" })
        val run="actions/backup/"+fresh()
        system.call(run,row("status" to "scheduled","scheduledAt" to "2099-01-01T00:00:00Z"))
        system.call(run,row("status" to "running"))
        system.call(run,row("status" to "succeeded","reference" to "Synthetic record","records" to 1,"photos" to 1,"notes" to "State transition test only"))
        assertEquals("succeeded",system.sync("backup_run").single().s("status"))
        val role="actions/role/"+id(3)
        system.call(role,row("role" to "moderator"))
        assertEquals("moderator",third.identity().role)
        system.call(role,row("role" to "contributor"))
        assertEquals("contributor",third.identity().role)
        admin.call("actions/publish/"+fresh(),row("type" to "community_rules","version" to "2","title" to "Rules","body" to "Updated fixture"))
        denied { publish(maker,"good") }
        val deletion=third.call("actions/deletion/"+fresh(),row("source" to "android")).id
        val process="actions/process/"+deletion
        denied { admin.call(process,row("status" to "completed","note" to "Skipped")) }
        admin.call(process,row("status" to "verified","note" to "Verified"))
        admin.call(process,row("status" to "processing","retentionUntil" to "2099-01-01T00:00:00Z","note" to "Test"))
        admin.call(process,row("status" to "completed","note" to "Test complete"))
        try { third.sync("account"); fail("Deleted account must lose access") }
        catch(e: Failure) { assertEquals(401,e.status) }
    }
}
