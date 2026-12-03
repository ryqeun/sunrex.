package com.runes.sunrex.alarm

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** S3: Vivo's switches are read from its permission provider; anything missing reads as "unknown", never a crash. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OemPermissionsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    /** Fake Vivo permission manager: lock screen denied (1), background start allowed (0). */
    class FakeVivo : ContentProvider() {
        override fun onCreate() = true
        override fun query(uri: Uri, p: Array<out String>?, sel: String?, args: Array<out String>?, sort: String?): Cursor =
            MatrixCursor(arrayOf("pkgname", "currentstate")).apply {
                addRow(arrayOf<Any?>(args?.first(), if (uri.lastPathSegment == "control_locked_screen_action") 1 else 0))
            }
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
        override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0
    }

    @Test
    fun vivoSwitchesAreRead() {
        Robolectric.setupContentProvider(FakeVivo::class.java, OemPermissions.VIVO_AUTHORITY)
        val r = OemPermissions.check(context, "vivo")
        assertEquals(OemPermissions.State.DENIED, r.lockScreen)
        assertEquals(OemPermissions.State.ALLOWED, r.backgroundPopups)
        assertTrue(r.denied)
    }

    @Test
    fun missingProviderOrHiddenOpsAreUnknown() {
        assertEquals(OemPermissions.State.UNKNOWN, OemPermissions.check(context, "vivo").lockScreen)
        val miui = OemPermissions.check(context, "xiaomi") // no MIUI ops on a stock framework: must not throw
        assertFalse(miui.lockScreen == OemPermissions.State.ALLOWED && miui.tried.isEmpty())
        assertFalse(OemPermissions.check(context, "google").denied)
    }
}
