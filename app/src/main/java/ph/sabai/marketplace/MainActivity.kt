package ph.sabai.marketplace

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import java.io.IOException

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repository = OfferRepository(BuildConfig.API_ORIGIN)

        setContent {
            MaterialTheme {
                Scaffold { contentPadding ->
                    OfferSearch(repository, Modifier.padding(contentPadding))
                }
            }
        }
    }
}

private sealed interface SearchState {
    data object Loading : SearchState
    data object Failed : SearchState
    data class Loaded(val offers: List<Offer>) : SearchState
}

@Composable
private fun OfferSearch(repository: OfferRepository, modifier: Modifier = Modifier) {
    var input by rememberSaveable { mutableStateOf("") }
    var submittedQuery by rememberSaveable { mutableStateOf("") }
    var attempt by rememberSaveable { mutableIntStateOf(0) }
    var state by remember { mutableStateOf<SearchState>(SearchState.Loading) }
    val focusManager = LocalFocusManager.current
    val query = OfferQuery.fromInput(input)
    val invalidQuery = query == null
    val submit = {
        if (query != null) {
            submittedQuery = query.keyword
            attempt += 1
            focusManager.clearFocus()
        }
    }

    LaunchedEffect(submittedQuery, attempt) {
        state = SearchState.Loading
        state = try {
            val offers = withContext(Dispatchers.IO) { repository.search(submittedQuery) }
            SearchState.Loaded(offers)
        } catch (_: IOException) {
            SearchState.Failed
        } catch (_: JSONException) {
            SearchState.Failed
        }
    }

    Column(
        modifier = modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.semantics { heading() },
        )
        OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.offer_query)) },
            supportingText = if (invalidQuery) {
                { Text(stringResource(R.string.offer_query_too_long, MAX_QUERY_LENGTH)) }
            } else {
                null
            },
            singleLine = true,
            isError = invalidQuery,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { submit() }),
        )
        Button(onClick = submit, enabled = !invalidQuery) {
            Text(stringResource(R.string.search))
        }

        when (val current = state) {
            SearchState.Loading -> {
                SearchStatus(stringResource(R.string.loading_offers))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            SearchState.Failed -> {
                SearchStatus(stringResource(R.string.offer_search_failed))
                Button(onClick = { attempt += 1 }) {
                    Text(stringResource(R.string.retry))
                }
            }
            is SearchState.Loaded -> {
                if (current.offers.isEmpty()) {
                    SearchStatus(stringResource(R.string.no_offers))
                } else {
                    SearchStatus(stringResource(R.string.offer_result_count, current.offers.size))
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(current.offers, key = { it.uuid }) { offer ->
                            OutlinedCard(Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(offer.title, style = MaterialTheme.typography.titleMedium)
                                    Text(offer.description, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        stringResource(R.string.offer_byline, offer.owner, offer.area),
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchStatus(message: String) {
    Text(message, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
}
