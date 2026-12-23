package com.nx.android.appstate

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nx.android.BuildConfig
import com.nx.android.data.UpdateChecker
import com.nx.android.data.discover.GameDownloads
import com.nx.android.data.ports.PortApps
import com.nx.android.domain.ForkBuild
import com.nx.android.domain.ForkBuilds
import com.nx.android.domain.UpdateController
import com.nx.android.domain.UpdatePhase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 有没有新版本 - for this fork (nx2marquee): a newer build of `Garrietta/nx2marquee` ([ForkBuilds]).
 *
 * 冷启动时安静地查一次，查不到就安静地过去；玩家在设置页可以自己再查一次，那一次把结果都摆出来。
 * A build is newer when its run number is higher than this app's own (`BuildConfig.FORK_BUILD`, 0 for
 * a build made anywhere but the fork's CI). Update downloads the build's APK (checked against the digest
 * GitHub gives) and hands it to the system installer; it is signed with the fork's key, so it installs
 * over this one. 玩家点「稍后」＝这一次启动不再问；下次冷启动还会问。
 */
@Singleton
class UpdateState @Inject constructor(
    private val downloads: GameDownloads,
    private val apps: PortApps,
) : UpdateController {

    /** 上一次检查的结果 */
    override var phase by mutableStateOf(UpdatePhase.IDLE); private set

    /** The new build's number ("57"); empty when there is none */
    override var latest by mutableStateOf(""); private set

    /** This app's own build number; empty for a build made outside the fork's CI */
    override var mine by mutableStateOf(""); private set

    /** What the new build says about itself (its notes, as simple HTML) */
    override var notes by mutableStateOf(""); private set

    /** 玩家说了「稍后」：这一次启动不再弹 */
    override var later by mutableStateOf(false); private set

    /** The build an update would install */
    private var pending by mutableStateOf<ForkBuild?>(null)

    override val downloading: Float?
        get() = pending?.let { b -> downloads.progressOf(keyOf(b))?.let { it.fraction ?: -1f } }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** 自动的那一次只查一次（一个进程一次） */
    private var checked = false

    /** 冷启动的那一次：查不到不出声 */
    fun checkQuietly() {
        if (checked) return
        checked = true
        scope.launch { run(manual = false) }
    }

    /** 玩家在设置页自己点的：结果都摆出来 */
    override fun checkNow() {
        scope.launch { run(manual = true) }
    }

    /** 玩家说「稍后」：这一次启动不再问 */
    override fun postpone() {
        later = true
    }

    /**
     * The new build onto the phone: an APK already downloaded whole goes to the installer at once;
     * otherwise it is downloaded (the downloads chip and the settings row show how far) and the main
     * screen hands it to the installer when it lands.
     */
    override fun install() {
        val build = pending ?: return
        later = true
        val file = downloads.apkFile(apkName(build))
        if (file.isFile && build.apkSize > 0 && file.length() == build.apkSize) {
            if (apps.canInstall()) apps.install(file) else apps.openInstallSettings()
            return
        }
        downloads.startApk(keyOf(build), apkName(build), build.apkUrl, build.apkSize, build.sha256)
    }

    private suspend fun run(manual: Boolean) {
        phase = UpdatePhase.CHECKING
        val build = UpdateChecker.forkBuild(BuildConfig.FORK_LINE).getOrElse {
            // 自动的那一次安静地过去；玩家自己问的那一次告诉他查不成
            phase = if (manual) UpdatePhase.FAILED else UpdatePhase.IDLE
            return
        }
        val own = BuildConfig.FORK_BUILD
        mine = if (own > 0) own.toString() else ""
        if (build == null || !ForkBuilds.isNewer(build, own)) {
            phase = UpdatePhase.UP_TO_DATE
            latest = ""
            notes = ""
            pending = null
            return
        }
        pending = build
        latest = build.build.toString()
        notes = build.notes.lines().filter { it.isNotBlank() }
            .joinToString("<br>") { android.text.TextUtils.htmlEncode(it) }
        later = false
        phase = UpdatePhase.AVAILABLE
    }

    private companion object {
        /** The download's key: the "apk|" prefix is what the main screen installs when it lands */
        fun keyOf(build: ForkBuild) = "apk|update:${build.build}"

        fun apkName(build: ForkBuild) = "nx2marquee-build-${build.build}.apk"
    }
}
