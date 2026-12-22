package dev.nxnative.android;

import android.app.Application;
import android.content.Context;
import android.content.Intent;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import dev.peanuts.build.BuildListener;
import dev.peanuts.build.BuildPipeline;
import dev.peanuts.build.BuildQueue;
import dev.peanuts.build.BuildRequest;

/**
 * nx2marquee's hold on the Peanuts Native engine it carries (peanuts/README.md): not part of the release.
 *
 * Marquee's application is the app's one Application, so the release's (NxApp) never runs: {@link #install} does
 * what its onCreate does, in every process (Peanuts' own ":game", ":pack" and the rest included). {@link #open}
 * is the way into Peanuts' own pages. The rest is its library and its builder for Marquee's own pages: what it can build,
 * starting a build, how the builds stand, and Play.
 */
public final class PeanutsEmbed {
    private PeanutsEmbed() {}

    /** The release's NxApp.onCreate, line for line. */
    public static void install(Application app) {
        PathUtil.app = app;
        PickedNup.install(app);
        dev.peanuts.ui.AppScreens.install(app);
        dev.peanuts.build.Kits.attach(app);
        dev.peanuts.ui.SystemBars.install(app);
    }

    /** Peanuts' home: its library, builds and settings, as a task of its own. */
    public static Intent open(Context c) {
        return new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    /** A game on Peanuts' list, for Marquee's library. */
    public static final class Title {
        public final String titleId, name;
        /** Built: its pack is there, so Play starts it. */
        public final boolean ready;
        /** When Peanuts last started it (ms), 0: never. */
        public final long used;

        Title(String titleId, String name, boolean ready, long used) {
            this.titleId = titleId;
            this.name = name;
            this.ready = ready;
            this.used = used;
        }
    }

    /** Peanuts' games (its Home's list), each with whether it is built. Reads files: off the main thread. */
    public static List<Title> games(Context c) {
        List<Title> out = new ArrayList<>();
        for (Game g : Game.load(c)) {
            boolean ready = new File(new File(AppStorage.packs(c), g.titleId), "pack.tsv").isFile();
            if (!ready) {
                File build = dev.peanuts.PeanutsPrefs.buildPackDir(c, g.titleId);
                ready = build != null && new File(build, "pack.tsv").isFile();
            }
            out.add(new Title(g.titleId, g.name, ready, g.used));
        }
        return out;
    }

    /**
     * Play: the game of this title ID through Peanuts' own frontend entry (FRONTENDS.md), which starts it at once when
     * it is built (on the system driver too) and opens Peanuts' Home on it only when it needs the player (a build,
     * shaders to make, a pack that does not fit).
     */
    public static Intent play(Context c, String titleId) {
        // "marquee": started straight away when it is built (patches/0003), not through Home's driver recommendation
        return new Intent(c, FrontendLaunch.class).putExtra("title_id", titleId).putExtra("marquee", true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    // ---- Building, from Marquee's own pages (BuildPipeline, without the screens around it) ----

    /** A game this engine builds: {title ID, name}; its table and what the build kits added to it. Slow the first time: off the main thread. */
    public static List<String[]> buildable() {
        List<String[]> out = new ArrayList<>();
        for (Profile p : Profile.all()) out.add(new String[] {p.titleId, p.name, p.status});
        return out;
    }

    /** One game of the build queue as it stands. */
    public static final class Build {
        public final int id;
        public final String titleId, name;
        /** "waiting", "running", "stopped" or "ready" (BuildQueue) */
        public final String state;
        /** Why it stopped (BuildListener's codes) and the engine's sentence about it; "" otherwise */
        public final String code, message;
        /** The running build's: percent of the whole, the step (BuildHistory: 0 import, 1 code, 2 find shaders, 3 shaders, 4 finish, 5 companion; -1 unknown),
         *  its own words for it, and the time left in ms (-1: not known yet) */
        public final int percent, step;
        public final String detail;
        public final long leftMs;

        Build(int id, String titleId, String name, String state, String code, String message, int percent, int step, String detail, long leftMs) {
            this.id = id; this.titleId = titleId; this.name = name; this.state = state; this.code = code; this.message = message;
            this.percent = percent; this.step = step; this.detail = detail; this.leftMs = leftMs;
        }
    }

    /** The build queue, first to last; reads its file the first time: off the main thread then. */
    public static List<Build> builds(Context c) {
        BuildQueue q = BuildPipeline.queue(c);
        java.util.Map<String, Object> now = BuildPipeline.snapshot();
        int running = BuildPipeline.running();
        List<Build> out = new ArrayList<>();
        for (BuildQueue.Item i : q.items()) {
            boolean runs = running != 0 && i.id == running;
            Object percent = runs && now != null ? now.get("percent") : null, detail = runs && now != null ? now.get("detail") : null;
            out.add(new Build(i.id, i.titleId().toUpperCase(java.util.Locale.ROOT), i.name(), runs ? BuildQueue.RUNNING : i.state,
                    i.code == null ? "" : i.code, i.message == null ? "" : i.message,
                    percent instanceof Integer ? (Integer) percent : 0, runs ? BuildPipeline.stage() : -1, detail == null ? "" : detail.toString(),
                    runs ? BuildPipeline.leftMs() : -1));
        }
        return out;
    }

    /** What the queue waits for before it goes on ("" when nothing holds it): heat, the battery, a pause. */
    public static String waitsFor() {
        String r = BuildPipeline.waitReason();
        return r == null || r.isEmpty() ? "" : BuildQueue.waitText(r);
    }

    /** Called on the main thread as a build moves on and whenever the queue changes. */
    public static void observe(Runnable r) { BuildPipeline.observe(r); }

    /** A build that could not start says why. */
    public interface Refused { void why(String message); }

    /**
     * Builds a game (or queues it behind the one that builds): its base file (NSP, XCI, NSZ, XCZ, .nup or a dump folder) with the update and DLC beside it.
     * {@code anyway} is the player's yes to a build the engine asked about (another version, files missing). The made .nup goes beside the game, or where
     * Peanuts' settings say. On the main thread.
     */
    public static boolean build(Context c, String titleId, String name, File base, File update, List<File> dlcs, boolean anyway, Refused refused) {
        BuildRequest r = new BuildRequest(titleId.toUpperCase(java.util.Locale.ROOT), name, base, update, dlcs, null, null);
        r.plainNsp = DumpLayout.plainNsp(base);
        File home = dev.peanuts.PeanutsPrefs.homeFor(c, base);
        r.gameDir = home != null ? home : base.getParentFile();
        r.buildDestination = dev.peanuts.PeanutsPrefs.chosenBuildDir(c, r.titleId);
        int[] taken = {0};
        taken[0] = BuildPipeline.start(c, r, anyway, new BuildListener() {
            @Override public void progress(String step, int percent, String detail) {}
            @Override public void done(boolean ok, String message, String code) { if (taken[0] == 0) refused.why(message); }
        });
        return taken[0] != 0;
    }

    /** A stopped build again, with the same files (it goes on where it stopped); false when it is not there. */
    public static boolean again(Context c, int id, boolean anyway, Refused refused) {
        BuildQueue.Item i = BuildPipeline.queue(c).get(id);
        if (i == null || !i.stopped()) return false;
        int[] taken = {0};
        taken[0] = BuildPipeline.start(c, i.request, anyway || i.buildAnyway, new BuildListener() {
            @Override public void progress(String step, int percent, String detail) {}
            @Override public void done(boolean ok, String message, String code) { if (taken[0] == 0) refused.why(message); }
        });
        return taken[0] != 0;
    }

    /** Stops the build that runs now. */
    public static void cancel(Context c) { BuildPipeline.cancel(c); }

    /** Takes a waiting game out of the queue, or a stopped one's card away. */
    public static void remove(Context c, int id) { BuildPipeline.remove(c, id); }

    /** A queue that the last process left goes on. */
    public static void resume(Context c) { BuildPipeline.resume(c); }

    /** The build kits (each game's recipe, a few MB at most) are fetched from Peanuts' releases only once the player allowed it. */
    public static boolean downloadsAllowed(Context c) { return !dev.peanuts.build.Kits.remote() || dev.peanuts.build.Kits.allowed(c); }

    public static void allowDownloads(Context c) { dev.peanuts.build.Kits.allow(c, true); }

    /** The release this is (for Marquee's settings and reports). */
    public static String version() { return BuildConfig.VERSION_NAME + " (" + BuildConfig.NX_COMMIT + ")"; }
}
