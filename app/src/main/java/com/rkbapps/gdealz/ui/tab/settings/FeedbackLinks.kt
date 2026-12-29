package com.rkbapps.gdealz.ui.tab.settings

import android.os.Build
import okhttp3.HttpUrl.Companion.toHttpUrl

/**
 * The project's forms on GitHub. The app sends nothing itself: the form opens in the browser, where
 * the user sees what is filled in and decides whether to submit it.
 */
internal object FeedbackLinks {
    private const val NEW_ISSUE = "https://github.com/cagekame/Game-Account-Manager/issues/new"

    const val FEATURE = "$NEW_ISSUE?template=feature.yml"

    fun bug(
        appVersion: String,
        phone: String = "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}",
    ): String = NEW_ISSUE.toHttpUrl().newBuilder()
        .addQueryParameter("template", "bug.yml")
        .addQueryParameter("version", appVersion)
        .addQueryParameter("device", phone)
        .build().toString()
}
