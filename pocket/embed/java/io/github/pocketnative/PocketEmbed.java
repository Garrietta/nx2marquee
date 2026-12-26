package io.github.pocketnative;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Environment;
import android.system.ErrnoException;
import android.system.Os;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * nx2marquee's hold on the Pocket Native engine it carries (pocket/README.md): not part of the release.
 *
 * Everything of the engine's is in one folder of Marquee's own storage ({@link #files}). The games it built are under
 * {@link #root}, laid out as the engine wants them; what the player may want to reach or keep - the saves, mods, cheats and
 * texture packs - is in Marquee/3DS on the shared storage, linked from there. A game's file is the player's own wherever it can be
 * played as it is, not a second copy.
 */
public final class PocketEmbed {
    private PocketEmbed() {}

    /** The extra that sends {@link Builder} to the queue of {@link PocketJob}s. */
    static final String QUEUE = "marquee";
    /** The engine's two processes: Peanuts Native has a ":game" of its own. */
    static final String GAME = ":pocketgame", BUILDER = ":pocketbuild";

    /** The release this is. */
    public static String version() { return Release.VERSION; }

    /** Whether this phone runs the engine: Android 11 and a 64-bit Arm processor. */
    public static boolean runsHere() {
        return Build.VERSION.SDK_INT >= 30 && Arrays.asList(Build.SUPPORTED_64_BIT_ABIS).contains("arm64-v8a");
    }

    // ---- where things are

    static File files(Context context) {
        File dir = new File(context.getApplicationContext().getFilesDir(), "pocket");
        dir.mkdirs();
        return dir;
    }

    /** What a build makes on the way, out of any backup. */
    static File scratch(Context context) {
        File dir = new File(context.getApplicationContext().getNoBackupFilesDir(), "pocket");
        dir.mkdirs();
        return dir;
    }

    /** The console's own keys, which only an encrypted dump needs. */
    static File keys(Context context) { return new File(files(context), "aes_keys.txt"); }

    public static boolean hasKeys(Context context) { return keys(context).isFile(); }

    /** Takes the player's aes_keys.txt; false when the file is not one. */
    public static boolean giveKeys(Context context, File from) {
        if (from.length() > 1 << 20) return false;
        String keys = text(from);
        // the slot every game's code is locked with, as every tool that writes the file names it
        if (!keys.toLowerCase(java.util.Locale.ROOT).contains("slot0x2ckeyx")) return false;
        try {
            write(keys(context), keys + "\n");
            return true;
        } catch (IOException error) {
            return false;
        }
    }

    /** What playing makes and what the player adds, on the shared storage: it stays when Marquee is uninstalled. */
    private static final String[] SHARED = {Folders.SAVES, "mods", "cheats", "textures", "amiibo", "filters"};
    private static boolean linked;

    /** The folder the games are in. */
    static synchronized File root(Context context) {
        File home = new File(files(context), "home");
        if (linked && home.isDirectory()) return home;
        Folders.games(home).mkdirs();
        new File(home, Folders.ROMS).mkdirs();
        File shared = new File(Environment.getExternalStorageDirectory(), "Marquee/3DS");
        boolean open = (shared.isDirectory() || shared.mkdirs()) && shared.canWrite();
        if (open) {
            try {
                // icons and texture packs kept out of the gallery
                new File(shared, ".nomedia").createNewFile();
            } catch (IOException ignored) {
            }
        }
        for (String name : SHARED) link(new File(home, name), new File(shared, name), open);
        // a picture of both screens, saved in a game's menu, is among the phone's own: to look at, and to send on
        link(new File(home, "pictures"), new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Marquee"), open);
        linked = open;
        return home;
    }

    /** {@code here} as a link to {@code there}; a folder of its own while the shared storage is closed to the app. */
    private static void link(File here, File there, boolean open) {
        if (!open) {
            if (!Files.isSymbolicLink(here.toPath())) here.mkdirs();
            return;
        }
        there.mkdirs();
        if (Files.isSymbolicLink(here.toPath())) return;
        String[] inside = here.list();
        if (inside != null && (inside.length > 0 || !here.delete())) return;   // made while the storage was closed, and used
        try {
            Os.symlink(there.getPath(), here.getPath());
        } catch (ErrnoException error) {
            here.mkdirs();
        }
    }

    /** What the engine reads, put in place: its games' profiles, and one screen as the screens' default. Files: off the main thread. */
    public static synchronized void prepare(Context context) {
        File files = files(context), titles = new File(files, "titles"), stamp = new File(files, "titles.version");
        root(context);
        if (!titles.isDirectory() || !Release.VERSION.equals(text(stamp))) {
            File part = new File(files, "titles.part");
            Launcher.deleteAll(part);
            try {
                unpack(context, "titles", part);
                Launcher.deleteAll(titles);
                if (part.renameTo(titles)) write(stamp, Release.VERSION);
            } catch (IOException error) {
                Launcher.deleteAll(part);
            }
        }
        arrange(context);
        Toml file = Toml.read(settings(context), false);
        // the first time, and once after a Marquee from before some games could be played as if they were made for one screen
        if (file != null && file.get("screens", MADE) == null) setScreens(context, NEW);
    }

    /** The assets in {@code path}, folders and all, into {@code to}. */
    private static void unpack(Context context, String path, File to) throws IOException {
        String[] inside = context.getAssets().list(path);
        if (inside == null || inside.length == 0) {
            try (InputStream in = context.getAssets().open(path)) {
                Launcher.copyFile(in, to);
            }
            return;
        }
        for (String name : inside) unpack(context, path + "/" + name, new File(to, name));
    }

    // ---- the screens

    /**
     * One big screen: a game the engine knows as if it were made for that, and any other with the small one over its corner while it shows
     * something new there; the same with the small one always there; the big one alone; the two side by side; one over the other.
     */
    public static final String NEW = "new", ONE = "one", TOP = "top", BESIDE = "beside", STACKED = "stacked";
    private static final String OVERLAY = "Overlay";
    private static final String[][] LAYOUTS = {{NEW, OVERLAY}, {ONE, OVERLAY}, {TOP, "TopOnly"}, {BESIDE, "BigBeside"}, {STACKED, "BigTop"}};

    /** When the small screen is there, a setting pocket/engine adds, and its words for these two. The player can pick a third in a game. */
    private static final String SHOWS = "small_shows", CHANGES = "Changes", ALWAYS = "Always";
    /** Whether a game it knows is played as if it were made for one screen, another setting of pocket/engine's, and those games. */
    private static final String MADE = "one_screen";
    private static final List<String> KNOWN = Arrays.asList(
            "0004000000055D00", "0004000000055E00",                       // X, Y
            "000400000E4C3100", "000400000E4C3200",                       // X and Y Legacy
            "000400000011C400", "000400000011C500",                       // Omega Ruby, Alpha Sapphire
            "000400000FF5C400", "000400000FF5C500",                       // Rising Ruby, Sinking Sapphire
            "0004000000164800", "0004000000175E00",                       // Sun, Moon
            "00040000001B5000", "00040000001B5100", "000400000FF5B100");  // Ultra Sun, Ultra Moon, Prismatic Moon

    private static File settings(Context context) { return new File(new File(files(context), "config"), "settings.toml"); }

    /** How the screens are shown in every game that has no layout of its own; "" for one picked in a game's menu, null before there is any. */
    public static String screens(Context context) {
        Toml file = Toml.read(settings(context), false);
        Toml.Entry layout = file == null ? null : file.get("screens", "layout");
        if (layout == null) return null;
        if (OVERLAY.equals(layout.text)) {
            Toml.Entry shows = file.get("screens", SHOWS);
            return shows == null || ALWAYS.equals(shows.text) ? ONE : CHANGES.equals(shows.text) ? NEW : "";
        }
        for (String[] each : LAYOUTS) if (each[1].equals(layout.text)) return each[0];
        return "";
    }

    /** Sets it, the rest of the settings left as they are; false when the file could not be written. */
    public static boolean setScreens(Context context, String which) {
        Toml file = Toml.read(settings(context), false);
        if (file == null) return false;
        for (String[] each : LAYOUTS) {
            if (each[0].equals(which)) file.set("screens", "layout", Toml.string(each[1]));
        }
        file.set("screens", "swapped", "false");
        // what is picked before the first start with this setting stays picked
        if (file.get("screens", MADE) == null) file.set("screens", MADE, "true");
        boolean comes = which.equals(NEW);
        if (comes || which.equals(ONE)) {
            corner(file);
            shows(file, comes);
            File[] games = new File(root(context), Folders.SAVES).listFiles();
            for (File each : games == null ? new File[0] : games) {
                // a game that was left with its screens another way has them written down as they were, the small one's ways too
                File own = new File(each, "settings.toml");
                Toml game = own.isFile() ? Toml.read(own, false) : null;
                Toml.Entry layout = game == null ? null : game.get("screens", "layout");
                if (layout == null) continue;
                if (comes && KNOWN.contains(each.getName())) {
                    game.set("screens", "layout", Toml.string(OVERLAY));
                    game.set("screens", "swapped", "false");
                    corner(game);
                } else if (!OVERLAY.equals(layout.text)) {
                    continue;
                }
                shows(game, comes);
                try {
                    game.write(own);
                } catch (IOException ignored) {
                    // it stays as it was in this one, and its menu has it
                }
            }
        }
        try {
            file.write(settings(context));
            return true;
        } catch (IOException error) {
            return false;
        }
    }

    /** A corner for the small screen and its size, the engine's own, written out: a line each to change. */
    private static void corner(Toml file) {
        if (file.get("screens", "small_corner") == null) file.set("screens", "small_corner", CORNER);
        if (file.get("screens", "small_size") == null) file.set("screens", "small_size", "35");
    }

    /**
     * The small screen coming and going, and none for a game that is played as if it had one, or always there. Always there the game shows
     * through it, a quarter; one that comes to be read is solid. A player's own of the two is left as it is.
     */
    private static void shows(Toml file, boolean comes) {
        file.set("screens", SHOWS, Toml.string(comes ? CHANGES : ALWAYS));
        if (comes) file.set("screens", MADE, "true");
        Toml.Entry solid = file.get("screens", "small_solid");
        if (solid == null || solid.raw.equals(comes ? "75" : "100")) file.set("screens", "small_solid", comes ? "100" : "75");
    }

    /** The small screen's corner: the engine's own, at the bottom, is where games have their text. */
    private static final String CORNER = "\"TopRight\"";

    /**
     * The touch controls of a phone held sideways: each one's middle across and down the display, and its size. The left hand's are where
     * the engine has them. The right hand's are below the small screen's corner, or the buttons would lie on the game's own touch screen.
     */
    private static final String[][] SIDEWAYS = {
        {"ZL", "0.068", "0.075", "1.0"}, {"L", "0.17", "0.075", "1.0"}, {"Circle pad", "0.13", "0.4", "0.94"},
        {"D-pad", "0.13", "0.74", "0.965"}, {"Menu", "0.13", "0.944", "1.0"},
        {"R", "0.83", "0.431", "1.0"}, {"ZR", "0.932", "0.431", "1.0"}, {"ABXY", "0.87", "0.656", "1.0"},
        {"C-stick", "0.785", "0.815", "0.8"}, {"Select", "0.808", "0.944", "1.0"}, {"Start", "0.932", "0.944", "1.0"},
    };

    /**
     * What one screen in two hands takes besides the layout, set once and the player's from then on: the small screen's corner, the touch
     * controls clear of it, ZL on them swapping the screens as L2 on a controller does (it is a button of the New 3DS that few games
     * know; one that does gets it back in its menu, under Controls), and no clock over the picture.
     */
    private static void arrange(Context context) {
        File touch = new File(settings(context).getParentFile(), "touch.toml");
        if (touch.isFile()) return;
        Toml file = Toml.read(settings(context), false);
        if (file == null) return;
        Toml.Entry corner = file.get("screens", "small_corner");
        // the corner Marquee set before
        if (corner == null || "BottomRight".equals(corner.text)) file.set("screens", "small_corner", CORNER);
        if (file.get("mapping", "ZL") == null) file.set("mapping", "ZL", "\"Off\"");
        if (file.get(null, "show_clock") == null) file.set(null, "show_clock", "false");
        StringBuilder controls = new StringBuilder();
        for (String[] each : SIDEWAYS) {
            controls.append("[[sideways]]\ncontrol = ").append(Toml.string(each[0])).append("\nx = ").append(each[1])
                    .append("\ny = ").append(each[2]).append("\nsize = ").append(each[3]).append("\n\n");
        }
        try {
            file.write(settings(context));
            write(touch, controls.toString());
        } catch (IOException ignored) {
            // the next start does it
        }
    }

    // ---- the games that are built

    /** A game that is built. */
    public static final class Built {
        /** Its title ID, 16 capital hex digits, and its name. */
        public final String id, name;
        /** Its file is where it was: Play starts it. Without, {@link #relink} gives it the file again. */
        public final boolean ready;
        /** The engine that built it, as {@link #version} gives it. */
        public final String version;
        /** The player's file it was built from, "" for one from before. */
        public final String from;

        Built(String id, String name, boolean ready, String version, String from) {
            this.id = id; this.name = name; this.ready = ready; this.version = version; this.from = from;
        }
    }

    /** In a build's folder: the player's file it was built from. */
    private static final String FROM = "from.txt";

    private static File code(Context context, String id) { return new File(new File(files(context), "code"), id + ".so"); }

    /** Deletes a game's code and what the engine has beside it, but for the files of these endings. */
    private static void dropCode(Context context, String id, String... kept) {
        File[] all = code(context, id).getParentFile().listFiles((dir, name) -> name.startsWith(id + ".") && !Arrays.asList(kept).contains(name.substring(id.length())));
        for (File each : all == null ? new File[0] : all) each.delete();
    }

    public static List<Built> built(Context context) {
        File root = root(context);
        List<Built> out = new ArrayList<>();
        String[] folders = Folders.games(root).list((dir, name) -> name.matches("[0-9A-F]{16}"));
        for (String id : folders == null ? new String[0] : folders) {
            if (!code(context, id).isFile()) continue;
            File folder = Folders.game(root, id);
            String name = text(new File(folder, "name.txt"));
            out.add(new Built(id, name.isEmpty() ? id : name, Folders.rom(root, id).isFile(),
                    text(new File(folder, "built.txt")), text(new File(folder, FROM))));
        }
        return out;
    }

    /** A built game's file given again after it moved: only the same game, decrypted, as it is played. */
    public static boolean relink(Context context, String id, File rom) {
        File there = Folders.rom(root(context), id);
        if (there.isFile()) return true;
        try {
            if (!id.equals(Launcher.titleId(rom)) || !plain(rom)) return false;
            Files.deleteIfExists(there.toPath());
            Os.symlink(rom.getAbsolutePath(), there.getPath());
            return true;
        } catch (IOException | ErrnoException error) {
            return false;
        }
    }

    /** Takes a build away; the saves, mods and cheats stay, and so does the player's own file. */
    public static void delete(Context context, String id) {
        File root = root(context);
        dropCode(context, id);
        Launcher.deleteAll(Folders.game(root, id));
        try {
            Files.deleteIfExists(Folders.rom(root, id).toPath());   // the link, or the copy made of an encrypted dump
        } catch (IOException ignored) {
        }
        Folders.update(root, id).delete();
        Folders.dlc(root, id).delete();
    }

    /** What a build takes up, the player's own file not counted. */
    public static long size(Context context, String id) {
        File root = root(context), rom = Folders.rom(root, id);
        long copy = Files.isSymbolicLink(rom.toPath()) ? 0 : rom.length();
        long size = copy + sizeOf(Folders.game(root, id)) + Folders.update(root, id).length() + Folders.dlc(root, id).length();
        File[] code = code(context, id).getParentFile().listFiles((dir, name) -> name.startsWith(id + "."));
        for (File each : code == null ? new File[0] : code) size += each.length();
        return size;
    }

    private static long sizeOf(File file) {
        File[] inside = file.listFiles();
        if (inside == null) return file.length();
        long size = 0;
        for (File each : inside) size += sizeOf(each);
        return size;
    }

    /** Starts a built game, or brings the one that runs back. */
    public static Intent play(Context context, String id) {
        return new Intent(context, Start.class).putExtra("game", Folders.game(root(context), id).getAbsolutePath())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    /** The title ID of the game whose process runs, on the screen or behind it; "" when none does. */
    public static String playing(Context context) {
        return process(context, GAME) == 0 ? "" : new File(text(new File(files(context), "playing"))).getName();
    }

    /** The engine's own pages: each game's cheats, mods, textures, buttons and saves, and its settings. */
    public static Intent open(Context context) {
        return new Intent(context, Launcher.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    // ---- building

    /** Builds a game from its file, or queues it behind the one that builds. The one it has in the queue already is not queued twice. */
    public static void build(Context context, File rom, String name) {
        for (PocketJob each : PocketJob.all(context)) {
            if (!each.rom.equals(rom)) continue;
            if (each.state.equals(PocketJob.STOPPED)) each.remove();
            else return;
        }
        PocketJob.add(context, rom, name, "");
        start(context);
    }

    /** Builds a built game again, from the file it plays, for a newer engine's fixes and with what playing it taught. */
    public static void rebuild(Context context, String id, String name) {
        for (PocketJob each : PocketJob.all(context)) {
            if (!each.titleId.equals(id)) continue;
            if (each.state.equals(PocketJob.STOPPED)) each.remove();
            else return;
        }
        PocketJob.add(context, Folders.rom(root(context), id), name, id);
        start(context);
    }

    /** The queue, first to last: the one that builds, the ones that wait, and the ones that stopped. */
    public static List<PocketJob> jobs(Context context) {
        List<PocketJob> all = PocketJob.all(context);
        int builder = process(context, BUILDER);
        for (PocketJob each : all) {
            // its process gone without a word: Android ended it, or the phone was switched off
            if (each.state.equals(PocketJob.RUNNING) && each.pid != builder) each.stop("stalled", "");
        }
        return all;
    }

    /** A stopped build again: it goes on with what is translated already. */
    public static void again(Context context, int id) {
        for (PocketJob each : PocketJob.all(context)) if (each.id == id && each.state.equals(PocketJob.STOPPED)) each.again();
        start(context);
    }

    /** Stops the build that runs, takes a waiting one out, or a stopped one's line away. Waits for the build's process to end: off the main thread. */
    public static void cancel(Context context, int id) {
        for (PocketJob each : jobs(context)) {
            if (each.id != id) continue;
            if (!each.state.equals(PocketJob.RUNNING)) {
                each.remove();
                continue;
            }
            // the kit has no way to be asked: its process ends
            android.os.Process.killProcess(each.pid);
            for (int tries = 0; tries < 40 && process(context, BUILDER) != 0; tries++) android.os.SystemClock.sleep(50);
            each.stop("cancelled", "");
            resume(context);
        }
    }

    /** A queue the last run of the app left goes on. */
    public static void resume(Context context) {
        for (PocketJob each : jobs(context)) {
            if (each.state.equals(PocketJob.WAITING)) {
                start(context);
                return;
            }
        }
    }

    private static void start(Context context) {
        context.startForegroundService(new Intent(context, Builder.class).putExtra(QUEUE, true));
    }

    /** The last build's log beside Marquee's own, for a report. */
    static void keepLog(File record) {
        File logs = new File(Environment.getExternalStorageDirectory(), "Marquee/Logs");
        if (!record.isFile() || !logs.isDirectory() && !logs.mkdirs()) return;
        try (InputStream in = new FileInputStream(record)) {
            Launcher.copyFile(in, new File(logs, "3ds-build.log"));
        } catch (IOException ignored) {
        }
    }

    /** How many threads a build takes: the engine's count ({@code verdict}'s second line), or for processors newer than its table their fast cores, with 1.5 GB of memory for each. */
    static int jobsAtOnce(String verdict) {
        int said = 1, fast = 0;
        try {
            said = Integer.parseInt(verdict.split("\n", -1)[1].trim());
        } catch (RuntimeException ignored) {
            // no count: the cores say it
        }
        for (int core = 0; core < 32; core++) {
            String most = text(new File("/sys/devices/system/cpu/cpu" + core + "/cpufreq/cpuinfo_max_freq"));
            if (most.isEmpty()) continue;
            try {
                if (Long.parseLong(most) >= 2_400_000) fast++;
            } catch (NumberFormatException ignored) {
            }
        }
        long memory = 0;
        for (String line : text(new File("/proc/meminfo")).split("\n")) {
            if (line.startsWith("MemTotal:")) memory = Long.parseLong(line.replaceAll("[^0-9]", ""));   // KiB
        }
        return Math.max(said, (int) Math.min(fast, memory * 2 / (3L << 20)));
    }

    /**
     * The game a build left as games/.built-&lt;title ID&gt; put in its place, as {@link Launcher} takes one in: its code into the app's
     * own storage and read only, its name and icon out of the game, what playing it made kept. Its file is the player's own when that
     * is the same byte for byte. Answers what went wrong, null when it is in.
     */
    static String takeBuilt(Context context, File from) {
        File root = root(context);
        File[] built = Folders.games(root).listFiles((dir, name) -> name.startsWith(".built-"));
        try (RandomAccessFile file = new RandomAccessFile(new File(files(context), "taking"), "rw"); FileLock lock = file.getChannel().lock()) {
            // the children of Download Play first, the game they belong to last
            for (File each : built == null ? new File[0] : built) {
                File coming = new File(each.getParentFile(), ".taking");
                Launcher.deleteAll(coming);
                if (!each.renameTo(coming)) return "could not take in " + each.getName();
                try {
                    take(context, root, coming, from);
                } finally {
                    Launcher.deleteAll(coming);
                }
            }
            return null;
        } catch (IOException error) {
            return error.getMessage();
        }
    }

    private static void take(Context context, File root, File coming, File from) throws IOException {
        File rom = new File(coming, "game.3ds");
        String id = Launcher.titleId(rom);
        File code = code(context, id), part = new File(code.getPath() + ".part"), copied = new File(coming, "title.so");
        code.getParentFile().mkdirs();
        part.delete();
        if (!copied.renameTo(part)) {
            try (InputStream in = new FileInputStream(copied)) {
                Launcher.copyFile(in, part);
            }
        }
        part.setReadOnly();
        // what the engine translated beside the old code goes
        dropCode(context, id, ".so", ".so.part", ".hints");
        if (!part.renameTo(code)) {
            part.delete();
            throw new IOException("could not put the game's code in place");
        }
        copied.delete();
        // the mark that all of the game is in it
        File whole = new File(coming, "title.whole");
        if (whole.isFile()) {
            try (InputStream in = new FileInputStream(whole)) {
                Launcher.copyFile(in, new File(code.getParentFile(), id + ".whole"));
            }
            whole.delete();
        }
        Launcher.banner(rom, coming);
        // its update and DLC beside its ROM: one from before goes with a build without
        for (File[] extra : new File[][] {{new File(coming, "game.update.3ds"), Folders.update(root, id)}, {new File(coming, "game.dlc.cia"), Folders.dlc(root, id)}}) {
            extra[1].delete();
            if (extra[0].isFile() && !extra[0].renameTo(extra[1])) throw new IOException("could not move its update or DLC");
        }
        File[] mods = new File(coming, "mods").listFiles();
        for (File mod : mods == null ? new File[0] : mods) {
            File there = new File(Folders.mods(root, id), mod.getName());
            if (there.exists()) {
                new File(there, "off").delete();
            } else {
                copyAll(mod, there);
            }
        }
        Launcher.deleteAll(new File(coming, "mods"));

        File there = Folders.rom(root, id);
        there.getParentFile().mkdirs();
        // built again from the game in its place already, which is what "from" names then
        if (!from.getCanonicalFile().equals(there.getCanonicalFile()) || !there.isFile()) {
            Files.deleteIfExists(there.toPath());
            boolean own = false;
            if (startsAs(from, rom)) {
                try {
                    Os.symlink(from.getAbsolutePath(), there.getPath());
                    own = true;
                } catch (ErrnoException ignored) {
                    // no links here: the copy it is
                }
            }
            if (!own && !rom.renameTo(there)) throw new IOException("could not move its game file");
        }
        rom.delete();

        File folder = Folders.game(root, id);
        folder.getParentFile().mkdirs();
        if (folder.isDirectory()) {
            // a game built again: its build replaced, what playing made stays
            for (String name : Launcher.GAME_FILES) {
                File old = new File(folder, name), fresh = new File(coming, name);
                Launcher.deleteAll(old);
                if (fresh.exists() && !fresh.renameTo(old)) throw new IOException("could not move " + name);
            }
        } else if (!coming.renameTo(folder)) {
            throw new IOException("could not move it into place");
        }
        if (!from.getParentFile().equals(new File(root, Folders.ROMS))) write(new File(folder, FROM), from.getPath());
    }

    /** A folder copied whole: the mods go from the app's own storage to the shared one, where a rename does not reach. */
    private static void copyAll(File from, File to) throws IOException {
        File[] inside = from.listFiles();
        if (inside == null) {
            try (InputStream in = new FileInputStream(from)) {
                Launcher.copyFile(in, to);
            }
            return;
        }
        to.mkdirs();
        for (File each : inside) copyAll(each, new File(to, each.getName()));
    }

    /** Whether the player's file is the built game's byte for byte, but for the empty end of a card's image that the kit leaves out. */
    private static boolean startsAs(File own, File made) {
        long left = made.length();
        if (own.length() < left) return false;
        byte[] a = new byte[1 << 20], b = new byte[1 << 20];
        try (RandomAccessFile one = new RandomAccessFile(own, "r"); RandomAccessFile two = new RandomAccessFile(made, "r")) {
            while (left > 0) {
                int size = (int) Math.min(left, a.length);
                one.readFully(a, 0, size);
                two.readFully(b, 0, size);
                if (!Arrays.equals(a, b)) return false;   // both hold the same end from the turn before
                left -= size;
            }
            return true;
        } catch (IOException error) {
            return false;
        }
    }

    /** Whether a card's image is decrypted: its first partition says so. */
    private static boolean plain(File rom) throws IOException {
        try (RandomAccessFile in = new RandomAccessFile(rom, "r")) {
            in.seek(0x120);
            long first = (Integer.reverseBytes(in.readInt()) & 0xFFFFFFFFL) * 0x200;
            in.seek(first + 0x18F);
            return (in.readByte() & 4) != 0;
        }
    }

    // ---- the parts

    /** The process of the engine's that runs under this name, 0 for none. */
    static int process(Context context, String name) {
        String whole = context.getPackageName() + name;
        List<ActivityManager.RunningAppProcessInfo> all = context.getSystemService(ActivityManager.class).getRunningAppProcesses();
        if (all == null) return 0;
        for (ActivityManager.RunningAppProcessInfo each : all) if (whole.equals(each.processName)) return each.pid;
        return 0;
    }

    /** A small file's text, "" when there is none. */
    static String text(File file) {
        try (InputStream in = new FileInputStream(file)) {
            java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = in.read(buffer)) > 0 && bytes.size() < 1 << 20) bytes.write(buffer, 0, read);
            return bytes.toString("UTF-8").trim();
        } catch (IOException error) {
            return "";
        }
    }

    /** Written whole or not at all. */
    static void write(File file, String text) throws IOException {
        File part = new File(file.getPath() + ".part");
        try (OutputStream out = new FileOutputStream(part)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
        if (!part.renameTo(file)) throw new IOException("could not write " + file.getName());
    }
}
