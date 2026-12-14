package ph.sabai.marketplace

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.lazy.*

internal fun MarketModel.block(id: String) = action("Block member","block",id,
    explanation="This cancels pending exchanges and stops messages, replies and new exchanges. Past messages remain available for reporting.")

@Composable internal fun Account(m: MarketModel,launch: (String)->Unit) {
    val c=m.content
    if(m.page.screen=="Policy") {
        val policy=c.detail
        Panel {
            Heading(policy.s("title"))
            Note("Version "+policy.s("version"))
            Text(policy.s("body"))
            if(m.member && m.page.target in listOf("terms","community_rules"))
                Act("Accept this version") { m.form=Form("Accept "+policy.s("title"),"policies/"+policy.id+"/accept",after="back") }
        }
        return
    }
    Column(verticalArrangement=Arrangement.spacedBy(Tokens.space3)) {
        if (BuildConfig.DEBUG && BuildConfig.API_ORIGIN == "http://127.0.0.1:19781") {
            Panel {
                Heading("Emulator role preview")
                Note("Uses sample accounts and data from the local test server.")
                for ((role, label) in listOf("guest" to "Guest", "contributor" to "Contributor",
                    "moderator" to "Moderator", "administrator" to "Administrator",
                    "system_administrator" to "System administrator")) {
                    FilterChip(selected = m.user.role == role, enabled = !m.busy,
                        onClick = { if (role == "guest") m.logout() else m.useFixtureRole(role) },
                        label = { Text(label) })
                }
            }
        }
        Panel {
            if(m.user.role=="guest") {
                Heading("Welcome to SaBai")
                Text("Browse offers freely. Posting and messaging require a verified student account and acceptance of the terms and community rules.")
                Button({m.login(launch)},Modifier.heightIn(min=Tokens.tapTargetLg)) { Text("Continue with Google") }
            } else {
                Heading(m.user.name.ifBlank { m.user.role.replace('_',' ') })
                Actions {
                    Act("Sign out") { m.logout() }
                    if(m.member) Act("Edit name") {
                        m.form=Form("Edit display name","sync/account",listOf(Field("name","Display name",m.user.name,max=60)),
                            row("uuid" to fresh(),"target" to m.user.id),command="profile",lastSeen=m.user.updatedAt)
                    }
                }
            }
        }
        Panel {
            Heading("Agreements & privacy")
            for((type,label) in mapOf("terms" to "Terms","community_rules" to "Community rules",
                "privacy_notice" to "Privacy notice","support_contact" to "Support contact")) {
                Act(label) { m.open("Policy",type) }
            }
            if(m.member) c["policy_acceptance"].forEach { Note("Accepted version "+it.s("policy_version")+" on "+it.s("accepted_at").take(10)) }
            Note("Public website")
            Actions {
                for(path in listOf("privacy","terms","cookies","data-deletion"))
                    Act(path.replace('-',' ')) { launch("https://moth-gold-web.vercel.app/"+path) }
            }
        }
        if(m.member) {
            Panel {
                Heading("Safety")
                c["account_block"].forEach { b ->
                    Act("Unblock "+b.s("blocked_uuid").take(8)) { m.action("Unblock member","unblock",b.s("blocked_uuid")) }
                }
                c["report"].forEach { Note(it.s("target_type")+" · "+it.s("reason_code")+" · "+it.s("status")) }
                c["account_deletion_request"].forEach { Note("Deletion request · "+it.s("status")) }
                Act("Request account deletion") {
                    m.action("Request account deletion","deletion",fresh(),listOf(Field("reason","Reason (optional)",optional=true)),
                        row("source" to "android"),"Support must verify your request. Review the public deletion and retention terms before confirming.")
                }
            }
        }
    }
}
internal fun LazyListScope.messages(m: MarketModel) {
    val c=m.content
    val me=m.user.id
    if(m.page.screen=="Inbox") {
        item { Heading(c.detail.s("unread")+" unread · "+c.detail.s("pending")+" to confirm") }
        if(c.items.isEmpty()) item { Note("No conversations yet. Message a member from an offer.") }
        items(c.items) { t ->
            val counts=c["counts"].find { it.id==t.id }
            Panel {
                Heading(c["offer"].find { it.id==t.s("offer_uuid") }?.s("title") ?: "Offer "+t.s("offer_uuid").take(8))
                Note("Thread "+t.id.take(8)+" · "+t.s("last_message_at").take(16).replace('T',' '))
                Note((counts?.s("unread") ?: "0")+" unread · "+(counts?.s("pending") ?: "0")+" pending")
                Act("Open chat") { m.open("Conversation",t.id) }
            }
        }
        return
    }
    if(m.page.screen!="Conversation" || c.detail.isNull("uuid")) return
    val thread=c.detail
    val other=if(thread.s("owner_uuid")==me) thread.s("participant_uuid") else thread.s("owner_uuid")
    val blocked=c["account_block"].any { it.s("blocked_uuid")==other }
    val base="conversations/"+thread.id
    item {
        Actions {
            Act("Reviews") { m.open("Reviews",other) }
            Act("Report member") { m.report("account",other) }
            if(!blocked) Act("Block") { m.block(other) }
            else Act("Unblock") { m.action("Unblock member","unblock",other) }
        }
        if(!blocked) Actions {
            Button({m.form=Form("Send message",base+"/messages",listOf(Field("body","Message",max=5000)),row("uuid" to fresh()))},Modifier.heightIn(min=Tokens.tapTargetLg)) { Text("Write message") }
            if(c["exchange"].none { it.s("status")=="pending" }) Act("Open exchange") {
                m.form=Form("Open exchange",base+"/exchanges",fixed=row("uuid" to fresh()),
                    explanation="Requires an active offer. Confirm only after handoff.")
            }
        }
    }
    items(c["exchange"].reversed()) { x ->
        val path="exchanges/"+x.id
        Panel {
            Heading("Exchange · "+x.s("status"))
            if(x.s("status")=="pending") {
                val confirmed=c["exchange_confirmation"].any { it.s("exchange_uuid")==x.id && it.s("participant_uuid")==me }
                if(confirmed) Note("Waiting for the other member.")
                Actions {
                    if(!confirmed) Act("Confirm handoff") { m.form=Form("Confirm handoff",path+"/confirm",
                        explanation="Confirm only after handoff. Both members must confirm to complete the exchange.") }
                    Act("Cancel exchange") { m.form=Form("Cancel exchange",path+"/cancel") }
                }
            }
            if(x.s("status")=="completed" && c["review"].none { it.s("exchange_uuid")==x.id && it.s("reviewer_uuid")==me })
                Act("Leave review") { m.form=Form("Leave review",path+"/review",listOf(choice("rating","Rating","1","2","3","4","5"),
                    Field("body","Review (optional)",optional=true,max=1000))) }
        }
    }
    if(c.items.isEmpty()) item { Note("No messages yet.") }
    items(c.items) { message ->
        val mine=message.s("created_by")==me
        Panel {
            Note((if(mine) "You" else "Member")+" · "+message.s("created_at").take(16).replace('T',' '))
            Text(message.s("body"))
            if(!mine) Actions {
                if(message.isNull("read_at")) Act("Mark read") { m.send("messages/"+message.id+"/read") }
                Act("Report message") { m.report("message",message.id) }
            }
        }
    }
}
