package io.github.pocketnative;

import android.content.Context;
import android.os.SystemClock;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * One game in Marquee's build queue: a small file in the engine's folder, so the queue outlives the app, and both processes - the
 * app's, which shows it, and the builder's, which works on it - read the same one. Its ending says how it stands: a ".job" waits, the
 * builder makes it a ".run" as it starts, and it is gone once the game is built, or an ".err" when it stopped. Only one process
 * writes a file of each kind.
 */
public final class PocketJob {
    /** How it stands. */
    public static final String WAITING = "waiting", RUNNING = "running", STOPPED = "stopped";
    /** The steps, as Marquee's pages count them (RecompBuild.step). */
    private static final int READ = 0, CODE = 1, SHADERS = 2, FINISH = 4;

    private final File dir;
    /** Its place in the queue: a later one has a higher number. */
    public final int id;
    /** The game's file, and what the player's library calls it. */
    public final File rom;
    public final String name;
    final boolean anyway;

    public String state = WAITING;
    /** The game's title ID, once the build has read it. */
    public String titleId = "";
    /** Of the whole build, its step (-1 before the first), the step's own numbers, and the time left (-1 while there is no telling). */
    public int percent, step = -1;
    public String detail = "";
    public long leftMs = -1;
    /** Why it stopped: "cancelled", "stalled", "keys", "space", "file", "update", "phone", "offline" or "failed", and the engine's words for it. */
    public String code = "", message = "";
    /** The process that builds it. */
    int pid;

    private long began, written;
    private int from;

    private PocketJob(File dir, int id, File rom, String name, boolean anyway) {
        this.dir = dir; this.id = id; this.rom = rom; this.name = name; this.anyway = anyway;
    }

    // ---- the files

    private static File dir(Context context) {
        File dir = new File(PocketEmbed.files(context), "builds");
        dir.mkdirs();
        return dir;
    }

    private static String ending(String state) { return state.equals(WAITING) ? ".job" : state.equals(RUNNING) ? ".run" : ".err"; }

    private File file() { return new File(dir, String.format(Locale.ROOT, "%06d", id) + ending(state)); }

    static List<PocketJob> all(Context context) {
        File dir = dir(context);
        String[] names = dir.list((d, name) -> name.matches("[0-9]{6}\\.(job|run|err)"));
        List<PocketJob> out = new ArrayList<>();
        if (names == null) return out;
        java.util.Arrays.sort(names);
        for (String name : names) {
            PocketJob job = read(dir, name);
            if (job != null) out.add(job);
        }
        return out;
    }

    private static PocketJob read(File dir, String file) {
        try {
            JSONObject json = new JSONObject(PocketEmbed.text(new File(dir, file)));
            PocketJob job = new PocketJob(dir, Integer.parseInt(file.substring(0, 6)), new File(json.getString("rom")), json.getString("name"), json.optBoolean("anyway"));
            job.state = file.endsWith(".job") ? WAITING : file.endsWith(".run") ? RUNNING : STOPPED;
            job.titleId = json.optString("titleId");
            job.percent = json.optInt("percent");
            job.step = json.optInt("step", -1);
            job.detail = json.optString("detail");
            job.leftMs = json.optLong("leftMs", -1);
            job.code = json.optString("code");
            job.message = json.optString("message");
            job.pid = json.optInt("pid");
            return job;
        } catch (JSONException | NumberFormatException broken) {
            return null;   // gone since it was listed, or not one of ours
        }
    }

    private void write() {
        try {
            JSONObject json = new JSONObject().put("rom", rom.getPath()).put("name", name).put("anyway", anyway).put("titleId", titleId)
                    .put("percent", percent).put("step", step).put("detail", detail).put("leftMs", leftMs)
                    .put("code", code).put("message", message).put("pid", pid);
            PocketEmbed.write(file(), json.toString());
            written = SystemClock.elapsedRealtime();
        } catch (JSONException | IOException error) {
            android.util.Log.w("PocketNative", "queue: " + error);
        }
    }

    static PocketJob add(Context context, File rom, String name, boolean anyway, String titleId) {
        File dir = dir(context);
        int last = 0;
        String[] names = dir.list();
        for (String each : names == null ? new String[0] : names) {
            if (each.matches("[0-9]{6}\\..*")) last = Math.max(last, Integer.parseInt(each.substring(0, 6)));
        }
        PocketJob job = new PocketJob(dir, last + 1, rom, name, anyway);
        job.titleId = titleId;
        job.write();
        return job;
    }

    void remove() { file().delete(); }

    /** From one ending to another; false when the file was gone, taken out of the queue. */
    private boolean become(String next) {
        File old = file();
        state = next;
        return old.renameTo(file());
    }

    void again() {
        code = message = "";
        percent = 0;
        step = -1;
        detail = "";
        leftMs = -1;
        // written first: the builder may take it as soon as it is a ".job"
        write();
        become(WAITING);
    }

    void stop(String code, String message) {
        this.code = code;
        this.message = message;
        write();
        become(STOPPED);
    }

    // ---- the builder's side

    /** The first that waits, which is this process's from now on; null when none does. */
    static PocketJob next(Context context) {
        for (PocketJob job : all(context)) {
            if (!job.state.equals(WAITING) || !job.become(RUNNING)) continue;
            job.pid = android.os.Process.myPid();
            job.write();
            return job;
        }
        return null;
    }

    /** How many wait behind it. */
    static int waiting(Context context) {
        int count = 0;
        for (PocketJob job : all(context)) if (job.state.equals(WAITING)) count++;
        return count;
    }

    /** What the kit says as it goes: a step's name with 0 of 0, or how many files are compiled. */
    synchronized void progress(int done, int of, String note) {
        long now = SystemClock.elapsedRealtime();
        int before = step;
        if (of > 0) {
            if (step == FINISH) {
                // a game that hands one out through Download Play: that one is compiled after the game's own end
                detail = done + " / " + of;
                if (now - written > 900) write();
                return;
            }
            if (step != CODE || began == 0) {
                began = now;
                from = done;
            }
            step = CODE;
            percent = Math.max(percent, 6 + (int) (84L * done / of));
            detail = done + " / " + of;
            long took = now - began;
            int made = done - from;
            // the longest files are started first and done last: a rough word, once there is enough to go by, and never less than a minute
            leftMs = took > 30_000 && made * 20 >= of ? took * (of - done) / made + 60_000 : -1;
        } else {
            String said = note == null ? "" : note;
            if (said.matches("[0-9A-F]{16}( .*)?")) titleId = said.substring(0, 16);
            if (said.startsWith("decompressing") || said.startsWith("decrypting") || step < 0) {
                step = READ;
                percent = Math.max(percent, 1);
            }
            if (said.startsWith("recompiling") && step < CODE) {
                step = CODE;
                percent = Math.max(percent, 3);
            } else if (said.startsWith("finding the game's shaders") && step < SHADERS) {
                step = SHADERS;
                percent = Math.max(percent, 91);
            } else if (said.startsWith("putting") || said.startsWith("copying the game")) {
                step = FINISH;
                percent = Math.max(percent, 96);
            }
            if (step != CODE) {
                detail = "";
                leftMs = -1;
            }
        }
        if (step != before || now - written > 900) write();
    }

    /** The build's end: gone from the queue, or stopped with the engine's reason, sorted by what helps. */
    synchronized void end(String error) {
        if (error == null) {
            remove();
            return;
        }
        String said = error.toLowerCase(Locale.ROOT);
        String why = said.contains("aes_keys") || said.contains("still encrypted") ? "keys"
                : said.contains("free storage") || said.contains("no space left") || said.contains("os error 28") ? "space"
                : said.contains("is an update") || said.contains("is dlc") ? "update"
                : said.contains("is not a .3ds") || said.contains("is not an ncch") || said.contains("cut short") || said.contains("header says") || said.contains("z3ds data") ? "file"
                : said.contains("no such file") ? "gone"
                : said.contains("arm processor") || said.contains("of memory, building") || said.contains("too slow to build") ? "phone"
                : said.contains("could not download") ? "offline"
                : "failed";
        stop(why, error);
    }
}
