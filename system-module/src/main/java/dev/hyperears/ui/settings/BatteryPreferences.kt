package dev.hyperears.ui.settings

import android.Manifest
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.hyperears.R
import dev.hyperears.localization.localizedText
import dev.hyperears.presentation.BatteryReminderReceiver
import dev.hyperears.settings.BatteryPresentationSettings
import dev.hyperears.settings.BatteryReminderThreshold

internal enum class BatteryReminderPreference(@StringRes private val titleRes: Int) {
    HEADSET(R.string.headset_low_battery_reminder),
    CASE(R.string.charging_case_low_battery_reminder),
    ;

    val title: String get() = localizedText(titleRes)
    fun selected(settings: BatteryPresentationSettings): BatteryReminderThreshold = when (this) {
        HEADSET -> settings.headsetLow
        CASE -> settings.caseLow
    }

    fun change(settings: BatteryPresentationSettings, threshold: BatteryReminderThreshold) = when (this) {
        HEADSET -> settings.copy(headsetLow = threshold)
        CASE -> settings.copy(caseLow = threshold)
    }
}

internal data class BatteryNotificationPermission(
    val granted: Boolean,
    val request: () -> Unit,
    val openSettings: () -> Unit,
)

@Composable
internal fun rememberBatteryNotificationPermission(): BatteryNotificationPermission {
    val context = LocalContext.current
    var granted by remember(context) { mutableStateOf(BatteryReminderReceiver.canNotify(context)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        granted = BatteryReminderReceiver.canNotify(context)
    }
    return BatteryNotificationPermission(
        granted = granted,
        request = { if (!granted) launcher.launch(Manifest.permission.POST_NOTIFICATIONS) },
        openSettings = {
            context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
        },
    )
}
