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
                secondaryContainer=Color(0xFFE2EDE4),outlineVariant=Color(0xFFDCE2DC))) {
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
    Text(text,color=Color(0xFF526359),style=MaterialTheme.typography.bodyMedium)
}
@Composable internal fun Panel(body: @Composable ColumnScope.()->Unit) {
    Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=Color.White),
        border=BorderStroke(1.dp,Color(0xFFDCE2DC))) {
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp),content=body)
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
    LaunchedEffect(p) { list.scrollToItem(0) }
    BackHandler(m.canBack) { m.back() }
    val tabs=listOf("Offers")+when(m.user.role) {
        "contributor" -> listOf("Requests","My listings","Inbox")
        "moderator" -> listOf("Moderation")
        "administrator" -> listOf("Pilot")
        "system_administrator" -> listOf("Operations")
        else -> emptyList()
    }+"Account"
    Scaffold { insets ->
        Column(Modifier.padding(insets).fillMaxSize().imePadding(),horizontalAlignment=Alignment.CenterHorizontally) {
            Surface(color=Color(0xFF244635),modifier=Modifier.fillMaxWidth()) {
                Row(Modifier.padding(horizontal=20.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
                    Image(painterResource(R.drawable.ic_sabai),null,Modifier.size(36.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.app_name),color=Color.White,style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    if(m.user.role=="guest") Text("CAMPUS  /  MARKET",color=Color(0xFFF3D791),style=MaterialTheme.typography.labelMedium)
                    else TextButton({m.tab("Account")}) { Text("Account",color=Color(0xFFF3D791)) }
                }
            }
            Column(Modifier.widthIn(max=780.dp).fillMaxWidth().padding(horizontal=16.dp)) {
                Actions {
                    if(p.screen !in tabs && m.canBack) Act("Back") { m.back() }
                    tabs.filter { it!="Account" || m.user.role=="guest" }.forEach { tab ->
                        FilterChip(p.screen==tab,{ m.tab(tab) },{ Text(tab) })
                    }
                }
                if (m.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (m.notice.isNotEmpty()) Text(m.notice,Modifier.semantics { liveRegion=LiveRegionMode.Polite })
                if (m.error.isNotEmpty() && m.form==null) {
                    Alert(m.error)
                    Act(stringResource(R.string.retry)) { m.load() }
                }
                LazyColumn(Modifier.fillMaxSize(),state=list,verticalArrangement=Arrangement.spacedBy(10.dp),
                    contentPadding=PaddingValues(vertical=10.dp)) {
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
        }
    }
    m.form?.let { key(it) { Editor(m,it) } }
}

@Composable private fun Discovery(m: MarketModel) {
    val p=m.page
    val offers=p.screen=="Offers"
    var input by rememberSaveable(p.screen,p.query) { mutableStateOf(p.query) }
    val valid=OfferQuery.fromInput(input)!=null
    val focus=LocalFocusManager.current
    fun search(category: String) {
        focus.clearFocus()
        if(valid) m.load(p.copy(query=input.trim(),category=category,number=1))
    }
    Heading(if(offers) "Explore offers" else "Community requests")
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(input,{ input=it },Modifier.weight(1f),singleLine=true,isError=!valid,
            label={ Text(if(offers) stringResource(R.string.offer_query) else "Search requests by keyword") },
            keyboardOptions=KeyboardOptions(imeAction=ImeAction.Search),
            keyboardActions=KeyboardActions(onSearch={search(p.category)}))
        Button({ search(p.category) },enabled=valid) { Text(stringResource(R.string.search)) }
    }
    if (!valid) Alert(stringResource(R.string.offer_query_too_long,MAX_QUERY_LENGTH))
    if(m.user.role=="guest" && m.categories.isNotEmpty()) Note("Filter by the same category as a listing")
    if (m.categories.isNotEmpty() || m.member) Actions {
        if(m.member && m.categories.any { it.optBoolean("is_active") })
            Act(if(offers) "New offer" else "New request") { m.listing(offers) }
        FilterChip(p.category=="",{search("")},{ Text("All") })
        m.categories.forEach { category ->
            FilterChip(p.category==category.id,{search(category.id)},{ Text(category.s("name").take(28)) })
        }
    }
    if(m.busy) Note(if(offers) stringResource(R.string.loading_offers) else "Loading requests…")
    else if(m.error.isEmpty()) {
        if(m.content.items.isEmpty()) {
            Panel {
                Heading(if(offers) stringResource(R.string.no_offers) else "No matching requests.")
                if(p.query.isNotEmpty() || p.category.isNotEmpty()) {
                    Note("Try a broader keyword or remove the category filter.")
                    Act("Clear filters") { input=""; m.load(Page(p.screen)) }
                } else {
                    Note("Active listings from members will appear here.")
                    if(m.user.role=="guest") Act("Sign in or read the rules") { m.tab("Account") }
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
