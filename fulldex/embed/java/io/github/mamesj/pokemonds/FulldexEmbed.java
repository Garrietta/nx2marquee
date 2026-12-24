package io.github.mamesj.pokemonds;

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
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * nx2marquee's hold on the Fulldex program it carries (fulldex/README.md): not part of the release.
 *
 * What the player may want to reach or keep - the settings, the saves, the save states - is in Marquee/Fulldex on the shared
 * storage. The program is given one game at a time: a link to the player's own file, alone in a folder of the app's own, so that it
 * never reads through a whole library, and a folder for that game's saves, so that two copies of a game never share one.
 */
public final class FulldexEmbed {
    private FulldexEmbed() {}

    static final String PREFS = "fulldex";
    /** The program's process: a game begins in a new one and ends with it. */
    static final String PROCESS = ":fulldex";

    /** The release this is. */
    public static String version() { return Release.VERSION; }

    /** Whether this phone runs the program: a 64-bit Arm processor. */
    public static boolean runsHere() { return Arrays.asList(Build.SUPPORTED_64_BIT_ABIS).contains("arm64-v8a"); }

    // ---- where things are

    /** The program's folder: settings.cfg, game.log, saves, states and cheats. It stays when Marquee is uninstalled. */
    public static File home(Context context) {
        File shared = new File(Environment.getExternalStorageDirectory(), "Marquee/Fulldex");
        if ((shared.isDirectory() || shared.mkdirs()) && shared.canWrite()) return shared;
        // the shared storage is closed to the app: a folder of its own there
        Context app = context.getApplicationContext();
        File own = app.getExternalFilesDir(null);
        File home = new File(own != null ? own : app.getFilesDir(), "fulldex");
        home.mkdirs();
        return home;
    }

    /** The folder with the game it plays, and nothing else. */
    static File roms(Context context) {
        File dir = new File(context.getApplicationContext().getFilesDir(), "fulldex/roms");
        dir.mkdirs();
        return dir;
    }

    /** The saves of one game, which goes by its file's name without the extension. */
    public static File saves(Context context, String game) { return new File(home(context), "saves/" + game); }

    /** Says which game the program was last given. */
    private static File last(Context context) { return new File(context.getApplicationContext().getFilesDir(), "fulldex/playing"); }

    /**
     * Everything in its place for one game: the link to its file, the folders, and the lines of the program's settings that say
     * where they are. The program must not be running.
     */
    static void prepare(Context context, File rom, String game) throws IOException {
        File roms = roms(context), home = home(context), saves = saves(context, game);
        for (File old : list(roms)) if (!old.delete()) throw new IOException("the last game's link is still there");
        File link = new File(roms, rom.getName());
        try {
            Os.symlink(rom.getAbsolutePath(), link.getPath());
        } catch (ErrnoException error) {
            throw new IOException(error);
        }
        File states = new File(home, "states/" + game), cheats = new File(home, "cheats"), settings = new File(home, "settings");
        for (File each : new File[] {saves, states, cheats, settings}) {
            if (!each.isDirectory() && !each.mkdirs()) throw new IOException("no folder " + each);
        }
        // its pictures are not the player's
        new File(home, ".nomedia").createNewFile();
        // a GBA game's save is named by what the program makes of the game: one brought here under the file's own name is taken in from beside it
        File brought = new File(saves, game + ".sav");
        if (rom.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".gba") && brought.isFile()) {
            copy(brought, new File(roms, stem(rom.getName()) + ".sav"));
        }
        Settings file = new Settings(home);
        file.set("folders_layout", "classic");
        file.set("saves_folder", saves.getPath());
        file.set("states_folder", states.getPath());
        file.set("cheats_folder", cheats.getPath());
        file.set("settings_folder", settings.getPath());
        file.set("setup_done", "1");   // its first questions are about its list of games
        file.write();
        write(last(context), rom.getAbsolutePath());
    }

    static String stem(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    // ---- the screens

    /** A DS game on one wide screen, the touch screen's buttons beside the action; the two side by side; one over the other. */
    public static final String ONE = "merged", BESIDE = "side", STACKED = "vertical";

    /** How the DS games are shown: one of the above, or another of the program's own layouts picked in a game's menu. */
    public static String screens(Context context) {
        String view = new Settings(home(context)).get("view");
        return view.isEmpty() ? ONE : view;
    }

    /** Sets it; false when the file could not be written. A game that runs keeps its own and writes it when it changes. */
    public static boolean setScreens(Context context, String view) {
        Settings file = new Settings(home(context));
        file.set("view", view);
        try {
            file.write();
            return true;
        } catch (IOException error) {
            return false;
        }
    }

    /** The program's settings.cfg: a line of {@code key=value} each. */
    private static final class Settings {
        private final File file;
        private final List<String> lines = new ArrayList<>();
        private boolean changed;

        Settings(File home) {
            file = new File(home, "settings.cfg");
            for (String line : text(file).split("\r?\n")) if (!line.isEmpty()) lines.add(line);
        }

        String get(String key) {
            String value = "";
            for (String line : lines) if (line.startsWith(key + "=")) value = line.substring(key.length() + 1);
            return value;
        }

        void set(String key, String value) {
            if (get(key).equals(value)) return;
            lines.removeIf(line -> line.startsWith(key + "="));
            lines.add(key + "=" + value);
            changed = true;
        }

        void write() throws IOException {
            if (changed) FulldexEmbed.write(file, String.join("\n", lines) + "\n");
        }
    }

    // ---- playing

    /** Starts a game, or brings it back when it is the one that runs. {@code game} names its saves. */
    public static Intent play(Context context, File rom, String game) {
        return new Intent(context, Start.class).putExtra("rom", rom.getAbsolutePath()).putExtra("game", game)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    /** The game's file whose program runs, "" when none does. */
    public static String playing(Context context) { return process(context) == 0 ? "" : text(last(context)); }

    /** The program's process, 0 when there is none. */
    static int process(Context context) {
        String name = context.getPackageName() + PROCESS;
        List<ActivityManager.RunningAppProcessInfo> all = context.getSystemService(ActivityManager.class).getRunningAppProcesses();
        for (ActivityManager.RunningAppProcessInfo each : all == null ? new ArrayList<ActivityManager.RunningAppProcessInfo>() : all) {
            if (each.processName.equals(name)) return each.pid;
        }
        return 0;
    }

    // ---- files

    private static File[] list(File dir) {
        File[] all = dir.listFiles();
        return all == null ? new File[0] : all;
    }

    static String text(File file) {
        if (!file.isFile()) return "";
        try (InputStream in = new FileInputStream(file)) {
            byte[] all = new byte[(int) Math.min(file.length(), 1 << 20)];
            int at = 0;
            for (int n; at < all.length && (n = in.read(all, at, all.length - at)) > 0; ) at += n;
            return new String(all, 0, at, StandardCharsets.UTF_8).trim();
        } catch (IOException error) {
            return "";
        }
    }

    /** Whole or not at all: through a file beside it. */
    private static void write(File file, String text) throws IOException {
        file.getParentFile().mkdirs();
        File part = new File(file.getPath() + ".part");
        try (OutputStream out = new FileOutputStream(part)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
        if (!part.renameTo(file)) throw new IOException("could not write " + file);
    }

    private static void copy(File from, File to) throws IOException {
        try (InputStream in = new FileInputStream(from); OutputStream out = new FileOutputStream(to)) {
            byte[] some = new byte[1 << 16];
            for (int n; (n = in.read(some)) > 0; ) out.write(some, 0, n);
        }
    }
}
