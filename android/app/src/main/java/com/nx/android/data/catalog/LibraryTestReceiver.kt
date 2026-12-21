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
 * phone, `--es do refresh` reads the folders again. The manifest guards it with DUMP, which only the shell and the
 * system hold, so no app can send it.
 */
class LibraryTestReceiver : BroadcastReceiver() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Entry {
        fun roms(): RomLibrary
    }

    override fun onReceive(context: Context, intent: Intent) {
        val roms = EntryPointAccessors.fromApplication(context.applicationContext, Entry::class.java).roms()
        when (intent.getStringExtra("do")) {
            "scan" -> roms.scanPhone()
            "refresh" -> roms.refresh(force = true)
        }
    }
}
