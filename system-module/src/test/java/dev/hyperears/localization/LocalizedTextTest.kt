package dev.hyperears.localization

import java.util.Locale
import java.util.Properties
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Test

class LocalizedTextTest {
    @Test
    fun selectsSupportedLanguages() {
        val key = "settings"
        assertEquals("设置", TranslationCatalog.text(key, Locale.SIMPLIFIED_CHINESE))
        assertEquals("설정", TranslationCatalog.text(key, Locale.KOREA))
        assertEquals("Settings", TranslationCatalog.text(key, Locale.US))
    }

    @Test
    fun unsupportedLanguagesFallBackToEnglish() {
        assertEquals("Settings", TranslationCatalog.text("settings", Locale.JAPAN))
    }

    @Test
    fun formatsArgumentsAfterSelectingTheLocale() {
        val key = "this_connection_records"
        assertEquals("This connection · 3 records", TranslationCatalog.text(key, Locale.US, 3))
        assertEquals("이번 연결 · 기록 3개", TranslationCatalog.text(key, Locale.KOREA, 3))
    }

    @Test
    fun localeFilesHaveTheSameKeysAndFormatArguments() {
        fun load(name: String): Properties = Properties().apply {
            val stream = requireNotNull(LocalizedTextTest::class.java.classLoader?.getResourceAsStream("hyperears/i18n/$name"))
            stream.reader(Charsets.UTF_8).use { load(it) }
        }

        val english = load("messages.properties")
        val placeholder = Regex("""%([0-9]+)[$]s""")
        for (name in listOf("messages_ko.properties", "messages_zh.properties")) {
            val translation = load(name)
            assertEquals(english.stringPropertyNames(), translation.stringPropertyNames())
            for (key in english.stringPropertyNames()) {
                val expected = placeholder.findAll(english.getProperty(key)).map { it.value }.toSet()
                val actual = placeholder.findAll(translation.getProperty(key)).map { it.value }.toSet()
                assertEquals(key, expected, actual)
                assertTrue(key, translation.getProperty(key).isNotBlank())
            }
        }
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
            assertEquals(TranslationCatalog.text("headset_status", Locale.US), node.label)
            assertEquals(TranslationCatalog.text("device_information", Locale.US), detail.title)
            assertEquals("Settings", destination.label)
            assertEquals("Device verified", evidence.label)
            assertEquals("Restart MiLink", action.title)
            assertEquals("Source code", link.title)

            Locale.setDefault(Locale.KOREA)
            assertEquals(TranslationCatalog.text("headset_status", Locale.KOREA), node.label)
            assertEquals(TranslationCatalog.text("device_information", Locale.KOREA), detail.title)
            assertEquals("설정", destination.label)
            assertEquals("실기기 검증", evidence.label)
            assertEquals("MiLink 다시 시작", action.title)
            assertEquals("소스 코드", link.title)
        } finally {
            Locale.setDefault(previous)
        }
    }
}
