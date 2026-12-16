package ph.sabai.marketplace

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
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
            Row(horizontalArrangement=Arrangement.spacedBy(Tokens.space2),verticalAlignment=Alignment.CenterVertically) {
                Badge("Version "+policy.s("version"),bg=Tokens.chip,fg=Tokens.brandStrong)
                val eff=policy.s("effective_at").take(10)
                if(eff.isNotBlank()) Badge("Effective "+eff,bg=Tokens.canvas,fg=Tokens.muted,border=Tokens.border)
            }
            HorizontalDivider(color=Tokens.border)
            Text(policy.s("body"),color=Tokens.ink,style=MaterialTheme.typography.bodyMedium)
            if(m.member && m.page.target in listOf("terms","community_rules")) {
                HorizontalDivider(color=Tokens.border)
                Button({ m.form=Form("Accept "+policy.s("title"),"policies/"+policy.id+"/accept",after="back") },
                    Modifier.fillMaxWidth().heightIn(min=Tokens.tapTargetLg),shape=MaterialTheme.shapes.small,
                    colors=ButtonDefaults.buttonColors(containerColor=Tokens.brand,contentColor=Tokens.onBrand)) {
                    Text("Accept this version",fontWeight=FontWeight.SemiBold)
                }
            }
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
        if(m.user.role=="guest") {
            Panel {
                Badge("Campus community",bg=Tokens.chip,fg=Tokens.brandStrong)
                Heading("Welcome to SaBai")
                Text("Browse offers freely. Posting and messaging require a verified student account and acceptance of the terms and community rules.",
                    color=Tokens.muted,style=MaterialTheme.typography.bodyMedium)
                Actions {
                    Badge("Verified students",bg=Tokens.canvas,fg=Tokens.ink,border=Tokens.border)
                    Badge("Safe campus handoffs",bg=Tokens.canvas,fg=Tokens.ink,border=Tokens.border)
                }
                Button({m.login(launch)},Modifier.fillMaxWidth().heightIn(min=Tokens.tapTargetLg).focusRing(),
                    shape=MaterialTheme.shapes.small,
                    colors=ButtonDefaults.buttonColors(containerColor=Tokens.brand,contentColor=Tokens.onBrand)) {
                    Text("Continue with Google",fontWeight=FontWeight.SemiBold)
                }
            }
        } else {
            Panel {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.spacedBy(Tokens.space3)) {
                    val displayName = m.user.name.ifBlank { m.user.role.replace('_',' ') }
                    Avatar(displayName,size=48.dp)
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(Tokens.space1)) {
                        Heading(displayName)
                        Badge(m.user.role.replace('_',' ').replaceFirstChar { it.uppercase() },
                            bg=Tokens.chip,fg=Tokens.brandStrong)
                    }
                }
                HorizontalDivider(color=Tokens.border)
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
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.SpaceBetween) {
                Heading("Agreements & privacy")
                Badge("Trust & safety",bg=Tokens.chip,fg=Tokens.brandStrong)
            }
            HorizontalDivider(color=Tokens.border)
            for((type,label) in mapOf("terms" to "Terms","community_rules" to "Community rules",
                "privacy_notice" to "Privacy notice","support_contact" to "Support contact")) {
                Surface(onClick={ m.open("Policy",type) },Modifier.fillMaxWidth().focusRing(),
                    color=Tokens.canvas,shape=MaterialTheme.shapes.small,
                    border=BorderStroke(1.dp,Tokens.border)) {
                    Row(Modifier.fillMaxWidth().heightIn(min=Tokens.tapTarget)
                        .padding(horizontal=Tokens.space4,vertical=Tokens.space2),
                        verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.SpaceBetween) {
                        Text(label,color=Tokens.ink,style=MaterialTheme.typography.bodyLarge,fontWeight=FontWeight.Medium)
                        Text("›",color=Tokens.muted,style=MaterialTheme.typography.titleLarge)
                    }
                }
            }
            if(m.member) c["policy_acceptance"].forEach { Note("Accepted version "+it.s("policy_version")+" on "+it.s("accepted_at").take(10)) }
            HorizontalDivider(color=Tokens.border)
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
        item {
            Surface(Modifier.fillMaxWidth(),color=Tokens.chip,shape=MaterialTheme.shapes.medium,
                border=BorderStroke(1.dp,Tokens.border)) {
                Row(Modifier.padding(Tokens.space3),verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.SpaceBetween) {
                    Heading(c.detail.s("unread")+" unread · "+c.detail.s("pending")+" to confirm")
                }
            }
        }
        if(c.items.isEmpty()) item { Panel { Note("No conversations yet. Message a member from an offer.") } }
        items(c.items) { t ->
            val counts=c["counts"].find { it.id==t.id }
            val title=c["offer"].find { it.id==t.s("offer_uuid") }?.s("title") ?: "Offer "+t.s("offer_uuid").take(8)
            Panel {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.spacedBy(Tokens.space3)) {
                    Avatar(title,size=42.dp)
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(Tokens.space1)) {
                        Heading(title)
                        Note("Thread "+t.id.take(8)+" · "+t.s("last_message_at").take(16).replace('T',' '))
                    }
                }
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.SpaceBetween) {
                    Badge((counts?.s("unread") ?: "0")+" unread · "+(counts?.s("pending") ?: "0")+" pending",
                        bg=Tokens.warningBg,fg=Tokens.brandStrong,border=Tokens.warningBorder)
                    Button({ m.open("Conversation",t.id) },Modifier.heightIn(min=Tokens.tapTarget),
                        shape=MaterialTheme.shapes.medium,
                        colors=ButtonDefaults.buttonColors(containerColor=Tokens.brand,contentColor=Tokens.onBrand)) {
                        Text("Open chat",fontWeight=FontWeight.SemiBold)
                    }
                }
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
        val st=x.s("status")
        Panel {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.SpaceBetween) {
                Heading("Exchange · "+st)
                Badge(st.replaceFirstChar { it.uppercase() },
                    bg=when(st) { "completed" -> Tokens.chip; "pending" -> Tokens.warningBg; else -> Tokens.canvas },
                    fg=when(st) { "completed" -> Tokens.success; "pending" -> Tokens.brandStrong; else -> Tokens.muted },
                    border=when(st) { "pending" -> Tokens.warningBorder; else -> Tokens.border })
            }
            if(st=="pending") {
                val confirmed=c["exchange_confirmation"].any { it.s("exchange_uuid")==x.id && it.s("participant_uuid")==me }
                if(confirmed) Note("Waiting for the other member.")
                Actions {
                    if(!confirmed) Button({ m.form=Form("Confirm handoff",path+"/confirm",
                        explanation="Confirm only after handoff. Both members must confirm to complete the exchange.") },
                        Modifier.heightIn(min=Tokens.tapTarget),shape=MaterialTheme.shapes.medium,
                        colors=ButtonDefaults.buttonColors(containerColor=Tokens.brand,contentColor=Tokens.onBrand)) {
                        Text("Confirm handoff",fontWeight=FontWeight.SemiBold)
                    }
                    Act("Cancel exchange") { m.form=Form("Cancel exchange",path+"/cancel") }
                }
            }
            if(st=="completed" && c["review"].none { it.s("exchange_uuid")==x.id && it.s("reviewer_uuid")==me })
                Act("Leave review") { m.form=Form("Leave review",path+"/review",listOf(choice("rating","Rating","1","2","3","4","5"),
                    Field("body","Review (optional)",optional=true,max=1000))) }
        }
    }
    if(c.items.isEmpty()) item { Panel { Note("No messages yet.") } }
    items(c.items) { message ->
        val mine=message.s("created_by")==me
        Row(Modifier.fillMaxWidth(),horizontalArrangement=if(mine) Arrangement.End else Arrangement.Start) {
            Surface(Modifier.widthIn(max=520.dp).fillMaxWidth(0.88f),
                color=if(mine) Tokens.brandStrong else Tokens.surface,
                shape=RoundedCornerShape(
                    topStart=Tokens.radiusLg,topEnd=Tokens.radiusLg,
                    bottomStart=if(mine) Tokens.radiusLg else Tokens.space1,
                    bottomEnd=if(mine) Tokens.space1 else Tokens.radiusLg),
                shadowElevation=Tokens.cardElevation,
                border=if(mine) null else BorderStroke(1.dp,Tokens.border)) {
                Column(Modifier.padding(Tokens.space4),verticalArrangement=Arrangement.spacedBy(Tokens.space2)) {
                    Text((if(mine) "You" else "Member")+" · "+message.s("created_at").take(16).replace('T',' '),
                        color=if(mine) Tokens.canvas else Tokens.muted,
                        style=MaterialTheme.typography.labelSmall)
                    Text(message.s("body"),color=if(mine) Tokens.onBrand else Tokens.ink,
                        style=MaterialTheme.typography.bodyMedium)
                    if(!mine) Actions {
                        if(message.isNull("read_at")) Act("Mark read") { m.send("messages/"+message.id+"/read") }
                        Act("Report message") { m.report("message",message.id) }
                    }
                }
            }
        }
    }
}
