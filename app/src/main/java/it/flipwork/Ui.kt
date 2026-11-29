package it.flipwork

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.widget.Button
import android.widget.TextView

/** Piccoli helper per costruire l'interfaccia da codice. */
object Ui {
    const val AMBER = 0xFFFFB000.toInt()
    const val PINK = 0xFFFF4081.toInt()
    const val BG = 0xFF120A22.toInt()
    const val CARD = 0xFF22163A.toInt()

    fun dp(ctx: Context, v: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, ctx.resources.displayMetrics).toInt()

    fun button(ctx: Context, label: String, color: Int = AMBER, onClick: () -> Unit): Button =
        Button(ctx).apply {
            text = label
            isAllCaps = false
            setTextColor(Color.BLACK)
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply {
                cornerRadius = dp(ctx, 14f).toFloat()
                setColor(color)
            }
            setPadding(dp(ctx, 16f), dp(ctx, 12f), dp(ctx, 16f), dp(ctx, 12f))
            setOnClickListener { onClick() }
        }

    fun title(ctx: Context, s: String, size: Float = 22f): TextView = TextView(ctx).apply {
        text = s
        textSize = size
        setTextColor(AMBER)
        typeface = Typeface.DEFAULT_BOLD
        setPadding(0, dp(ctx, 16f), 0, dp(ctx, 8f))
    }

    fun label(ctx: Context, s: String, size: Float = 15f, color: Int = Color.WHITE): TextView = TextView(ctx).apply {
        text = s
        textSize = size
        setTextColor(color)
        gravity = Gravity.START
    }
}
