package com.runes.sunrex

import leakcanary.LeakCanary

/** Debug e2e build: one heap dump + leak analysis on request. */
object E2eLeaks {
    fun dumpHeap() {
        LeakCanary.config = LeakCanary.config.copy(dumpHeap = true)
        LeakCanary.dumpHeap()
    }
}
