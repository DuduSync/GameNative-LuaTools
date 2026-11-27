package app.gamenative.luatools

import java.lang.reflect.Field
import java.util.zip.ZipInputStream
import timber.log.Timber
import `in`.dragonbra.javasteam.depotdownloader.DepotDownloader

/**
 * Seeds LuaTools-supplied depot decryption keys into JavaSteam's DepotDownloader
 * at runtime, so a non-owned depot — for which Steam refuses to hand out a key —
 * can still be decrypted.
 *
 * JavaSteam's `Steam3Session.requestDepotKey()` short-circuits whenever the key
 * is already present in its `depotKeys` map. By reflecting into the downloader's
 * `steam3` session and pre-populating that map before the download starts, we
 * make it use our keys instead of asking Steam. This needs no change to (or
 * rebuild of) the JavaSteam dependency.
 *
 * GameNative 1.4.x only still routes **Workshop** downloads through
 * JavaSteam's DepotDownloader (game depots moved to the native `gn-download`
 * engine, whose key lookup is patched in `GameDownloadService`). That is the
 * call site that uses this.
 *
 * Note: relies on the internal field names `steam3` / `depotKeys`, which are
 * preserved in debug builds. If a future JavaSteam version renames them the seed
 * simply no-ops (logged) and owned games are unaffected.
 */
object LuaDepotKeyInjector {

    fun seed(depotDownloader: Any?) {
        if (depotDownloader == null) return
        val keys = LuaDepotKeyProvider.allBytes()
        if (keys.isEmpty()) return

        runCatching {
            val steam3 = readField(depotDownloader, "steam3") ?: return
            @Suppress("UNCHECKED_CAST")
            val depotKeys = readField(steam3, "depotKeys") as? MutableMap<Int, ByteArray> ?: return

            var added = 0
            keys.forEach { (depotId, key) ->
                if (depotKeys.putIfAbsent(depotId, key) == null) added++
            }
            Timber.i("LuaTools: seeded $added depot key(s) into DepotDownloader")
        }.onFailure {
            Timber.w(it, "LuaTools: depot key injection failed (JavaSteam internals changed?)")
        }
    }

    fun seed(depotDownloader: DepotDownloader?) = seed(depotDownloader as Any?)

    /** Reads a (possibly private/internal) field by name, walking up the class hierarchy. */
    private fun readField(target: Any, name: String): Any? {
        var cls: Class<*>? = target.javaClass
        while (cls != null) {
            try {
                val field: Field = cls.getDeclaredField(name)
                field.isAccessible = true
                return field.get(target)
            } catch (_: NoSuchFieldException) {
                cls = cls.superclass
            }
        }
        return null
    }
}

/**
 * Looks for a SteamTools-style `.lua` (and any `.manifest` next to it) that the
 * user dropped into the app's private storage, so a manifest can be added
 * without any network source:
 *
 * ```
 * Android/data/app.gamenative/files/luatools/730.lua
 * Android/data/app.gamenative/files/luatools/730_730.manifest   (optional)
 * ```
 *
 * The same `.lua`/`.manifest` the PC-side LuaTools app downloads. Returns null
 * when there is no local file for [appId].
 */
object LuaLocalFiles {
    private const val DIR = "luatools"

    fun dir(context: android.content.Context) = java.io.File(context.filesDir, DIR)

    fun findLua(context: android.content.Context, appId: Int): java.io.File? {
        val f = java.io.File(dir(context), "$appId.lua")
        return f.takeIf { it.isFile }
    }

    /** Manifest blobs named `<depotId>_<gid>.manifest`, keyed by file name. */
    fun manifests(context: android.content.Context, appId: Int): Map<String, ByteArray> {
        val d = dir(context)
        val out = LinkedHashMap<String, ByteArray>()
        d.listFiles { f -> f.isFile && f.name.endsWith(".manifest") }?.forEach { f ->
            runCatching { out[f.name] = f.readBytes() }
        }
        return out
    }

    /** Pulls `<appid>.lua` / `*.manifest` out of a user-picked zip into [DIR]. */
    fun importZip(context: android.content.Context, zipBytes: ByteArray, appId: Int): Int {
        val d = dir(context).apply { mkdirs() }
        var wrote = 0
        ZipInputStream(zipBytes.inputStream().buffered()).use { zis ->
            var e = zis.nextEntry
            while (e != null) {
                val base = e.name.substringAfterLast('/')
                if (!e.isDirectory && (base.matches(Regex("""\d+\.lua""")) || base.endsWith(".manifest"))) {
                    runCatching { java.io.File(d, base).writeBytes(zis.readBytes()); wrote++ }
                }
                zis.closeEntry()
                e = zis.nextEntry
            }
        }
        Timber.i("LuaTools: imported $wrote local file(s) for $appId")
        return wrote
    }
}
