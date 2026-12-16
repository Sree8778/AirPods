package dev.podbridge.wear

import org.junit.Assert.assertEquals
import org.junit.Test

class ShortNameTest {
    private fun short(n: String) = PodsState(name = n).shortName

    @Test fun dropsOwnerWithCurlyApostrophe() = assertEquals("AirPods Pro", short("Alex’s AirPods Pro"))
    @Test fun dropsOwnerWithStraightApostrophe() = assertEquals("AirPods Max", short("Jo Ann's AirPods Max"))
    @Test fun keepsNameWithoutOwner() = assertEquals("AirPods Pro 3", short("AirPods Pro 3"))
    @Test fun keepsNameThatIsOnlyAnOwner() = assertEquals("Alex’s", short("Alex’s"))
}
