package dev.hyperears.localization

import dev.hyperears.R
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/** Read the real Android source XML in the host JVM, without booting a framework. */
internal object TestStrings : AppStrings {
    private val dir = File("src/main/res")
    private val parser = DocumentBuilderFactory.newInstance().newDocumentBuilder()
    private val names = R.string::class.java.fields.associate { it.getInt(null) to it.name }
    private val plurals = R.plurals::class.java.fields.associate { it.getInt(null) to it.name }

    val cardKeys = parser.parse(File(dir, "values/card_strings.xml")).getElementsByTagName("string").let { nodes ->
        List(nodes.length) { (nodes.item(it) as Element).getAttribute("name") }
    }

    val translations = listOf("en", "zh-Hans", "zh-Hant", "ja", "ko").associateWith { tag ->
        val folder = when (tag) {
            "en" -> "values"
            "zh-Hans", "zh-Hant" -> "values-b+" + tag.replace('-', '+')
            else -> "values-$tag"
        }
        buildMap<String, String> {
            for (file in listOf("strings.xml", "card_strings.xml")) {
                val entries = parser.parse(File(dir, "$folder/$file")).documentElement.childNodes
                for (i in 0 until entries.length) {
                    val node = entries.item(i) as? Element ?: continue
                    val key = node.getAttribute("name")
                    if (node.tagName == "plurals") {
                        val items = node.getElementsByTagName("item")
                        for (j in 0 until items.length) {
                            val item = items.item(j) as Element
                            put(key + "." + item.getAttribute("quantity"), item.textContent)
                        }
                    } else if (node.getAttribute("translatable") != "false") {
                        put(key, node.textContent.removeSurrounding("\"").replace("\\n", "\n"))
                    }
                }
            }
        }
    }

    private fun language(locale: Locale) = when (locale.language) {
        "zh" -> if (locale.script == "Hant" || locale.country in setOf("TW", "HK", "MO")) "zh-Hant" else "zh-Hans"
        "ja", "ko" -> locale.language
        else -> "en"
    }

    override fun text(id: Int, vararg args: Any): String {
        val template = translations.getValue(language(Locale.getDefault())).getValue(names.getValue(id))
        return if (args.isEmpty()) template else template.format(*args)
    }

    override fun quantity(id: Int, count: Int): String {
        val table = translations.getValue(language(Locale.getDefault()))
        val key = plurals.getValue(id)
        return ((if (count == 1) table["$key.one"] else null) ?: table.getValue("$key.other")).format(count)
    }

    override fun variants(id: Int) = translations.values.map { it.getValue(names.getValue(id)) }.distinct()
}

class LocalizedTextTest {
    @get:org.junit.Rule
    val resources = ChineseLabels()

    @Test
    fun applicationAndModuleTranslationsAgree() {
        val labels = mapOf("en" to "Settings", "zh-Hans" to "设置", "zh-Hant" to "設定",
            "ja" to "設定", "ko" to "설정")
        val expected = TestStrings.translations.getValue("en").keys.filterNot { it.endsWith(".one") }.toSet()
        for ((language, label) in labels) {
            val strings = TestStrings.translations.getValue(language)
            assertEquals(language, expected, strings.keys.filterNot { it.endsWith(".one") }.toSet())
            assertEquals(label, strings.getValue("settings"))
            assertTrue(strings.values.none(String::isBlank))
            for (key in TestStrings.cardKeys) {
                assertEquals(language + key, strings.getValue(key), CardText.text(key, language))
            }
        }
        assertEquals("Game mode", CardText.text("game_mode", "unknown"))
    }

    @Test
    fun quantityFormsAreSelectedIndependently() {
        Locale.setDefault(Locale.US)
        assertEquals("1 connected device", localizedQuantity(R.plurals.connected_devices, 1))
        assertEquals("2 connected devices", localizedQuantity(R.plurals.connected_devices, 2))
        assertEquals("1 MiLink process", localizedQuantity(R.plurals.milink_processes, 1))
        assertEquals("This connection · 1 record", localizedQuantity(R.plurals.this_connection_records, 1))
        assertEquals("This connection · 0 records", localizedQuantity(R.plurals.this_connection_records, 0))
    }

    @Test
    fun existingLabelsFollowTheCurrentLocale() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.US)
            val destination = dev.hyperears.ui.navigation.TopLevelDestination.SETTINGS
            val node = dev.hyperears.ui.dashboard.DeviceObservationKind.STATE_RECEIVED
            val detail = dev.hyperears.ui.dashboard.DashboardDetail.DEVICE
            val evidence = dev.hyperears.ui.about.EvidenceLevel.VERIFIED
            val action = dev.hyperears.root.RootAction.RESTART_MILINK
            val link = dev.hyperears.ui.about.projectLinks.first()
            assertEquals(localizedText(R.string.headset_status), node.label)
            assertEquals(localizedText(R.string.device_information), detail.title)
            assertEquals("Settings", destination.label)
            assertEquals("Device verified", evidence.label)
            assertEquals("Restart MiLink", action.title)
            assertEquals("Source code", link.title)

            Locale.setDefault(Locale.KOREA)
            assertEquals(localizedText(R.string.headset_status), node.label)
            assertEquals(localizedText(R.string.device_information), detail.title)
            assertEquals("설정", destination.label)
            assertEquals("실기기 검증", evidence.label)
            assertEquals("MiLink 다시 시작", action.title)
            assertEquals("소스 코드", link.title)
        } finally {
            Locale.setDefault(previous)
        }
    }
}
