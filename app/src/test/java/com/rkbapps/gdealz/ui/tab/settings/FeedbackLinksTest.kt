package com.rkbapps.gdealz.ui.tab.settings

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Test

class FeedbackLinksTest {

    @Test
    fun `the bug form is filled in with the version and the phone`() {
        val url = FeedbackLinks.bug("2.0.1", "A & B, Android 16").toHttpUrl()
        assertEquals("bug.yml", url.queryParameter("template"))
        assertEquals("2.0.1", url.queryParameter("version"))
        assertEquals("A & B, Android 16", url.queryParameter("device"))
    }
}
