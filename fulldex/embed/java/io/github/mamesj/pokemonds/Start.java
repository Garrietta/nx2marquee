package io.github.mamesj.pokemonds;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;

/**
 * Starts a game from Marquee or a shortcut on the home screen: a page with nothing of its own on it, unless another game still runs -
 * ending that one loses what was not saved, so it asks. The game that runs already is brought back as it is.
 */
public final class Start extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state == null) start(getIntent()); else finish();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        start(intent);
    }

    private void start(Intent intent) {
        String path = intent.getStringExtra("rom"), game = intent.getStringExtra("game");
        File rom = path == null ? null : new File(path);
        if (rom == null || game == null || !rom.isFile()) {
            word(R.string.fulldex_gone);
            return;
        }
        int pid = FulldexEmbed.process(this);
        String running = FulldexEmbed.playing(this);
        if (pid == 0) {
            begin(rom, game);
        } else if (running.equals(rom.getAbsolutePath())) {
            startActivity(new Intent(this, GameActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            leave();
        } else {
            new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle(getString(R.string.fulldex_other_runs, FulldexEmbed.stem(new File(running).getName())))
                    .setMessage(R.string.fulldex_other_runs_note)
                    .setPositiveButton(R.string.fulldex_end_it, (dialog, which) -> {
                        android.os.Process.killProcess(pid);
                        begin(rom, game);
                    })
                    .setNegativeButton(android.R.string.cancel, (dialog, which) -> finish())
                    .setOnCancelListener(dialog -> finish())
                    .show();
        }
    }

    /** Once the process that ends is gone: a game started sooner would go into it. */
    private void begin(File rom, String game) {
        new Thread(() -> {
            for (int tries = 0; tries < 60 && FulldexEmbed.process(this) != 0; tries++) SystemClock.sleep(50);
            IOException wrong = null;
            try {
                FulldexEmbed.prepare(this, rom, game);
            } catch (IOException error) {
                wrong = error;
                Log.e("Fulldex", "not started", error);
            }
            boolean ready = wrong == null;
            runOnUiThread(() -> {
                if (isFinishing()) return;
                if (!ready) {
                    word(R.string.fulldex_cannot);
                    return;
                }
                startActivity(new Intent(this, GameActivity.class).setAction(Intent.ACTION_VIEW).setData(Uri.fromFile(rom))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
                leave();
            });
        }, "start").start();
    }

    private void word(int word) {
        Toast.makeText(this, word, Toast.LENGTH_LONG).show();
        finish();
    }

    private void leave() {
        finish();
        overridePendingTransition(0, 0);
    }
}
