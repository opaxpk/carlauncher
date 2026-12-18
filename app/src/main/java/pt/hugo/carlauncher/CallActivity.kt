package pt.hugo.carlauncher

import android.app.Activity
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** Ecrã simples durante uma chamada feita pelo Carlauncher: nome, tempo e botão de desligar. */
class CallActivity : Activity() {
    private val h = Handler(Looper.getMainLooper())
    private val start = SystemClock.elapsedRealtime()
    private lateinit var time: TextView
    private var seenCall = false

    private val tick = object : Runnable {
        override fun run() {
            val s = (SystemClock.elapsedRealtime() - start) / 1000
            time.text = "%d:%02d".format(s / 60, s % 60)
            // Fecha sozinho quando a chamada acaba no telemóvel.
            if (BtPhone.inCall()) seenCall = true else if (seenCall || s > 45) { finish(); return }
            h.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val d = { v: Int -> Ui.dp(this, v) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(getColor(R.color.bg))
        }
        root.addView(TextView(this).apply {
            text = intent.getStringExtra("name") ?: ""
            textSize = Ui.XL; typeface = Typeface.DEFAULT_BOLD; setTextColor(getColor(R.color.ink))
        })
        root.addView(TextView(this).apply {
            text = intent.getStringExtra("number") ?: ""
            textSize = Ui.L; setTextColor(getColor(R.color.mute))
        })
        time = TextView(this).apply { textSize = Ui.L; setTextColor(getColor(R.color.acc)); setPadding(0, d(8), 0, d(32)) }
        root.addView(time)
        // Chamada a entrar: botões Atender e Rejeitar; atendida, fica só o Desligar.
        if (intent.getBooleanExtra("incoming", false)) {
            val row = LinearLayout(this).apply { gravity = Gravity.CENTER }
            row.addView(ImageView(this).apply {
                setImageResource(R.drawable.ic_phone); rotation = 135f
                setColorFilter(getColor(R.color.ink)); setBackgroundResource(R.drawable.btn_hangup)
                scaleType = ImageView.ScaleType.CENTER; contentDescription = "Rejeitar"
                setOnClickListener { BtPhone.reject(this@CallActivity); finish() }
            }, LinearLayout.LayoutParams(d(80), d(80)).apply { marginEnd = d(48) })
            row.addView(ImageView(this).apply {
                setImageResource(R.drawable.ic_phone)
                setColorFilter(getColor(R.color.onAcc)); setBackgroundResource(R.drawable.btn_call)
                scaleType = ImageView.ScaleType.CENTER; contentDescription = "Atender"
                setOnClickListener { BtPhone.accept(this@CallActivity); row.visibility = android.view.View.GONE; hang.visibility = android.view.View.VISIBLE }
            }, LinearLayout.LayoutParams(d(80), d(80)))
            root.addView(row)
        }
        root.addView(hang, LinearLayout.LayoutParams(d(80), d(80)))
        if (intent.getBooleanExtra("incoming", false)) hang.visibility = android.view.View.GONE
        setContentView(root)
        h.post(tick)
    }

    private val hang by lazy {
        ImageView(this).apply {
            setImageResource(R.drawable.ic_phone)
            rotation = 135f
            setColorFilter(getColor(R.color.ink))
            setBackgroundResource(R.drawable.btn_hangup)
            scaleType = ImageView.ScaleType.CENTER
            contentDescription = "Desligar"
            setOnClickListener { BtPhone.hangUp(this@CallActivity); finish() }
        }
    }

    override fun onDestroy() { h.removeCallbacks(tick); super.onDestroy() }
}
