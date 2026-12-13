package ph.sabai.marketplace

import java.time.Instant
import java.time.OffsetDateTime

internal data class Field(val key: String,val label: String,val initial: String="",
    val options: Map<String,String> = emptyMap(),val optional: Boolean=false,val max: Int=10000)
internal fun choice(key: String,label: String,vararg values: String) =
    Field(key,label,options=values.associateWith { it.replace('_',' ') })
internal data class Form(val title: String, val path: String, val fields: List<Field> = emptyList(),
    val fixed: Row = row(),val after: String="",val explanation: String="",val command: String="",val lastSeen: String="") {
    fun payload(values: Map<String,String>,now: Instant=Instant.now()): Row {
        val stamp=if(lastSeen.isBlank()) now else maxOf(now,OffsetDateTime.parse(lastSeen).toInstant().plusMillis(1))
        val data=Row(fixed.toString())
        for (f in fields) {
            val text=values[f.key].orEmpty().trim()
            if (text.isEmpty() && f.optional) continue
            require(text.isNotEmpty() && text.codePointCount(0,text.length)<=f.max &&
                (f.options.isEmpty() || text in f.options)) { "Check "+f.label+" (up to "+f.max+" characters)." }
            val value: Any = when(f.key) {
                "price_amount" -> {
                    require(Regex("[0-9]{1,10}([.][0-9]{1,2})?").matches(text)) { "Use a nonnegative peso price with up to two decimals." }
                    text
                }
                "active" -> text.toBooleanStrict()
                "days","records","photos","rating" -> {
                    val range=when(f.key) { "days" -> 1..3650; "rating" -> 1..5; else -> 0..Int.MAX_VALUE }
                    require(text.toIntOrNull() in range) { "Enter a whole number in "+range }
                    text.toInt()
                }
                "scheduledAt","retentionUntil" -> {
                    val date=runCatching { OffsetDateTime.parse(text).toInstant() }.getOrNull()
                    require(date!=null && date>now) { "Use a future time like 2027-01-25T10:00:00+08:00." }
                    date.toString()
                }
                "name" -> {
                    if (command=="profile") require('@' !in text && text.count { it.isDigit() }<7) { "Leave contact details out of your name." }
                    text
                }
                else -> text
            }
            data.put(f.key,value)
        }
        return when {
            path.endsWith("/batch") -> batch(data)
            command=="profile" || command=="consent" -> batch(row("uuid" to fixed.id,"target" to fixed.s("target"),
                "action" to command,"updated_at" to stamp.toString(),"data" to data.apply { remove("uuid");remove("target") }))
            path.startsWith("sync/") -> batch(data.put("updated_at",stamp.toString()))
            else -> data
        }
    }
}
internal fun MarketModel.action(title: String,op: String,id: String, fields: List<Field> = emptyList(),
    fixed: Row=row(), explanation: String="") {
    form=Form(title,"actions/"+op+"/"+id,fields,fixed,explanation=explanation)
}
internal fun MarketModel.report(type: String,id: String) = action("Report "+type.replace('_',' '),"report",id,
    listOf(choice("reason","Reason","spam","scam","prohibited_item","harassment","inappropriate_content","other"),
        Field("details","Details (optional)",optional=true)),row("uuid" to fresh(),"type" to type))
internal fun MarketModel.listing(offer: Boolean, existing: Row? = null) {
    val noun=if(offer) "offer" else "request"
    val fields=mutableListOf(Field("title","Title",existing?.s("title").orEmpty(),max=200),
        Field("description","Description",existing?.s("description").orEmpty(),max=5000))
    if (existing!=null) {
        form=Form("Edit offer","sync/offer",fields,row("uuid" to existing.id,"action" to "edit"),lastSeen=existing.s("updated_at"))
        return
    }
    val options=categories.filter { it.optBoolean("is_active") }.associate { it.id to it.s("name") }
    fields.add(Field("category_uuid","Category",options=options))
    if (offer) {
        fields.add(choice("kind","Type","good","service"))
        fields.add(Field("price_amount","Price in PHP (blank for quote)",optional=true))
    }
    form=Form("Publish "+noun,noun+"s/batch",fields,row("uuid" to fresh()),"My listings",
        if(offer) "Add an optional photo from My listings after publication." else "")
}
internal fun MarketModel.closeListing(type: String,listing: Row) {
    form=Form("Close "+type,"sync/"+type,fixed=row("uuid" to listing.id,"action" to "close"),lastSeen=listing.s("updated_at"),
        explanation="This listing will leave discovery. Existing conversations remain available.")
}
