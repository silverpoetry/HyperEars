package dev.hyperears.presentation

import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.DrawableWrapper
import android.view.animation.LinearInterpolator
import androidx.core.animation.doOnEnd
import androidx.core.graphics.withTranslation
import dev.hyperears.motion.ConnectionMotion

/** One timeline per native connection window. Battery refreshes may rebind the icon mid-flight. */
internal class ArtworkEntrance {
    private val visible = mutableSetOf<Drawable>()
    private val reflections = mutableMapOf<Bitmap, Reflection>()
    private var animator: ValueAnimator? = null
    private var pose: ConnectionMotion.Window? = ConnectionMotion.window(0f)

    fun wrap(image: BitmapDrawable): Drawable {
        if (pose == null || !ValueAnimator.areAnimatorsEnabled()) return image
        return object : DrawableWrapper(image) {
            override fun draw(canvas: Canvas) {
                val frame = pose
                if (frame == null || callback == null || bounds.isEmpty) {
                    super.draw(canvas)
                    return
                }
                visible.add(this)
                if (animator == null) start()
                canvas.withTranslation(y = bounds.height() * frame.offset) {
                    scale(frame.scale, frame.scale, bounds.exactCenterX(), bounds.exactCenterY())
                    if (frame.light > 0f && frame.light < 1f && isHardwareAccelerated) {
                        val reflection = reflections.getOrPut(image.bitmap) { Reflection(image.bitmap) }
                        reflection.draw(this, image, frame.light)
                    } else {
                        super.draw(canvas)
                    }
                }
            }
        }
    }

    private fun start() {
        val animation = ValueAnimator.ofFloat(0f, 1f)
        animator = animation
        animation.duration = ConnectionMotion.WINDOW_MS
        // Each movement has its own easing and start time in ConnectionMotion.
        animation.interpolator = LinearInterpolator()
        animation.addUpdateListener {
            pose = ConnectionMotion.window(it.animatedFraction)
            visible.forEach(Drawable::invalidateSelf)
        }
        animation.doOnEnd {
            pose = null
            visible.clear()
            reflections.clear()
            animator = null
        }
        animation.start()
    }

    fun release() {
        pose = null
        animator?.cancel()
    }
}

/** Light the original pixels directly. Preserve the premultiplied edge and the host's opacity. */
private class Reflection(bitmap: Bitmap) {
    private val shader = try {
        RuntimeShader(LIGHT)
    } catch (_: IllegalArgumentException) {
        null
    }?.apply {
        val source = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        source.filterMode = BitmapShader.FILTER_MODE_LINEAR
        setInputShader("art", source)
        setFloatUniform("size", bitmap.width.toFloat(), bitmap.height.toFloat())
    }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).also { it.shader = shader }

    fun draw(canvas: Canvas, image: BitmapDrawable, progress: Float) {
        if (shader == null) return image.draw(canvas)
        shader.setFloatUniform("phase", progress)
        paint.alpha = image.alpha
        val rect = image.bounds
        val w = image.bitmap.width.toFloat()
        val h = image.bitmap.height.toFloat()
        canvas.withTranslation(rect.left.toFloat(), rect.top.toFloat()) {
            scale(rect.width() / w, rect.height() / h)
            drawRect(0f, 0f, w, h, paint)
        }
    }

    private companion object {
        const val LIGHT = """
            uniform shader art;
            uniform float2 size;
            uniform float phase;

            half4 main(float2 p) {
                half4 c = art.eval(p);
                float2 uv = p / size;
                float luma = dot(c.rgb, half3(.21, .72, .07)) / max(c.a, .001);
                float path = uv.x + .28 * uv.y - .10 * luma;
                float d = abs(path - mix(-.42, 1.60, phase));
                float glow = .27 * (1. - smoothstep(.0, .28, d)) + .19 * (1. - smoothstep(.0, .072, d));
                c.rgb += (c.aaa - c.rgb) * glow * smoothstep(.04, .42, luma);
                return c;
            }
        """
    }
}
