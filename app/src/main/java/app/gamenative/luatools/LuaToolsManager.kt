package app.gamenative.luatools

import app.gamenative.service.SteamService
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber

/**
 * Management for games added from a community manifest — the ones that have a synthetic
 * licence and no Steam ownership behind them.
 *
 * These are exactly the entries GameNative's normal library flow cannot clean up properly:
 * "uninstall" removes the files but leaves the entry looking owned, and nothing removes the
 * fake licence. This gives the user one place to list them and delete them for real.
 */
object LuaToolsManager {

    /** One added game, with what is actually on disk right now. */
    data class Entry(
        val appId: Int,
        val name: String,
        val installed: Boolean,
        val sizeBytes: Long,
        val depotKeyCount: Int,
        val cachedManifestCount: Int,
    ) {
        val sizeLabel: String
            get() = when {
                sizeBytes <= 0L -> "—"
                sizeBytes >= 1L shl 30 -> "%.1f GB".format(sizeBytes.toDouble() / (1L shl 30))
                else -> "%d MB".format(sizeBytes / (1L shl 20))
            }
    }

    /** Every app added from a manifest, newest state read from the DB and the filesystem. */
    suspend fun list(): List<Entry> = withContext(Dispatchers.IO) {
        LuaToolsPrefs.getAddedAppIds().mapNotNull { appId ->
            runCatching {
                val app = SteamService.getAppInfoOf(appId)
                val dir = File(SteamService.getAppDirPath(appId))
                val cache = File(
                    SteamService.instance?.applicationContext?.filesDir ?: return@runCatching null,
                    "luatools_manifests/$appId",
                )
                Entry(
                    appId = appId,
                    name = app?.name?.takeIf { it.isNotBlank() } ?: "App $appId",
                    installed = dir.isDirectory && dir.listFiles()?.isNotEmpty() == true,
                    sizeBytes = if (dir.isDirectory) dirSize(dir) else 0L,
                    depotKeyCount = LuaToolsPrefs.getDepotKeys().keys.count { it in depotIdsOf(appId) },
                    cachedManifestCount = cache.listFiles { f -> f.isFile && f.name.endsWith(".manifest") }
                        ?.size ?: 0,
                )
            }.getOrNull()
        }.sortedBy { it.name.lowercase() }
    }

    /**
     * Removes an added game completely: files, the synthetic licence (so it stops showing up
     * as owned), the cached manifests, its depot keys and the "added" mark.
     * Returns true when the files are gone.
     */
    suspend fun remove(appId: Int): Boolean = withContext(Dispatchers.IO) {
        var ok = true
        runCatching {
            if (SteamService.isAppInstalled(appId)) {
                ok = SteamService.deleteApp(appId)
            }
        }.onFailure { Timber.w(it, "LuaTools: deleteApp($appId) failed") }

        runCatching {
            SteamService.instance?.licenseDao?.let { dao ->
                val pkg = SteamService.getAppInfoOf(appId)?.packageId ?: appId
                dao.deleteStaleLicenses(listOf(pkg))
            }
        }.onFailure { Timber.w(it, "LuaTools: licence cleanup for $appId failed") }

        runCatching {
            File(
                SteamService.instance?.applicationContext?.filesDir ?: return@runCatching,
                "luatools_manifests/$appId",
            ).deleteRecursively()
        }

        runCatching {
            val keys = LuaToolsPrefs.getDepotKeys().toMutableMap()
            depotIdsOf(appId).forEach { keys.remove(it) }
            LuaToolsPrefs.setDepotKeys(keys)
        }

        LuaToolsPrefs.removeAddedAppId(appId)
        Timber.i("LuaTools: removed $appId (files deleted = $ok)")
        ok
    }

    /** Depot ids that belong to [appId], read from the app's PICS entry when present. */
    private fun depotIdsOf(appId: Int): Set<Int> =
        runCatching { SteamService.getAppInfoOf(appId)?.depots?.keys.orEmpty() }.getOrDefault(emptySet())

    private fun dirSize(dir: File): Long =
        runCatching {
            dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }.getOrDefault(0L)
}
