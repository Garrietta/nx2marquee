package com.nx.android.domain.ports

import org.json.JSONArray
import org.json.JSONObject

/**
 * The Recompa index (https://recompa.app/index.json) and Marquee's curated ports (assets
 * `discover/ports_curated.json`) read with org.json into the same types Marquee decodes them into
 * ([RecompaIndex], [Port]), so [mapCatalogPort] and [mergeCatalogs] work on them unchanged.
 *
 * Like Marquee's reader, a text that is not JSON, or an index whose `schema_version` is not
 * [RECOMPA_SCHEMA_VERSION], gives null: a schema change must never feed wrong data into the page,
 * and the caller falls back to the curated ports.
 */
object RecompaJson {

    fun parseIndex(text: String): RecompaIndex? = try {
        val o = JSONObject(text)
        val schema = o.optInt("schema_version", 0)
        if (schema != RECOMPA_SCHEMA_VERSION) null
        else RecompaIndex(
            schema_version = schema,
            generated_at = o.optString("generated_at"),
            ports = o.optJSONArray("ports").objects().map(::port),
            platforms = o.optJSONArray("platforms").objects().map { RecompaPlatform(it.optString("id"), it.optString("name")) },
        )
    } catch (e: Exception) {
        null
    }

    /** Marquee's curated ports (the 5 it ships); empty when the text is not the catalog. */
    fun parseCurated(text: String): List<Port> = try {
        JSONObject(text).optJSONArray("ports").objects().map { p ->
            Port(
                id = p.optString("id"),
                title = p.optString("title"),
                game = p.optString("game"),
                system = p.optString("system"),
                type = p.optString("type"),
                repo = p.optString("repo"),
                releasesUrl = p.optString("releasesUrl"),
                packageNames = p.optJSONArray("packageNames").strings(),
                fileExtensions = p.optJSONArray("fileExtensions").strings(),
                fileNameHints = p.optJSONArray("fileNameHints").strings(),
                fileNameRegex = p.str("fileNameRegex"),
                requiredDump = p.optString("requiredDump"),
                minAndroid = p.optInt("minAndroid", 24),
                notes = p.optString("notes"),
            )
        }.filter { it.id.isNotEmpty() }
    } catch (e: Exception) {
        emptyList()
    }

    private fun port(p: JSONObject) = RecompaPort(
        id = p.optString("id"),
        name = p.optString("name"),
        game = p.optString("game"),
        original_platform = p.optString("original_platform"),
        type = p.optString("type"),
        description = p.optString("description"),
        downloads = p.long("downloads"),
        forks = p.optJSONArray("forks").objects().map(::fork),
        requirements = p.optJSONObject("requirements")?.let { r ->
            RecompaRequirements(
                abi = r.optJSONArray("abi").strings(),
                min_sdk = if (r.has("min_sdk") && !r.isNull("min_sdk")) r.optInt("min_sdk") else null,
                vulkan = if (r.has("vulkan") && !r.isNull("vulkan")) r.optBoolean("vulkan") else null,
            )
        },
        // absent and empty are different: no assets[] at all means "no file info in the catalog"
        assets = p.optJSONArray("assets")?.objects()?.map(::asset),
        art = p.optJSONObject("art")?.let {
            RecompaArt(
                cover = it.str("cover"),
                hero = it.str("hero"),
                logo = it.str("logo"),
                igdbCover = it.str("igdb_cover"),
                screenshot = it.optJSONArray("screenshots").strings().firstOrNull(),
            )
        },
    )

    private fun fork(f: JSONObject) = RecompaFork(
        repo = f.optString("repo"),
        name = f.str("name"),
        packageName = f.str("package"),
        signer_sha256 = f.str("signer_sha256"),
        verified = if (f.has("verified") && !f.isNull("verified")) f.optBoolean("verified") else null,
        release = f.optJSONObject("release")?.let { r ->
            RecompaRelease(
                tag = r.optString("tag"),
                asset = r.optJSONObject("asset")?.let { a ->
                    RecompaReleaseAsset(a.optString("name"), a.optString("url"), a.optLong("size", 0L), a.optString("sha256"))
                },
            )
        },
    )

    private fun asset(a: JSONObject) = RecompaAsset(
        id = a.optString("id"),
        label = a.optString("label"),
        accepted = a.optJSONArray("accepted").objects().map { RecompaAccepted(it.str("label"), it.optString("format")) },
        convert_from = a.optJSONArray("convert_from").strings(),
        zip_ok = a.optBoolean("zip_ok", false),
        manual = a.optBoolean("manual", false),
        instructionsMd = a.optString("instructions_md"),
    )

    private fun JSONArray?.objects(): List<JSONObject> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

    private fun JSONArray?.strings(): List<String> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { i -> optString(i).takeIf { it.isNotEmpty() } }

    /** A string that may be missing or null (optString would turn null into "null"). */
    private fun JSONObject.str(key: String): String? =
        if (!has(key) || isNull(key)) null else optString(key).takeIf { it.isNotEmpty() }

    private fun JSONObject.long(key: String): Long? =
        if (!has(key) || isNull(key)) null else optLong(key)
}
