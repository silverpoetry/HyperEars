package dev.hyperears.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.core.net.toUri
import dev.hyperears.R

/** A browser that backgrounds its task on Back must not take the HyperEars screen with it. */
internal fun Context.openProjectLink(url: String, @StringRes error: Int = R.string.catalog_browser_missing) {
    val browser = Intent(Intent.ACTION_VIEW, url.toUri())
        .addCategory(Intent.CATEGORY_BROWSABLE)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        startActivity(browser)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, error, Toast.LENGTH_SHORT).show()
    }
}
