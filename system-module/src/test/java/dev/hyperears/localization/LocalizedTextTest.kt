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

    private val languages = parser.parse(File(dir, "xml/locales_config.xml")).getElementsByTagName("locale").let { tags ->
        List(tags.length) { (tags.item(it) as Element).getAttribute("android:name") }
    }

    val translations = tables("strings.xml")
    val cards = tables("card_strings.xml")

    private fun tables(file: String) = languages.associateWith { tag ->
        val folder = when {
            tag == "en" -> "values"
            '-' in tag -> "values-b+" + tag.replace('-', '+')
            else -> "values-$tag"
        }
        buildMap<String, String> {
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
        val base = TestStrings.translations.getValue("en")
        val expected = base.keys.filterNot { it.endsWith(".one") }.toSet()
        val baseCards = TestStrings.cards.getValue("en")
        val argument = Regex("""%\d+\$[a-zA-Z]""")
        fun arguments(value: String) = argument.findAll(value).map { it.value }.sorted().toList()
        for ((language, strings) in TestStrings.translations) {
            val cards = TestStrings.cards.getValue(language)
            assertEquals(language, expected, strings.keys.filterNot { it.endsWith(".one") }.toSet())
            assertEquals(language, baseCards.keys, cards.keys)
            assertTrue(strings.keys.intersect(cards.keys).isEmpty())
            labels[language]?.let { assertEquals(it, strings.getValue("settings")) }
            for ((key, text) in strings) {
                assertTrue("$language/$key", text.isNotBlank())
                assertEquals("$language/$key", arguments(base.getValue(key)), arguments(text))
            }
            for ((key, text) in cards) {
                assertTrue("$language/$key", text.isNotBlank())
                assertEquals("$language/$key", arguments(baseCards.getValue(key)), arguments(text))
                assertEquals("$language/$key", text, CardText.text(key, language))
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
            val author = dev.hyperears.ui.about.contributions.first()
            assertEquals(localizedText(R.string.headset_status), node.label)
            assertEquals(localizedText(R.string.device_information), detail.title)
            assertEquals("Settings", destination.label)
            assertEquals("Device verified", evidence.label)
            assertEquals("Restart MiLink", action.title)
            assertEquals("Project maintainer", author.description)

            Locale.setDefault(Locale.KOREA)
            assertEquals(localizedText(R.string.headset_status), node.label)
            assertEquals(localizedText(R.string.device_information), detail.title)
            assertEquals("설정", destination.label)
            assertEquals("실기기 검증", evidence.label)
            assertEquals("MiLink 다시 시작", action.title)
            assertEquals("프로젝트 유지 관리", author.description)
        } finally {
            Locale.setDefault(previous)
        }
    }
}
