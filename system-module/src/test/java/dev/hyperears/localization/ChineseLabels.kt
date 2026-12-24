package dev.hyperears.localization

import java.util.Locale
import org.junit.rules.ExternalResource

/** Only tests asserting literal Chinese text need this fixture. */
class ChineseLabels : ExternalResource() {
    private lateinit var original: Locale

    override fun before() {
        appStrings = TestStrings
        original = Locale.getDefault()
        Locale.setDefault(Locale.SIMPLIFIED_CHINESE)
    }

    override fun after() = Locale.setDefault(original)
}
