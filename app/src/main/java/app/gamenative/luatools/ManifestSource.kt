package app.gamenative.luatools

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * A LuaTools manifest source. Mirrors the entries in the original plugin's
 * `api.json` / `load_free_manifest_apis` list: a named endpoint whose URL may
 * contain the `<appid>` placeholder and, optionally, one or more API-key
 * placeholders (e.g. `<moapikey>`).
 */
@Serializable
data class ManifestSource(
    val name: String,
    val url: String,
    @SerialName("success_code") val successCode: Int = 200,
    @SerialName("unavailable_code") val unavailableCode: Int = 404,
    val enabled: Boolean = true,
)

@Serializable
data class ManifestSourceList(
    @SerialName("api_list") val apiList: List<ManifestSource> = emptyList(),
)

object ManifestSources {
    const val APPID_PLACEHOLDER = "<appid>"

    /** Any placeholder whose name contains "key" is treated as a user-supplied API key. */
    val KEY_PLACEHOLDER = Regex("<[a-zA-Z0-9_]*key[a-zA-Z0-9_]*>", RegexOption.IGNORE_CASE)

    /**
     * Bundled default sources.
     *
     * `steamtools.games` is the only one that answered at all (Nov 2026): it serves the
     * same SteamTools package the PC-side generator produces — `<appid>_public.lua`
     * with `addappid` keys + `setManifestid` gids inside a zip. TwentyTwo Cloud was
     * answering 521 and the Sushi repo was deleted, so neither is bundled any more.
     * Ryuu still works but needs a session cookie, so it stays off until a key is set.
     */
    val DEFAULTS: List<ManifestSource> = listOf(
        // ManiLuaHub: open registry, no account and no API key. Its metadata endpoint is
        // public; the file endpoints answer 200 but have been shipping 0 bytes, so it is
        // tried first and falls through cleanly when empty.
        ManifestSource(
            "ManiLuaHub",
            "https://maniluahub.com/api/files/<appid>/zip",
        ),
        // Hubcap: the one that delivers the .manifest binaries the downloader needs.
        // Free key, 25 manifests/day.
        ManifestSource(
            "Hubcap",
            "https://hubcapmanifest.com/api/v1/manifest/<appid>?api_key=<moapikey>",
        ),
        // ManifestHub: free key valid 24h, issued at manifesthub2.filegear-sg.me.
        // Takes depot+manifest ids, so it is used through its zip-compatible path only.
        ManifestSource(
            "ManifestHub",
            "https://api.manifesthub2.filegear-sg.me/zip?apikey=<mhkey>&appid=<appid>",
            enabled = false,
        ),
        // Dead as of Dec/2026 — kept visible so the toggle explains itself.
        ManifestSource(
            "Steamtools.games",
            "https://steamtools.games/api/files/<appid>/zip",
            enabled = false,
        ),
        ManifestSource(
            "Ryuu",
            "https://generator.ryuu.lol/api/download/<appid>?auth_key=<moapikey>",
            enabled = false,
        ),
        ManifestSource(
            "TwentyTwo Cloud",
            "https://api.twentytwocloud.com/download?appid=<appid>",
            enabled = false,
        ),
        ManifestSource(
            "Sushi",
            "https://raw.githubusercontent.com/sushi-dev55-alt/sushitools-games-repo-alt/refs/heads/main/<appid>.zip",
            enabled = false,
        ),
    )

    private val PLACEHOLDER_LABELS = mapOf(
        "<moapikey>" to "Hubcap API key",
        "<mhkey>" to "ManifestHub API key",
    )

    fun placeholdersIn(url: String): List<String> =
        KEY_PLACEHOLDER.findAll(url).map { it.value }.distinct().toList()

    fun labelFor(placeholder: String): String =
        PLACEHOLDER_LABELS[placeholder]
            ?: placeholder.trim('<', '>').replace('_', ' ')
                .replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
}
