package ru.ivanivorontsov.pocoguard

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.roundToInt

object Ui {
    const val BG = Color.BLACK
    val CARD = 0xFF111418.toInt()
    val BTN = 0xFF1F2A33.toInt()
    val TEXT = Color.WHITE
    val MUTED = 0xFFB8C0C8.toInt()
    val ACCENT = 0xFF4FC3F7.toInt()
    val OK = 0xFF69F0AE.toInt()
    val BAD = 0xFFFF6E6E.toInt()
    val WARN = 0xFFFFD54F.toInt()
    val CONFIRM = 0xFF8E1B1B.toInt()

    fun dp(ctx: Context, v: Int) = (v * ctx.resources.displayMetrics.density).roundToInt()

    fun rounded(color: Int, radius: Float, stroke: Int? = null, ctx: Context? = null) = GradientDrawable().apply {
        setColor(color); cornerRadius = radius
        if (stroke != null && ctx != null) setStroke(dp(ctx, 1), stroke)
    }

    fun text(ctx: Context, s: CharSequence, sp: Float = 16f, color: Int = TEXT, bold: Boolean = false) =
        TextView(ctx).apply {
            text = s; textSize = sp; setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            setLineSpacing(0f, 1.1f)
        }

    fun button(ctx: Context, s: CharSequence, bg: Int = BTN, fg: Int = TEXT, onClick: (View) -> Unit) =
        Button(ctx).apply {
            text = s; isAllCaps = false; textSize = 16f; setTextColor(fg)
            background = rounded(bg, dp(ctx, 12).toFloat())
            minHeight = dp(ctx, 48)
            setPadding(dp(ctx, 14), dp(ctx, 8), dp(ctx, 14), dp(ctx, 8))
            stateListAnimator = null
            setOnClickListener(onClick)
        }

    fun vbox(ctx: Context) = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
    fun hbox(ctx: Context) = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
    }

    fun card(ctx: Context) = vbox(ctx).apply {
        background = rounded(CARD, dp(ctx, 16).toFloat(), 0xFF263238.toInt(), ctx)
        val p = dp(ctx, 16)
        setPadding(p, p, p, p)
    }

    fun lp(ctx: Context, w: Int = ViewGroup.LayoutParams.MATCH_PARENT, h: Int = ViewGroup.LayoutParams.WRAP_CONTENT,
           top: Int = 0, weight: Float = 0f) =
        LinearLayout.LayoutParams(w, h, weight).apply { topMargin = dp(ctx, top) }

    fun weighted(ctx: Context, marginEnd: Int = 6) =
        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = dp(ctx, marginEnd) }
}
