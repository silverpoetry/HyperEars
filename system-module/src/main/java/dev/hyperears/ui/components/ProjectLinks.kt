package dev.hyperears.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.net.toUri
import dev.hyperears.R

/** Keep the return path to the calling screen. Browsers without Custom Tabs receive a regular VIEW. */
internal fun Context.openProjectLink(url: String, @StringRes error: Int = R.string.catalog_browser_missing) {
    try {
        CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(this, url.toUri())
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, error, Toast.LENGTH_SHORT).show()
    }
}
