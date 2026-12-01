package com.nx.android.feature.gamedetail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import com.nx.android.data.Gamespec
import com.nx.android.data.FpsTargetSettings
import com.nx.android.data.saves.SaveIo
import com.nx.android.domain.GameApkExportService
import com.nx.android.domain.saves.SaveRepository
import com.nx.android.domain.playback.EnvSwitchChoice
import com.nx.android.domain.playback.RunOptionsRepository
import com.nx.android.domain.playback.RunOptionsSnapshot
import javax.inject.Inject
import java.io.File
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Only the small, restorable identity of the open detail panel belongs in its ViewModel. */
data class GameDetailUiState(
    val titleId: String? = null,
    val runOptions: RunOptionsSnapshot? = null,
    val runOptionsFailure: Throwable? = null,
    /** 帧率限制（数据包 settings.txt 的 fps_target=）：0 游戏自己的，60/30。始终显示该行 */
    val fpsTarget: Int = 0,
    /** 这一局有没有攻关档案：管理下拉里的「导出AI修复包」按它显隐。 */
    val hasFixPackage: Boolean = false,
)

@HiltViewModel
class GameDetailViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    val saveRepository: SaveRepository,
    val saveIo: SaveIo,
    private val runOptionsRepository: RunOptionsRepository,
    /** The export of a finished port as a game of its own (an APK the player installs). */
    val exportService: GameApkExportService,
    /** 那口导出状态：活儿在前台 ExportService 里跑，界面从这口看进度与结果 */
    val exportState: com.nx.android.appstate.ExportState,
    /** 导出身份（包名/作者/邮箱/描述）按 titleId 存着，弹框打开自动预填 */
    val apkMetaStore: com.nx.android.domain.ApkMetaStore,
    /** 档案有没有：只读，游戏页的下拉靠它决定给不给「导出AI修复包」。 */
    private val fixPackages: Gamespec.Presence,
) : ViewModel() {
    private val mutableUiState = MutableStateFlow(
        GameDetailUiState(savedStateHandle[KEY_TITLE_ID]),
    )
    val uiState: StateFlow<GameDetailUiState> = mutableUiState
    private var activePack: File? = null
    private var runOptionsJob: Job? = null

    fun open(titleId: String, pack: File?) {
        val changed = mutableUiState.value.titleId != titleId
        savedStateHandle[KEY_TITLE_ID] = titleId
        activePack = pack
        mutableUiState.value = if (changed) {
            GameDetailUiState(titleId, hasFixPackage = fixPackages.has(titleId))
        } else {
            mutableUiState.value.copy(hasFixPackage = fixPackages.has(titleId))
        }
        if (pack != null) {
            runOptionsJob?.cancel()
            runOptionsJob = viewModelScope.launch {
                val target = FpsTargetSettings.read(pack)   // 几百字节的 settings.txt，直接在调用处读（ViewModel 测试的可控调度器不覆盖真实 IO 线程）
                if (mutableUiState.value.titleId == titleId) mutableUiState.value =
                    mutableUiState.value.copy(fpsTarget = target)
                runCatching { runOptionsRepository.read(pack) }.fold(
                    onSuccess = { snapshot ->
                        if (mutableUiState.value.titleId == titleId) mutableUiState.value =
                            mutableUiState.value.copy(runOptions = snapshot, runOptionsFailure = null)
                    },
                    onFailure = { failure ->
                        if (failure is CancellationException) throw failure
                        if (mutableUiState.value.titleId == titleId) mutableUiState.value =
                            mutableUiState.value.copy(runOptionsFailure = failure)
                    },
                )
            }
        }
    }

    private val replay: EnvSwitchChoice get() = mutableUiState.value.runOptions?.replay ?: EnvSwitchChoice.FOLLOW
    private val menuButton: EnvSwitchChoice get() = mutableUiState.value.runOptions?.menuButton ?: EnvSwitchChoice.FOLLOW
    private val movieFast: EnvSwitchChoice get() = mutableUiState.value.runOptions?.movieFast ?: EnvSwitchChoice.FOLLOW

    fun selectLanguage(language: String?) = updateRunOptions(language, mutableUiState.value.runOptions?.driver, replay, menuButton, movieFast)

    fun selectDriver(driver: String?) = updateRunOptions(mutableUiState.value.runOptions?.language, driver, replay, menuButton, movieFast)

    fun selectReplay(value: EnvSwitchChoice) = updateRunOptions(mutableUiState.value.runOptions?.language, mutableUiState.value.runOptions?.driver, value, menuButton, movieFast)

    fun selectMenuButton(value: EnvSwitchChoice) = updateRunOptions(mutableUiState.value.runOptions?.language, mutableUiState.value.runOptions?.driver, replay, value, movieFast)

    fun selectMovieFast(value: EnvSwitchChoice) = updateRunOptions(mutableUiState.value.runOptions?.language, mutableUiState.value.runOptions?.driver, replay, menuButton, value)

    /** 帧率限制：写数据包 settings.txt 的 fps_target=，下次启动游戏生效（宿主只在启动时读一次） */
    fun selectFpsTarget(target: Int) {
        val pack = activePack ?: return
        val titleId = mutableUiState.value.titleId ?: return
        viewModelScope.launch {
            FpsTargetSettings.write(pack, target)   // 几百字节的 settings.txt，直接在调用处写（同上）
            if (mutableUiState.value.titleId == titleId) mutableUiState.value =
                mutableUiState.value.copy(fpsTarget = target)
        }
    }

    private fun updateRunOptions(language: String?, driver: String?, replay: EnvSwitchChoice,
                                  menuButton: EnvSwitchChoice, movieFast: EnvSwitchChoice) {
        val pack = activePack ?: return
        val titleId = mutableUiState.value.titleId ?: return
        runOptionsJob?.cancel()
        runOptionsJob = viewModelScope.launch {
            runCatching { runOptionsRepository.update(pack, language, driver, replay, menuButton, movieFast) }.fold(
                onSuccess = { snapshot ->
                    if (mutableUiState.value.titleId == titleId) mutableUiState.value =
                        mutableUiState.value.copy(runOptions = snapshot, runOptionsFailure = null)
                },
                onFailure = { failure ->
                    if (failure is CancellationException) throw failure
                    if (mutableUiState.value.titleId == titleId) mutableUiState.value =
                        mutableUiState.value.copy(runOptionsFailure = failure)
                },
            )
        }
    }

    fun close(titleId: String) {
        if (mutableUiState.value.titleId != titleId) return
        runOptionsJob?.cancel()
        runOptionsJob = null
        activePack = null
        savedStateHandle[KEY_TITLE_ID] = null
        mutableUiState.value = GameDetailUiState()
    }

    private companion object {
        const val KEY_TITLE_ID = "gameDetailTitleId"
    }
}
