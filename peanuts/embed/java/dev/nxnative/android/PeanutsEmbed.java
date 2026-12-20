package dev.nxnative.android;

import android.app.Application;
import android.content.Context;
import android.content.Intent;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * nx2marquee's hold on the Peanuts Native engine it carries (peanuts/README.md): not part of the release.
 *
 * Marquee's application is the app's one Application, so the release's (NxApp) never runs: {@link #install} does
 * what its onCreate does, in every process (Peanuts' own ":game", ":pack" and the rest included). {@link #open}
 * is the way into Peanuts' own pages.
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

    /** The release this is (for Marquee's settings and reports). */
    public static String version() { return BuildConfig.VERSION_NAME + " (" + BuildConfig.NX_COMMIT + ")"; }
}
