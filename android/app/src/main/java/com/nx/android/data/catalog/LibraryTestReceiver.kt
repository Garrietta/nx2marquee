package com.nx.android.data.catalog

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/**
 * The ROM library's test entry for the shell (the Android app workflow's smoke job): `--es do scan` scans the
 * phone, `--es do refresh` reads the folders again, `--es do onboarded` marks the first-run setup as done (so a
 * screenshot shows the pages, not the setup). The manifest guards it with DUMP, which only the shell and the
 * system hold, so no app can send it.
 */
class LibraryTestReceiver : BroadcastReceiver() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Entry {
        fun roms(): RomLibrary
        fun prefs(): com.nx.android.data.PrefsStore
    }

    override fun onReceive(context: Context, intent: Intent) {
        val entry = EntryPointAccessors.fromApplication(context.applicationContext, Entry::class.java)
        when (intent.getStringExtra("do")) {
            "scan" -> entry.roms().scanPhone()
            "refresh" -> entry.roms().refresh(force = true)
            "onboarded" -> {
                // written at once (commit, not apply): the shell stops the app right after
                val ok = context.getSharedPreferences(com.nx.android.data.PrefsStore.NAME, Context.MODE_PRIVATE).edit()
                    .putBoolean(com.nx.android.data.PrefsStore.OB_COMPLETED, true)
                    .putBoolean(com.nx.android.data.PrefsStore.OSS_NOTICE_SHOWN, true).commit()
                entry.prefs().put(com.nx.android.data.PrefsStore.OB_COMPLETED, true)
                resultCode = if (ok) 1 else 0
                resultData = "onboarded=$ok"
            }
        }
    }
}
