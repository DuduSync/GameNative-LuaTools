package app.gamenative.ui.screen.luatools

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.gamenative.R
import app.gamenative.luatools.LuaToolsManager
import app.gamenative.luatools.LuaToolsPrefs
import app.gamenative.luatools.LuaToolsRepository
import app.gamenative.luatools.SteamStoreSearchClient
import app.gamenative.service.SteamService
import app.gamenative.ui.theme.PluviaTheme
import com.skydoves.landscapist.ImageOptions
import com.skydoves.landscapist.coil.CoilImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber

/**
 * Catalog for community-manifest games.
 *
 * Tab 1 searches the Steam store by name — the ID comes from the store, so the user never has
 * to look an AppID up anywhere. Adding runs the LuaTools pipeline and, by default, starts the
 * download right away.
 *
 * Tab 2 lists what was added: what is installed, how much space it takes, and a delete that
 * removes files, the synthetic licence, cached manifests and depot keys in one go.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LuaToolsCatalogScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val search = remember { SteamStoreSearchClient() }

    var tab by remember { mutableStateOf(0) } // 0 = search, 1 = added
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<SteamStoreSearchClient.Result>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf(false) }
    val busy = remember { mutableStateMapOf<Int, String>() } // appId -> status line
    var entries by remember { mutableStateOf<List<LuaToolsManager.Entry>>(emptyList()) }
    var confirmDelete by remember { mutableStateOf<LuaToolsManager.Entry?>(null) }

    suspend fun reloadAdded() {
        entries = runCatching { LuaToolsManager.list() }.getOrElse { emptyList() }
    }
    LaunchedEffect(tab) { reloadAdded() }

    fun doSearch() {
        val q = query.trim()
        if (q.length < 2) return
        searching = true
        searched = true
        scope.launch {
            results = withContext(Dispatchers.IO) { search.search(q, limit = 40) }
            searching = false
        }
    }

    fun add(appId: Int, name: String) {
        if (busy.containsKey(appId)) return
        busy[appId] = context.getString(R.string.lt_fetching)
        scope.launch {
            val added = LuaToolsRepository.addGame(appId)
            busy[appId] = added.fold(
                onSuccess = { context.getString(R.string.lt_added_x, it.depotKeyCount, it.manifestIdCount) },
                onFailure = { context.getString(R.string.lt_add_failed, it.message ?: "") },
            )
            reloadAdded()
            // Download immediately: the whole point of the catalog is add-and-play.
            added.onSuccess {
                runCatching {
                    SteamService.downloadApp(
                        appId,
                        SteamService.resumeModeFor(appId),
                    )
                }.onFailure { Timber.w(it, "LuaTools: auto-download for $appId failed") }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.lt_catalog_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                },
            )
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            // Tab switch
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                TabButton(stringResource(R.string.lt_tab_search), tab == 0, Modifier.weight(1f)) { tab = 0 }
                Spacer(Modifier.width(8.dp))
                TabButton(
                    stringResource(R.string.lt_tab_added, entries.size),
                    tab == 1,
                    Modifier.weight(1f),
                ) { tab = 1 }
            }

            if (tab == 0) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        label = { Text(stringResource(R.string.lt_search_label)) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = ::doSearch, enabled = !searching && query.trim().length >= 2) {
                        Text(stringResource(R.string.lt_search_action))
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (searching) {
                    Row(
                        Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.lt_working))
                    }
                } else if (searched && results.isEmpty()) {
                    Text(
                        stringResource(R.string.lt_search_empty),
                        Modifier.padding(16.dp),
                        color = PluviaTheme.colors.textMuted,
                    )
                }
                LazyColumn(Modifier.fillMaxSize()) {
                    items(results, key = { it.appId }) { r ->
                        StoreRow(
                            name = r.name,
                            appId = r.appId,
                            status = busy[r.appId],
                            actionLabel = stringResource(R.string.lt_catalog_add),
                            onAction = { add(r.appId, r.name) },
                        )
                    }
                }
            } else {
                if (entries.isEmpty()) {
                    Text(
                        stringResource(R.string.lt_added_empty),
                        Modifier.padding(16.dp),
                        color = PluviaTheme.colors.textMuted,
                    )
                }
                LazyColumn(Modifier.fillMaxSize()) {
                    items(entries, key = { it.appId }) { e ->
                        AddedRow(
                            entry = e,
                            onDelete = { confirmDelete = e },
                        )
                    }
                }
            }
        }
    }

    confirmDelete?.let { e ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text(stringResource(R.string.lt_remove_title, e.name)) },
            text = { Text(stringResource(R.string.lt_remove_body, e.sizeLabel)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = null
                    scope.launch {
                        runCatching { SteamService.deleteApp(e.appId) }
                        runCatching { app.gamenative.luatools.LuaToolsPrefs.removeAddedAppId(e.appId) }
                        reloadAdded()
                    }
                }) { Text(stringResource(R.string.lt_remove_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun TabButton(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val bg = if (selected) PluviaTheme.colors.accentCyan else MaterialTheme.colorScheme.surfaceVariant
    Box(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
private fun StoreRow(
    name: String,
    appId: Int,
    status: String?,
    actionLabel: String,
    onAction: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoilImage(
            imageModel = { "https://shared.akamai.steamstatic.com/store_item_assets/steam/apps/$appId/capsule_231x87.jpg" },
            imageOptions = ImageOptions(contentScale = ContentScale.Crop),
            modifier = Modifier.width(96.dp).height(45.dp).clip(RoundedCornerShape(6.dp)),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name, maxLines = 1)
            Text(
                status ?: "App $appId",
                style = MaterialTheme.typography.labelSmall,
                color = PluviaTheme.colors.textMuted,
                maxLines = 2,
            )
        }
        Spacer(Modifier.width(8.dp))
        Button(onClick = onAction, enabled = status == null) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(actionLabel)
        }
    }
}

@Composable
private fun AddedRow(entry: LuaToolsManager.Entry, onDelete: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(entry.name, maxLines = 1)
            Text(
                buildString {
                    append(if (entry.installed) "Instalado" else "Não instalado")
                    append(" · ")
                    append(entry.sizeLabel)
                    if (entry.depotKeyCount > 0) append(" · ${entry.depotKeyCount} chaves")
                },
                style = MaterialTheme.typography.labelSmall,
                color = PluviaTheme.colors.textMuted,
            )
        }
        IconButton(onClick = onDelete) {
            Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.uninstall))
        }
    }
}
