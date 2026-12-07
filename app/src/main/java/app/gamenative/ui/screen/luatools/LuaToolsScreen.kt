package app.gamenative.ui.screen.luatools

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.gamenative.R
import app.gamenative.ui.screen.settings.SettingsGroupLuaTools
import app.gamenative.ui.theme.PluviaTheme

/**
 * LuaTools as a first-class destination.
 *
 * The settings group used to live at the very bottom of Settings, which meant scrolling
 * through the whole page to reach the one thing this fork exists for. It gets its own
 * screen now, reachable from the system menu, and the catalog is one tap away at the top.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LuaToolsScreen(onBack: () -> Unit) {
    var showCatalog by remember { mutableStateOf(false) }

    if (showCatalog) {
        LuaToolsCatalogScreen(onBack = { showCatalog = false })
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.lt_section_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                },
            )
        },
    ) { pad ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(pad)
                .verticalScroll(rememberScrollState()),
        ) {
            // The catalog first: it is what most people come here for.
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Button(
                    onClick = { showCatalog = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.lt_open_catalog))
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.lt_open_catalog_sub),
                    style = MaterialTheme.typography.labelSmall,
                    color = PluviaTheme.colors.textMuted,
                )
            }

            SettingsGroupLuaTools()

            Spacer(Modifier.height(32.dp))
        }
    }
}
