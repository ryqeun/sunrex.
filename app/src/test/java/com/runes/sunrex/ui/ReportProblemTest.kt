package com.runes.sunrex.ui

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** I1: the report goes through the system share sheet as plain text holding the log. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReportProblemTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun shareSheetWithTheLog() {
        val chooser = ReportProblem.intent(context, "Score, 30 days: 3/3 on time")
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        @Suppress("DEPRECATION")
        val send = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        assertEquals(Intent.ACTION_SEND, send.action)
        assertEquals("text/plain", send.type)
        assertTrue(send.getStringExtra(Intent.EXTRA_TEXT)!!.endsWith("Score, 30 days: 3/3 on time"))
        assertTrue(send.getStringExtra(Intent.EXTRA_SUBJECT)!!.startsWith("Sunrex problem report"))
    }
}
