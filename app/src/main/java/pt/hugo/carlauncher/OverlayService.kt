package pt.hugo.carlauncher

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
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

    private fun tv(size: Float, color: String, bold: Boolean = false) = TextView(this).apply {
        textSize = size
        setTextColor(Color.parseColor(color))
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
                setColor(Color.parseColor("#E60B0D10"))
                cornerRadius = dp(14).toFloat()
            }
            setPadding(dp(6), 0, dp(6), 0)
            setOnClickListener {
                startActivity(Intent(this@OverlayService, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
        left = tv(20f, "#22282F", true).apply { text = "◀" }
        speed = tv(22f, "#E9EDF1", true)
        rpm = tv(17f, "#5CC8FF", true)
        door = tv(15f, "#FF5A4E", true)
        right = tv(20f, "#22282F", true).apply { text = "▶" }
        listOf(left, speed, rpm, door, right).forEach { b.addView(it) }
        bar = b

        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            dp(44),
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(4)
        }
        try { wm?.addView(b, lp) } catch (_: Exception) { stopSelf() }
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
        left.setTextColor(Color.parseColor(if (d.left) "#3DDC84" else "#22282F"))
        right.setTextColor(Color.parseColor(if (d.right) "#3DDC84" else "#22282F"))
    }
}
