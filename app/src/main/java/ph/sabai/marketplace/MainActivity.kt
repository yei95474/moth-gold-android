package ph.sabai.marketplace

import androidx.compose.foundation.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import android.content.Intent
import androidx.core.net.toUri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

class MainActivity : ComponentActivity() {
    internal val model by lazy { ViewModelProvider(this)[MarketModel::class.java] }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handle(intent)
        setContent {
            SabaiTheme {
                Market(model) { url -> startActivity(Intent(Intent.ACTION_VIEW,url.toUri())) }
            }
        }
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }
    private fun handle(intent: Intent) {
        val uri=intent.data ?: return
        if(intent.action==Intent.ACTION_VIEW && uri.toString().substringBefore('?').substringBefore('#')==CALLBACK)
            model.callback(uri.getQueryParameter("code").orEmpty())
    }
}

@Composable internal fun Heading(title: String) {
    Text(title,Modifier.semantics { heading() },style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
}
@Composable internal fun Note(text: String) {
    Text(text,color=Tokens.muted,style=MaterialTheme.typography.bodyMedium)
}
@Composable internal fun Panel(body: @Composable ColumnScope.()->Unit) {
    Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=Tokens.surface),
        shape=MaterialTheme.shapes.large,border=BorderStroke(1.dp,Tokens.border)) {
        Column(Modifier.padding(Tokens.space4),verticalArrangement=Arrangement.spacedBy(Tokens.space2),content=body)
    }
}
@Composable internal fun Actions(body: @Composable RowScope.()->Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(Tokens.space2),
        verticalAlignment=Alignment.CenterVertically,content=body)
}
@Composable internal fun Act(label: String,click: ()->Unit) {
    OutlinedButton(onClick=click,modifier=Modifier.heightIn(min=Tokens.tapTarget),
        shape=MaterialTheme.shapes.small,border=BorderStroke(1.dp,Tokens.border)) { Text(label) }
}
@Composable private fun Alert(text: String) {
    Surface(Modifier.fillMaxWidth(),color=Tokens.warningBg,shape=MaterialTheme.shapes.small,
        border=BorderStroke(1.dp,Tokens.danger)) {
        Column(Modifier.padding(Tokens.space3),verticalArrangement=Arrangement.spacedBy(Tokens.space1)) {
            Text("Attention",color=Tokens.danger,style=MaterialTheme.typography.labelMedium,fontWeight=FontWeight.Bold)
            Text(text,Modifier.semantics { liveRegion=LiveRegionMode.Polite },color=Tokens.ink,style=MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable internal fun Market(m: MarketModel, launch: (String)->Unit) {
    val p=m.page
    val list=rememberLazyListState()
    val keyboardFocus = LocalFocusManager.current
    LaunchedEffect(p) { list.scrollToItem(0) }
    BackHandler(m.canBack) { m.back() }
    val tabs=listOf("Offers")+when(m.user.role) {
        "contributor" -> listOf("Requests","My listings","Inbox")
        "moderator" -> listOf("Moderation")
        "administrator" -> listOf("Pilot")
        "system_administrator" -> listOf("Operations")
        else -> emptyList()
    }+"Account"
    val wide = LocalConfiguration.current.screenWidthDp >= 840
    val typing = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
    val compactHeight = LocalConfiguration.current.screenHeightDp < 480
    val selected = when (p.screen) {
        "Conversation" -> "Inbox"
        "Policy" -> "Account"
        "Replies" -> "My listings"
        "Link offer" -> "Requests"
        "Evidence" -> "Moderation"
        else -> p.screen
    }
    Scaffold(containerColor = Tokens.canvas) { insets ->
        Row(Modifier.padding(insets).fillMaxSize().imePadding()) {
            if (wide) NavigationRail(containerColor = Tokens.surface) {
                tabs.forEach { tab ->
                    key(tab) {
                        NavigationRailItem(selected == tab, { m.tab(tab) },
                            icon = { DestinationIcon(tab) }, label = { Text(tab) },
                            colors = NavigationRailItemDefaults.colors(
                                indicatorColor = Tokens.chip,
                                selectedIconColor = Tokens.brandStrong,
                                selectedTextColor = Tokens.brandStrong,
                                unselectedIconColor = Tokens.muted,
                                unselectedTextColor = Tokens.muted))
                    }
                }
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                if (!compactHeight || p.screen !in tabs) {
                    Surface(color = Tokens.brandStrong, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(horizontal=Tokens.space4).heightIn(min=Tokens.header),
                                verticalAlignment=Alignment.CenterVertically) {
                                Image(painterResource(R.drawable.ic_sabai),null,Modifier.size(Tokens.brandIcon))
                                Spacer(Modifier.width(Tokens.space2))
                                Text(stringResource(R.string.app_name),color=Tokens.onBrand,
                                    style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
                                Spacer(Modifier.weight(1f))
                                if(p.screen !in tabs && m.canBack) {
                                    TextButton({ m.back() },Modifier.heightIn(min=Tokens.tapTarget)) { Text("Back",color=Tokens.onBrand) }
                                } else {
                                    Text("Campus market",color=Tokens.canvas,style=MaterialTheme.typography.bodyMedium)
                                }
                            }
                            HorizontalDivider(thickness=2.dp,color=Tokens.accent)
                        }
                    }
                }
                Column(Modifier.weight(1f).widthIn(max=Tokens.contentWidth).fillMaxWidth()
                    .padding(horizontal=if(wide) Tokens.space8 else Tokens.space4)) {
                    if (m.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (m.notice.isNotEmpty()) Surface(Modifier.fillMaxWidth().padding(top=Tokens.space2),
                        color=Tokens.chip,shape=MaterialTheme.shapes.small,border=BorderStroke(1.dp,Tokens.border)) {
                        Text(m.notice,Modifier.padding(Tokens.space3).semantics { liveRegion=LiveRegionMode.Polite },
                            color=Tokens.brandStrong,style=MaterialTheme.typography.bodyMedium)
                    }
                    if (m.error.isNotEmpty() && m.form==null) {
                        Spacer(Modifier.height(Tokens.space2))
                        Alert(m.error)
                        Spacer(Modifier.height(Tokens.space2))
                        Act(stringResource(R.string.retry)) { keyboardFocus.clearFocus(); m.load() }
                    }
                    LazyColumn(Modifier.fillMaxSize(),state=list,verticalArrangement=Arrangement.spacedBy(Tokens.space4),
                        contentPadding=PaddingValues(vertical=Tokens.space5)) {
                        if(p.screen in listOf("Offers","Requests")) item { Discovery(m) }
                        else item {
                            Row(verticalAlignment=Alignment.CenterVertically) {
                                Heading(p.screen)
                                Spacer(Modifier.weight(1f))
                                TextButton({m.load()},Modifier.heightIn(min=Tokens.tapTarget)) { Text("Refresh") }
                            }
                        }
                        if(p==m.page && !m.busy && (m.error.isEmpty() || p.screen=="Account")) {
                            when(p.screen) {
                                "Offers","Requests","My listings","Photo","Link offer","Replies","Reviews" -> listings(m)
                                "Conversation","Inbox" -> messages(m)
                                "Account","Policy" -> item { Account(m,launch) }
                                else -> staff(m)
                            }
                        }
                    }
                }
                if (!wide && !typing) NavigationBar(containerColor=Tokens.surface,windowInsets=WindowInsets(0)) {
                    tabs.forEach { tab ->
                        key(tab) {
                            NavigationBarItem(selected == tab, { m.tab(tab) },
                                icon = { DestinationIcon(tab) },
                                label = { Text(tab, textAlign=TextAlign.Center) },
                                colors = NavigationBarItemDefaults.colors(
                                    indicatorColor=Tokens.chip,
                                    selectedIconColor=Tokens.brandStrong,
                                    selectedTextColor=Tokens.brandStrong,
                                    unselectedIconColor=Tokens.muted,
                                    unselectedTextColor=Tokens.muted))
                        }
                    }
                }
            }
        }
    }
    m.form?.let { key(it) { Editor(m,it) } }
}

@Composable private fun DestinationIcon(tab: String) {
    val resource = when (tab) {
        "Offers" -> R.drawable.nav_offers
        "Inbox" -> R.drawable.nav_inbox
        "Account" -> R.drawable.nav_account
        "Requests" -> R.drawable.nav_requests
        else -> R.drawable.nav_listings
    }
    Icon(painterResource(resource), contentDescription=null)
}

@Composable private fun Discovery(m: MarketModel) {
    val p=m.page
    val offers=p.screen=="Offers"
    var input by rememberSaveable(p.screen,p.query) { mutableStateOf(p.query) }
    val focus=LocalFocusManager.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    LaunchedEffect(p.query, p.category) {
        if (p.query.isNotEmpty() || p.category.isNotEmpty()) {
            focus.clearFocus(force=true)
            keyboard?.hide()
        }
    }
    val valid=OfferQuery.fromInput(input)!=null

    fun search(category: String) {
        keyboard?.hide()
        focus.clearFocus(force=true)
        if(valid) m.load(p.copy(query=input.trim(),category=category,number=1))
    }
    Spacer(Modifier.height(Tokens.space1))
    Text(if(offers) "Explore offers" else "Community requests",
        Modifier.semantics { heading() }, style=MaterialTheme.typography.headlineMedium,
        fontWeight=FontWeight.Bold)
    Spacer(Modifier.height(Tokens.space3))
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(Tokens.space2)) {
        OutlinedTextField(input,{ input=it },Modifier.weight(1f),singleLine=true,isError=!valid,
            shape=MaterialTheme.shapes.medium,
            colors=OutlinedTextFieldDefaults.colors(unfocusedContainerColor=Tokens.surface,
                focusedContainerColor=Tokens.surface),
            label={ Text(if(offers) stringResource(R.string.offer_query) else "Search requests by keyword") },
            keyboardOptions=KeyboardOptions(imeAction=ImeAction.Search, autoCorrectEnabled=false),
            keyboardActions=KeyboardActions(onSearch={search(p.category)}))
        Button({ search(p.category) },Modifier.heightIn(min=56.dp),shape=MaterialTheme.shapes.medium,enabled=valid) { Text(stringResource(R.string.search)) }
    }
    Spacer(Modifier.height(Tokens.space4))
    if (!valid) Alert(stringResource(R.string.offer_query_too_long,MAX_QUERY_LENGTH))

    if (m.categories.isNotEmpty() || m.member) Actions {
        if(m.member && m.categories.any { it.optBoolean("is_active") })
            Act(if(offers) "New offer" else "New request") { m.listing(offers) }
        FilterChip(p.category=="",{search("")},{ Text("All categories") })
        m.categories.forEach { category ->
            FilterChip(p.category==category.id,{search(category.id)},{ Text(category.s("name").take(28)) })
        }
    }
    if(m.busy) Note(if(offers) stringResource(R.string.loading_offers) else "Loading requests…")
    else if(m.error.isEmpty()) {
        if(m.content.items.isEmpty()) {
            Panel {
                val filtered = p.query.isNotEmpty() || p.category.isNotEmpty()
                Column(Modifier.fillMaxWidth().padding(vertical=Tokens.space3),
                    horizontalAlignment=Alignment.CenterHorizontally,
                    verticalArrangement=Arrangement.spacedBy(Tokens.space3)) {
                    if (!filtered) Image(painterResource(R.drawable.campus_market),null,
                        Modifier.widthIn(max=320.dp).fillMaxWidth().aspectRatio(320f/170))
                    Heading(if(offers) stringResource(R.string.no_offers) else "No matching requests.")
                    Text(if(filtered) "Try a different keyword or clear your filters."
                        else "New listings from your campus will appear here.",
                        color=Tokens.muted,textAlign=TextAlign.Center)
                    if(filtered) Act("Clear filters") { input=""; m.load(Page(p.screen)) }
                    else if(m.user.role=="guest") Button({m.tab("Account")},Modifier.heightIn(min=Tokens.tapTargetLg)) { Text("Sign in to participate") }
                }
            }
        } else Note(if(offers) stringResource(R.string.offer_result_count,m.content.items.size) else "Requests shown: "+m.content.items.size)
    }
}

@Composable private fun Editor(m: MarketModel,f: Form) {
    val values=remember { mutableStateMapOf<String,String>().apply { f.fields.forEach { put(it.key,it.initial) } } }
    var warning by remember { mutableStateOf("") }
    fun cancel() { if(!m.writing) { m.form=null; m.dismissError() } }
    Dialog(::cancel,properties=DialogProperties(usePlatformDefaultWidth=false)) {
        Surface(Modifier.padding(Tokens.space4).widthIn(max=560.dp).fillMaxWidth().imePadding(),
            color=Tokens.surface,shape=MaterialTheme.shapes.large,border=BorderStroke(1.dp,Tokens.border)) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(Tokens.space5),verticalArrangement=Arrangement.spacedBy(Tokens.space2)) {
                Heading(f.title)
                if(f.explanation.isNotBlank()) Note(f.explanation)
                f.fields.forEach { field ->
                    val v=values[field.key].orEmpty()
                    if(field.options.isEmpty()) OutlinedTextField(v,{ values[field.key]=it },Modifier.fillMaxWidth(),
                        label={Text(field.label)},maxLines=5,enabled=!m.writing)
                    else {
                        Note(field.label)
                        Actions { field.options.forEach { (id,label) ->
                            FilterChip(id==v,{values[field.key]=id},{Text(label)},enabled=!m.writing)
                        } }
                    }
                }
                if(warning.isNotBlank()) Alert(warning)
                if(m.error.isNotBlank()) Alert(m.error)
                Actions {
                    TextButton(::cancel,Modifier.heightIn(min=Tokens.tapTarget),enabled=!m.writing) { Text("Cancel") }
                    Button({
                        warning=""
                        try {
                            val body=f.payload(values)
                            val path=if (f.path.endsWith("{account}")) {
                                val id=java.util.UUID.fromString(body.getString("account").also { body.remove("account") })
                                "actions/reinstate/"+id
                            } else f.path
                            m.send(path,body,f.after)
                        }
                        catch(e: IllegalArgumentException) { warning=e.message.orEmpty() }
                    },Modifier.heightIn(min=Tokens.tapTargetLg),enabled=!m.writing) { Text(if(m.writing) "Saving…" else "Confirm") }
                }
            }
        }
    }
}
