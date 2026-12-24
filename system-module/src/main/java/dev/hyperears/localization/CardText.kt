package dev.hyperears.localization

import android.os.LocaleList
import java.util.Locale
import java.util.Properties

/** MiLink uses its host languages. Lookup stays independent of companion visibility and lifecycle. */
internal object CardText {
    private fun resource(file: String) = CardText::class.java.classLoader
        ?.getResourceAsStream("hyperears/cards/$file")?.bufferedReader(Charsets.UTF_8)

    private val languages by lazy {
        resource("languages")?.use { it.readLines().map(Locale::forLanguageTag) }.orEmpty()
    }
    private val translations = mutableMapOf<String, Properties>()

    private fun table(tag: String) = synchronized(translations) {
        translations.getOrPut(tag) {
            Properties().apply { resource("$tag.properties")?.use { load(it) } }
        }
    }

    fun text(key: String, tag: String): String =
        table(tag).getProperty(key) ?: table("en").getProperty(key) ?: key

    fun language(locales: LocaleList): String {
        for (index in 0 until locales.size()) {
            val match = languages.firstOrNull { LocaleList.matchesLanguageAndScript(it, locales[index]) }
            if (match != null) return match.toLanguageTag()
        }
        return "en"
    }
}

internal fun cardText(key: String): String = CardText.text(key, CardText.language(LocaleList.getDefault()))
