package pt.hugo.carlauncher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View

/** Carro visto de cima, de frente para a esquerda. Portas abertas aparecem a vermelho e afastadas. */
class DoorsView @JvmOverloads constructor(c: Context, a: AttributeSet? = null) : View(c, a) {
    private var doors = Doors()
    private val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#2A3038") }
    private val glass = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1B2027") }
    private val open = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FF5A4E"); strokeCap = Paint.Cap.ROUND; style = Paint.Style.STROKE
    }
    private val r = RectF()

    fun set(d: Doors) { if (d != doors) { doors = d; invalidate() } }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val pad = h * 0.2f
        val l = pad; val t = pad; val rr = w - pad; val b = h - pad
        val bh = b - t
        r.set(l, t, rr, b)
        cv.drawRoundRect(r, bh * 0.4f, bh * 0.4f, body)
        val cw = rr - l
        r.set(l + cw * 0.3f, t + bh * 0.15f, l + cw * 0.72f, b - bh * 0.15f)
        cv.drawRoundRect(r, bh * 0.12f, bh * 0.12f, glass)

        open.strokeWidth = h * 0.07f
        val front = l + cw * 0.3f; val mid = l + cw * 0.5f; val back = l + cw * 0.72f
        val o = h * 0.18f
        // Lado esquerdo do carro fica em cima (vista de cima, frente para a esquerda).
        if (doors.fl) cv.drawLine(front, t, front + (mid - front) * 0.8f, t - o, open)
        if (doors.rl) cv.drawLine(mid, t, mid + (back - mid) * 0.8f, t - o, open)
        if (doors.fr) cv.drawLine(front, b, front + (mid - front) * 0.8f, b + o, open)
        if (doors.rr) cv.drawLine(mid, b, mid + (back - mid) * 0.8f, b + o, open)
        if (doors.trunk) cv.drawLine(rr, t + bh * 0.2f, rr, b - bh * 0.2f, open)
    }
}
