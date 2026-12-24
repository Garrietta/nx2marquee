package io.github.pocketnative;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

import java.io.File;

/**
 * Starts a built game from Marquee, from a shortcut on the home screen, and again after Reset in its menu: a page with nothing of its
 * own on it, unless another game still runs - ending that one loses what was not saved, so it asks. The game it brings back is
 * the one that runs already.
 */
public final class Start extends Activity {
    /** The game has ended and is wanted again: wait for its process to be gone. */
    static final String AGAIN = "again";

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
        String path = intent.getStringExtra("game");
        File game = path == null ? null : new File(path);
        File root = PocketEmbed.root(this);
        if (game == null || !game.isDirectory() || !(Launcher.DOWNLOAD_PLAY.equals(game.getName()) || Folders.rom(root, game.getName()).isFile())) {
            Toast.makeText(this, R.string.pocket_gone, Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        if (intent.getBooleanExtra(AGAIN, false)) {
            afterIt(game);
            return;
        }
        int pid = PocketEmbed.process(this, PocketEmbed.GAME);
        String running = pid == 0 ? "" : PocketEmbed.text(new File(PocketEmbed.files(this), "playing"));
        if (pid == 0) {
            play(game, true);
        } else if (game.getAbsolutePath().equals(running)) {
            play(game, false);
        } else {
            new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle(getString(R.string.pocket_other_runs, name(running)))
                    .setMessage(R.string.pocket_other_runs_note)
                    .setPositiveButton(R.string.pocket_end_it, (dialog, which) -> {
                        android.os.Process.killProcess(pid);
                        afterIt(game);
                    })
                    .setNegativeButton(android.R.string.cancel, (dialog, which) -> finish())
                    .setOnCancelListener(dialog -> finish())
                    .show();
        }
    }

    private String name(String running) {
        String name = running.isEmpty() ? "" : PocketEmbed.text(new File(running, "name.txt"));
        return name.isEmpty() ? getString(R.string.pocket_another_game) : name;
    }

    /** Fresh, once the process that ends is gone: a game started sooner would go into it. */
    private void afterIt(File game) {
        new Thread(() -> {
            for (int tries = 0; tries < 60 && PocketEmbed.process(this, PocketEmbed.GAME) != 0; tries++) android.os.SystemClock.sleep(50);
            runOnUiThread(() -> {
                if (!isFinishing()) play(game, true);
            });
        }, "start").start();
    }

    private void play(File game, boolean fresh) {
        startActivity(new Intent(this, Game.class)
                .putExtra("game", game.getAbsolutePath())
                .putExtra("root", PocketEmbed.root(this).getAbsolutePath())
                .putExtra("orientation", getSharedPreferences("pocket_launcher", MODE_PRIVATE).getString("orientation", "auto"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | (fresh ? Intent.FLAG_ACTIVITY_CLEAR_TASK : 0)));
        finish();
        overridePendingTransition(0, 0);
    }
}
