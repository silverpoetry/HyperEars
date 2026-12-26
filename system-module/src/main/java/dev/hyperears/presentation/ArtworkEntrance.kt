package dev.hyperears.presentation

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.graphics.drawable.DrawableWrapper
import android.view.animation.PathInterpolator
import androidx.core.animation.doOnEnd
import androidx.core.graphics.withTranslation

/** One timeline per native connection window. Battery refreshes may rebind the icon mid-flight. */
internal class ArtworkEntrance {
    private val visible = mutableSetOf<Drawable>()
    private var animator: ValueAnimator? = null
    private var remaining = 1f

    fun wrap(image: Drawable): Drawable {
        if (remaining == 0f || !ValueAnimator.areAnimatorsEnabled()) return image
        return object : DrawableWrapper(image) {
            override fun draw(canvas: Canvas) {
                if (remaining == 0f || callback == null || bounds.isEmpty) {
                    super.draw(canvas)
                    return
                }
                visible.add(this)
                if (animator == null) start()
                val factor = 1f - .18f * remaining
                canvas.withTranslation(y = bounds.height() * .095f * remaining) {
                    scale(factor, factor, bounds.exactCenterX(), bounds.exactCenterY())
                    super.draw(canvas)
                }
            }
        }
    }

    private fun start() {
        val animation = ValueAnimator.ofFloat(0f, 1f)
        animator = animation
        animation.duration = 680
        animation.interpolator = PathInterpolator(.21f, .8f, .26f, 1.08f)
        animation.addUpdateListener {
            remaining = 1f - it.animatedFraction
            visible.forEach(Drawable::invalidateSelf)
        }
        animation.doOnEnd {
            remaining = 0f
            visible.clear()
            animator = null
        }
        animation.start()
    }

    fun release() {
        remaining = 0f
        animator?.cancel()
    }
}
