package dev.hyperears.presentation

import dev.hyperears.integration.EarbudAdapterRegistry
import dev.hyperears.integration.HeadsetShape
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.imageio.ImageIO

class NativeArtworkCoverageTest {
    @Test
    fun everyBundledModelResourceExistsAndSurvivesResourceShrinking() {
        val resources = File("src/main/res/drawable-nodpi")
        val defaults = HeadsetShape.entries.map { it.artwork }
        val declarations = EarbudAdapterRegistry.adapters.map { it.artwork } + defaults
        declarations.flatMap { listOfNotNull(it.headset, it.chargingCase) }.distinct().forEach {
            val file = resources.listFiles().orEmpty().single { file -> file.nameWithoutExtension == it.value }
            if (file.extension == "webp") {
                val bytes = file.readBytes()
                assertEquals("RIFF", String(bytes, 0, 4, Charsets.US_ASCII))
                assertEquals("WEBPVP8X", String(bytes, 8, 8, Charsets.US_ASCII))
                assertTrue("Expected transparent artwork $file", bytes[20].toInt() and 16 != 0)
                fun dimension(offset: Int) = 1 + (0..2).sumOf { i ->
                    (bytes[offset + i].toInt() and 255) shl (8 * i)
                }
                assertTrue(dimension(24) in 1..4096 && dimension(27) in 1..4096)
            } else {
                val image = ImageIO.read(file)
                assertTrue("Expected transparent artwork $file", image.colorModel.hasAlpha())
                assertTrue(image.width in 1..4096 && image.height in 1..4096)
            }
        }
        assertTrue(File("src/main/res/raw/headset_artwork_keep.xml").readText()
            .contains("@drawable/headset_*"))
    }
}
