package dev.hyperears.presentation

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import dev.hyperears.R
import dev.hyperears.bridge.BroadcastIdentity
import dev.hyperears.bridge.ModuleContract
import dev.hyperears.hook.ModuleLog
import dev.hyperears.integration.DeviceFeatureSnapshot
import dev.hyperears.integration.EarbudState
import dev.hyperears.settings.ModuleSettingsStore

/** Publishes in HyperEars' package from authenticated Bluetooth-session decisions. */
class BatteryReminderReceiver : BroadcastReceiver() {
    @SuppressLint("MissingPermission")
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_BATTERY_REMINDER) return
        if (!BroadcastIdentity.accepts(context, sentFromPackage, sentFromUid, ModuleContract.BLUETOOTH_PACKAGE)) return
        val session = intent.getStringExtra(EXTRA_SESSION)?.takeIf(String::isNotBlank) ?: return
        val system = context.getSystemService(NotificationManager::class.java) ?: return
        val settings = ModuleSettingsStore.readLocal(context)
        val levels = BatteryComponent.entries.mapNotNull { component ->
            val threshold = component.threshold(settings.batteryPresentation) ?: return@mapNotNull null
            val level = intent.getIntExtra(component.name, -1).takeIf { it in 0..threshold }
                ?: return@mapNotNull null
            context.getString(R.string.low_battery_level, context.getString(component.label()), level)
        }
        if (settings.modulePaused || levels.isEmpty()) {
            system.cancel(session, NOTIFICATION_ID)
            return
        }
        if (!canNotify(context) || !system.areNotificationsEnabled()) return
        if (!intent.getBooleanExtra(EXTRA_CAN_POST, false) &&
            system.activeNotifications.none { it.tag == session && it.id == NOTIFICATION_ID }
        ) return
        val payload = intent.getParcelableExtra(EXTRA_HEADSET, Intent::class.java) ?: return
        val state = with(ModuleContract) { payload.readState() }?.takeIf { it.sessionActive } ?: return
        val name = state.deviceName?.takeIf(String::isNotBlank) ?: state.adapter?.displayName
            ?: context.getString(R.string.app_name)
        system.createNotificationChannel(NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.low_battery_channel),
            NotificationManager.IMPORTANCE_DEFAULT,
        ))
        val target = Intent(payload)
            .setClass(context, BatteryReminderSettingsActivity::class.java)
            .setIdentifier(session)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val click = PendingIntent.getActivity(
            context, 0, target, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val details = levels.joinToString(" · ")
        system.notify(session, NOTIFICATION_ID, Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_battery_low)
            .setContentTitle(context.getString(R.string.low_battery_title, name))
            .setContentText(details)
            .setStyle(Notification.BigTextStyle().bigText(details))
            .setContentIntent(click)
            .setCategory(Notification.CATEGORY_STATUS)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setTimeoutAfter(EXPIRY_MS)
            .build())
    }

    private fun BatteryComponent.label(): Int = when (this) {
        BatteryComponent.HEADSET -> R.string.low_battery_headset
        BatteryComponent.LEFT -> R.string.low_battery_left
        BatteryComponent.RIGHT -> R.string.low_battery_right
        BatteryComponent.CASE -> R.string.low_battery_case
    }

    internal companion object {
        private const val CHANNEL_ID = "headset_low_battery"
        private const val NOTIFICATION_ID = 1
        private const val EXPIRY_MS = 15 * 60 * 1000L
        private const val ACTION_BATTERY_REMINDER = "dev.hyperears.esnative.action.BATTERY_REMINDER"
        private const val EXTRA_SESSION = "dev.hyperears.low_battery.SESSION"
        private const val EXTRA_CAN_POST = "dev.hyperears.low_battery.CAN_POST"
        private const val EXTRA_HEADSET = "dev.hyperears.low_battery.HEADSET"

        fun canNotify(context: Context): Boolean = context.packageManager.checkPermission(
            Manifest.permission.POST_NOTIFICATIONS, ModuleContract.MODULE_PACKAGE,
        ) == PackageManager.PERMISSION_GRANTED

        fun send(context: Context, session: String, state: EarbudState, notice: BatteryReminderPolicy.Notice) {
            val intent = Intent(ACTION_BATTERY_REMINDER)
                .setClassName(ModuleContract.MODULE_PACKAGE, BatteryReminderReceiver::class.java.name)
                .putExtra(EXTRA_SESSION, session)
                .putExtra(EXTRA_CAN_POST, notice.canPost)
            if (notice.levels.isNotEmpty()) {
                notice.levels.forEach { (component, level) -> intent.putExtra(component.name, level) }
                val payload = with(ModuleContract) {
                    Intent(ACTION_STATE_CHANGED)
                        .putState(state.copy(features = DeviceFeatureSnapshot(), retainedCasePercent = null))
                }
                intent.putExtra(EXTRA_HEADSET, payload)
            }
            runCatching { BroadcastIdentity.send(context, intent) }
                .onFailure { ModuleLog.warn("BatteryReminder", "could not deliver low-battery decision", it) }
        }
    }
}
