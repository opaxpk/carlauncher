package pt.hugo.carlauncher

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Barra fina por cima das outras apps (CarPlay, Waze, etc.) com velocidade, rotações, piscas e portas.
 * Toque na barra para voltar ao launcher.
 */
class OverlayService : Service() {
    private var wm: WindowManager? = null
    private var bar: LinearLayout? = null
    private lateinit var left: TextView
    private lateinit var right: TextView
    private lateinit var speed: TextView
    private lateinit var rpm: TextView
    private lateinit var door: TextView
    private val listener: (CarData) -> Unit = { render(it) }

    companion object {
        private var instance: OverlayService? = null
        private var wantVisible = false

        fun allowed(ctx: Context) = Settings.canDrawOverlays(ctx)

        fun show(ctx: Context, visible: Boolean) {
            wantVisible = visible && Prefs.overlay && allowed(ctx)
            val inst = instance
            if (inst != null) inst.apply()
            else if (wantVisible) {
                try { ctx.startService(Intent(ctx, OverlayService::class.java)) } catch (_: Exception) {}
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        build()
        CarHub.add(listener)
        apply()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        apply()
        return START_STICKY
    }

    override fun onDestroy() {
        CarHub.remove(listener)
        bar?.let { try { wm?.removeView(it) } catch (_: Exception) {} }
        bar = null
        instance = null
        super.onDestroy()
    }

    private fun tv(size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        textSize = size
        setTextColor(getColor(color))
        if (bold) typeface = Typeface.DEFAULT_BOLD
        setPadding(dp(10), 0, dp(10), 0)
        gravity = Gravity.CENTER_VERTICAL
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun build() {
        val b = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                setColor(0xE60B0D10.toInt()) // fundo escuro a 90 %
                cornerRadius = dp(20).toFloat()
            }
            setPadding(dp(6), 0, dp(6), 0)
        }
        left = tv(Ui.L, R.color.off, true).apply { text = "◀" }
        speed = tv(Ui.L, R.color.ink, true)
        rpm = tv(Ui.M, R.color.acc, true)
        door = tv(Ui.M, R.color.warn, true)
        right = tv(Ui.L, R.color.off, true).apply { text = "▶" }
        listOf(left, speed, rpm, door, right).forEach { b.addView(it) }
        bar = b

        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            dp(40),
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            // Canto superior esquerdo por defeito, para não tapar o título das apps; pode ser arrastada.
            gravity = Gravity.TOP or Gravity.START
            x = Prefs.str("overlay_x").toIntOrNull() ?: dp(8)
            y = Prefs.str("overlay_y").toIntOrNull() ?: dp(8)
        }
        drag(b, lp)
        try { wm?.addView(b, lp) } catch (_: Exception) { stopSelf() }
    }

    /** Arrastar com o dedo muda o sítio (e fica guardado); um toque abre o launcher. */
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private fun drag(v: View, lp: WindowManager.LayoutParams) {
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var moved = false
        v.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY; startX = lp.x; startY = lp.y; moved = false
                }
                android.view.MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX; val dy = e.rawY - downY
                    if (moved || dx * dx + dy * dy > dp(8) * dp(8)) {
                        moved = true
                        lp.x = (startX + dx).toInt().coerceAtLeast(0)
                        lp.y = (startY + dy).toInt().coerceAtLeast(0)
                        try { wm?.updateViewLayout(v, lp) } catch (_: Exception) {}
                    }
                }
                android.view.MotionEvent.ACTION_UP -> {
                    if (moved) {
                        Prefs.put("overlay_x", lp.x.toString()); Prefs.put("overlay_y", lp.y.toString())
                    } else {
                        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
            }
            true
        }
    }

    private fun apply() {
        bar?.visibility = if (wantVisible) View.VISIBLE else View.GONE
    }

    private fun render(d: CarData) {
        if (bar == null) return
        speed.text = (if (d.live) "" else "DEMO  ") + "${d.speed} km/h"
        rpm.text = "${d.rpm} rpm"
        door.text = if (d.doors.any) d.doors.describe() else ""
        door.visibility = if (d.doors.any) View.VISIBLE else View.GONE
        left.setTextColor(getColor(if (d.left) R.color.ok else R.color.off))
        right.setTextColor(getColor(if (d.right) R.color.ok else R.color.off))
    }
}
