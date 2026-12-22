package dev.peanuts.ui;

import android.content.Context;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import dev.peanuts.PeanutsPrefs;

/**
 * nx2marquee's: the console setup of the Peanuts pages (LibrarySettings' keys and firmware) without their screens, for Marquee's own. Not part of the release.
 * Every call reads files: off the main thread.
 */
public final class EmbedConsole {
    private EmbedConsole() {}

    public static boolean hasKeys(Context c) { return PeanutsPrefs.hasKeys(c); }
    public static boolean hasFirmware(Context c) { return PeanutsPrefs.hasFonts(c); }

    /** Whether this game stops at its start without the console's firmware fonts */
    public static boolean needsFirmware(String titleId) { return FontGate.needs(titleId); }

    /**
     * The picked keys file into the engine: checked beside the keys it has, and in their place only when the importer reads it (as LibrarySettings.copyKeys).
     * Null when it is in, else why not. Nothing of the file's text is ever in the answer.
     */
    public static synchronized String keys(Context c, File picked) {
        if (picked == null || !picked.isFile()) return "That file is not there any more.";
        if (picked.length() == 0 || picked.length() > 1 << 20) return "That file is not a prod.keys.";
        File out = PeanutsPrefs.keysFile(c);
        File dir = out.getParentFile();
        if (dir != null) dir.mkdirs();
        File tmp = new File(out.getPath() + "." + System.nanoTime() + ".tmp");
        try {
            Files.copy(picked.toPath(), tmp.toPath(), StandardCopyOption.REPLACE_EXISTING);
            ImporterPort imp = ImporterPort.get();
            if (imp.available() && imp.keys(tmp.getPath()) != 0) {
                ImporterPort.Holder.KEYS_OK = false;   // the importer holds the wrong file's keys now: the app's own again, when it has them
                ImporterPort.ensureKeys(c);
                return "That file is not a prod.keys the engine can read.";
            }
            Files.move(tmp.toPath(), out.toPath(), StandardCopyOption.REPLACE_EXISTING);
            ImporterPort.Holder.KEYS_OK = imp.available();
            return null;
        } catch (IOException | SecurityException e) {
            return "The keys could not be copied.";
        } finally {
            tmp.delete();
        }
    }

    /** The console's firmware (its folder of .nca files, or a .zip of it) into the engine: null when its fonts are in, else why not */
    public static synchronized String firmware(Context c, File source) {
        ImporterPort imp = ImporterPort.get();
        if (!imp.available()) return "The importer is not in this build.";
        if (!ImporterPort.ensureKeys(c)) return "Add your prod.keys first.";
        File out = PeanutsPrefs.fontsDir(c);
        out.mkdirs();
        if (imp.firmwareFonts(source.getPath(), out.getPath()) != 0) return imp.lastError();
        PeanutsPrefs.firmwareDir(c, source.getPath());
        PeanutsPrefs.firmwareRead(c, LibrarySettings.FIRMWARE_READ);
        return null;
    }

    /** What a game file holds, by the importer: {the base game's title ID, its name}, or null when it is not a base game it can read */
    public static synchronized String[] baseOf(Context c, File file) {
        ImporterPort imp = ImporterPort.get();
        if (!imp.available() || !ImporterPort.ensureKeys(c)) return null;
        String json = imp.probe(file.getPath());
        if (json == null) return null;
        try {
            JSONArray a = new JSONArray(json);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                if (o.optInt("kind", -1) == 0) return new String[] {o.getString("title_id").toUpperCase(java.util.Locale.ROOT), o.optString("name")};
            }
        } catch (JSONException e) {
            // not an answer this app reads: as no game
        }
        return null;
    }
}
