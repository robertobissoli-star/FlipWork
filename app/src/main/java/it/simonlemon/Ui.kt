package it.simonlemon

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.widget.Button
import android.widget.TextView

/** Helper per l'interfaccia in stile cartone animato. */
object Ui {
    const val AMBER = 0xFFFFEB3B.toInt()   // giallo limone
    const val PINK = 0xFF8BC34A.toInt()    // verde foglia
    const val BG = 0xFF33691E.toInt()      // verde scuro
    const val CARD = 0xFF558B2F.toInt()
    const val INK = 0xFF19141E.toInt()     // contorno quasi nero
    val CARTOON: Typeface = Typeface.create("casual", Typeface.BOLD)

    fun dp(ctx: Context, v: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, ctx.resources.displayMetrics).toInt()

    fun button(ctx: Context, label: String, color: Int = AMBER, onClick: () -> Unit): Button =
        Button(ctx).apply {
            text = label
            isAllCaps = false
            setTextColor(INK)
            textSize = 20f
            typeface = CARTOON
            background = GradientDrawable().apply {
                cornerRadius = dp(ctx, 22f).toFloat()
                setColor(color)
                setStroke(dp(ctx, 3f), INK)
            }
            stateListAnimator = null
            setPadding(dp(ctx, 16f), dp(ctx, 14f), dp(ctx, 16f), dp(ctx, 14f))
            setOnClickListener { onClick() }
        }

    fun title(ctx: Context, s: String, size: Float = 24f): TextView = TextView(ctx).apply {
        text = s
        textSize = size
        setTextColor(AMBER)
        typeface = CARTOON
        setShadowLayer(1f, dp(ctx, 2f).toFloat(), dp(ctx, 2f).toFloat(), INK)
        setPadding(0, dp(ctx, 18f), 0, dp(ctx, 8f))
    }

    fun label(ctx: Context, s: String, size: Float = 15f, color: Int = Color.WHITE): TextView = TextView(ctx).apply {
        text = s
        textSize = size
        setTextColor(color)
        gravity = Gravity.START
    }
}
