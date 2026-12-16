package ph.sabai.marketplace

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.style.TextOverflow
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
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
                Panel {
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.SpaceBetween) {
                        Column(verticalArrangement=Arrangement.spacedBy(Tokens.space1)) {
                            Heading("Seller dashboard")
                            Note("${c["offer"].size} offers · ${c["request"].size} requests")
                        }
                        Badge("Active seller",bg=Tokens.chip,fg=Tokens.brandStrong)
                    }
                    HorizontalDivider(color=Tokens.border)
                    if(m.categories.none { it.optBoolean("is_active") }) Note("No active categories. Check back later.")
                    else Actions {
                        Button({ m.listing(true) },Modifier.heightIn(min=Tokens.tapTarget),
                            shape=MaterialTheme.shapes.small,
                            colors=ButtonDefaults.buttonColors(containerColor=Tokens.brand,contentColor=Tokens.onBrand)) {
                            Text("New offer",fontWeight=FontWeight.SemiBold)
                        }
                        Act("New request") { m.listing(false) }
                    }
                }
            }
            for(type in listOf("offer","request")) {
                item {
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.SpaceBetween) {
                        Heading("Your "+type+"s")
                        Badge(c[type].size.toString(),bg=Tokens.chip,fg=Tokens.brandStrong)
                    }
                }
                if(c[type].isEmpty()) item { Panel { Note("No "+type+"s yet.") } }
                items(c[type].reversed()) { item -> Listing(m,item,type,true) }
            }
        }
        "Photo" -> item {
            Panel {
                Heading("Listing photo")
                val photo=remember(c) {
                    val bytes=Base64.getDecoder().decode(c.detail.s("jpeg"))
                    BitmapFactory.decodeByteArray(bytes,0,bytes.size)?.asImageBitmap()
                }
                if(photo!=null) Surface(Modifier.fillMaxWidth(),color=Tokens.canvas,
                    shape=MaterialTheme.shapes.medium,border=BorderStroke(1.dp,Tokens.border)) {
                    Image(photo,"Listing photo",Modifier.fillMaxWidth().heightIn(max=480.dp),
                        contentScale=ContentScale.Fit)
                }
                else Note("Photo unavailable.")
                if(m.member) Actions {
                    Act("Report photo") { m.report("photo",c.detail.id) }
                }
            }
        }
        "Link offer" -> {
            item {
                Panel {
                    Heading("Select an offer to link")
                    Note("Only your active, unexpired offers can be linked to this request.")
                }
            }
            if(c.items.isEmpty()) item { Panel { Note("Publish an active offer first.") } }
            items(c.items) { o -> Panel {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(Tokens.space1)) {
                        Heading(o.s("title"))
                        Note(if(o.isNull("price_amount")) "Request a quote" else "₱"+o.s("price_amount"))
                    }
                    Button({
                        m.form=Form("Reply with "+o.s("title"),"requests/"+p.target+"/replies",
                            fixed=row("offerUuid" to o.id),after="back")
                    },Modifier.heightIn(min=Tokens.tapTarget),shape=MaterialTheme.shapes.small,
                        colors=ButtonDefaults.buttonColors(containerColor=Tokens.brand,contentColor=Tokens.onBrand)) {
                        Text("Link this offer",fontWeight=FontWeight.SemiBold)
                    }
                }
            } }
        }
        "Replies" -> {
            if(c.items.isEmpty()) item { Panel { Note("No replies yet.") } }
            items(c.items) { reply ->
                val linked=c["offers"].find { it.id==reply.s("offerUuid") }
                val available=reply.optBoolean("available") && linked!=null
                Column(verticalArrangement=Arrangement.spacedBy(Tokens.space2)) {
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.SpaceBetween) {
                        Badge(if(available) "Linked offer available" else "Linked offer unavailable",
                            bg=if(available) Tokens.chip else Tokens.warningBg,
                            fg=if(available) Tokens.success else Tokens.danger,
                            border=if(available) Tokens.border else Tokens.warningBorder)
                        Act("Report reply") { m.report("request_reply",reply.id) }
                    }
                    if(linked!=null) Listing(m,linked,"offer",false)
                    else Panel { Note("Linked offer unavailable.") }
                }
            }
        }
        "Reviews" -> {
            if(c.items.isEmpty()) item { Panel { Note("No published reviews.") } }
            items(c.items) { review ->
                val rating=review.optInt("rating",0).coerceIn(0,5)
                val stars="â˜…".repeat(rating)+"â˜†".repeat(5-rating)
                Panel {
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.SpaceBetween) {
                        Row(horizontalArrangement=Arrangement.spacedBy(Tokens.space2),verticalAlignment=Alignment.CenterVertically) {
                            Text(stars,color=Tokens.brandStrong,style=MaterialTheme.typography.titleMedium)
                            Heading(review.s("rating")+" / 5")
                        }
                        val date=review.s("published_at").take(10)
                        if(date.isNotBlank()) Badge(date,bg=Tokens.canvas,fg=Tokens.muted,border=Tokens.border)
                    }
                    if(review.s("body").isNotBlank()) Text(review.s("body"),color=Tokens.ink,style=MaterialTheme.typography.bodyMedium)
                    if(review.s("reviewer_uuid")!=m.user.id) Actions {
                        Act("Report review") { m.report("review",review.id) }
                    }
                }
            }
        }
        "Offers", "Requests" -> items(c.items, key = { it.id }) { listing ->
            BrowseListing(m, listing, p.screen == "Offers")
        }
    }
    if (p.screen in listOf("Offers","Requests","Reviews") && (p.number>1 || (c.items.size==20 && p.number<=250))) item {
        Surface(Modifier.fillMaxWidth(),color=Tokens.surface,shape=MaterialTheme.shapes.medium,
            border=BorderStroke(1.dp,Tokens.border)) {
            Row(Modifier.fillMaxWidth().padding(Tokens.space3),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.SpaceBetween) {
                if (p.number>1) Act("Previous") { m.load(p.copy(number=p.number-1)) }
                else Spacer(Modifier.width(Tokens.space1))
                Badge("Page "+p.number,bg=Tokens.canvas,fg=Tokens.muted,border=Tokens.border)
                if (c.items.size==20 && p.number<=250) Act("Next page") { m.load(p.copy(number=p.number+1)) }
                else Spacer(Modifier.width(Tokens.space1))
            }
        }
    }
}

@Composable
private fun BrowseListing(m: MarketModel, listing: Row, offer: Boolean) {
    var expanded by rememberSaveable(listing.id) { mutableStateOf(false) }
    if (expanded) {
        Listing(m, listing, if (offer) "offer" else "request", false)
        TextButton({ expanded = false }, Modifier.heightIn(min = Tokens.tapTarget)) {
            Text("Hide details")
        }
        return
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = Tokens.surface,
        border = BorderStroke(1.dp, Tokens.border),
    ) {
        Row(
            Modifier.padding(Tokens.space3),
            horizontalArrangement = Arrangement.spacedBy(Tokens.space3),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (offer) OfferThumbnail(listing.id)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Tokens.space1)) {
                if (offer) {
                    Text(
                        if (listing.isNull("price_amount")) "Request a quote" else "₱" + listing.s("price_amount"),
                        color = Tokens.brandStrong,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(listing.s("title"), style = MaterialTheme.typography.titleMedium,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                val owner = listing.optJSONObject("owner")
                val area = listing.optJSONObject("pilotArea")
                if (owner != null && area != null) {
                    Text(stringResource(R.string.offer_byline, owner.s("displayName"), area.s("name")),
                        color = Tokens.muted, style = MaterialTheme.typography.bodySmall)
                }
                val category = m.categories.find { it.id == listing.s("category_uuid") }?.s("name")
                val kind = if (!offer) "Request" else if (listing.s("kind") == "service") "Service" else "Goods"
                Text(listOfNotNull(kind, category?.takeUnless { it.startsWith("Like ") }).joinToString(" · "),
                    color = Tokens.muted, style = MaterialTheme.typography.labelMedium)
                TextButton({ expanded = true }, Modifier.heightIn(min = Tokens.tapTarget).focusRing()) {
                    Text("View details")
                }
            }
        }
    }
}

@Composable
private fun OfferThumbnail(id: String) {
    val thumbnail by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, id) {
        value = withContext(Dispatchers.IO) {
            try {
                val bytes = Base64.getDecoder().decode(MarketApi().call("offers/" + encode(id) + "/photo").s("jpeg"))
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 384) sample *= 2
                val options = BitmapFactory.Options().apply { inSampleSize = sample }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }
    }
    Surface(Modifier.size(88.dp), color = Tokens.canvas, shape = MaterialTheme.shapes.small) {
        Box(contentAlignment = Alignment.Center) {
            val image = thumbnail
            if (image != null) Image(image, "Offer photo", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Icon(painterResource(R.drawable.nav_offers), null, Modifier.size(26.dp), tint = Tokens.muted)
        }
    }
}

@Composable private fun Listing(m: MarketModel,r: Row,type: String,manage: Boolean) {
    val owner=r.optJSONObject("owner")
    val mine=manage || (m.member && owner?.s("uuid")==m.user.id)
    val offer=type=="offer"
    val category=m.categories.find { it.id==r.s("category_uuid") }
    val catLabel=category?.s("name")?.takeUnless { it.startsWith("Like ") }
    Panel {
        // Standard marketplace media header strip for offers
        if(offer) {
            Surface(Modifier.fillMaxWidth(),color=Tokens.canvas,shape=MaterialTheme.shapes.medium,
                border=BorderStroke(1.dp,Tokens.border)) {
                Row(Modifier.fillMaxWidth().padding(Tokens.space3),verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.SpaceBetween) {
                    Row(horizontalArrangement=Arrangement.spacedBy(Tokens.space2),verticalAlignment=Alignment.CenterVertically) {
                        Surface(color=Tokens.chip,shape=MaterialTheme.shapes.small) {
                            Icon(painterResource(R.drawable.nav_offers),contentDescription=null,
                                Modifier.padding(Tokens.space2).size(20.dp),tint=Tokens.brandStrong)
                        }
                        val service = r.s("kind")=="service"
                        Badge(if(service) "Service" else "Goods",
                            bg=if(service) Tokens.warningBg else Tokens.chip,
                            fg=Tokens.brandStrong,
                            border=if(service) Tokens.warningBorder else null)
                        if(!catLabel.isNullOrBlank()) Badge(catLabel,bg=Tokens.surface,fg=Tokens.muted,border=Tokens.border)
                    }
                    if(manage && r.s("status").isNotBlank()) Badge(r.s("status"),bg=Tokens.chip,fg=Tokens.brandStrong)
                    else if(!manage || r.active()) TextButton({ m.open("Photo",r.id) },
                        Modifier.heightIn(min=Tokens.tapTarget)) {
                        Text("View photo",color=Tokens.brand,fontWeight=FontWeight.SemiBold)
                    }
                }
            }
        } else {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.SpaceBetween) {
                Row(horizontalArrangement=Arrangement.spacedBy(Tokens.space2),verticalAlignment=Alignment.CenterVertically) {
                    Badge("Request",bg=Tokens.warningBg,fg=Tokens.brandStrong,border=Tokens.warningBorder)
                    if(!catLabel.isNullOrBlank()) Badge(catLabel,bg=Tokens.canvas,fg=Tokens.muted,border=Tokens.border)
                }
                if(manage && r.s("status").isNotBlank()) Badge(r.s("status"),bg=Tokens.chip,fg=Tokens.brandStrong)
            }
        }

        // Standard marketplace price-first + title block
        if(offer) {
            if(r.isNull("price_amount")) {
                Badge("Request a quote",bg=Tokens.warningBg,fg=Tokens.brandStrong,border=Tokens.warningBorder)
            } else {
                Text("₱"+r.s("price_amount"),color=Tokens.brandStrong,
                    style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.ExtraBold)
            }
        }
        Heading(r.s("title"))
        Text(r.s("description"),color=Tokens.ink,style=MaterialTheme.typography.bodyMedium)
        if(owner!=null) {
            Surface(Modifier.fillMaxWidth(),color=Tokens.canvas,shape=MaterialTheme.shapes.medium,
                border=BorderStroke(1.dp,Tokens.border)) {
                Row(Modifier.padding(horizontal=Tokens.space3,vertical=Tokens.space2),
                    verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.spacedBy(Tokens.space3)) {
                    Avatar(owner.s("displayName"),size=36.dp)
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.offer_byline,owner.s("displayName"),r.optJSONObject("pilotArea")?.s("name").orEmpty()),
                            color=Tokens.brandStrong,style=MaterialTheme.typography.labelLarge,fontWeight=FontWeight.SemiBold)
                        val expiry=r.s("expires_at").take(10)
                        if(expiry.isNotBlank()) Text("Expires "+expiry,color=Tokens.muted,style=MaterialTheme.typography.labelSmall)
                    }
                }
            }
        } else {
            val expiry=r.s("expires_at").take(10)
            if(expiry.isNotBlank()) Note(listOfNotNull(catLabel,
                "Expiry "+expiry,if(manage) r.s("status") else null).joinToString("  ·  "))
        }
        HorizontalDivider(color=Tokens.border)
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
            if(offer && manage && r.active()) Act("View photo") { m.open("Photo",r.id) }
            if(!offer && mine) Act("View replies") { m.open("Replies",r.id) }
            if(m.member && !mine && owner!=null) {
                if(offer) Button({ m.send("offers/"+r.id+"/conversation",after="Conversation") },
                    Modifier.heightIn(min=Tokens.tapTargetLg),shape=MaterialTheme.shapes.small,
                    colors=ButtonDefaults.buttonColors(containerColor=Tokens.brand,contentColor=Tokens.onBrand)) {
                    Text("Message",fontWeight=FontWeight.SemiBold)
                }
                else Button({ m.open("Link offer",r.id) },
                    Modifier.heightIn(min=Tokens.tapTargetLg),shape=MaterialTheme.shapes.small,
                    colors=ButtonDefaults.buttonColors(containerColor=Tokens.brand,contentColor=Tokens.onBrand)) {
                    Text("Reply",fontWeight=FontWeight.SemiBold)
                }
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
