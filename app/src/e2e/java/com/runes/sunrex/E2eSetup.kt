package com.runes.sunrex

import android.content.ContentProvider
import android.content.ContentValues
import android.net.Uri
import leakcanary.LeakCanary

/** Runs at app start in the e2e build: no automatic heap dumps (they'd pause ringing mid-test). */
class E2eSetup : ContentProvider() {
    override fun onCreate(): Boolean {
        LeakCanary.config = LeakCanary.config.copy(dumpHeap = false)
        return true
    }
    override fun query(u: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?) = null
    override fun getType(u: Uri) = null
    override fun insert(u: Uri, v: ContentValues?) = null
    override fun delete(u: Uri, s: String?, a: Array<String>?) = 0
    override fun update(u: Uri, v: ContentValues?, s: String?, a: Array<String>?) = 0
}
