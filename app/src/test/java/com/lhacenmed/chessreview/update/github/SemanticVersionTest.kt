package com.lhacenmed.chessreview.update.github

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SemanticVersionTest {

    private fun v(text: String) = requireNotNull(SemanticVersion.parse(text))

    @Test
    fun `a release outranks its own pre-releases, which rank by stage then build`() {
        assertTrue(v("v1.3.0") > v("v1.3.0-rc.2"))
        assertTrue(v("v1.3.0-rc.1") > v("v1.3.0-beta.9"))
        assertTrue(v("v1.3.0-beta.10") > v("v1.3.0-beta.9"))
        assertTrue(v("v1.3.0-alpha.1") > v("v1.2.0"))
    }

    @Test
    fun `a debug build's name reads as its release, and text without a version as none`() {
        assertEquals(v("1.2.0"), SemanticVersion.parse("1.2.0-debug".removeSuffix("-debug")))
        assertNull(SemanticVersion.parse("latest"))
    }
}
