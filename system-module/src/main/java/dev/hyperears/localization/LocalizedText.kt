package dev.hyperears.localization

import android.app.LocaleConfig
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes

/** Android resolves normal text from the current application configuration.
 * Only the compatibility search index reads translations in other languages. */
internal interface AppStrings {
    fun text(@StringRes id: Int, vararg args: Any): String
    fun quantity(@PluralsRes id: Int, count: Int): String
    fun variants(@StringRes id: Int): List<String>
}

internal class AndroidStrings(private val app: Context) : AppStrings {
    override fun text(id: Int, vararg args: Any): String =
        if (args.isEmpty()) app.getString(id) else app.getString(id, *args)

    override fun quantity(id: Int, count: Int): String = app.resources.getQuantityString(id, count, count)

    private val searchResources: List<Resources> by lazy {
        val locales = LocaleConfig(app).supportedLocales ?: return@lazy listOf(app.resources)
        List(locales.size()) { index ->
            val config = Configuration().apply { setLocale(locales[index]) }
            app.createConfigurationContext(config).resources
        }
    }

    private val searchTerms = mutableMapOf<Int, List<String>>()

    override fun variants(id: Int): List<String> = synchronized(searchTerms) {
        searchTerms.getOrPut(id) { searchResources.map { it.getString(id) }.distinct() }
    }
}

internal lateinit var appStrings: AppStrings

internal fun localizedText(@StringRes id: Int, vararg args: Any): String = appStrings.text(id, *args)

internal fun localizedQuantity(@PluralsRes id: Int, count: Int): String = appStrings.quantity(id, count)
