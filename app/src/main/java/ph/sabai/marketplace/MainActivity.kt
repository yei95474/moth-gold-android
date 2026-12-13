package ph.sabai.marketplace

import androidx.compose.foundation.*
import androidx.compose.foundation.shape.RoundedCornerShape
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
            MaterialTheme(colorScheme=lightColorScheme(primary=Color(0xFF315B47),onPrimary=Color.White,
                background=Color(0xFFF7F5EF),surface=Color.White,onSurface=Color(0xFF1D2924),
                onBackground=Color(0xFF1D2924),error=Color(0xFFA3332C),
                outline=Color(0xFF59665F),secondaryContainer=Color(0xFFE9EEE9),outlineVariant=Color(0xFFDCE2DC))) {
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
    Text(text,color=Color(0xFF59665F),style=MaterialTheme.typography.bodyMedium)
}
@Composable internal fun Panel(body: @Composable ColumnScope.()->Unit) {
    Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=Color.White),
        shape=RoundedCornerShape(20.dp),border=BorderStroke(1.dp,Color(0xFFDCE2DC))) {
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp),content=body)
    }
}
@Composable internal fun Actions(body: @Composable RowScope.()->Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp),
        verticalAlignment=Alignment.CenterVertically,content=body)
}
@Composable internal fun Act(label: String,click: ()->Unit) {
    OutlinedButton(onClick=click) { Text(label) }
}
@Composable private fun Alert(text: String) {
    Text(text,Modifier.semantics { liveRegion=LiveRegionMode.Polite },color=MaterialTheme.colorScheme.error)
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
    Scaffold(containerColor = Color(0xFFF7F5EF)) { insets ->
        Row(Modifier.padding(insets).fillMaxSize().imePadding()) {
            if (wide) NavigationRail(containerColor = Color.White) {
                tabs.forEach { tab ->
                    key(tab) {
                        NavigationRailItem(selected == tab, { m.tab(tab) },
                            icon = { DestinationIcon(tab) }, label = { Text(tab) })
                    }
                }
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                if (!compactHeight || p.screen !in tabs) {
                    Surface(color = Color(0xFF244635), modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(horizontal=16.dp).heightIn(min=64.dp),
                            verticalAlignment=Alignment.CenterVertically) {
                            Image(painterResource(R.drawable.ic_sabai),null,Modifier.size(40.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.app_name),color=Color.White,
                                style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
                            Spacer(Modifier.weight(1f))
                            if(p.screen !in tabs && m.canBack) {
                                TextButton({ m.back() }) { Text("Back",color=Color.White) }
                            } else {
                                Text("Campus market",color=Color(0xFFF7F5EF),style=MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
                Column(Modifier.weight(1f).widthIn(max=800.dp).fillMaxWidth()
                    .padding(horizontal=if(wide) 32.dp else 16.dp)) {
                    if (m.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (m.notice.isNotEmpty()) Text(m.notice,Modifier.semantics { liveRegion=LiveRegionMode.Polite })
                    if (m.error.isNotEmpty() && m.form==null) {
                        Alert(m.error)
                        Act(stringResource(R.string.retry)) { keyboardFocus.clearFocus(); m.load() }
                    }
                    LazyColumn(Modifier.fillMaxSize(),state=list,verticalArrangement=Arrangement.spacedBy(16.dp),
                        contentPadding=PaddingValues(vertical=20.dp)) {
                        if(p.screen in listOf("Offers","Requests")) item { Discovery(m) }
                        else item {
                            Row(verticalAlignment=Alignment.CenterVertically) {
                                Heading(p.screen)
                                Spacer(Modifier.weight(1f))
                                TextButton({m.load()}) { Text("Refresh") }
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
                if (!wide && !typing) NavigationBar(containerColor=Color.White,windowInsets=WindowInsets(0)) {
                    tabs.forEach { tab ->
                        key(tab) {
                            NavigationBarItem(selected == tab, { m.tab(tab) },
                                icon = { DestinationIcon(tab) },
                                label = { Text(tab, textAlign=TextAlign.Center) },
                                colors = NavigationBarItemDefaults.colors(
                                    indicatorColor=Color(0xFFE9EEE9),
                                    selectedIconColor=Color(0xFF244635),
                                    selectedTextColor=Color(0xFF244635),
                                    unselectedIconColor=Color(0xFF59665F)))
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
    Spacer(Modifier.height(4.dp))
    Text(if(offers) "Explore offers" else "Community requests",
        Modifier.semantics { heading() }, style=MaterialTheme.typography.headlineMedium,
        fontWeight=FontWeight.Bold)
    Spacer(Modifier.height(12.dp))
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(input,{ input=it },Modifier.weight(1f),singleLine=true,isError=!valid,
            shape=RoundedCornerShape(14.dp),
            colors=OutlinedTextFieldDefaults.colors(unfocusedContainerColor=Color.White,
                focusedContainerColor=Color.White, unfocusedBorderColor=Color(0xFFB4C2B7)),
            label={ Text(if(offers) stringResource(R.string.offer_query) else "Search requests by keyword") },
            keyboardOptions=KeyboardOptions(imeAction=ImeAction.Search, autoCorrectEnabled=false),
            keyboardActions=KeyboardActions(onSearch={search(p.category)}))
        Button({ search(p.category) },Modifier.heightIn(min=56.dp),shape=RoundedCornerShape(14.dp),enabled=valid) { Text(stringResource(R.string.search)) }
    }
    Spacer(Modifier.height(16.dp))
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
                Column(Modifier.fillMaxWidth().padding(vertical=12.dp),
                    horizontalAlignment=Alignment.CenterHorizontally,
                    verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    if (!filtered) Image(painterResource(R.drawable.campus_market),null,
                        Modifier.widthIn(max=320.dp).fillMaxWidth().aspectRatio(320f/170))
                    Heading(if(offers) stringResource(R.string.no_offers) else "No matching requests.")
                    Text(if(filtered) "Try a different keyword or clear your filters."
                        else "New listings from your campus will appear here.",
                        color=Color(0xFF59665F),textAlign=TextAlign.Center)
                    if(filtered) Act("Clear filters") { input=""; m.load(Page(p.screen)) }
                    else if(m.user.role=="guest") Button({m.tab("Account")}) { Text("Sign in to participate") }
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
        Surface(Modifier.padding(16.dp).widthIn(max=560.dp).fillMaxWidth().imePadding(),shape=MaterialTheme.shapes.large) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(18.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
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
                    TextButton(::cancel,enabled=!m.writing) { Text("Cancel") }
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
                    },enabled=!m.writing) { Text(if(m.writing) "Saving…" else "Confirm") }
                }
            }
        }
    }
}
