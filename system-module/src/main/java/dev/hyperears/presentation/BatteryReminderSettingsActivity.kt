package dev.hyperears.presentation

import android.app.Activity
import android.os.Bundle
import dev.hyperears.bridge.HeadsetSettingsNavigator
import dev.hyperears.bridge.ModuleContract
import dev.hyperears.settings.ModuleSettingsStore

/** A direct Activity PendingIntent keeps notification clicks on Android's navigation path. */
class BatteryReminderSettingsActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val state = with(ModuleContract) { intent.readState() }
        val settings = ModuleSettingsStore.readLocal(this)
        val address = state?.address
        if (address != null && !settings.modulePaused) {
            HeadsetSettingsNavigator(this).open(address, state, settings.moreSettingsTarget)
        }
        finish()
    }
}
