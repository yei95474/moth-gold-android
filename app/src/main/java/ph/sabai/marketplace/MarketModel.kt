package ph.sabai.marketplace

import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.*


internal data class Page(val screen: String = "Offers", val target: String = "",
    val query: String = "", val category: String = "", val number: Int = 1)
internal data class Content(val items: List<Row> = emptyList(), val extra: Map<String,List<Row>> = emptyMap(),
    val detail: Row = row()) {
    operator fun get(key: String) = extra[key].orEmpty()
}
internal fun searchPath(p: Page): String {
    val query = requireNotNull(OfferQuery.fromInput(p.query))
    return p.screen.lowercase() + "?page="+p.number+"&pageSize=20&q="+encode(query.keyword)+
        if (p.category.isEmpty()) "" else "&categoryUuid="+encode(p.category)
}

internal fun MarketApi.fetch(p: Page, user: Identity): Content {
    val id = p.target
    fun tables(vararg names: String) = names.associateWith { sync(it) }
    return when(p.screen) {
        "Offers","Requests" -> {
            val data = call(searchPath(p))
            validateListings(data)
            Content(data.rows())
        }
        "My listings" -> Content(extra=tables("offer","request"))
        "Account" -> if (user.role == "contributor") Content(extra=tables("account_block","account_deletion_request","policy_acceptance","report")) else Content()
        "Policy" -> Content(detail=call("policies/"+id))
        "Photo" -> Content(detail=call("offers/"+id+"/photo"))
        "Reviews" -> Content(call("members/"+id+"/reviews?page="+p.number+"&pageSize=20").rows())
        "Link offer" -> Content(sync("offer").filter { it.active() })
        "Replies" -> {
            val links = call("actions/replies/"+id).rows()
            val ids = links.filter { it.optBoolean("available") }.map { it.s("offerUuid") }.toSet()
            val found = ids.mapNotNull { offerId ->
                try {
                    call("offers/" + encode(offerId))
                } catch (e: Failure) {
                    if (e.status != 404) throw e
                    null // The offer may have closed since the replies were loaded.
                }
            }
            Content(links,mapOf("offers" to found))
        }
        "Inbox" -> {
            val counts = call("actions/inbox/"+user.id)
            Content(sync("conversation").sortedByDescending { it.s("last_message_at") },
                mapOf("counts" to counts.rows("threads"),"offer" to sync("offer")),counts)
        }
        "Conversation" -> {
            val thread = sync("conversation").single { it.id == id }
            val messages = sync("message").filter { it.s("conversation_uuid")==id }.sortedBy { it.s("created_at") }
            val exchanges = sync("exchange").filter { it.s("conversation_uuid")==id }
            Content(messages,tables("exchange_confirmation","review","account_block")+("exchange" to exchanges),thread)
        }
        "Moderation" -> Content(sync("report").filter { it.s("status")=="open" }, tables("moderation_action"))
        "Evidence" -> Content(detail=call("actions/evidence/"+id))
        "Pilot" -> Content(sync("category"),tables("setting","account_deletion_request"))
        "Operations" -> Content(sync("account"),tables("backup_run"))
        else -> error("Unknown screen")
    }
}
internal class MarketModel : ViewModel() {
    private val scope = CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private var api = MarketApi()
    private var flow: GoogleFlow? = null
    private val history = mutableListOf<Page>()
    var user by mutableStateOf(Identity()); private set
    var page by mutableStateOf(Page()); private set
    var content by mutableStateOf(Content()); private set
    var categories by mutableStateOf(listOf<Row>()); private set
    var busy by mutableStateOf(false); private set
    var writing by mutableStateOf(false); private set
    var error by mutableStateOf(""); private set
    var notice by mutableStateOf(""); private set
    var form by mutableStateOf<Form?>(null)
    private var job: Job? = null
    private var catalogJob: Job? = null
    val member get() = user.role == "contributor"
    val canBack get() = history.isNotEmpty() || page != Page()
    init { load() }

    private fun work(write: Boolean = false, block: suspend () -> Unit) {
        if (writing) return
        job?.cancel()
        busy=true
        writing=write
        error=""
        notice=""
        job=scope.launch {
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (e is Failure && e.status==401 && user.role!="guest") {
                    reset()
                    error=e.message.orEmpty()
                } else error = when {
                    !write && page.screen=="Offers" -> "Couldn’t load offers. Check your connection and try again."
                    e is Failure && e.status==404 && page.screen=="Photo" -> "No photo is available for this listing."
                    e is Failure && e.status==404 && page.screen=="Policy" -> "This policy has not been published. Check the public links under Account."
                    e is Failure -> e.message.orEmpty()
                    write -> "Couldn’t confirm the result. Refresh before resubmitting."
                    else -> "Couldn’t load this page. Check your connection and retry."
                }
            } finally { if (isActive) { busy=false; writing=false } }
        }
    }
    private suspend fun refresh() {
        val current = api
        val p=page
        val identity=user
        val result = if (p.screen == "Offers") {
            val request = scope.async(Dispatchers.IO) { current.fetch(p, identity) }
            try {
                withTimeoutOrNull(12_000) { request.await() }
                    ?: throw Failure(408, "Offer search timed out.")
            } finally {
                request.cancel()
            }
        } else {
            withContext(Dispatchers.IO) { current.fetch(p, identity) }
        }
        if(member && p.screen in listOf("My listings","Offers","Requests")) {
            categories=withContext(Dispatchers.IO) { current.sync("category").sortedBy { it.optInt("rank") } }
        }
        content=result
        if (p.screen=="Pilot") categories=result.items
        if (p.screen=="Offers" && !member) {
            catalogJob?.cancel()
            val inferred = result.items.mapNotNull {
                val id = it.s("category_uuid")
                if (id.isBlank()) null else row("uuid" to id, "name" to ("Like " + it.s("title")))
            }
            categories = (categories + inferred).distinctBy { it.id }
            // Catalog failure must not block available offers or their empty state.
            catalogJob = scope.launch {
                try {
                    val catalog = withContext(Dispatchers.IO) { MarketApi().call("categories").rows() }
                    if (api === current && page.screen == "Offers") categories = catalog
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Keep cached or inferred categories until the next browse request.
                }
            }
        }
    }
    fun load(next: Page = page, push: Boolean=false) {
        if (writing) return
        catalogJob?.cancel()
        if (push) history.add(page)
        page=next
        content=Content()
        work { refresh() }
    }
    fun open(screen: String, target: String="") = load(Page(screen,target),true)
    fun tab(screen: String) {
        if (writing) return
        history.clear()
        load(Page(screen))
    }
    fun back() {
        if (!writing) load(history.removeLastOrNull() ?: Page())
    }
    private fun reset() {
        user=Identity()
        api=MarketApi()
        form=null
        flow=null
        categories=emptyList()
        history.clear()
        content=Content()
        page=Page("Account")
    }
    fun logout() {
        if (writing) return
        job?.cancel()
        reset()
        load()
    }
    internal fun useFixtureRole(role: String) = work(true) {
        check(BuildConfig.DEBUG && BuildConfig.API_ORIGIN == "http://127.0.0.1:19781")
        connect(MarketApi(role))
    }

    fun login(launch: (String)->Unit) = work(true) {
        val attempt = GoogleFlow()
        val url=withContext(Dispatchers.IO) { attempt.start() }
        flow=attempt
        launch(url)
        notice="Finish Google sign-in in your browser."
    }
    fun callback(code: String) {
        val attempt=flow ?: return
        flow=null
        work(true) {
            val token=withContext(Dispatchers.IO) { attempt.finish(code) }
            connect(MarketApi(token))
        }
    }
    internal suspend fun connect(client: MarketApi) {
        val identity=withContext(Dispatchers.IO) { client.identity() }
        val choices=withContext(Dispatchers.IO) {
            if (identity.role=="contributor") client.sync("category").sortedBy { it.optInt("rank") } else emptyList()
        }
        reset()
        api=client
        user=identity
        categories=choices
        refresh()
    }
    fun send(path: String, payload: Row = row(), after: String = "") = work(true) {
        val current=api
        val result=withContext(Dispatchers.IO) { current.call(path,payload) }
        form=null
        if (after=="Conversation") {
            history.add(page)
            page=Page(after,result.id)
        } else if (after=="back") page=history.removeLastOrNull() ?: Page()
        else if (after.isNotEmpty()) { history.clear(); page=Page(after) }
        content=Content()
        notice=if(result.optInt("created",1)==0) "Already submitted. Check My listings." else "Saved."
        if(path=="sync/account") {
            val command=payload.rows().single()
            user=user.copy(name=command.getJSONObject("data").s("name"),updatedAt=command.s("updated_at"))
        }
        try { refresh() }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            if (e is Failure && e.status==401) throw e
            error="Couldn’t reload this page. Retry to refresh the saved result."
        }
    }
    fun dismissError() { error="" }
    override fun onCleared() { scope.cancel() }
}
