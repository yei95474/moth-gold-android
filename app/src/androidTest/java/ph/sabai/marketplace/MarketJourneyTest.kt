package ph.sabai.marketplace

import android.content.Intent
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class MarketJourneyTest {
    private val runner=InstrumentationRegistry.getInstrumentation()
    private val device=UiDevice.getInstance(runner)
    private val member=MarketApi("contributor")
    private val other="b2267780-d0e9-4bf8-a38a-2cb86f516fa8"
    private val offer="ac6e8ca4-591b-4aa3-8db7-98e69fd73017"
    @Before fun isolated() {
        check(BuildConfig.API_ORIGIN=="http://127.0.0.1:19781")
    }
    private fun visible(text: String) = checkNotNull(device.wait(Until.findObject(By.text(text)),15000)) {
        "Missing "+text+" in "+device.findObjects(By.pkg("ph.sabai.marketplace")).mapNotNull { it.text }
    }
    @Test fun screenOutcomesForAllRoles() {
        val activity=runner.startActivitySync(Intent(runner.targetContext,MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) as MainActivity
        try {
            visible("Bamboo basket")
            for((role,tab,outcome) in listOf(
                Triple("contributor","Requests","Need a textbook"),
                Triple("moderator","Moderation","message · spam"),
                Triple("administrator","Pilot","Add category"),
                Triple("system_administrator","Operations","Backups & recovery"))) {
                runner.runOnMainSync { activity.model.tab("Account") }
                val label = role.replace('_',' ').replaceFirstChar { it.uppercase() }
                visible(label).click()
                // Wait for the new account and its navigation items to finish composing.
                runner.waitForIdleSync()
                device.waitForIdle(2000)
                visible(tab).click()
                visible(outcome)
                if(role=="contributor") {
                    runner.runOnMainSync { activity.model.tab("Inbox") }
                    visible("Open chat").click()
                    visible("Write message")
                }
            }
        } finally { runner.runOnMainSync { activity.finish() } }
    }
    @Test fun publishEditLinkAndClose() {
        val me=member.identity()
        val category=member.sync("category").single().id
        val offerId=fresh()
        val requestId=fresh()
        for((type,id) in mapOf("offer" to offerId,"request" to requestId)) {
            val listing=row("uuid" to id,"title" to "Book","description" to "Math","category_uuid" to category)
            if(type=="offer") listing.put("kind","service").put("price_amount","15.00")
            assertEquals(1,member.call(type+"s/batch",batch(listing)).getInt("created"))
            assertTrue(member.sync(type).any { it.id==id && it.active() })
        }
        val image=android.graphics.Bitmap.createBitmap(16,16,android.graphics.Bitmap.Config.ARGB_8888)
        val out=java.io.ByteArrayOutputStream()
        image.compress(android.graphics.Bitmap.CompressFormat.JPEG,85,out)
        val photo="offers/"+offerId+"/photo"
        val uploaded=member.call(photo,row("jpeg" to java.util.Base64.getEncoder().encodeToString(out.toByteArray())))
        assertEquals(uploaded.id,MarketApi().call(photo).id)
        assertTrue(member.call("offers/"+offerId+"/renew",row("available" to true,"expectedExpiry" to "2025-01-01T00:00:00Z")).has("expiresAt"))
        val profile=Form("Edit","sync/account",listOf(Field("name","Name")),row("uuid" to fresh(),"target" to me.id),command="profile")
        member.call(profile.path,profile.payload(mapOf("name" to "Sam")))
        val edit=Form("Edit","sync/offer",listOf(Field("title","Title")),row("uuid" to offerId,"action" to "edit"))
        member.call(edit.path,edit.payload(mapOf("title" to "Tutoring")))
        assertEquals("Tutoring",member.sync("offer").single { it.id==offerId }.s("title"))
        val request=member.fetch(Page("Requests"),me).items.first { it.getJSONObject("owner").id==other }
        member.call("requests/"+request.id+"/replies",row("offerUuid" to offerId))
        val replies=member.fetch(Page("Replies",requestId),me)
        assertTrue(replies.items.any { !it.getBoolean("available") })
        assertTrue(replies["offers"].any { it.id==offer })
        for((type,id) in mapOf("offer" to offerId,"request" to requestId)) {
            val close=Form("Close","sync/"+type,fixed=row("uuid" to id,"action" to "close"))
            member.call(close.path,close.payload(emptyMap()))
            assertEquals("closed",member.sync(type).single { it.id==id }.s("status"))
        }
    }
    @Test fun policiesInboxExchangeAndReview() {
        val me=member.identity()
        for(type in listOf("terms","community_rules")) {
            val policy=member.fetch(Page("Policy",type),me).detail
            member.call("policies/"+policy.id+"/accept",row())
        }
        val thread=member.call("offers/"+offer+"/conversation",row()).id
        val chat=Page("Conversation",thread)
        assertEquals("1",member.fetch(Page("Inbox"),me).detail.s("unread"))
        val incoming=member.fetch(chat,me).items.first { it.s("created_by")==other }
        member.call("messages/"+incoming.id+"/read",row())
        val key=fresh()
        member.call("conversations/"+thread+"/messages",row("uuid" to key,"body" to "Hello"))
        assertTrue(member.fetch(chat,me).items.any { it.id==key })
        for(operation in listOf("cancel","confirm")) {
            val id=fresh()
            member.call("conversations/"+thread+"/exchanges",row("uuid" to id))
            assertEquals("pending",member.fetch(chat,me)["exchange"].single().s("status"))
            member.call("exchanges/"+id+"/"+operation,row())
            if(operation=="confirm") member.call("exchanges/"+id+"/review",row("rating" to 5))
        }
        member.fetch(Page("Reviews",other),me)
    }
    @Test fun safetyAndStaffContracts() {
        val moderator=MarketApi("moderator")
        val admin=MarketApi("administrator")
        val system=MarketApi("system_administrator")
        assertEquals("moderator",moderator.identity().role)
        assertEquals("administrator",admin.identity().role)
        assertEquals("system_administrator",system.identity().role)
        for(op in listOf("block","unblock")) member.call("actions/"+op+"/"+other,row())
        member.call("actions/report/"+other,row("type" to "account","reason" to "spam","uuid" to fresh()))
        member.call("actions/deletion/"+fresh(),row("source" to "android"))
        val report=moderator.sync("report").single()
        moderator.call("actions/claim/"+report.id,row())
        assertEquals("Hello from campus",moderator.call("actions/evidence/"+report.id).s("body"))
        for(op in listOf("remove","dismiss","suspend","reinstate"))
            moderator.call("actions/"+op+"/"+report.id,row("reason" to "Fixture decision"))
        admin.call("actions/expiry/"+fresh(),row("days" to 45))
        assertEquals("45",admin.sync("setting").first().s("value"))
        admin.call("actions/category/"+fresh(),row("active" to true,"name" to "Bags"))
        admin.call("actions/publish/"+fresh(),row("type" to "community_rules","title" to "Rules","body" to "Text","version" to "2"))
        admin.call("actions/process/"+admin.sync("account_deletion_request").first().id,row("status" to "verified","note" to "Fixture"))
        system.call("actions/role/"+other,row("role" to "administrator"))
        system.call("actions/support/"+other,row())
        val id=fresh()
        system.call("actions/backup/"+id,row("status" to "scheduled","scheduledAt" to "2099-01-01T00:00:00Z"))
        system.call("actions/backup/"+id,row("status" to "running"))
        system.call("actions/backup/"+id,row("status" to "succeeded","reference" to "fixture","records" to 2,"photos" to 1))
        assertEquals("succeeded",system.sync("backup_run").first().s("status"))
    }
}
