package dev.nxnative.android;

import android.app.Application;
import android.content.Context;
import android.content.Intent;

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

    /** The release this is (for Marquee's settings and reports). */
    public static String version() { return BuildConfig.VERSION_NAME + " (" + BuildConfig.NX_COMMIT + ")"; }
}
