package dev.hyperears.localization

import java.io.InputStreamReader
import java.util.Locale
import java.util.Properties

/**
 * Locale files are packaged as Java resources so the same strings can be read from the app
 * and from hooked processes without a host Android Context.
 */
internal object TranslationCatalog {
    private fun load(suffix: String): Properties {
        val path = "hyperears/i18n/messages${suffix}.properties"
        return Properties().apply {
            TranslationCatalog::class.java.classLoader?.getResourceAsStream(path)?.use { stream ->
                load(InputStreamReader(stream, Charsets.UTF_8))
            }
        }
    }

    private val english by lazy { load("") }
    private val korean by lazy { load("_ko") }
    private val chinese by lazy { load("_zh") }

    fun text(key: String, locale: Locale, vararg arguments: Any?): String {
        val strings = when (locale.language) {
            "ko" -> korean
            "zh" -> chinese
            else -> english
        }
        val template = strings.getProperty(key) ?: english.getProperty(key) ?: return key
        return if (arguments.isEmpty()) template else String.format(locale, template, *arguments)
    }

    private val sourceKeys by lazy {
        chinese.stringPropertyNames().sorted().associateBy { chinese.getProperty(it) }
    }

    fun localizedValue(value: String, locale: Locale): String =
        sourceKeys[value]?.let { text(it, locale) } ?: value

    private val searchTerms by lazy {
        buildMap<String, MutableSet<String>> {
            for (key in english.stringPropertyNames()) {
                val variants = listOfNotNull(english.getProperty(key), korean.getProperty(key), chinese.getProperty(key))
                for (variant in variants) {
                    getOrPut(variant.lowercase(Locale.ROOT)) { linkedSetOf() }.addAll(variants)
                }
            }
        }
    }

    fun searchableText(value: String): String =
        searchTerms[value.lowercase(Locale.ROOT)]?.joinToString(" ") ?: value
}

internal fun localizedText(key: String, vararg arguments: Any?): String =
    TranslationCatalog.text(key, Locale.getDefault(), *arguments)

internal fun localizedValue(value: String): String =
    TranslationCatalog.localizedValue(value, Locale.getDefault())
