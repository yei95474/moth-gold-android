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

internal fun LazyListScope.staff(m: MarketModel) {
    val c=m.content
    when(m.page.screen) {
        "Evidence" -> item { Panel { Heading("Reported message"); Text(c.detail.s("body")) } }
        "Moderation" -> {
            val reason=listOf(Field("reason","Decision reason"))
            item {
                Panel {
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.SpaceBetween) {
                        Heading("Report queue")
                        Badge("${c.items.size} open",bg=if(c.items.isEmpty()) Tokens.chip else Tokens.warningBg,
                            fg=Tokens.brandStrong,border=if(c.items.isEmpty()) Tokens.border else Tokens.warningBorder)
                    }
                    Note("Claim an open report before reviewing evidence or deciding.")
                    Act("Reinstate by account ID") {
                        m.form=Form("Reinstate account","actions/reinstate/{account}",listOf(Field("account","Account UUID"))+reason)
                    }
                    if(c.items.isEmpty()) Note("No open reports.")
                }
            }
            items(c.items) { r ->
                val kind=r.s("target_type")
                Panel {
                    Heading(kind.replace('_',' ')+" · "+r.s("reason_code"))
                    Text(r.s("details"))
                    Note("Target "+r.s("target_uuid"))
                    Actions {
                        Act("Claim") { m.action("Claim report","claim",r.id) }
                        if(kind=="message") Act("View evidence") { m.open("Evidence",r.id) }
                    }
                    Actions {
                        Act("Dismiss") { m.action("Dismiss report","dismiss",r.id,reason) }
                        if(kind=="account") Act("Suspend") { m.action("Suspend account","suspend",r.id,reason) }
                        else Act("Remove content") { m.action("Remove content","remove",r.id,reason) }
                    }
                }
            }
            item { Heading("Your decisions") }
            items(c["moderation_action"].reversed()) { action -> Panel {
                Text(action.s("action_type").replace('_',' ')+" · "+action.s("action_at").take(10))
                Note(action.s("reason"))
                if(action.s("action_type")=="suspend_account")
                    Act("Reinstate") { m.action("Reinstate account","reinstate",action.s("target_uuid"),reason) }
            } }
        }
        "Pilot" -> {
            fun edit(r: Row?) = m.action("Save category","category",r?.id ?: fresh(),
                listOf(Field("name","Category name",r?.s("name").orEmpty()),
                    Field("active","Visibility",r?.s("is_active") ?: "true",mapOf("true" to "Active","false" to "Inactive"))))
            item {
                Panel {
                    val days=c["setting"].find { it.s("name")=="listing_expiry_days" }?.s("value").orEmpty()
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.SpaceBetween) {
                        Heading("Listing expiry · "+days+" days")
                        Badge("${c.items.size} categories",bg=Tokens.chip,fg=Tokens.brandStrong)
                    }
                    HorizontalDivider(color=Tokens.border)
                    Actions {
                        Act("Set expiry") { m.action("Set expiry","expiry",fresh(),listOf(Field("days","Days",days))) }
                        Act("Add category") { edit(null) }
                    }
                    Act("Publish community rules") {
                        m.action("Publish community rules","publish",fresh(),listOf(Field("title","Title"),Field("version","Version"),
                            Field("body","Approved text")),row("type" to "community_rules"),"This version takes effect immediately.")
                    }
                }
            }
            items(c.items) { category ->
                Act(category.s("name")+if(category.optBoolean("is_active")) " · Active" else " · Inactive") { edit(category) }
            }
            item {
                Heading("Assigned deletion requests")
                if(c["account_deletion_request"].isEmpty()) Note("No assigned requests.")
            }
            items(c["account_deletion_request"]) { d ->
                Panel {
                    Heading(d.s("status"))
                    Note("Account "+d.s("account_uuid")+" · "+d.s("requested_at").take(10))
                    Text(d.s("reason"))
                    Note(d.s("retention_until"))
                    val states=when(d.s("status")) {
                        "pending" -> listOf("verified","rejected")
                        "verified" -> listOf("processing","rejected")
                        "processing" -> listOf("completed")
                        else -> emptyList()
                    }
                    Actions {
                        states.forEach { state -> Act("Mark "+state) {
                            val fields=mutableListOf(Field("note","Decision note"))
                            if(state=="processing") fields.add(Field("retentionUntil","Retain until (ISO date and time with zone)"))
                            m.action("Mark "+state,"process",d.id,fields,row("status" to state),
                                "Follow the published verification and retention policy. Completion removes account access.")
                        } }
                    }
                }
            }
        }
        "Operations" -> {
            item {
                Panel {
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.SpaceBetween) {
                        Heading("Backups & recovery")
                        Badge("${c["backup_run"].size} runs",bg=Tokens.chip,fg=Tokens.brandStrong)
                    }
                    Text("Schedule the actual job in the operations console. These records track operator checks only.",
                        color=Tokens.ink,style=MaterialTheme.typography.bodyMedium)
                    Note("Copy the snapshot, receipts, deletion decisions and private photos. Verify the latest job, counts, sizes and SHA-256 hashes. Restore to an empty isolated project with integrations disabled. Apply later deletions and retention limits. Test archived access denial and owner photo recovery before recording success.")
                    Act("Record schedule") { m.action("Record schedule","backup",fresh(),
                        listOf(Field("scheduledAt","Scheduled time (ISO with zone)")),row("status" to "scheduled")) }
                }
            }
            items(c["backup_run"].sortedByDescending { it.s("scheduled_at") }) { run ->
                Panel {
                    Heading(run.s("status"))
                    Note(run.s("scheduled_at")+" · "+run.s("storage_ref"))
                    Note("Records "+run.s("records_checked")+" · Photos "+run.s("photos_checked"))
                    Text(run.s("notes"))
                    if(run.s("status")=="scheduled") Act("Mark running") {
                        m.action("Mark running","backup",run.id,fixed=row("status" to "running"))
                    }
                    if(run.s("status")=="running") Actions {
                        Act("Record verification") { m.action("Record verification","backup",run.id,
                            listOf(Field("reference","Non-secret reference"),Field("records","Records checked"),
                                Field("photos","Photos checked"),Field("notes","Recovery scope and results")),row("status" to "succeeded")) }
                        Act("Mark failed") { m.action("Mark failed","backup",run.id,listOf(Field("notes","Failure details")),row("status" to "failed")) }
                    }
                }
            }
            item { Heading("Verified accounts") }
            items(c.items.filter { it.s("eligibility")=="verified" && it.s("account_status")=="active" }) { account ->
                Panel {
                    Heading(account.s("display_name"))
                    Note(account.s("account_role")+" · "+account.id)
                    Act("Change role") { m.action("Change role","role",account.id,
                        listOf(choice("role","Role","contributor","moderator","administrator","system_administrator")),
                        explanation="Choose contributor to revoke staff permissions. You cannot change your own role.") }
                    if(account.s("account_role")=="administrator") Act("Assign support owner") {
                        m.action("Assign support owner","support",account.id,explanation="Open deletion requests move to this administrator.")
                    }
                }
            }
        }
    }
}
