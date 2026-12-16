package pt.hugo.carlauncher

import android.app.Activity
import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** Peças partilhadas pelos ecrãs, para todos terem o mesmo cabeçalho, cores e escala de letra. */
object Ui {
    // Escala de letra (sp): 12, 14, 16, 20, 28, 40.
    const val XS = 12f
    const val S = 14f
    const val M = 16f
    const val L = 20f
    const val XL = 28f
    const val XXL = 40f

    fun dp(c: Context, v: Int) = (v * c.resources.displayMetrics.density).toInt()
    fun color(c: Context, id: Int) = c.getColor(id)

    /** Cabeçalho de 56 dp: seta para voltar, título a 20 sp e, à direita, o que for preciso. */
    fun header(a: Activity, title: String, onBack: () -> Unit = { a.finish() }): LinearLayout {
        val bar = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(a, 56)
        }
        bar.addView(ImageView(a).apply {
            setImageResource(R.drawable.ic_back)
            setBackgroundResource(R.drawable.btn_round)
            scaleType = ImageView.ScaleType.CENTER
            contentDescription = "Voltar"
            setOnClickListener { onBack() }
        }, LinearLayout.LayoutParams(dp(a, 56), dp(a, 56)))
        bar.addView(TextView(a).apply {
            text = title
            textSize = L
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(color(a, R.color.ink))
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(dp(a, 16), 0, dp(a, 8), 0)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        return bar
    }

    /** Etiqueta de estado verde (sim) ou vermelha (não). */
    fun chip(c: Context, label: String, ok: Boolean) = TextView(c).apply {
        text = (if (ok) "✓  " else "✕  ") + label
        textSize = S
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(color(c, if (ok) R.color.ok else R.color.warn))
        setBackgroundResource(if (ok) R.drawable.chip_ok else R.drawable.chip_warn)
        setPadding(dp(c, 12), dp(c, 6), dp(c, 12), dp(c, 6))
    }

    fun hide(v: View, hidden: Boolean) { v.visibility = if (hidden) View.GONE else View.VISIBLE }
}
