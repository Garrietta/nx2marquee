package dev.swap2nat.android;

import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Environment;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * nx2marquee's hold on the Switch 2 engine it carries, Swap2-Native (swap2/README.md): not part of the release.
 *
 * The engine was a whole app and keeps its files where an app does. Here each of those places is a folder of its own inside
 * Marquee's; the player's games stay in Switch2/Games on the shared storage, where the engine and its own app both look.
 */
public final class Swap2Embed {
    private Swap2Embed() {}

    /** The release this is. */
    public static String version() { return BuildConfig.VERSION_NAME; }

    /** Whether this phone can run the engine at all: Android 13 and a 64-bit Arm processor. Its readiness check says the rest (the GPU, the memory). */
    public static boolean runsHere() {
        return Build.VERSION.SDK_INT >= 33 && Arrays.asList(Build.SUPPORTED_64_BIT_ABIS).contains("arm64-v8a");
    }

    /** What the release's Application does at its start, in the engine's own processes and in Marquee's, whose tasks its pages are in. */
    public static void install(Application app, String process) {
        if (!runsHere()) return;
        boolean marquee = process == null || process.equals(app.getPackageName()), engine = process != null && process.contains(":swap2");
        if (!marquee && !engine) return;
        PickedNup.install(app);
        if (engine) PadNav.install(app);
        Profile.cacheChain = BuildConfig.NX_DMSH_VK_CHAIN;
        Profile.cache = new File(files(app), "profiles");
    }

    // ---- where things are

    private static File made(File dir) {
        dir.mkdirs();
        return dir;
    }

    static File data(Context context) { return made(new File(context.getApplicationContext().getFilesDir(), "swap2")); }

    static File files(Context context) { return made(new File(data(context), "files")); }

    static File cache(Context context) { return made(new File(data(context), "cache")); }

    static File scratch(Context context) { return made(new File(data(context), "no_backup")); }

    /** Null, as Android's own, while the shared storage is not there. */
    static File external(Context context) {
        File own = context.getApplicationContext().getExternalFilesDir(null);
        return own == null ? null : made(new File(own, "swap2/files"));
    }

    // ---- the engine's libraries

    private static native String bind0(Class<?> type, String library, String prefix, String[] names, String[] signatures);

    /**
     * Gives the native methods of one of the engine's classes the functions of the library that has them, under the name the class has
     * in the release. The library must be loaded.
     */
    static void bind(Class<?> type, String library) {
        System.loadLibrary("s2names");
        List<String> names = new ArrayList<>(), signatures = new ArrayList<>();
        for (Method method : type.getDeclaredMethods()) {
            if (!Modifier.isNative(method.getModifiers())) continue;
            StringBuilder signature = new StringBuilder("(");
            for (Class<?> each : method.getParameterTypes()) signature.append(code(each));
            names.add(method.getName());
            signatures.add(signature.append(')').append(code(method.getReturnType())).toString());
        }
        String missing = bind0(type, library, "Java_dev_nxnative_android_" + type.getSimpleName() + "_", names.toArray(new String[0]), signatures.toArray(new String[0]));
        if (missing != null) throw new UnsatisfiedLinkError(library + ": " + missing);
    }

    /** A type as JNI writes it. */
    private static String code(Class<?> type) {
        if (type == void.class) return "V";
        if (type == boolean.class) return "Z";
        if (type == int.class) return "I";
        if (type == long.class) return "J";
        if (type == float.class) return "F";
        if (type == double.class) return "D";
        if (type == byte.class) return "B";
        if (type == char.class) return "C";
        if (type == short.class) return "S";
        return type.isArray() ? type.getName().replace('.', '/') : "L" + type.getName().replace('.', '/') + ";";
    }

    // ---- games

    /** Where the engine looks for games by itself: dump folders and .nup files. */
    public static File games() { return new File(Environment.getExternalStorageDirectory(), "Switch2/Games"); }

    /** Starts a game that is prepared; one that is not opens on the engine's own page, which prepares it first. */
    public static Intent play(Context context, File game) {
        return new Intent(context, FrontendLaunch.class).putExtra("game", game.getAbsolutePath()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    /** The engine's own pages: its games, each one's settings, saves and mods, the GPU driver and the readiness check. */
    public static Intent open(Context context) { return new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); }

    /** The title ID in a game's file or dump folder, "" when it is none. Reads the file: off the main thread. */
    public static String titleId(File game) {
        try {
            String id = Pack.titleIdOf(game);
            return id == null ? "" : id;
        } catch (IOException | RuntimeException error) {
            return "";
        }
    }

    /** Whether Play would start the game at once. Reads its files: off the main thread. */
    public static boolean ready(Context context, File game, String titleId) {
        try {
            return FrontendLaunch.ready(context, game, titleId) != null;
        } catch (RuntimeException error) {
            return false;
        }
    }

    // ---- preparing

    /** One game's preparation as it stands. */
    public static final class Task {
        public static final String RUNNING = "running", WAITING = "waiting", STOPPED = "stopped", DONE = "done";
        public final String titleId, name, state;
        /** The game it prepares. */
        public final File game;
        /** Its place on the phone, which {@link #resume} takes. */
        public final File file;
        /** 0 to 100, and which step of how many. */
        public final int percent, step, steps;
        /** The step and its count, or why it stopped and what helps, in the player's language. */
        public final String said;
        /** What is left, -1 when it is not known. */
        public final long leftMs;
        /** The player paused it, rather than something going wrong. */
        public final boolean paused;
        /** When it last moved: another number once anything about it changed. */
        public final long updated;

        Task(PrepareState s) {
            titleId = s.titleId; name = s.name; game = s.dump; file = s.file;
            state = s.phase == PrepareState.Phase.DONE ? DONE : s.phase == PrepareState.Phase.RUNNING ? RUNNING : s.canPause ? WAITING : STOPPED;
            percent = (int) Math.floor(100 * s.overall); step = s.step; steps = s.steps; said = s.status;
            leftMs = s.remaining >= 0 ? s.remaining * 1000 : -1;
            paused = s.phase == PrepareState.Phase.PAUSED;
            updated = s.updated;
        }
    }

    /** Every game's preparation there is a record of, the newest first. Reads files: off the main thread. */
    public static List<Task> tasks(Context context) {
        boolean alive = AppStorageReport.processAlive(context, ":swap2pack");
        List<Task> out = new ArrayList<>();
        File remembered = Job.remembered(context);
        for (Job job : Ondevice.gameJobs(context)) {
            // the service works on one at a time, the one it was last given
            boolean here = alive && remembered != null && remembered.equals(job.file);
            out.add(new Task(PrepareState.of(context, job, here, false)));
        }
        return out;
    }

    /** Pauses the preparation that runs: what is done is kept. */
    public static void pause(Context context) {
        context.startService(new Intent(context, PackService.class).setAction(PackService.ACTION_PAUSE).putExtra(PackService.EXTRA_FROM, "launcher"));
    }

    /** Goes on with one that stopped. */
    public static void resume(Context context, File file) {
        Job.remember(context, file);
        context.startForegroundService(new Intent(context, PackService.class).setAction(PackService.ACTION_START).putExtra(PackService.EXTRA_JOB, file.getPath()));
    }
}
