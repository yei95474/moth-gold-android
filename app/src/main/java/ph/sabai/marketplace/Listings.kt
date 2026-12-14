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
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.lazy.*
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.*
import java.io.ByteArrayOutputStream
import java.util.Base64

internal fun LazyListScope.listings(m: MarketModel) {
    val p=m.page
    val c=m.content
    when(p.screen) {
        "My listings" -> {
            item {
                if(m.categories.none { it.optBoolean("is_active") }) Note("No active categories. Check back later.")
                else Actions {
                    Act("New offer") { m.listing(true) }
                    Act("New request") { m.listing(false) }
                }
            }
            for(type in listOf("offer","request")) {
                item { Heading("Your "+type+"s") }
                if(c[type].isEmpty()) item { Note("No "+type+"s yet.") }
                items(c[type].reversed()) { item -> Listing(m,item,type,true) }
            }
        }
        "Photo" -> item {
            val photo=remember(c) {
                val bytes=Base64.getDecoder().decode(c.detail.s("jpeg"))
                BitmapFactory.decodeByteArray(bytes,0,bytes.size)?.asImageBitmap()
            }
            if(photo!=null) Image(photo,"Listing photo",Modifier.fillMaxWidth().heightIn(max=480.dp))
            else Note("Photo unavailable.")
            if(m.member) Act("Report photo") { m.report("photo",c.detail.id) }
        }
        "Link offer" -> {
            if(c.items.isEmpty()) item { Note("Publish an active offer first.") }
            items(c.items) { o -> Panel {
                Heading(o.s("title"))
                Act("Link this offer") {
                    m.form=Form("Reply with "+o.s("title"),"requests/"+p.target+"/replies",
                        fixed=row("offerUuid" to o.id),after="back")
                }
            } }
        }
        "Replies" -> {
            if(c.items.isEmpty()) item { Note("No replies yet.") }
            items(c.items) { reply ->
                val linked=c["offers"].find { it.id==reply.s("offerUuid") }
                if(linked!=null) Listing(m,linked,"offer",false)
                else Note("Linked offer unavailable.")
                Act("Report reply") { m.report("request_reply",reply.id) }
            }
        }
        "Reviews" -> {
            if(c.items.isEmpty()) item { Note("No published reviews.") }
            items(c.items) { review -> Panel {
                Heading(review.s("rating")+" / 5")
                Text(review.s("body"))
                if(review.s("reviewer_uuid")!=m.user.id) Act("Report review") { m.report("review",review.id) }
            } }
        }
        else -> items(c.items) { listing -> Listing(m,listing,if(p.screen=="Offers") "offer" else "request",false) }
    }
    if (p.screen in listOf("Offers","Requests","Reviews")) item {
        Actions {
            if (p.number>1) Act("Previous") { m.load(p.copy(number=p.number-1)) }
            if (c.items.size==20 && p.number<=250) Act("Next page") { m.load(p.copy(number=p.number+1)) }
        }
    }
}

@Composable private fun Listing(m: MarketModel,r: Row,type: String,manage: Boolean) {
    val owner=r.optJSONObject("owner")
    val mine=manage || (m.member && owner?.s("uuid")==m.user.id)
    val offer=type=="offer"
    val category=m.categories.find { it.id==r.s("category_uuid") }
    Panel {
        Heading(r.s("title"))
        if(owner!=null) Text(stringResource(R.string.offer_byline,owner.s("displayName"),r.optJSONObject("pilotArea")?.s("name").orEmpty()),
            color=MaterialTheme.colorScheme.primary,fontWeight=FontWeight.SemiBold)
        if(offer) Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Surface(color=Tokens.chip,shape=MaterialTheme.shapes.small) {
                Text(if(r.s("kind")=="service") "Service" else "Goods",
                    Modifier.padding(horizontal=Tokens.space3,vertical=Tokens.space1),color=Tokens.brandStrong)
            }
            Spacer(Modifier.width(Tokens.space3))
            Text(if(r.isNull("price_amount")) "Request a quote" else "₱"+r.s("price_amount"),
                style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
        }
        Text(r.s("description"))
        val expiry=r.s("expires_at").take(10)
        if(expiry.isNotBlank()) Note(listOfNotNull(category?.s("name")?.takeUnless { it.startsWith("Like ") },
            "Expiry "+expiry,if(manage) r.s("status") else null).joinToString("  ·  "))
        if(manage) {
            if(r.active()) {
                Actions {
                    if(offer) Act("Edit") { m.listing(true,r) }
                    Act("Close "+type) { m.closeListing(type,r) }
                    if(offer) PhotoPicker(m,r.id)
                }
            } else if(offer && r.s("status") in listOf("active","expired")) {
                if(category?.optBoolean("is_active")==true) Act("Renew") {
                    m.form=Form("Still available?","offers/"+r.id+"/renew",fixed=row("available" to true,
                        "expectedExpiry" to r.s("expires_at")),explanation="Confirm that this offer is still available.")
                } else Note("Renewal requires an active category.")
            }
        }
        Actions {
            if(offer && (!manage || r.active())) Act("View photo") { m.open("Photo",r.id) }
            if(!offer && mine) Act("View replies") { m.open("Replies",r.id) }
            if(m.member && !mine && owner!=null) {
                if(offer) Button({ m.send("offers/"+r.id+"/conversation",after="Conversation") },Modifier.heightIn(min=Tokens.tapTargetLg)) { Text("Message") }
                else Button({ m.open("Link offer",r.id) },Modifier.heightIn(min=Tokens.tapTargetLg)) { Text("Reply") }
                Act("Reviews") { m.open("Reviews",owner.id) }
            }
        }
        if(m.member && !mine && owner!=null) Actions {
            Act("Report "+type) { m.report(type,r.id) }
            Act("Report member") { m.report("account",owner.id) }
            Act("Block") { m.block(owner.id) }
        }
    }
}

@Composable private fun PhotoPicker(m: MarketModel,id: String) {
    val resolver=LocalContext.current.contentResolver
    val scope=rememberCoroutineScope()
    var failed by remember(id) { mutableStateOf(false) }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if(uri!=null) scope.launch {
            try {
                val encoded=withContext(Dispatchers.IO) {
                    val bounds=BitmapFactory.Options().apply { inJustDecodeBounds=true }
                    resolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it,null,bounds) }
                    require(bounds.outWidth>0 && bounds.outHeight>0)
                    bounds.inJustDecodeBounds=false
                    while(maxOf(bounds.outWidth,bounds.outHeight)/bounds.inSampleSize.coerceAtLeast(1)>760)
                        bounds.inSampleSize=bounds.inSampleSize.coerceAtLeast(1)*2
                    val image=resolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it,null,bounds) }!!
                    val out=ByteArrayOutputStream()
                    try { require(image.compress(Bitmap.CompressFormat.JPEG,82,out) && out.size()<=350000) }
                    finally { image.recycle() }
                    Base64.getEncoder().encodeToString(out.toByteArray())
                }
                m.form=Form("Upload photo","offers/"+id+"/photo",fixed=row("jpeg" to encoded),
                    explanation="This replaces the listing photo and makes the image public.")
            } catch(e: Exception) { failed=true }
        }
    }
    Act(if(failed) "Choose a smaller JPEG" else "Add or replace photo") { picker.launch("image/jpeg") }
}
