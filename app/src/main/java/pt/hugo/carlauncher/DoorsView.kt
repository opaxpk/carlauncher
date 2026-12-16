package pt.hugo.carlauncher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View

/**
 * Carro visto de cima, de frente para a esquerda (lado esquerdo do carro em cima).
 * Cada porta é um painel do lado do carro; aberta fica pintada a vermelho por inteiro e afastada,
 * para se ver de relance a conduzir.
 */
class DoorsView @JvmOverloads constructor(c: Context, a: AttributeSet? = null) : View(c, a) {
    private var doors = Doors()
    private val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c.getColor(R.color.body) }
    private val glass = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c.getColor(R.color.glass) }
    private val panel = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c.getColor(R.color.line) }
    private val open = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c.getColor(R.color.warn) }
    private val r = RectF()
    private val p = Path()

    fun set(d: Doors) { if (d != doors) { doors = d; invalidate() } }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val padX = w * 0.04f; val padY = h * 0.2f
        val l = padX; val t = padY; val rr = w - padX; val b = h - padY
        val bw = rr - l; val bh = b - t

        // Carroçaria e vidros.
        r.set(l, t, rr, b)
        cv.drawRoundRect(r, bh * 0.38f, bh * 0.38f, body)
        r.set(l + bw * 0.28f, t + bh * 0.16f, l + bw * 0.74f, b - bh * 0.16f)
        cv.drawRoundRect(r, bh * 0.12f, bh * 0.12f, glass)

        // Portas: frente de 28 % a 50 % do comprimento, trás de 51 % a 72 %.
        val f0 = l + bw * 0.28f; val f1 = l + bw * 0.50f
        val r0 = l + bw * 0.51f; val r1 = l + bw * 0.72f
        val th = bh * 0.14f // espessura do painel
        door(cv, f0, f1, t, th, top = true, isOpen = doors.fl)
        door(cv, r0, r1, t, th, top = true, isOpen = doors.rl)
        door(cv, f0, f1, b, th, top = false, isOpen = doors.fr)
        door(cv, r0, r1, b, th, top = false, isOpen = doors.rr)

        // Mala na traseira (à direita).
        val tx = rr - bw * 0.07f
        r.set(tx, t + bh * 0.18f, rr - bw * 0.01f, b - bh * 0.18f)
        if (doors.trunk) {
            r.offset(bw * 0.04f, 0f)
            cv.drawRoundRect(r, th, th, open)
        } else cv.drawRoundRect(r, th, th, panel)
    }

    /** Fechada: painel cinzento junto à carroçaria. Aberta: painel vermelho rodado para fora. */
    private fun door(cv: Canvas, x0: Float, x1: Float, edge: Float, th: Float, top: Boolean, isOpen: Boolean) {
        if (!isOpen) {
            r.set(x0 + th * 0.3f, if (top) edge else edge - th, x1 - th * 0.3f, if (top) edge + th else edge)
            cv.drawRoundRect(r, th / 2, th / 2, panel)
            return
        }
        // A dobradiça fica do lado da frente; a porta abre cerca de 35 graus para fora.
        val len = x1 - x0
        val dir = if (top) -1f else 1f
        val ex = x0 + len * 0.82f; val ey = edge + dir * len * 0.57f
        p.reset()
        p.moveTo(x0, edge)
        p.lineTo(ex, ey)
        p.lineTo(ex + th * 0.6f, ey - dir * th)
        p.lineTo(x0 + th, edge)
        p.close()
        cv.drawPath(p, open)
        // Abertura pintada no lado do carro, para a porta se ver mesmo com o desenho pequeno.
        r.set(x0, if (top) edge else edge - th, x1, if (top) edge + th else edge)
        cv.drawRect(r, open)
    }
}
