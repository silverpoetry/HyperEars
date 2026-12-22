package dev.hyperears.hook

import android.view.View
import androidx.core.view.isGone
import dev.hyperears.integration.EarbudState
import dev.hyperears.integration.MiLinkCardPresentationId
import dev.hyperears.integration.SennheiserEarbudAdapter
import java.util.WeakHashMap

/** Tracks and toggles MiLink's native volume slider section with clean restoration. */
internal object MiLinkVolumeSectionVisibility {
    private val lock = Any()
    private val originalVisibilities = WeakHashMap<View, Int>()

    fun hide(root: View): Boolean {
        val section = root.findMiLinkVolumeSection() ?: return false
        synchronized(lock) {
            originalVisibilities.putIfAbsent(root, section.visibility)
        }
        if (section.isGone) return false
        section.visibility = View.GONE
        return true
    }

    fun restore(root: View): Boolean {
        val original = synchronized(lock) {
            originalVisibilities.remove(root)
        } ?: return false
        val section = root.findMiLinkVolumeSection() ?: return false
        if (section.visibility == original) return false
        section.visibility = original
        return true
    }
}

/** Hides the native volume slider row on the MOMENTUM TW 5 MiLink card. */
internal object SennheiserMomentumTw5MiLinkCardAdapter : MiLinkCardAdapter {
    override val presentationId = MiLinkCardPresentationId(
        SennheiserEarbudAdapter.MOMENTUM_TW_5_PRESENTATION_ID,
    )
    override val hidesVolumeControl: Boolean = true

    override fun bind(
        root: View,
        address: String,
        environment: MiLinkCardEnvironment,
    ): MiLinkCardBinding {
        if (MiLinkVolumeSectionVisibility.hide(root)) {
            environment.onVolumeVisibilityChanged(root)
        }
        return object : MiLinkCardBinding {
            override fun render(state: EarbudState) {
                if (MiLinkVolumeSectionVisibility.hide(root)) {
                    environment.onVolumeVisibilityChanged(root)
                }
            }

            override fun unbind() {
                if (MiLinkVolumeSectionVisibility.restore(root)) {
                    environment.onVolumeVisibilityChanged(root)
                }
            }
        }
    }
}
