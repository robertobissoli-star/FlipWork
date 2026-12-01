package it.poliziescogso

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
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

    /**
     * Da Android 15 le app disegnano sotto le barre di sistema e il foro della fotocamera.
     * Aggiunge al padding della vista lo spazio occupato da barre e foro.
     * cutoutOnly = true: considera solo il foro (schermate di gioco a tutto schermo).
     */
    fun applySafeInsets(view: View, cutoutOnly: Boolean = false) {
        val l0 = view.paddingLeft
        val t0 = view.paddingTop
        val r0 = view.paddingRight
        val b0 = view.paddingBottom
        view.setOnApplyWindowInsetsListener { v, insets ->
            var l = 0; var t = 0; var r = 0; var b = 0
            if (Build.VERSION.SDK_INT >= 30) {
                val types = if (cutoutOnly) WindowInsets.Type.displayCutout()
                else WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
                val i = insets.getInsets(types)
                l = i.left; t = i.top; r = i.right; b = i.bottom
            } else {
                if (!cutoutOnly) {
                    @Suppress("DEPRECATION")
                    run { l = insets.systemWindowInsetLeft; t = insets.systemWindowInsetTop; r = insets.systemWindowInsetRight; b = insets.systemWindowInsetBottom }
                }
                if (Build.VERSION.SDK_INT >= 28) {
                    insets.displayCutout?.let {
                        l = maxOf(l, it.safeInsetLeft); t = maxOf(t, it.safeInsetTop)
                        r = maxOf(r, it.safeInsetRight); b = maxOf(b, it.safeInsetBottom)
                    }
                }
            }
            v.setPadding(l0 + l, t0 + t, r0 + r, b0 + b)
            insets
        }
        view.requestApplyInsets()
    }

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
