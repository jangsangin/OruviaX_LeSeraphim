package com.mi.oruviax.ui.intro

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.widget.FrameLayout
import androidx.compose.ui.platform.ComposeView
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.withSave
import com.mi.oruviax.R
import com.mi.oruviax.ui.intro.IntroTiming.Finish
import com.mi.oruviax.ui.intro.IntroTiming.ease
import com.mi.oruviax.ui.intro.IntroTiming.spring
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** Draw in the preview's 1060 × 2310 design space. Only the plate grows into the window. */
internal class IntroView(
    context: Context,
    start: Float,
    private val prepareLanguage: () -> Unit,
    onContinue: () -> Unit,
) : FrameLayout(context) {
    private var titleLocales = resources.configuration.locales
    private var titles = IntroTitles(context)
    private val clock = IntroClock(context)
    private val drops = IntroLiquid()
    private val touch = IntroHaptics(this)
    val language = ComposeView(context).apply { visibility = GONE }
    private val button = IntroContinueButton(context)
    private val platePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xff202022.toInt() }
    private val plate = Path().apply {
        // Same superellipse and sample count as the last pose of the clock glass.
        repeat(240) {
            val theta = it * PI / 120
            val u = cos(theta)
            val v = sin(theta)
            val r = 252.928 / (abs(u).pow(4.8) + abs(v).pow(4.8)).pow(1.0 / 4.8)
            if (it == 0) moveTo(r.toFloat(), 0f) else lineTo((u * r).toFloat(), (v * r).toFloat())
        }
        close()
    }
    private var scale = 1f
    private var play = false
    private var showingLanguage = false
    private var progress = 0f
    private var finalPage = false
    private var caption = R.string.intro_next
    private var transferBlocked = false
    private var agreementBlocked = false
    private var themeFill = IntroRed
    private var themeInk = IntroInk
    private var completionAllowed = false
    private var inTransition = false
    private var prepared = false
    private var previous = 0L
    private var fading = false
    private var settled = false
    private val touchExploration = context.getSystemService(AccessibilityManager::class.java)
    var seconds: Float = start
        private set

    init {
        setWillNotDraw(false)
        keepScreenOn = start < Finish
        contentDescription = context.getString(R.string.intro_skip)
        setOnClickListener {
            if (!fading && seconds < Finish) {
                // Tapping the canvas skips to the same resting pose, never straight into the app.
                fading = true
                touch.stop()
                animate().alpha(0f).setDuration(130L).withEndAction {
                    seconds = Finish
                    previous = 0L
                    invalidate()
                    animate().alpha(1f).setDuration(220L).withEndAction { fading = false }.start()
                }.start()
            }
        }
        addView(language)
        button.visibility = INVISIBLE
        button.label = context.getString(R.string.intro_next)
        button.contentDescription = context.getString(R.string.intro_start)
        button.setOnClickListener { if (button.isEnabled && !fading) onContinue() }
        addView(button)
    }

    fun feedback(strength: Float, rebound: Float) = touch.play(strength, rebound)

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (newConfig.locales == titleLocales) return
        titleLocales = newConfig.locales
        // The canvas and the morphing button live outside Compose's resource scope.
        if (seconds < IntroTiming.Clock) titles = IntroTitles(context)
        if (!settled) contentDescription = context.getString(R.string.intro_skip)
        button.label = context.getString(caption)
        button.contentDescription = if (progress == 1f) button.label else context.getString(R.string.intro_start)
        if (showingLanguage) updateButton()
        invalidate()
    }

    fun buttonColors(background: Int, foreground: Int) {
        themeFill = background
        themeInk = foreground
        applyButtonColors()
    }

    private fun applyButtonColors() {
        if (agreementBlocked) button.colors(Color.rgb(114, 114, 116), Color.WHITE)
        else button.colors(themeFill, themeInk)
    }

    private var verifying = false
    fun allowCompletion(allowed: Boolean, checking: Boolean = false) {
        if (completionAllowed == allowed && verifying == checking) return
        verifying = checking
        completionAllowed = allowed
        if (finalPage) updateButton()
    }

    private fun updateButton() {
        val permissionsBlocked = finalPage && !completionAllowed
        button.isEnabled = !inTransition && !agreementBlocked && !permissionsBlocked && !transferBlocked
        button.isClickable = button.isEnabled
        button.stateDescription = when {
            agreementBlocked -> context.getString(R.string.agreement_accept)
            !permissionsBlocked -> null
            verifying -> context.getString(R.string.access_starting)
            else -> context.getString(R.string.access_required)
        }
        button.dim(permissionsBlocked || transferBlocked)
    }

    fun stopLoop() {
        showingLanguage = true
        previous = 0L
        touch.stop()
        button.isEnabled = false
    }

    fun revealLanguage(position: Float, moving: Boolean, agreementAccepted: Boolean,
                       transfer: IntroTransferState, picking: Boolean) {
        val value = position.coerceIn(0f, 1f)
        val resize = progress != value
        progress = value
        val page = IntroStep.entries[position.roundToInt()]
        finalPage = page == IntroStep.Permissions
        transferBlocked = page == IntroStep.Transfer && (transfer.busy || picking)
        val next = when (page) {
            IntroStep.Permissions -> transfer.finalLabel
            IntroStep.Transfer -> transfer.transferLabel
            else -> R.string.intro_next
        }
        if (caption != next) {
            caption = next
            button.label = context.getString(caption)
        }
        val needsAgreement = !agreementAccepted && page == IntroStep.Agreements
        if (agreementBlocked != needsAgreement) {
            agreementBlocked = needsAgreement
            applyButtonColors()
        }
        val fadeFrom = if (transfer.transferLabel == R.string.intro_next) IntroStep.Transfer else IntroStep.Agreements
        button.captionOpacity = if (position < fadeFrom.position) 1f else 1f - ease(.12f, .5f, abs(position - page.position))
        showingLanguage = moving || value > 0f
        previous = 0L
        if (showingLanguage) seconds = max(seconds, Finish)
        language.visibility = if (showingLanguage) VISIBLE else INVISIBLE
        language.importantForAccessibility = if (moving) IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            else IMPORTANT_FOR_ACCESSIBILITY_AUTO
        inTransition = moving
        updateButton()
        button.contentDescription = if (value == 1f) button.label else context.getString(R.string.intro_start)
        if (resize) {
            button.transition(value)
            requestLayout()
        }
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        setMeasuredDimension(w, h)
        scale = min(w / 1060f, h / 2120f).coerceAtLeast(.01f)
        if (language.visibility != GONE) language.measure(widthMeasureSpec, heightMeasureSpec)
        val density = resources.displayMetrics.density
        val original = max(202f * scale, 48f * density)
        val endWidth = min(220f * density, (w - 48f * density).coerceAtLeast(original))
        val width = original + (endWidth - original) * button.morph
        val height = original + (48f * density - original) * button.morph
        button.measure(MeasureSpec.makeMeasureSpec(width.roundToInt(), MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(height.roundToInt(), MeasureSpec.EXACTLY))
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        if (language.visibility != GONE) language.layout(0, 0, width, height)
        val x = (width - button.measuredWidth) / 2
        val start = height * .5f + 886f * scale
        val end = height - 55f * resources.displayMetrics.density
        val y = (start + (end - start) * button.morph - button.measuredHeight * .5f).roundToInt()
            .coerceIn(0, (height - button.measuredHeight).coerceAtLeast(0))
        button.layout(x, y, x + button.measuredWidth, y + button.measuredHeight)
    }

    fun pause() {
        play = false
        previous = 0L
        touch.stop()
    }

    fun resume() {
        play = true
        previous = 0L
        invalidate()
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        previous = 0L
        if (hasWindowFocus) invalidate() else touch.stop()
    }

    override fun onDetachedFromWindow() {
        touch.stop()
        animate().cancel()
        super.onDetachedFromWindow()
    }

    private fun advance() {
        if (!play || showingLanguage || !hasWindowFocus()) return
        val durationScale = ValueAnimator.getDurationScale()
        if (durationScale <= 0f || !ValueAnimator.areAnimatorsEnabled() || touchExploration?.isTouchExplorationEnabled == true) {
            if (previous != 0L) touch.stop()
            seconds = Finish
            previous = 0L
            return
        }
        val now = drawingTime
        if (previous > 0L) {
            val before = seconds
            val delta = (now - previous).coerceIn(0L, 96L)
            seconds += delta / (1000f * durationScale)
            if (!fading) {
                IntroTiming.contactBetween(before, seconds)?.let { cue ->
                    touch.play(cue, durationScale, seconds - cue.time)
                }
            }
        }
        previous = now
        postInvalidateOnAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        advance()
        val t = seconds
        val clockTime = IntroTiming.clockTime(t)
        canvas.drawColor(if (t >= Finish) platePaint.color else Color.BLACK)
        // Prepare the list on the quiet black frames, off the cold launch path.
        if (!prepared && t >= IntroTiming.Quiet) {
            prepared = true
            post { if (isAttachedToWindow) prepareLanguage() }
        }
        val leave = ease(.10f, .40f, progress)
        if (leave < 1f) canvas.withSave {
            translate(width * .5f, height * .5f - 100f * leave * scale)
            scale(1f - .17f * leave, 1f - .17f * leave)
            scale(scale, scale)
            if (t < IntroTiming.Clock) {
                if (t < IntroTiming.Quiet) drops.draw(this, t / IntroTiming.LiquidRate)
                titles.draw(this, t)
            } else {
                if (clockTime >= IntroTiming.Plate && t < Finish) {
                    val reach = ease(IntroTiming.Plate, 8.98f, clockTime)
                    // Cover the far corners even in landscape and multi-window.
                    val radius = max(width / (2f * scale), height / (2f * scale) + 209f)
                    val enlargement = 1f + (radius * 1.17f / 252.928f - 1f) * reach
                    withSave {
                        translate(0f, -209f)
                        scale(enlargement, enlargement)
                        drawPath(plate, platePaint)
                    }
                }
                clock.draw(this, clockTime, (t - Finish).coerceAtLeast(0f), ease(0f, .24f, progress))
                titles.signature(this, clockTime)
            }
        }
        if (leave > 0f && leave < 1f) {
            canvas.drawColor(Color.argb((leave * 255).roundToInt(), 32, 32, 34))
        }
        if (clockTime > 7.78f) {
            if (!settled) {
                settled = true
                keepScreenOn = false
                contentDescription = null
                setOnClickListener(null)
                isClickable = false
                isFocusable = false
                button.visibility = VISIBLE
            }
            button.update(clockTime - 7.78f)
            if (!showingLanguage) button.isEnabled = t >= Finish
        }
    }

    // The same button and accessibility node stay in place across both stages.
    private class IntroContinueButton(context: Context) : View(context) {
        private var dimmed = false
        fun dim(value: Boolean) {
            if (dimmed == value) return
            dimmed = value
            val target = if (value) .40f else 1f
            if (isLaidOut) animate().alpha(target).setDuration(180L).start() else alpha = target
        }

        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = IntroInk
            textAlign = Paint.Align.CENTER
            typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, 600, false)
        }
        var label = ""
            set(value) {
                field = value
                invalidate()
            }
        var captionOpacity = 1f
            set(value) {
                if (field == value) return
                field = value
                invalidate()
            }
        private var fill = IntroRed
        private var ink = IntroInk
        private var targetColors: Pair<Int, Int>? = null
        private var coloring: ValueAnimator? = null

        fun colors(background: Int, foreground: Int) {
            if (targetColors == (background to foreground)) return
            val first = targetColors == null
            targetColors = background to foreground
            coloring?.cancel()
            if (first || !isShown || !ValueAnimator.areAnimatorsEnabled()) {
                fill = background
                ink = foreground
                invalidate()
                return
            }
            val startFill = fill
            val startInk = ink
            coloring = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 340
                interpolator = android.view.animation.PathInterpolator(.3f, 0f, .1f, 1f)
                addUpdateListener {
                    fill = ColorUtils.blendARGB(startFill, background, it.animatedFraction)
                    ink = ColorUtils.blendARGB(startInk, foreground, it.animatedFraction)
                    invalidate()
                }
                start()
            }
        }

        override fun onDetachedFromWindow() {
            coloring?.end()
            coloring = null
            super.onDetachedFromWindow()
        }

        private var age = 0f
        private var progress = 0f
        var morph = 0f
            private set

        override fun getAccessibilityClassName(): CharSequence = android.widget.Button::class.java.name

        fun transition(value: Float) {
            progress = value
            morph = ease(.1875f, .60f, progress)
            invalidate()
        }

        fun update(seconds: Float) {
            if (age == seconds) return
            age = seconds
            invalidate()
        }

        override fun drawableStateChanged() {
            super.drawableStateChanged()
            val target = if (!isPressed) 1f else if (progress == 1f) .97f else .91f
            animate().scaleX(target).scaleY(target).setDuration(if (isPressed) 75L else 155L).start()
        }

        override fun onDraw(canvas: Canvas) {
            val k = spring(age, 8.5f, .697f)
            val density = resources.displayMetrics.density
            val s = height / 202f
            canvas.withSave {
                translate(width / 2f, height / 2f + 35f * (1f - k) * s * (1f - morph))
                val r = 83f * k * s * (1f - morph) + 22f * density * morph
                val halfWidth = r + (width * .5f - r) * morph
                paint.color = ColorUtils.blendARGB(IntroRed, fill, morph)
                paint.alpha = (255 * ease(0f, .376f, age)).toInt()
                drawRoundRect(-halfWidth, -r, halfWidth, r, r, r, paint)
                val arrow = 1f - ease(.15f, .38f, progress)
                if (arrow > 0f) {
                    paint.color = IntroInk
                    paint.alpha = (255 * arrow).roundToInt()
                    for (i in -4..4) for (j in -3..3) {
                        if (j != 0 && i != 4 - abs(j)) continue
                        val v = spring(age - .179f - (i + 4) * .034f, 14f, .717f)
                        if (v > 0f) drawCircle((i * 11.04f - 36f * (1f - v)) * s,
                            j * 11.04f * s, 4.91f * v * s, paint)
                    }
                }
                val alpha = ease(.38f, .63f, progress)
                if (alpha > 0f && label.isNotEmpty()) {
                    textPaint.textSize = android.util.TypedValue.applyDimension(
                        android.util.TypedValue.COMPLEX_UNIT_SP, 16f, resources.displayMetrics,
                    ).coerceAtMost(23f * density)
                    val space = (width - 26f * density).coerceAtLeast(1f)
                    textPaint.textSize *= (space / textPaint.measureText(label)).coerceAtMost(1f)
                    textPaint.color = ink
                    textPaint.alpha = (255 * alpha * captionOpacity).roundToInt()
                    drawText(label, 0f, -(textPaint.ascent() + textPaint.descent()) * .5f, textPaint)
                }
            }
        }
    }
}
