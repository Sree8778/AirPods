package dev.podbridge.protocol

import org.junit.Assert.assertEquals
import org.junit.Test

class LinkHealthTest {
    private val full = listOf(LinkHealth.A2DP_SINK, LinkHealth.HANDSFREE, "74ec2172-0bad-4d01-8f77-997b2be0722a")

    @Test fun audioConnectedIsHealthy() =
        assertEquals(LinkIssue.NONE, LinkHealth.evaluate(full, audioConnected = true, linkUpForMs = 60_000, podsInEar = 2))

    @Test fun withinGracePeriodIsHealthy() =
        assertEquals(LinkIssue.NONE, LinkHealth.evaluate(full, audioConnected = false, linkUpForMs = 3_000, podsInEar = 2))

    @Test fun noAudioAfterGraceIsFlagged() =
        assertEquals(LinkIssue.AUDIO_NOT_CONNECTED, LinkHealth.evaluate(full, false, 10_000, 1))

    @Test fun unknownEarStateStillFlagged() =
        assertEquals(LinkIssue.AUDIO_NOT_CONNECTED, LinkHealth.evaluate(null, false, 10_000, null))

    @Test fun podsInCaseNotFlagged() =
        assertEquals(LinkIssue.NONE, LinkHealth.evaluate(full, false, 60_000, 0))

    @Test fun missingAudioServicesFlaggedImmediately() =
        assertEquals(
            LinkIssue.NO_AUDIO_SERVICES,
            LinkHealth.evaluate(listOf("74EC2172-0BAD-4D01-8F77-997B2BE0722A"), false, 0, 0),
        )

    @Test fun uuidCaseIgnored() =
        assertEquals(LinkIssue.NONE, LinkHealth.evaluate(listOf(LinkHealth.A2DP_SINK.uppercase()), false, 1_000, 2))
}
