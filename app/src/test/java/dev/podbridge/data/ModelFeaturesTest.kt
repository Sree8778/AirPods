package dev.podbridge.data

import dev.podbridge.protocol.ListeningMode.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelFeaturesTest {
    private fun of(modelNumber: String) = ModelFeatures.of(ModelNames.fromModelNumber(modelNumber))

    @Test fun unknownModelShowsEverything() = assertEquals(ModelFeatures.EVERYTHING, ModelFeatures.of(null))

    @Test fun proModelsHaveFullControls() {
        listOf("A3063", "A3048", "A2698").forEach { assertEquals(it, ModelFeatures.EVERYTHING, of(it)) }
        assertEquals(ModelFeatures.EVERYTHING, ModelFeatures.of("AirPods Pro 2 (USB-C)"))   // BLE name
    }

    @Test fun firstProHasNoAdaptiveOrConversationAwareness() {
        val f = of("A2083")
        assertEquals(listOf(OFF, TRANSPARENCY, NOISE_CANCELLATION), f.modes)
        assertFalse(f.conversationAwareness); assertFalse(f.headGestures); assertTrue(f.pressAndHold)
    }

    @Test fun airPods4WithoutAncHasNoNoiseControl() {
        val f = of("A3053")
        assertFalse(f.noiseControl); assertFalse(f.conversationAwareness); assertFalse(f.pressAndHold)
        assertTrue(f.headGestures)
    }

    @Test fun airPods4AncHasNoiseControl() {
        val f = of("A3056")
        assertEquals(listOf(OFF, TRANSPARENCY, ADAPTIVE, NOISE_CANCELLATION), f.modes)
        assertTrue(f.conversationAwareness); assertFalse(f.earTips)
        assertTrue(ModelFeatures.of("AirPods 4 (ANC)").noiseControl)
    }

    @Test fun olderAirPodsAreBasic() {
        listOf("A2032", "A2564", "A1523").forEach {
            val f = of(it)
            assertFalse(it, f.noiseControl); assertFalse(it, f.headGestures); assertFalse(it, f.personalisedVolume)
        }
        assertFalse(ModelFeatures.of("AirPods (3rd gen)").noiseControl)
    }

    @Test fun maxHasOneBatteryAndNoAdaptive() {
        val f = of("A2096")
        assertTrue(f.singleBattery); assertFalse(ADAPTIVE in f.modes); assertFalse(f.pressAndHold)
    }

    @Test fun tileCycleSkipsMissingModes() {
        assertEquals(TRANSPARENCY, PodRepository.nextMode(NOISE_CANCELLATION, listOf(OFF, TRANSPARENCY, NOISE_CANCELLATION)))
        assertEquals(NOISE_CANCELLATION, PodRepository.nextMode(TRANSPARENCY, listOf(OFF, TRANSPARENCY, NOISE_CANCELLATION)))
        assertEquals(null, PodRepository.nextMode(null, emptyList()))
    }
}
