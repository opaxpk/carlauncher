package pt.hugo.carlauncher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import kotlin.math.min

/** Mostrador de velocidade (arco exterior) e rotações (arco interior), com os piscas nos cantos. */
class GaugeView @JvmOverloads constructor(c: Context, a: AttributeSet? = null) : View(c, a) {
    var speed = 0
    var rpm = 0
    var left = false
    var right = false
    var maxSpeed = 220
    var maxRpm = 5000
    var live = true

    private val dp = resources.displayMetrics.density
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; color = c.getColor(R.color.line)
    }
    private val arc = Paint(track).apply { color = c.getColor(R.color.acc) }
    private val rpmArc = Paint(track).apply { color = c.getColor(R.color.ink) }
    private val big = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = c.getColor(R.color.ink); textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
    }
    private val small = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = c.getColor(R.color.mute); textAlign = Paint.Align.CENTER
    }
    private val rpmText = Paint(small).apply { color = c.getColor(R.color.acc); typeface = Typeface.DEFAULT_BOLD }
    private val arrowOn = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c.getColor(R.color.ok) }
    private val arrowOff = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c.getColor(R.color.off) }
    private val tick = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c.getColor(R.color.hint); textAlign = Paint.Align.CENTER }
    private val demoBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33FF5A4E }
    private val demoText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = c.getColor(R.color.warn); textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD
    }
    private val rect = RectF()
    private val path = Path()

    fun set(d: CarData) {
        speed = d.speed; rpm = d.rpm; left = d.left; right = d.right; live = d.live
        invalidate()
    }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val size = min(w, h * 1.25f)
        val stroke = size * 0.055f
        val r = size / 2 - stroke * 2f // espaço à volta para as marcas 0, 100 e 200
        val cx = w / 2
        val cy = h / 2 + r * 0.12f
        val start = 150f; val sweep = 240f

        track.strokeWidth = stroke; arc.strokeWidth = stroke
        rect.set(cx - r, cy - r, cx + r, cy + r)
        cv.drawArc(rect, start, sweep, false, track)
        cv.drawArc(rect, start, sweep * (speed.coerceIn(0, maxSpeed) / maxSpeed.toFloat()).coerceAtLeast(0.004f), false, arc)

        val r2 = r - stroke * 1.6f
        val s2 = stroke * 0.45f
        track.strokeWidth = s2; rpmArc.strokeWidth = s2
        rect.set(cx - r2, cy - r2, cx + r2, cy + r2)
        cv.drawArc(rect, start, sweep, false, track)
        rpmArc.color = context.getColor(if (rpm > maxRpm * 0.85) R.color.warn else R.color.ink)
        cv.drawArc(rect, start, sweep * (rpm.coerceIn(0, maxRpm) / maxRpm.toFloat()).coerceAtLeast(0.004f), false, rpmArc)

        big.textSize = r * 0.62f
        cv.drawText(speed.toString(), cx, cy + big.textSize * 0.3f, big)
        small.textSize = r * 0.14f
        cv.drawText("km/h", cx, cy + big.textSize * 0.3f + small.textSize * 1.4f, small)
        rpmText.textSize = r * 0.16f
        cv.drawText("%,d rpm".format(rpm).replace(',', ' '), cx, cy + r * 0.78f, rpmText)

        // Marcas de velocidade (0, 100, 200) no arco de fora e de rotações (0 e 5k rpm) no de dentro.
        tick.textSize = 12 * resources.displayMetrics.scaledDensity
        val rt = r + stroke * 1.3f
        for (v in intArrayOf(0, 100, 200)) {
            val ang = Math.toRadians((start + sweep * v / maxSpeed).toDouble())
            val tx = cx + (rt * Math.cos(ang)).toFloat()
            val ty = cy + (rt * Math.sin(ang)).toFloat() + tick.textSize * 0.35f
            cv.drawText(v.toString(), tx, ty, tick)
        }
        for (v in intArrayOf(0, 5)) {
            val ang = Math.toRadians((start + sweep * v * 1000f / maxRpm).toDouble())
            val ri = r2 - s2 * 3f
            cv.drawText(if (v == 0) "0" else "${v}k rpm", cx + (ri * Math.cos(ang)).toFloat(), cy + (ri * Math.sin(ang)).toFloat() + tick.textSize * 0.35f, tick)
        }

        // Etiqueta curta quando os dados são inventados.
        if (!live) {
            demoText.textSize = 12 * resources.displayMetrics.scaledDensity
            val tw = demoText.measureText("DEMO") / 2 + 10 * dp
            val ty = cy - big.textSize * 0.55f
            rect.set(cx - tw, ty - demoText.textSize - 4 * dp, cx + tw, ty + 6 * dp)
            cv.drawRoundRect(rect, 10 * dp, 10 * dp, demoBg)
            cv.drawText("DEMO", cx, ty, demoText)
        }

        val a = size * 0.08f
        arrow(cv, a * 0.6f, a, a, true, if (left) arrowOn else arrowOff)
        arrow(cv, w - a * 0.6f, a, a, false, if (right) arrowOn else arrowOff)
    }

    private fun arrow(cv: Canvas, x: Float, y: Float, s: Float, pointsLeft: Boolean, p: Paint) {
        val d = if (pointsLeft) 1 else -1
        path.reset()
        path.moveTo(x, y)
        path.lineTo(x + d * s, y - s * 0.7f)
        path.lineTo(x + d * s, y - s * 0.3f)
        path.lineTo(x + d * s * 1.9f, y - s * 0.3f)
        path.lineTo(x + d * s * 1.9f, y + s * 0.3f)
        path.lineTo(x + d * s, y + s * 0.3f)
        path.lineTo(x + d * s, y + s * 0.7f)
        path.close()
        cv.drawPath(path, p)
    }

    init { minimumHeight = (120 * dp).toInt() }
}
