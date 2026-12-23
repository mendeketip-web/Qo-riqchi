package uz.qoriqchi

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.view.View
import android.view.animation.LinearInterpolator

/** Markazdagi katta dumaloq skaner tugmasi. */
class ScanCircle(context: Context) : View(context) {
    private var phase = 0f
    private var progress = 0
    private var result: Int? = null
    var scanning = false
        private set

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val oval = RectF()
    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 2200
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener { phase = it.animatedValue as Float; invalidate() }
    }

    init { isClickable = true; contentDescription = "Skanerlash" }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); animator.start() }
    override fun onDetachedFromWindow() { animator.cancel(); super.onDetachedFromWindow() }

    fun start() { scanning = true; progress = 0; result = null; invalidate() }
    fun update(value: Int) { progress = value; invalidate() }
    fun finish(safety: Int?) { scanning = false; result = safety; invalidate() }

    private fun accent(): Int {
        val r = result ?: return CYAN
        return if (r >= 80) MINT else if (r >= 50) AMBER else CORAL
    }

    override fun onDraw(c: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val radius = minOf(cx, cy) * 0.84f
        val accent = accent()

        // Tarqaluvchi to‘lqinlar
        paint.style = Paint.Style.FILL
        for (i in 0..1) {
            val p = (phase + i * 0.5f) % 1f
            paint.color = accent
            paint.alpha = ((1f - p) * 55).toInt()
            c.drawCircle(cx, cy, radius * (1f + p * 0.18f), paint)
        }

        paint.alpha = 255
        paint.shader = LinearGradient(cx - radius, cy - radius, cx + radius, cy + radius,
            Color.parseColor("#1B2350"), Color.parseColor("#0D1230"), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, radius, paint)
        paint.shader = null

        val stroke = radius * 0.09f
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = stroke
        paint.strokeCap = Paint.Cap.ROUND
        oval.set(cx - radius, cy - radius, cx + radius, cy + radius)
        paint.color = Color.parseColor("#222B52")
        c.drawOval(oval, paint)

        paint.color = Color.WHITE
        paint.shader = SweepGradient(cx, cy, intArrayOf(accent, VIOLET, accent), null)
        val sweep = if (scanning) progress * 3.6f else (result?.let { it * 3.6f } ?: 360f)
        c.drawArc(oval, -90f, sweep, false, paint)
        paint.shader = null

        if (scanning) {
            paint.color = Color.WHITE
            paint.strokeWidth = stroke * 0.4f
            oval.inset(stroke * 1.6f, stroke * 1.6f)
            c.drawArc(oval, phase * 360f, 70f, false, paint)
        }

        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.color = TEXT
        val big = if (scanning) "$progress%" else result?.let { "$it%" } ?: "SKANER"
        paint.textSize = radius * if (big == "SKANER") 0.3f else 0.46f
        c.drawText(big, cx, cy + radius * 0.06f, paint)
        paint.typeface = Typeface.DEFAULT
        paint.textSize = radius * 0.13f
        paint.color = accent
        val small = if (scanning) "tekshirilmoqda..." else if (result != null) "xavfsizlik darajasi" else "boshlash uchun bosing"
        c.drawText(small, cx, cy + radius * 0.34f, paint)
    }
}
