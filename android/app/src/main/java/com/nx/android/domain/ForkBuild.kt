package com.nx.android.domain

import org.json.JSONObject

/**
 * This fork's builds, the app's updates (the same scheme as the owner's Haven app).
 *
 * Every push of the `nx2marquee` branch is built and signed with the fork's key, and CI replaces one
 * pre-release of `Garrietta/nx2marquee`, tagged [ForkBuilds.TAG], with it (a branch that is tried out before
 * it is merged has one of its own, [ForkBuilds.tagsOf]): the APK
 * (`nx2marquee-build-<run number>.apk`) and a `Build: <run number>` line in its notes. The app knows
 * its own run number (`BuildConfig.FORK_BUILD`; 0 for a build made anywhere else), so a higher number
 * is newer. The repository is public: no sign-in is needed to read it.
 *
 * @property sha256 the APK's digest as GitHub gives it ("" when it gives none)
 */
data class ForkBuild(
    val build: Int,
    val title: String,
    val notes: String,
    val apkUrl: String,
    val apkSize: Long,
    val sha256: String,
    val pageUrl: String,
)

object ForkBuilds {

    /** The fork's repository: its updates, and its source. */
    const val REPO = "Garrietta/nx2marquee"
    const val REPO_URL = "https://github.com/$REPO"

    /** The rolling pre-release every build replaces. */
    const val TAG = "nx2marquee-build"

    /** The pre-releases a build of the branch [line] follows: its own branch's and the fork's. */
    fun tagsOf(line: String): List<String> = listOf(if (line.isBlank()) TAG else "$line-build", TAG).distinct()

    fun apiUrl(tag: String) = "https://api.github.com/repos/$REPO/releases/tags/$tag"

    /** The release's asset list on github.com: read when the API's hourly allowance is used up. */
    fun assetsPageUrl(tag: String) = "$REPO_URL/releases/expanded_assets/$tag"

    fun pageUrl(tag: String) = "$REPO_URL/releases/tag/$tag"

    /** The build number of a release: "Build: 175" in its notes, or "Build 175" in its name. */
    fun buildNumber(notes: String, name: String): Int? =
        Regex("""(?im)^\s*Build:\s*(\d+)\s*$""").find(notes)?.groupValues?.get(1)?.toIntOrNull()
            ?: Regex("""(?i)\bbuild\s+(\d+)""").find(name)?.groupValues?.get(1)?.toIntOrNull()

    /** A release as the API gives it; null when it carries no build number or no APK. */
    fun parseRelease(release: JSONObject): ForkBuild? {
        val name = release.optString("name")
        val body = release.optString("body")
        val build = buildNumber(body, name) ?: return null
        val assets = release.optJSONArray("assets") ?: return null
        val apk = (0 until assets.length()).mapNotNull { assets.optJSONObject(it) }
            .firstOrNull { it.optString("name").endsWith(".apk", ignoreCase = true) } ?: return null
        val digest = apk.optString("digest")
        return ForkBuild(
            build = build,
            title = name.ifEmpty { "Build $build" },
            notes = body.lines().filterNot { it.trim().startsWith("Build:", ignoreCase = true) }.joinToString("\n").trim(),
            apkUrl = apk.optString("browser_download_url"),
            apkSize = apk.optLong("size", 0L),
            sha256 = if (digest.startsWith("sha256:", ignoreCase = true)) digest.substring(7) else "",
            pageUrl = release.optString("html_url").ifEmpty { pageUrl(TAG) },
        )
    }

    /** The build from the asset page of the release [tag]: the APK named <tag>-<number>.apk. */
    fun parseAssetsPage(html: String, tag: String = TAG): ForkBuild? {
        // the number is the one right before ".apk" ("nx2marquee" has a digit of its own)
        val match = Regex("""/${Regex.escape(REPO)}/releases/download/${Regex.escape(tag)}/([^"/]*?-(\d+)\.apk)""", RegexOption.IGNORE_CASE)
            .find(html) ?: return null
        val build = match.groupValues[2].toIntOrNull() ?: return null
        return ForkBuild(build, "Build $build", "", "https://github.com" + match.value, 0L, "", pageUrl(tag))
    }

    /**
     * The build to follow of those found, one a pre-release: the one with the highest number, as one count runs through all
     * branches. A build of a branch that was tried out goes on to the fork's builds once the branch is merged and built there.
     */
    fun newest(builds: List<ForkBuild?>): ForkBuild? = builds.filterNotNull().maxByOrNull { it.build }

    /** The build is newer than the one installed. */
    fun isNewer(build: ForkBuild, installed: Int): Boolean = build.build > installed
}
