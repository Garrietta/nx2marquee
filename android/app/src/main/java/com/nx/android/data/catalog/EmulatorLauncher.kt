package com.nx.android.data.catalog

import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import android.webkit.MimeTypeMap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import com.nx.android.core.di.ApplicationCoroutineScope
import com.nx.android.data.PrefsStore
import com.nx.android.domain.catalog.EmulatorRecipe
import com.nx.android.domain.catalog.EmulatorRecipes
import com.nx.android.domain.catalog.GameSystem
import com.nx.android.domain.catalog.GameSystems
import com.nx.android.domain.catalog.NxRedux
import com.nx.android.domain.catalog.RomFile
import com.nx.android.domain.emulation.BuiltInCores
import com.nx.android.feature.player.RetroActivity
import com.nx.android.R
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject

/** An emulator the player can pick for a system: a known one ([recipe]) or any app ("app:<package>"). */
data class EmulatorChoice(val id: String, val name: String, val packageName: String, val recipe: EmulatorRecipe?)

/** What Play did. */
sealed interface LaunchResult {
    data class Started(val emulator: String) : LaunchResult

    /** The emulator would not take the ROM: it is open, and the player picks the file in it. */
    data class OpenedOnly(val emulator: String) : LaunchResult

    data object NoEmulator : LaunchResult
    data object Gone : LaunchResult

    /** NX Redux has no path for the game (it is in no folder of its library): it is open on its menu. */
    data class NotInLibrary(val emulator: String) : LaunchResult
}

/**
 * The emulators on the phone and the player's pick per system, and Play: a ROM handed to its system's
 * emulator - RetroArch with the system's core, a standalone emulator the way it takes a file, or any
 * app the player picked.
 */
@Singleton
class EmulatorLauncher @Inject constructor(
    @ApplicationContext private val ctx: Context,
    private val prefs: PrefsStore,
    @ApplicationCoroutineScope private val scope: CoroutineScope,
) {
    private companion object {
        const val CHOICES = "catalog.emulators"
        const val NXREDUX_FOLDER = "catalog.nxredux.folder"
    }

    /**
     * The folder the player added to NX Redux that holds their ROMs (empty: the top folder of the ROM's
     * storage, such as /storage/emulated/0/ROMs).
     */
    var nxReduxFolder by mutableStateOf(prefs.str(NXREDUX_FOLDER))
        private set

    fun keepNxReduxFolder(path: String) {
        nxReduxFolder = path.trim()
        prefs.put(NXREDUX_FOLDER, nxReduxFolder)
    }

    /** The installed package of each known emulator, by its recipe id. */
    var installed by mutableStateOf<Map<String, String>>(emptyMap())
        private set

    /** The player's pick per system id: a recipe id, or "app:<package>". */
    var choices by mutableStateOf<Map<String, String>>(emptyMap())
        private set

    init {
        val o = prefs.json(CHOICES)
        choices = o.keys().asSequence().associateWith { o.optString(it) }
        refresh()
    }

    /** Looks for the emulators again (the tab calls this when it comes back to the front). */
    fun refresh() {
        scope.launch(Dispatchers.IO) {
            val pm = ctx.packageManager
            installed = EmulatorRecipes.ALL.mapNotNull { r ->
                r.packages.firstOrNull { pkg -> runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess }?.let { r.id to it }
            }.toMap()
        }
    }

    /** The emulators on the phone that play [system], in the order they are offered. */
    fun candidates(system: GameSystem): List<EmulatorChoice> =
        EmulatorRecipes.forSystem(system).mapNotNull { r ->
            if (r.id == BuiltInCores.ID) builtIn(system) else installed[r.id]?.let { EmulatorChoice(r.id, r.name, it, r) }
        }

    /** The app's own player for [system], when the APK carries its core. */
    private fun builtIn(system: GameSystem): EmulatorChoice? {
        val s = BuiltInCores.forSystem(system.id) ?: return null
        if (!RetroActivity.available(ctx, system.id)) return null
        return EmulatorChoice(BuiltInCores.ID, ctx.getString(R.string.games_builtin, s.core.name), ctx.packageName, EmulatorRecipes.byId(BuiltInCores.ID))
    }

    /** The player's pick for [system] when it is still installed, else the first that plays it. */
    fun choiceFor(system: GameSystem): EmulatorChoice? {
        val picked = choices[system.id]
        if (picked != null) {
            if (picked.startsWith(EmulatorRecipes.APP_PREFIX)) {
                val pkg = picked.removePrefix(EmulatorRecipes.APP_PREFIX)
                appLabel(pkg)?.let { return EmulatorChoice(picked, it, pkg, null) }
            } else if (picked == BuiltInCores.ID) {
                builtIn(system)?.let { return it }
            } else {
                val recipe = EmulatorRecipes.byId(picked)
                val pkg = installed[picked]
                if (recipe != null && pkg != null) return EmulatorChoice(recipe.id, recipe.name, pkg, recipe)
            }
        }
        return candidates(system).firstOrNull()
    }

    fun choose(systemId: String, choiceId: String?) {
        choices = if (choiceId == null) choices - systemId else choices + (systemId to choiceId)
        prefs.putJson(CHOICES, JSONObject(choices))
    }

    fun appLabel(pkg: String): String? = runCatching {
        ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(pkg, 0)).toString()
    }.getOrNull()

    /** Hands [rom] to its system's emulator; [title] is the name the game shows (NX Redux's launch cover). */
    fun launch(rom: RomFile, title: String = rom.title): LaunchResult {
        val file = File(rom.path)
        if (!file.isFile) return LaunchResult.Gone
        val system = GameSystems.byId(rom.systemId) ?: return LaunchResult.NoEmulator
        val choice = choiceFor(system) ?: return LaunchResult.NoEmulator
        if (choice.id == NxRedux.ID) return nxRedux(choice, file, title)
        if (choice.id == BuiltInCores.ID) {
            return if (runCatching { ctx.startActivity(RetroActivity.intent(ctx, file.path, system.id, title)) }.isSuccess) {
                LaunchResult.Started(choice.name)
            } else LaunchResult.NoEmulator
        }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
        val attempts = buildList {
            if (choice.id == EmulatorRecipes.RETROARCH) retroArch(choice.packageName, system, file)?.let(::add)
            choice.recipe?.activity?.let { activity ->
                val extra = choice.recipe.romExtra
                add(
                    Intent(Intent.ACTION_VIEW).setComponent(ComponentName(choice.packageName, activity)).apply {
                        if (extra != null) putExtra(extra, if (choice.recipe.extraIsPath) file.path else uri.toString())
                        setDataAndType(uri, mimeOf(file))
                        clipData = ClipData.newRawUri(rom.name, uri)
                    },
                )
            }
            add(Intent(Intent.ACTION_VIEW).setDataAndType(uri, mimeOf(file)).setPackage(choice.packageName))
        }
        for (intent in attempts) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (runCatching { ctx.startActivity(intent) }.isSuccess) return LaunchResult.Started(choice.name)
        }
        val open = ctx.packageManager.getLaunchIntentForPackage(choice.packageName)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return if (open != null && runCatching { ctx.startActivity(open) }.isSuccess) LaunchResult.OpenedOnly(choice.name)
        else LaunchResult.NoEmulator
    }

    /**
     * NX Redux's own launch: its LaunchActivity with the game's path in its library (the way its
     * home-screen shortcuts start a game). A ROM neither in NX Redux's home nor in the folder added to it
     * has no such path: NX Redux then opens on its menu.
     */
    private fun nxRedux(choice: EmulatorChoice, file: File, title: String): LaunchResult {
        val path = nxReduxPath(file.path)
        if (path != null) {
            val intent = Intent(Intent.ACTION_VIEW).setComponent(ComponentName(choice.packageName, NxRedux.ACTIVITY))
                .putExtra(NxRedux.EXTRA_GAME, path)
                .putExtra(NxRedux.EXTRA_NAME, title)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { ctx.startActivity(intent) }.isSuccess) return LaunchResult.Started(choice.name)
        }
        val open = ctx.packageManager.getLaunchIntentForPackage(choice.packageName)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return if (open != null && runCatching { ctx.startActivity(open) }.isSuccess) {
            if (path == null) LaunchResult.NotInLibrary(choice.name) else LaunchResult.OpenedOnly(choice.name)
        } else LaunchResult.NoEmulator
    }

    /**
     * The path NX Redux knows the ROM at [romPath] by (null: none). Its home first; then the folder added
     * to it that holds the ROM, learnt from NX Redux's own lists (recent, pinned, hidden, collections: the
     * id it really uses); then the folder named in Settings, else the ROM's top folder, with the id worked
     * out the way NX Redux makes it for a folder added with All files access.
     */
    fun nxReduxPath(romPath: String): String? {
        val homes = nxReduxHomes()
        val learnt = NxRedux.learnRoot(romPath, nxReduxLists(homes)) { File(it).isFile }
        val picked = nxReduxFolder.trimEnd('/').takeIf { it.isNotEmpty() && romPath.startsWith("$it/") }
        return NxRedux.gamePath(romPath, { isNxReduxHome(it, homes) }, picked ?: NxRedux.topFolder(romPath), learnt)
    }

    /** The phone's storage volumes (the main one first). */
    private fun volumes(): List<File> {
        val main = Environment.getExternalStorageDirectory()
        val others = if (android.os.Build.VERSION.SDK_INT >= 30) {
            ctx.getSystemService(android.os.storage.StorageManager::class.java)?.storageVolumes?.mapNotNull { it.directory }.orEmpty()
        } else emptyList()
        return (listOf(main) + others).filter { it.isDirectory }.distinctBy { it.path }
    }

    /** NX Redux's home folders on the phone: a top folder holding its lists, or its Roms/ beside Bios/. */
    private fun nxReduxHomes(): List<File> = volumes().flatMap { v ->
        v.listFiles()?.filter { d ->
            d.isDirectory && (File(d, NxRedux.LISTS).isDirectory || (File(d, "Roms").isDirectory && File(d, "Bios").isDirectory))
        }.orEmpty()
    }

    /** Every game path NX Redux's lists name: its recent, pinned and hidden games and its collections. */
    private fun nxReduxLists(homes: List<File>): List<String> = homes.flatMap { home ->
        val lists = NxRedux.LIST_FILES.map { File(File(home, NxRedux.LISTS), it) } +
            File(home, "Collections").listFiles()?.filter { it.isFile && it.extension.equals("txt", true) }.orEmpty()
        lists.filter { it.isFile }.flatMap { f -> runCatching { NxRedux.parseList(f.readText()) }.getOrDefault(emptyList()) }
    }

    /** NX Redux's home: one found on the phone, its NXRedux folder, or a folder holding its Bios/, Saves/ or Collections/. */
    private fun isNxReduxHome(dir: String, homes: List<File>): Boolean {
        val d = File(dir)
        return homes.any { it.path == d.path } || d.name.startsWith("NXRedux") ||
            listOf("Bios", "Saves", "Collections").any { File(d, it).isDirectory }
    }

    /** Plays every one of [systemIds] that NX Redux runs in it. */
    fun useNxReduxFor(systemIds: Collection<String>) {
        if (installed[NxRedux.ID] == null) return
        choices = choices + systemIds.filter { it in NxRedux.SYSTEMS }.associateWith { NxRedux.ID }
        prefs.putJson(CHOICES, JSONObject(choices))
    }

    /**
     * RetroArch's own launch: its RetroActivityFuture with the ROM's path, the system's core and its
     * config file (the way ES-DE and Daijishō start it). The core must be installed in RetroArch.
     */
    private fun retroArch(pkg: String, system: GameSystem, file: File): Intent? {
        val core = EmulatorRecipes.retroarchCore(system, pkg) ?: return null
        val info = runCatching { ctx.packageManager.getApplicationInfo(pkg, 0) }.getOrNull() ?: return null
        val storage = Environment.getExternalStorageDirectory().path
        val external = "$storage/Android/data/$pkg/files"
        return Intent(Intent.ACTION_MAIN).setComponent(ComponentName(pkg, EmulatorRecipes.RETROARCH_ACTIVITY))
            .putExtra("ROM", file.path)
            .putExtra("LIBRETRO", core)
            .putExtra("CONFIGFILE", "$external/retroarch.cfg")
            .putExtra("IME", Settings.Secure.getString(ctx.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD))
            .putExtra("DATADIR", info.dataDir)
            .putExtra("APK", info.sourceDir)
            .putExtra("SDCARD", storage)
            .putExtra("EXTERNAL", external)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }

    private fun mimeOf(file: File): String =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase()) ?: "application/octet-stream"

    /** For the settings' "Other app": any app opens the ROM as a file. */
    fun openWith(pkg: String, rom: RomFile): Boolean {
        val uri: Uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", File(rom.path))
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mimeOf(File(rom.path))).setPackage(pkg)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return runCatching { ctx.startActivity(intent) }.isSuccess
    }
}
