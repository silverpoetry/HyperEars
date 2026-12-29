package dev.hyperears.presentation

import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.DrawableWrapper
import android.view.animation.LinearInterpolator
import androidx.core.animation.doOnEnd
import androidx.core.graphics.withTranslation
import dev.hyperears.motion.ConnectionMotion
import dev.hyperears.motion.HeadsetModel
import dev.hyperears.motion.PopupMotion
import dev.hyperears.settings.HeadsetAppearance

/** All native image slots in a window share one clock, including after battery updates. */
internal class ArtworkEntrance {
    private val visible = mutableSetOf<Drawable>()
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private var animator: ValueAnimator? = null
    private var motion: PopupMotion? = null
    private var progress = 0f

    fun prepare(appearance: HeadsetAppearance, artwork: Bitmap) {
        motion?.release()
        motion = null
        if (progress >= 1f || !ValueAnimator.areAnimatorsEnabled()) return
        val model = HeadsetModel.from(appearance) ?: return
        motion = PopupMotion(model, artwork, ::invalidate).also { it.start(progress) }
    }

    fun wrap(image: BitmapDrawable, chargingCase: Boolean = false): Drawable {
        if (progress >= 1f || !ValueAnimator.areAnimatorsEnabled()) return image
        return object : DrawableWrapper(image) {
            override fun draw(canvas: Canvas) {
                if (progress >= 1f || callback == null || bounds.isEmpty) return super.draw(canvas)
                visible.add(this)
                if (animator == null) start()
                val model = if (chargingCase) null else motion
                val frame = model?.image
                if (frame != null) {
                    paint.alpha = image.alpha
                    canvas.drawBitmap(frame, null, bounds, paint)
                } else if (model == null || progress > 0f) {
                    val scale = ConnectionMotion.accessoryScale(progress)
                    canvas.withTranslation(y = bounds.height() * .45f * (1f - scale)) {
                        scale(scale, scale, bounds.exactCenterX(), bounds.exactCenterY())
                        super.draw(canvas)
                    }
                }
            }
        }
    }

    private fun invalidate() {
        visible.removeAll { it.callback == null }
        visible.forEach(Drawable::invalidateSelf)
    }

    private fun start() {
        val animation = ValueAnimator.ofFloat(0f, 1f)
        animator = animation
        animation.duration = ConnectionMotion.WINDOW_MS
        animation.interpolator = LinearInterpolator()
        animation.addUpdateListener {
            val next = ConnectionMotion.popupProgress(it.animatedFraction)
            if (next != progress) {
                progress = next
                if (next >= 1f) return@addUpdateListener
                val player = motion
                if (player == null || player.image == null) invalidate()
                player?.requestFrame(progress)
            }
        }
        animation.doOnEnd {
            // The final drawable is the same full-resolution bitmap used in the device card.
            animator = null
            motion?.release()
            motion = null
            progress = 1f
            invalidate()
            visible.clear()
        }
        animation.start()
    }

    fun release() {
        progress = 1f
        motion?.release()
        motion = null
        animator?.cancel()
        visible.clear()
    }
}
