package dev.podbridge.ui

import dev.podbridge.data.ModelNames
import dev.podbridge.protocol.AirPodsModel
import dev.podbridge.ui.components.Pods3DScene
import org.junit.Assert.assertEquals
import org.junit.Test

class PodModelStyleTest {
    @Test fun everyModelHasItsOwn3dDesign() {
        val expected = mapOf(
            AirPodsModel.AIRPODS_1 to Pods3DScene.STYLE_CLASSIC,
            AirPodsModel.AIRPODS_2 to Pods3DScene.STYLE_CLASSIC,
            AirPodsModel.AIRPODS_3 to Pods3DScene.STYLE_OPEN,
            AirPodsModel.AIRPODS_4 to Pods3DScene.STYLE_OPEN_4,
            AirPodsModel.AIRPODS_4_ANC to Pods3DScene.STYLE_OPEN_4,
            AirPodsModel.AIRPODS_PRO to Pods3DScene.STYLE_PRO,
            AirPodsModel.AIRPODS_PRO_2 to Pods3DScene.STYLE_PRO,
            AirPodsModel.AIRPODS_PRO_2_USBC to Pods3DScene.STYLE_PRO,
            AirPodsModel.AIRPODS_PRO_3 to Pods3DScene.STYLE_PRO_3,
            AirPodsModel.AIRPODS_MAX to Pods3DScene.STYLE_MAX,
            AirPodsModel.AIRPODS_MAX_USBC to Pods3DScene.STYLE_MAX,
        )
        AirPodsModel.entries.forEach { m -> assertEquals(m.displayName, expected[m], Pods3DScene.styleFor(m.displayName)) }
    }

    @Test fun genericNameIsTheClassicShape() = assertEquals(Pods3DScene.STYLE_CLASSIC, Pods3DScene.styleFor("AirPods"))

    @Test fun nonProModelNumbersMapToTheirBroadcastModel() {
        assertEquals(AirPodsModel.AIRPODS_2, ModelNames.bleModelFor("A2032"))
        assertEquals(AirPodsModel.AIRPODS_3, ModelNames.bleModelFor("A2564"))
        assertEquals(AirPodsModel.AIRPODS_4, ModelNames.bleModelFor("A3053"))
        assertEquals(AirPodsModel.AIRPODS_4_ANC, ModelNames.bleModelFor("A3056"))
        assertEquals(AirPodsModel.AIRPODS_MAX_USBC, ModelNames.bleModelFor("A3184"))
    }

    @Test fun everyModelNumberAgreesWithItsBroadcastModel() {
        listOf("A1523", "A2031", "A2565", "A3050", "A3057", "A2096", "A2084", "A2699", "A3063").forEach { n ->
            val name = ModelNames.fromModelNumber(n)!!
            assertEquals(n, Pods3DScene.styleFor(name), Pods3DScene.styleFor(ModelNames.bleModelFor(n)!!.displayName))
        }
    }
}
