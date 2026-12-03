package com.runes.sunrex.ui

import android.content.Context
import android.content.Intent
import com.runes.sunrex.R

/**
 * I1: "Report a problem" hands the event log (which already starts with the score, phone and Android version) to
 * the share sheet: email, chat, whatever the user picks. Sunrex itself sends nothing (no INTERNET permission).
 */
object ReportProblem {
    /** Studio support address, prefilled when set. Empty until chat confirms the public address. */
    const val SUPPORT_EMAIL = ""

    fun intent(c: Context, log: String): Intent {
        val version = runCatching { c.packageManager.getPackageInfo(c.packageName, 0).versionName }.getOrNull() ?: "?"
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, c.getString(R.string.report_subject, version))
            .putExtra(Intent.EXTRA_TEXT, c.getString(R.string.report_intro) + "\n\n" + log)
        if (SUPPORT_EMAIL.isNotEmpty()) send.putExtra(Intent.EXTRA_EMAIL, arrayOf(SUPPORT_EMAIL))
        return Intent.createChooser(send, c.getString(R.string.report_problem))
    }
}
