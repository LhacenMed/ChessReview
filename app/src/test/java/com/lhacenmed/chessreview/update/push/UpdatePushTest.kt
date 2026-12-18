package com.lhacenmed.chessreview.update.push

import com.lhacenmed.chessreview.update.UpdateChannel
import org.junit.Assert.assertEquals
import org.junit.Test

class UpdatePushTest {

    @Test
    fun `topics are named as the release pipeline sends to them`() {
        // scripts/push-update.sh sends to chessreview-updates-<channel>: a rename here must be made there too.
        assertEquals("chessreview-updates-stable", UpdatePush.topicOf(UpdateChannel.STABLE))
        assertEquals("chessreview-updates-artifact", UpdatePush.topicOf(UpdateChannel.ARTIFACT))
    }

    @Test
    fun `a stable follower hears releases, an artifact follower hears both, and nobody hears what they turned off`() {
        assertEquals(setOf("chessreview-updates-stable"), UpdatePush.topicsFor(UpdateChannel.STABLE, isWanted = true))
        assertEquals(
            setOf("chessreview-updates-stable", "chessreview-updates-artifact"),
            UpdatePush.topicsFor(UpdateChannel.ARTIFACT, isWanted = true),
        )
        assertEquals(emptySet<String>(), UpdatePush.topicsFor(UpdateChannel.ARTIFACT, isWanted = false))
    }
}
