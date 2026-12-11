package com.runes.sunrex.ui

import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A6: the privacy policy button opens the hosted page in a browser, and only an https link. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PrivacyPolicyTest {
    @Test
    fun opensAnHttpsLinkInTheBrowser() {
        val i = PrivacyPolicy.intent("https://example.org/privacy")!!
        assertEquals(Intent.ACTION_VIEW, i.action)
        assertEquals("https://example.org/privacy", i.dataString)
        assertTrue(i.hasCategory(Intent.CATEGORY_BROWSABLE))
    }

    @Test
    fun nothingToOpenWithoutAUrl() {
        assertNull(PrivacyPolicy.intent(""))
        assertNull(PrivacyPolicy.intent("http://example.org/privacy"))
        assertNull(PrivacyPolicy.intent("javascript:alert(1)"))
    }
}
