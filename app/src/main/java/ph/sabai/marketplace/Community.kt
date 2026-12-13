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
    Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Panel {
            if(m.user.role=="guest") {
                Heading("Welcome to SaBai")
                Text("Browse offers freely. Posting and messaging require a verified student account and acceptance of the terms and community rules.")
                Button({m.login(launch)}) { Text("Continue with Google") }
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
