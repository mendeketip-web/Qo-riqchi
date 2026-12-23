package uz.qoriqchi

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.MotionEvent
import android.view.View
import android.widget.TextView

val BG = Color.parseColor("#070B1A")
val CARD = Color.parseColor("#141B34")
val TEXT = Color.parseColor("#F1F5FF")
val MUTED = Color.parseColor("#8B96B8")
val CYAN = Color.parseColor("#22D3EE")
val VIOLET = Color.parseColor("#8B5CF6")
val MINT = Color.parseColor("#34D399")
val AMBER = Color.parseColor("#FBBF24")
val CORAL = Color.parseColor("#FB7185")

fun Context.dp(v: Int) = (v * resources.displayMetrics.density).toInt()

fun Context.rounded(vararg colors: Int, radius: Int = 20) =
    GradientDrawable(GradientDrawable.Orientation.TL_BR, if (colors.size > 1) colors else intArrayOf(colors[0], colors[0]))
        .apply { cornerRadius = dp(radius).toFloat() }

fun Context.label(value: String, size: Float = 15f, color: Int = TEXT) = TextView(this).apply {
    text = value
    textSize = size
    setTextColor(color)
}

/** Bosilganda tugma kichrayib, qaytadi. */
fun View.pressAnimation() {
    setOnTouchListener { v, e ->
        when (e.action) {
            MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.93f).scaleY(0.93f).setDuration(90).start()
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f).setDuration(160).start()
        }
        false
    }
}
