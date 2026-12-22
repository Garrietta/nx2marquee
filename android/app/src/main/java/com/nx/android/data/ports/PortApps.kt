package com.nx.android.data.ports

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import com.nx.android.domain.ports.Port
import com.nx.android.domain.ports.PortFork
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The port apps on this phone: which of the catalog's ports are installed (by the package names the
 * catalog lists - the manifest's launcher query lets the app see them), opening one, and handing a
 * downloaded APK to the system installer. The same steps Marquee takes; nothing is installed without
 * the system's own confirmation.
 */
@Singleton
class PortApps @Inject constructor(@ApplicationContext private val ctx: Context) {

    /** The installed package of each port that has one, by the port's id. */
    var installed by mutableStateOf<Map<String, String>>(emptyMap())
        private set

    /** Looks for every port's packages again (the page calls this when it comes back to the front). */
    suspend fun refresh(ports: List<Port>) {
        val found = withContext(Dispatchers.IO) {
            // every app with a launcher icon in one question: asking for each of the catalog's packages in turn was a
            // call to the system per port, thousands of them each time the app came to the front
            val launchable = runCatching {
                @Suppress("DEPRECATION")
                ctx.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                    .mapTo(HashSet()) { it.activityInfo.packageName }
            }.getOrDefault(HashSet())
            buildMap {
                for (port in ports) {
                    val packages = (port.packageNames + port.forks.mapNotNull { it.packageName }).distinct()
                    packages.firstOrNull { it in launchable }?.let { put(port.id, it) }
                }
            }
        }
        installed = found
    }

    /** Opens an installed port; false when it is gone (the caller says so and looks again). */
    fun launch(pkg: String): Boolean {
        val intent = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { ctx.startActivity(intent) }.isSuccess
    }

    /** The app may hand APKs to the installer (the player allowed it in the system settings). */
    fun canInstall(): Boolean = ctx.packageManager.canRequestPackageInstalls()

    /** Hands a downloaded APK to the system installer (which asks the player to confirm). */
    fun install(apk: File): Boolean {
        if (!apk.isFile) return false
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", apk)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return runCatching { ctx.startActivity(intent) }.isSuccess
    }

    /** The system screen where the player lets this app install apps. */
    fun openInstallSettings() {
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { ctx.startActivity(intent) }
    }

    /** A web page (a port's releases on GitHub) in the browser. */
    fun openUrl(url: String): Boolean = try {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: ActivityNotFoundException) {
        false
    }

    companion object {
        /** The fork the page offers first: one with an APK in its latest release, else the first. */
        fun preferredFork(port: Port): PortFork? =
            port.forks.firstOrNull { it.latestAssetUrl.endsWith(".apk", ignoreCase = true) } ?: port.forks.firstOrNull()

        /** The download key of a fork's APK (shared with the game files' downloads). */
        fun apkKey(port: Port, fork: PortFork): String = "apk:${port.id}:${fork.repo}:${fork.latestTag}"

        /** The APK's file name: the release asset's own, or one made from the repo and tag. */
        fun apkName(fork: PortFork): String =
            fork.latestAssetName.takeIf { it.endsWith(".apk", ignoreCase = true) }
                ?: "${fork.repo.substringAfter('/')}-${fork.latestTag}.apk"
    }
}
