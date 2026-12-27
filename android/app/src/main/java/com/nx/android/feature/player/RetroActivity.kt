package com.nx.android.feature.player

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.RectF
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.lifecycleScope
import com.nx.android.R
import com.nx.android.data.recomp.N3dsSaves
import com.nx.android.data.recomp.SaveBridge
import com.nx.android.domain.emulation.BuiltInCores
import com.nx.android.domain.emulation.BuiltInSystem
import com.nx.android.domain.emulation.DualView
import com.nx.android.domain.emulation.PadKind
import com.nx.android.domain.recomp.FulldexGames
import com.nx.android.domain.recomp.N3dsFiles
import com.swordfish.libretrodroid.GLRetroView
import com.swordfish.libretrodroid.ScreenRect
import com.swordfish.libretrodroid.ScreenRegion
import com.swordfish.libretrodroid.GLRetroViewData
import com.swordfish.libretrodroid.LibretroDroid
import com.swordfish.libretrodroid.NxLog
import com.swordfish.libretrodroid.ShaderConfig
import com.swordfish.libretrodroid.Variable
import io.github.mamesj.pokemonds.FulldexEmbed
import io.github.pocketnative.PocketEmbed
import java.io.File
import java.io.RandomAccessFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.nx.android.core.ui.nav.NavKeys
import kotlinx.coroutines.delay
import com.nx.android.domain.emulation.SaveWatch

/**
 * The built-in player: one game on a libretro core NX Redux builds (see emulation/README.md), in a process of its
 * own (":retro") so a core that crashes takes only the game down. The game draws in a [GLRetroView] (NX Redux's
 * runner); the touch pad ([PadView]) lies over it, and the menu (Back, the controller's Home button, or Select and
 * Start together) pauses the game: resume, save and load a state, reset, show or hide the touch controls, quit.
 *
 * The battery save is written whenever the game leaves the screen; the cores that allow it also keep a state at
 * exit, so the next start resumes where the player left off.
 */
class RetroActivity : ComponentActivity() {

    companion object {
        private const val EXTRA_PATH = "path"
        private const val EXTRA_SYSTEM = "system"
        private const val EXTRA_TITLE = "title"
        private const val PREFS = "retro"
        private const val PREF_PAD = "pad.visible"

        /** A two-screen console shows one screen large: with the touch pad (off at first), and while a controller is played (on at first). */
        private const val PREF_ONE_PAD = "dual.one.pad"
        private const val PREF_ONE_CONTROLLER = "dual.one.controller"

        /** Players told that L2 swaps the screens. */
        private const val PREF_SWAP_SAID = "dual.swap.said"
        private const val LOG = "MarqueePlayer"

        /** The battery save is looked at this often while the game is played ([SaveWatch]). */
        private const val SAVE_LOOK_MS = 10_000L

        fun intent(ctx: Context, path: String, systemId: String, title: String): Intent =
            Intent(ctx, RetroActivity::class.java)
                .putExtra(EXTRA_PATH, path)
                .putExtra(EXTRA_SYSTEM, systemId)
                .putExtra(EXTRA_TITLE, title)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        /** Whether the APK carries the core for [systemId] (a build without the cores job's output has none). */
        fun available(ctx: Context, systemId: String): Boolean =
            BuiltInCores.forSystem(systemId)?.let { File(ctx.applicationInfo.nativeLibraryDir, it.core.library).isFile } == true
    }

    private lateinit var system: BuiltInSystem
    private lateinit var files: RetroFiles
    private lateinit var romPath: String
    private lateinit var stem: String
    private var title by mutableStateOf("")

    private lateinit var root: FrameLayout
    private lateinit var overlay: ComposeView
    private var retroView: GLRetroView? = null
    private var padView: PadView? = null

    /** The game has drawn its first frame: saving and states are safe from here on. */
    private var loaded = false
    private var quitting = false
    private var saves = SaveWatch(null)

    // what the overlay shows
    private var menuOpen by mutableStateOf(false)
    private var loading by mutableStateOf(true)
    private var error by mutableStateOf<String?>(null)
    private var padWanted by mutableStateOf(true)
    private var hasSlot by mutableStateOf(false)

    /** How a two-screen console's screens are shown now; null for the others. */
    private var oneScreen by mutableStateOf<Boolean?>(null)
    /** With one screen large: that is the touch screen. */
    private var swapped = false
    /** L2 is held down; [l2Axis]: this controller tells of it by an axis, whatever keys it sends beside that. */
    private var l2Held = false
    private var l2Axis = false

    /** The touch pad is out of the way because a controller is being played. */
    private var padHiddenForController = false
    /** Where the skin puts the game's picture, in pixels (the pad's own size is the root's): a two-screen console's top screen, or its large one. */
    private var skinScreen: RectF? = null
    /** A two-screen console's other screen in the skin, in pixels. */
    private var skinSecond: RectF? = null
    private val heldMenuKeys = HashSet<Int>()

    override fun onCreate(savedInstanceState: Bundle?) {
        PlayerCrashes.step(this, "activity create")
        super.onCreate(savedInstanceState)
        try {
            create()
        } catch (t: Throwable) {
            // whatever stops the page from starting is shown and noted, not a crash
            PlayerCrashes.step(this, "create failed: ${t.javaClass.simpleName}")
            NxLog.e(LOG, "the player could not start", t)
            runCatching { java.io.File(PlayerCrashes.logsDir(this), "player-exception.txt").writeText(t.stackTraceToString()) }
            // on screen until it is read (a toast from a page that closes at once was easy to miss)
            runCatching {
                setContentView(android.widget.TextView(this).apply {
                    text = "The player could not start\n\n$t\n\nThe details are in Marquee/Logs/player-exception.txt.\n\nTap to close"
                    setTextColor(android.graphics.Color.WHITE)
                    setBackgroundColor(android.graphics.Color.BLACK)
                    gravity = android.view.Gravity.CENTER
                    val pad = (24 * resources.displayMetrics.density).toInt()
                    setPadding(pad, pad, pad, pad)
                    setOnClickListener { finish() }
                })
            }.onFailure { finish() }
        }
    }

    private fun create() {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // all of the display, whichever side of it the camera's hole is on (a long one on some that fold)
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    if (Build.VERSION.SDK_INT >= 30) WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    else WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        immersive()
        PlayerCrashes.step(this, "window ready")

        val path = intent.getStringExtra(EXTRA_PATH)
        val found = intent.getStringExtra(EXTRA_SYSTEM)?.let { BuiltInCores.forSystem(it) }
        if (path == null || found == null) { finish(); return }
        romPath = path
        system = found
        stem = BuiltInCores.saveStem(path)
        title = intent.getStringExtra(EXTRA_TITLE) ?: stem
        files = RetroFiles(this, system)
        padWanted = getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(PREF_PAD, true)
        startDiagnostics(path)
        PlayerCrashes.step(this, "diagnostics on (${system.core.id})")

        root = FrameLayout(this).apply { setBackgroundColor(android.graphics.Color.BLACK) }
        overlay = ComposeView(this).apply {
            setContent {
                PlayerOverlay(
                    title = title,
                    systemName = system.core.name,
                    loading = loading,
                    error = error,
                    menuOpen = menuOpen,
                    padShown = padWanted,
                    oneScreen = oneScreen,
                    hasSlot = hasSlot,
                    onResume = ::closeMenu,
                    onSaveState = ::saveSlot,
                    onLoadState = ::loadSlot,
                    onReset = ::resetGame,
                    onTogglePad = ::togglePad,
                    onToggleOne = ::toggleOne,
                    onSwap = { swapScreens(); closeMenu() },
                    onQuit = ::quit,
                )
            }
        }
        root.addView(overlay, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        setContentView(root)
        PlayerCrashes.step(this, "page shown")
        root.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> placePicture() }
        // the overlay is in the way only while it shows something: otherwise touches reach the pad and the game
        lifecycleScope.launch {
            snapshotFlow { menuOpen || loading || error != null }.collect { shown ->
                overlay.visibility = if (shown) View.VISIBLE else View.GONE
                if (shown) overlay.requestFocus()
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    error != null || loading -> quit()
                    menuOpen -> closeMenu()
                    else -> openMenu()
                }
            }
        })
        start()
    }

    private fun start() {
        val coreFile = File(applicationInfo.nativeLibraryDir, system.core.library)
        lifecycleScope.launch {
            val prepared = runCatching {
                withContext(Dispatchers.IO) {
                    if (!coreFile.isFile) throw IllegalStateException(getString(R.string.player_no_core, system.core.name))
                    val rom = File(romPath)
                    if (!rom.isFile) throw IllegalStateException(getString(R.string.player_no_game))
                    files.prepareSystem(rom)
                    val game = files.gameFile(rom)
                    bringProgress()
                    val sram = files.sramFile(stem).takeIf { it.isFile }?.readBytes()
                    val resume = if (system.core.resume) files.resumeFile(stem).takeIf { it.isFile }?.readBytes() else null
                    Triple(game, sram, resume)
                }
            }
            prepared.onFailure { error = it.message ?: it.toString(); loading = false; return@launch }
            hasSlot = files.slotFile(stem).isFile
            PlayerCrashes.step(this@RetroActivity, "files ready")
            val (game, sram, resume) = prepared.getOrThrow()
            NxLog.i(LOG, "starting ${system.core.id} on ${game.absolutePath} (${game.length()} bytes)")
            runCatching { attach(coreFile, game, sram, resume) }.onFailure {
                NxLog.e(LOG, "could not start the game", it)
                error = getString(R.string.player_error_other, -1) + "\n" + it
                loading = false
            }
        }
    }

    /**
     * A DS or GBA game may have been played on in Fulldex since: its newer save takes the place of this one ([SaveBridge]), and the
     * place the player left the game here, which would bring the older one back, is not returned to.
     */
    private fun bringProgress() {
        if (system.systemId == "3ds") bring3dsProgress()
        if (system.systemId !in FulldexGames.EXTENSIONS) return
        if (!SaveBridge.toPlayer(files.sramFile(stem), FulldexEmbed.saves(this, stem))) return
        val resume = files.resumeFile(stem)
        if (resume.isFile) resume.renameTo(File(resume.path + ".old"))
        NxLog.i(LOG, "the save is Fulldex's: it is newer")
    }

    /** A 3DS game may have been played on in its native build: its save follows ([N3dsSaves]), unless the build is still open. */
    private fun bring3dsProgress() {
        val id = runCatching {
            RandomAccessFile(File(romPath), "r").use { f ->
                N3dsFiles.read { at, size -> if (at + size > f.length()) null else ByteArray(size).also { f.seek(at); f.readFully(it) } }
            }
        }.getOrNull()?.titleId.orEmpty()
        if (id.isEmpty() || PocketEmbed.playing(this) == id) return
        if (runCatching { N3dsSaves.toPlayer(files.root, id) }.getOrDefault(false)) NxLog.i(LOG, "the save is the native build's")
    }

    // ---- diagnostics: the player's log and crash notes in Marquee/Logs (PlayerCrashes) ----

    private var logcat: java.lang.Process? = null

    private fun startDiagnostics(path: String) {
        runCatching {
            val logs = PlayerCrashes.logsDir(this)
            @Suppress("DEPRECATION")
            val version = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull()
            File(logs, "player-session.txt").writeText(
                "app $version, core ${system.core.id} (${system.core.library}), system ${system.systemId}, game $path"
            )
            // one game after another in the same process: the last one's log reader goes first
            logcat?.destroy()
            val log = File(logs, "player.log")
            log.delete()
            // this process's own lines, the runner's and the core's included (the runner logs in full for the
            // game's start: see the first frame below), to the file as they come; a crash's last lines land there
            logcat = ProcessBuilder("logcat", "-v", "threadtime", "--pid=${Process.myPid()}", "-f", log.absolutePath)
                .redirectErrorStream(true).start()
        }
        NxLog.enabled = true
    }


    private fun attach(coreFile: File, game: File, sram: ByteArray?, resume: ByteArray?) {
        saves = SaveWatch(sram)
        val data = GLRetroViewData(this).apply {
            coreFilePath = coreFile.absolutePath
            gameFilePath = game.absolutePath
            systemDirectory = files.systemDir.absolutePath
            savesDirectory = files.savesDir.absolutePath
            variables = system.core.options.map { (k, v) -> Variable(k, v) }.toTypedArray()
            saveRAMState = sram
            rumbleEventsEnabled = false
            system.port0Device?.let { controllerPorts = mapOf(0 to it) }
            // crisp pixels for the 2D systems, smooth sampling for the 3D ones
            shader = when (system.pad) {
                PadKind.N64, PadKind.GC, PadKind.WII, PadKind.N3DS -> ShaderConfig.Default(linear = true)
                else -> ShaderConfig.Sharp
            }
        }
        PlayerCrashes.step(this, "creating the runner")
        val view = GLRetroView(this, data)
        retroView = view
        PlayerCrashes.step(this, "runner created")
        root.addView(view, 0, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val pad = PadView(this, system, object : PadView.Output {
            override fun key(code: Int, down: Boolean) =
                view.sendKeyEvent(if (down) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP, code, 0)
            override fun stick(source: Int, x: Float, y: Float) = view.sendMotionEvent(source, x, y, 0)
            override fun menu() = openMenu()
            override fun swap() = swapScreens()
            override fun touch(x: Float, y: Float, down: Boolean) = view.hostTouch(x, y, down)
        }) { screen, second ->
            skinScreen = screen
            skinSecond = second
            placePicture()
        }
        padView = pad
        root.addView(pad, 1, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        showPad()
        PlayerCrashes.step(this, "pad shown")
        lifecycle.addObserver(view)
        PlayerCrashes.step(this, "core created")

        lifecycleScope.launch {
            view.getGLRetroErrors().collect { code ->
                error = when (code) {
                    LibretroDroid.ERROR_LOAD_LIBRARY -> getString(R.string.player_error_core, system.core.name)
                    LibretroDroid.ERROR_LOAD_GAME -> getString(R.string.player_error_game)
                    LibretroDroid.ERROR_GL_NOT_COMPATIBLE -> getString(R.string.player_error_gl)
                    else -> getString(R.string.player_error_other, code)
                }
                loading = false
            }
        }
        lifecycleScope.launch {
            view.getGLRetroEvents().first { it is GLRetroView.GLRetroEvents.FrameRendered }
            loaded = true
            loading = false
            NxLog.i(LOG, "first frame")
            PlayerCrashes.step(this@RetroActivity, "playing")
            // the start is what a report needs; the rest of the session logs errors only
            lifecycleScope.launch { delay(20_000); NxLog.enabled = false }
            if (resume != null) {
                val ok = withContext(Dispatchers.IO) { runCatching { view.unserializeState(resume) }.getOrDefault(false) }
                if (ok) toast(getString(R.string.player_resumed))
            }
        }
        lifecycleScope.launch { view.getShutdownRequests().first(); quit() }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    delay(SAVE_LOOK_MS)
                    if (loaded && !menuOpen && !quitting) withContext(Dispatchers.IO) { keepSave(view, onEmulationThread = true, last = false) }
                }
            }
        }
    }

    // ---- the picture and the pad ----

    /**
     * With the touch pad: the picture in the skin's screen; without it (a controller is played): the whole screen. A two-screen
     * console's two screens are cut from the core's one frame and drawn apart, or one large and the other small over its corner; the
     * touch screen takes the touches.
     */
    private fun placePicture() {
        val view = retroView ?: return
        val w = root.width.toFloat()
        val h = root.height.toFloat()
        if (w <= 0f || h <= 0f) return
        val padOn = padView?.visibility == View.VISIBLE
        val s = skinScreen
        val second = skinSecond
        val dual = if (::system.isInitialized) system.dual else null
        fun norm(r: RectF) = ScreenRect(r.left / w, r.top / h, r.right / w, r.bottom / h)
        fun src(b: com.nx.android.domain.emulation.Box) = ScreenRect(b.left, b.top, b.right, b.bottom)
        if (dual != null && (!padOn || s != null && second != null)) {
            val full = RectF(0f, 0f, 1f, 1f)
            if (view.viewport != full) view.viewport = full
            val one = oneScreen == true
            val touchFirst = one && swapped
            val (first, other) = if (padOn) s!! to second!! else {
                val (a, b) = when {
                    !one -> DualView.both(dual.topAspect, dual.bottomAspect, w, h)
                    touchFirst -> DualView.one(dual.bottomAspect, dual.topAspect, w, h)
                    else -> DualView.one(dual.topAspect, dual.bottomAspect, w, h)
                }
                RectF(a.left, a.top, a.right, a.bottom) to RectF(b.left, b.top, b.right, b.bottom)
            }
            // back to front: a small screen lies over the large one
            view.screenRegions = listOf(
                ScreenRegion(src(if (touchFirst) dual.bottomSrc else dual.topSrc), norm(first), shaded = true, touch = touchFirst),
                ScreenRegion(src(if (touchFirst) dual.topSrc else dual.bottomSrc), norm(other), shaded = true, touch = !touchFirst),
            )
            return
        }
        view.screenRegions = emptyList()
        val rect = if (padOn && s != null) RectF(s.left / w, s.top / h, s.right / w, s.bottom / h) else RectF(0f, 0f, 1f, 1f)
        if (view.viewport != rect) view.viewport = rect
    }

    private fun showPad() {
        val pad = padView ?: return
        val on = padWanted && !padHiddenForController
        pad.visibility = if (on) View.VISIBLE else View.GONE
        if (!on) pad.releaseAll()
        if (system.dual != null) {
            oneScreen = getSharedPreferences(PREFS, MODE_PRIVATE).run { if (on) getBoolean(PREF_ONE_PAD, false) else getBoolean(PREF_ONE_CONTROLLER, true) }
            pad.show(oneScreen == true, swapped)
        }
        placePicture()
    }

    private fun toggleOne() {
        val key = if (padView?.visibility == View.VISIBLE) PREF_ONE_PAD else PREF_ONE_CONTROLLER
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(key, oneScreen != true).apply()
        swapped = false
        showPad()
        closeMenu()
    }

    /** The large screen and the small one change places. */
    private fun swapScreens() {
        if (oneScreen != true) return
        swapped = !swapped
        padView?.show(true, swapped)
        placePicture()
    }

    private fun togglePad() {
        padWanted = !padWanted
        padHiddenForController = false
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(PREF_PAD, padWanted).apply()
        showPad()
    }

    /** A controller is being played: the touch pad steps aside until the screen is touched again. */
    private fun controllerUsed() {
        if (!padHiddenForController && padWanted) {
            padHiddenForController = true
            showPad()
        }
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        if (oneScreen == true && !prefs.getBoolean(PREF_SWAP_SAID, false)) {
            prefs.edit().putBoolean(PREF_SWAP_SAID, true).apply()
            toast(getString(R.string.player_swap_hint))
        }
    }

    // ---- input ----

    private fun fromController(e: KeyEvent): Boolean {
        val s = e.source
        return s and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD ||
            s and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK ||
            (e.device?.controllerNumber ?: 0) > 0
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        // a D-pad of plain buttons, which Android has no name for
        val dpad = if (e.keyCode == KeyEvent.KEYCODE_UNKNOWN) NavKeys.dpadKeyCode(e.scanCode) else null
        if (dpad != null) return dispatchKeyEvent(
            KeyEvent(e.downTime, e.eventTime, e.action, dpad, e.repeatCount, e.metaState, e.deviceId, e.scanCode, e.flags, e.source)
        )
        val view = retroView
        if (menuOpen || view == null || error != null) {
            if (menuOpen && e.action == KeyEvent.ACTION_DOWN && (e.keyCode == KeyEvent.KEYCODE_BUTTON_B || e.keyCode == KeyEvent.KEYCODE_BUTTON_MODE)) {
                closeMenu(); return true
            }
            // the controller's confirm button presses the focused item
            if (menuOpen && e.keyCode == KeyEvent.KEYCODE_BUTTON_A) {
                return super.dispatchKeyEvent(KeyEvent(e.downTime, e.eventTime, e.action, KeyEvent.KEYCODE_DPAD_CENTER, e.repeatCount))
            }
            return super.dispatchKeyEvent(e)
        }
        if (e.keyCode == KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(e)
        if (!fromController(e)) return super.dispatchKeyEvent(e)
        controllerUsed()
        if (e.keyCode == KeyEvent.KEYCODE_BUTTON_MODE) {
            if (e.action == KeyEvent.ACTION_DOWN) openMenu()
            return true
        }
        // with one of two screens large, L2 is the player's: it swaps them
        if (oneScreen == true && e.keyCode == KeyEvent.KEYCODE_BUTTON_L2) {
            if (!l2Axis) pressedL2(e.action == KeyEvent.ACTION_DOWN)
            return true
        }
        // Select and Start together open the menu (a controller with no Home button)
        if (e.keyCode == KeyEvent.KEYCODE_BUTTON_SELECT || e.keyCode == KeyEvent.KEYCODE_BUTTON_START) {
            if (e.action == KeyEvent.ACTION_DOWN) heldMenuKeys += e.keyCode else heldMenuKeys -= e.keyCode
            if (heldMenuKeys.size == 2) {
                heldMenuKeys.clear()
                view.sendKeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BUTTON_SELECT, (e.device?.controllerNumber ?: 1) - 1)
                view.sendKeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BUTTON_START, (e.device?.controllerNumber ?: 1) - 1)
                openMenu()
                return true
            }
        }
        val handled = when (e.action) {
            KeyEvent.ACTION_DOWN -> view.onKeyDown(e.keyCode, e)
            KeyEvent.ACTION_UP -> view.onKeyUp(e.keyCode, e)
            else -> false
        }
        return handled || super.dispatchKeyEvent(e)
    }

    override fun dispatchGenericMotionEvent(e: MotionEvent): Boolean {
        val view = retroView
        if (view != null && !menuOpen && e.source and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK &&
            e.action == MotionEvent.ACTION_MOVE
        ) {
            val moved = listOf(MotionEvent.AXIS_X, MotionEvent.AXIS_Y, MotionEvent.AXIS_Z, MotionEvent.AXIS_RZ, MotionEvent.AXIS_HAT_X, MotionEvent.AXIS_HAT_Y)
                .any { kotlin.math.abs(e.getAxisValue(it)) > 0.4f }
            if (moved) controllerUsed()
            view.onGenericMotionEvent(e)
            val port = (e.device?.controllerNumber ?: 0) - 1
            if (port >= 0) {
                val l2 = maxOf(e.getAxisValue(MotionEvent.AXIS_LTRIGGER), e.getAxisValue(MotionEvent.AXIS_BRAKE))
                val r2 = maxOf(e.getAxisValue(MotionEvent.AXIS_RTRIGGER), e.getAxisValue(MotionEvent.AXIS_GAS))
                if (l2 > 0.05f) l2Axis = true
                if (oneScreen == true && l2Axis) pressedL2(l2 > if (l2Held) 0.1f else 0.6f)
                view.sendTriggers(port, if (oneScreen == true) 0f else l2, r2)
            }
            return true
        }
        return super.dispatchGenericMotionEvent(e)
    }

    /** One press is one swap, however the controller tells of it: by a key, by an axis, or by both, each at a point of its own. */
    private fun pressedL2(down: Boolean) {
        if (down && !l2Held) swapScreens()
        l2Held = down
    }

    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        // the screen touched again: the touch pad comes back (not on the DS and 3DS, whose screen is the game's)
        if (e.actionMasked == MotionEvent.ACTION_DOWN && padHiddenForController && !menuOpen && ::system.isInitialized && !system.tall) {
            padHiddenForController = false
            showPad()
        }
        return super.dispatchTouchEvent(e)
    }

    // ---- the menu ----

    private fun openMenu() {
        if (quitting || loading || error != null) return
        padView?.releaseAll()
        retroView?.let { it.frameSpeed = 0; it.audioEnabled = false }
        hasSlot = files.slotFile(stem).isFile
        menuOpen = true
    }

    private fun closeMenu() {
        menuOpen = false
        retroView?.let { it.frameSpeed = 1; it.audioEnabled = true }
        immersive()
    }

    private fun saveSlot() {
        val view = retroView ?: return
        if (!loaded) return
        lifecycleScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = view.serializeState()
                    if (bytes.isEmpty()) false else { writeAtomically(files.slotFile(stem), bytes); true }
                }.getOrDefault(false)
            }
            hasSlot = hasSlot || ok
            toast(getString(if (ok) R.string.player_state_saved else R.string.player_state_not_saved))
            if (ok) closeMenu()
        }
    }

    private fun loadSlot() {
        val view = retroView ?: return
        if (!loaded) return
        lifecycleScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { view.unserializeState(files.slotFile(stem).readBytes()) }.getOrDefault(false)
            }
            toast(getString(if (ok) R.string.player_state_loaded else R.string.player_state_not_loaded))
            if (ok) closeMenu()
        }
    }

    private fun resetGame() {
        val view = retroView ?: return
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { runCatching { view.reset() } }
            closeMenu()
        }
    }

    /** Saves the battery save and the resume state, then ends the player. */
    private fun quit() {
        if (quitting) return
        quitting = true
        menuOpen = false
        val view = retroView
        lifecycleScope.launch {
            if (view != null && loaded) {
                // the game may be paused (the menu): the emulation thread still runs its requests
                withContext(Dispatchers.IO) { saveAll(view, onEmulationThread = true) }
            }
            finish()
        }
    }

    /** The battery save, written when it is new ([SaveWatch]); from any thread. */
    private fun keepSave(view: GLRetroView, onEmulationThread: Boolean, last: Boolean) {
        val number = saves.begin()
        val save = runCatching { view.serializeSRAM(onEmulationThread) }.getOrNull() ?: return
        if (saves.look(number, save, last)) runCatching { writeAtomically(files.sramFile(stem), save) }.onFailure { saves.failed() }
    }

    /** The battery save, and the resume state for a core that keeps one. */
    private fun saveAll(view: GLRetroView, onEmulationThread: Boolean) {
        keepSave(view, onEmulationThread, last = true)
        if (system.core.resume) runCatching {
            val state = view.serializeState(onEmulationThread)
            if (state.isNotEmpty()) writeAtomically(files.resumeFile(stem), state)
        }
    }

    override fun onPause() {
        super.onPause()
        // The runner paused its emulation thread just before this (the lifecycle's ON_PAUSE): the core is still,
        // so its save is read on this thread. A phone call or the home screen never loses progress.
        val view = retroView
        if (view != null && loaded && !quitting) keepSave(view, onEmulationThread = false, last = true)
        padView?.releaseAll()
    }

    override fun onStop() {
        super.onStop()
        val view = retroView
        if (view != null && loaded && !quitting && ::system.isInitialized && system.core.resume) {
            runCatching {
                val state = view.serializeState(useEmulationThread = false)
                if (state.isNotEmpty()) writeAtomically(files.resumeFile(stem), state)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        immersive()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Another game: this one is saved, then the player starts over on the new one (in the same process; the
        // runner unloads the old core when its view goes).
        if (::romPath.isInitialized && intent.getStringExtra(EXTRA_PATH) == romPath) return
        val view = retroView
        lifecycleScope.launch {
            if (view != null && loaded) withContext(Dispatchers.IO) { saveAll(view, onEmulationThread = true) }
            setIntent(intent)
            recreate()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // the views lay out again on their own (the pad from its new size, the picture from the root's layout)
        immersive()
    }

    override fun onDestroy() {
        super.onDestroy()
        // the player's own process: gone with the game, so the next game starts on a clean slate
        if (isFinishing) {
            Handler(Looper.getMainLooper()).postDelayed({
                runCatching { logcat?.destroy() }
                Process.killProcess(Process.myPid())
            }, 300)
        }
    }

    private fun immersive() {
        // the window's decor first: before the page's content is set there is none yet, and the window's insets
        // controller is read off it (a NullPointerException in PhoneWindow.getInsetsController otherwise, which
        // closed the player on every start)
        window.decorView
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.let {
                it.hide(WindowInsets.Type.systemBars())
                it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN)
        }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
