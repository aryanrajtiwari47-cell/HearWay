package com.quantamspark.hearway

import com.quantamspark.hearway.ui.HearWayMapLayerMode
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SatelliteLayerStyleTest {

    @Test
    fun testAllMapLayerModesConfiguredCorrectly() {
        val modes = HearWayMapLayerMode.values()
        assertEquals("Expected 4 distinct map layer modes", 4, modes.size)

        for (mode in modes) {
            assertNotNull(mode.displayName)
            assertNotNull(mode.badgeLabel)
            assertTrue("Style string must not be blank", mode.styleJsonOrUrl.isNotBlank())
            assertTrue("Default zoom must be in realistic driving range [10, 20]", mode.defaultZoom in 10.0..20.0)
            assertTrue("Default pitch must be in driving tilt range [0, 80]", mode.defaultPitch in 0.0..80.0)
        }
    }

    @Test
    fun testSatelliteHybridStyleJsonStructure() {
        val satelliteMode = HearWayMapLayerMode.SATELLITE_HYBRID
        val jsonStr = satelliteMode.styleJsonOrUrl.trim()
        assertTrue("Satellite style must start with JSON open brace", jsonStr.startsWith("{"))

        val json = JSONObject(jsonStr)
        assertEquals("MapLibre style spec version must be 8", 8, json.getInt("version"))

        val sources = json.getJSONObject("sources")
        assertTrue("Must contain esri-world-imagery source", sources.has("esri-world-imagery"))
        assertTrue("Must contain esri-boundaries-labels source", sources.has("esri-boundaries-labels"))

        val imagerySource = sources.getJSONObject("esri-world-imagery")
        assertEquals("raster", imagerySource.getString("type"))
        assertEquals(256, imagerySource.getInt("tileSize"))
        val imageryTiles = imagerySource.getJSONArray("tiles")
        assertTrue("Imagery tiles must contain at least 1 URL template", imageryTiles.length() > 0)
        assertTrue(
            "Imagery URL must contain MapLibre z/y/x or z/x/y placeholders",
            imageryTiles.getString(0).contains("{z}") && imageryTiles.getString(0).contains("{y}") && imageryTiles.getString(0).contains("{x}")
        )

        val labelsSource = sources.getJSONObject("esri-boundaries-labels")
        assertEquals("raster", labelsSource.getString("type"))
        assertEquals(256, labelsSource.getInt("tileSize"))

        val layers = json.getJSONArray("layers")
        assertTrue("Must have at least 2 layers (base imagery + labels)", layers.length() >= 2)

        val layer0 = layers.getJSONObject(0)
        assertEquals("raster", layer0.getString("type"))
        assertEquals("esri-satellite-layer", layer0.getString("id"))
        assertEquals("esri-world-imagery", layer0.getString("source"))

        val layer1 = layers.getJSONObject(1)
        assertEquals("raster", layer1.getString("type"))
        assertEquals("esri-labels-layer", layer1.getString("id"))
        assertEquals("esri-boundaries-labels", layer1.getString("source"))
    }

    @Test
    fun testVectorStylesAreValidHttpsUrls() {
        val vectorModes = listOf(
            HearWayMapLayerMode.STANDARD_VECTOR,
            HearWayMapLayerMode.STATUE_3D_LANDMARK,
            HearWayMapLayerMode.DARK_NIGHT
        )

        for (mode in vectorModes) {
            assertTrue(
                "Mode ${mode.name} must use valid HTTPS URL",
                mode.styleJsonOrUrl.startsWith("https://")
            )
        }
    }
}
