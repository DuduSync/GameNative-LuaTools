package app.gamenative.ui.screen.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.gamenative.R
import app.gamenative.luatools.FixesRepository
import app.gamenative.luatools.LuaToolsPrefs
import app.gamenative.ui.util.SnackbarManager
import kotlinx.coroutines.launch
import timber.log.Timber

/**
 * "Install Fix" entry point for a Steam game added from a community manifest.
 *
 * Fixes (crack/bypass DLLs and online-play patches) are what make an added title
 * actually launch: the depot download gives you the game files, but the DRM
 * handshake still expects an owned licence. A fix replaces that DLL and the DLL
 * overrides recorded here are re-applied on every launch by
 * [app.gamenative.gamefixes.GameFixesRegistry].
 *
 * Only shown for apps LuaTools added — owned games get their Steam DLL from
 * GameNative's own launcher pipeline and must not be patched.
 */
@Composable
fun LuaToolsFixDialog(
    appId: Int,
    gameName: String,
    visible: Boolean,
    onDismiss: () -> Unit,
) {
    if (!visible || appId <= 0) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isAdded = remember(appId) {
        runCatching { LuaToolsPrefs.getAddedAppIds().contains(appId) }.getOrDefault(false)
    }
    if (!isAdded) {
        AlertDialog(
            onDismissRequest = onDismiss,
            confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ok)) } },
            title = { Text(stringResource(R.string.lt_fix_title)) },
            text = { Text(stringResource(R.string.lt_fix_not_added)) },
        )
        return
    }

    var options by remember(appId) { mutableStateOf<List<FixesRepository.FixOption>?>(null) }
    var loading by remember(appId) { mutableStateOf(false) }
    var installing by remember(appId) { mutableStateOf<String?>(null) }
    var status by remember(appId) { mutableStateOf<String?>(null) }

    if (options == null && !loading) {
        loading = true
        scope.launch {
            options = runCatching { FixesRepository.listFixes(appId, gameName) }
                .getOrElse { Timber.w(it, "LuaTools fix list failed"); emptyList() }
            loading = false
        }
    }

    AlertDialog(
        onDismissRequest = { if (installing == null) onDismiss() },
        confirmButton = {
            TextButton(onClick = onDismiss, enabled = installing == null) {
                Text(stringResource(R.string.close))
            }
        },
        title = { Text(stringResource(R.string.lt_fix_title)) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.lt_fix_desc, gameName),
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(8.dp))
                when {
                    loading -> Text(stringResource(R.string.lt_working))
                    options.isNullOrEmpty() -> Text(stringResource(R.string.lt_fix_none))
                    else -> options!!.forEach { option ->
                        OutlinedButton(
                            onClick = {
                                installing = option.title
                                status = null
                                scope.launch {
                                    val result: Result<FixesRepository.FixResult> = runCatching {
                                        FixesRepository.applyFix(appId, option).getOrThrow()
                                    }
                                    installing = null
                                    status = result.fold(
                                        onSuccess = {
                                            context.getString(
                                                R.string.lt_fix_ok, option.title, it.files,
                                            )
                                        },
                                        onFailure = {
                                            context.getString(
                                                R.string.lt_fix_failed, it.message ?: "",
                                            )
                                        },
                                    )
                                    result.onSuccess { r: FixesRepository.FixResult ->
                                        SnackbarManager.show(
                                            context.getString(R.string.lt_fix_ok, option.title, r.files),
                                        )
                                    }
                                }
                            },
                            enabled = installing == null,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                        ) {
                            Text("${option.source} · ${option.title} [${option.badge}]")
                        }
                    }
                }
                if (installing != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.lt_working))
                }
                status?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
    )
}

/**
 * Adds a non-owned Steam app to the library by AppID from the game screen.
 * Mirrors the settings entry point but stays next to the game you just opened.
 */
@Composable
fun LuaToolsAddButton(
    appId: Int,
    gameName: String,
    modifier: Modifier = Modifier,
) {
    if (appId <= 0) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val added = remember(appId) {
        runCatching { LuaToolsPrefs.getAddedAppIds().contains(appId) }.getOrDefault(false)
    }
    if (added) return
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }

    Column(modifier.fillMaxWidth()) {
        Button(
            onClick = {
                busy = true
                status = null
                scope.launch {
                    val result = app.gamenative.luatools.LuaToolsRepository.addGame(appId)
                    busy = false
                    status = result.fold(
                        onSuccess = {
                            context.getString(
                                R.string.lt_add_success, it.appId, it.depotKeyCount, it.manifestIdCount,
                            )
                        },
                        onFailure = { context.getString(R.string.lt_add_failed, it.message ?: "") },
                    )
                }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                if (busy) stringResource(R.string.lt_fetching) else stringResource(R.string.lt_add_game),
            )
        }
        status?.let {
            Spacer(Modifier.height(4.dp))
            Text(it, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** True when this Steam app was added from a community manifest (not owned). */
fun isLuaToolsAddedApp(appId: Int): Boolean =
    appId > 0 && runCatching { LuaToolsPrefs.getAddedAppIds().contains(appId) }.getOrDefault(false)
