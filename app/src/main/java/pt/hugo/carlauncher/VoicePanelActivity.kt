package pt.hugo.carlauncher

import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** Painel do "Oi Mercedes": mostra o que se ouviu, o que vai fazer, e deixa cancelar. */
class VoicePanelActivity : Activity() {
    private val h = Handler(Looper.getMainLooper())
    private lateinit var title: TextView
    private lateinit var sub: TextView
    private lateinit var label: TextView
    private lateinit var chips: LinearLayout
    private var pending: Commands.Action? = null
    private val close = Runnable { finish() }
    private val run = Runnable { pending?.let { execute(it) }; pending = null }

    private fun dp(v: Int) = Ui.dp(this, v)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = FrameLayout(this).apply {
            setBackgroundColor(0xCC05080C.toInt())
            setOnClickListener { cancel() }
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.card)
            setPadding(dp(32), dp(28), dp(32), dp(24))
            isClickable = true
        }
        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        top.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_mic)
            setColorFilter(getColor(R.color.onAcc))
            scaleType = ImageView.ScaleType.CENTER
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(getColor(R.color.acc)) }
            setOnClickListener { Hey.listenNow(); listening() }
            contentDescription = "Ouvir outra vez"
        }, LinearLayout.LayoutParams(dp(80), dp(80)))
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(24), 0, 0, 0) }
        title = TextView(this).apply { textSize = Ui.XL; typeface = Typeface.DEFAULT_BOLD; setTextColor(getColor(R.color.ink)) }
        sub = TextView(this).apply { textSize = Ui.M; setTextColor(getColor(R.color.mute)) }
        texts.addView(title); texts.addView(sub)
        top.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        card.addView(top)
        label = TextView(this).apply { textSize = Ui.S; setTextColor(getColor(R.color.hint)); setPadding(0, dp(20), 0, dp(4)) }
        card.addView(label)
        chips = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        card.addView(chips)
        card.addView(TextView(this).apply {
            text = "Cancelar"; textSize = Ui.M; typeface = Typeface.DEFAULT_BOLD; setTextColor(getColor(R.color.ink))
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.btn_text)
            setPadding(dp(24), 0, dp(24), 0)
            setOnClickListener { cancel() }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(56)).apply { gravity = Gravity.END; topMargin = dp(8) })
        root.addView(card, FrameLayout.LayoutParams(dp(820), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        setContentView(root)
        start(intent)
    }

    /** Aberto à mão (botão): começa logo a ouvir, sem precisar de "Oi Mercedes". */
    private fun start(i: Intent?) {
        listening()
        if (i?.getBooleanExtra("manual", false) != true) return
        if (!Hey.running) {
            title.text = "O \"Oi Mercedes\" está desligado"
            sub.text = "Liga-o em Definições › Telefone, mensagens e voz. Manter premido o botão abre a Siri."
            chips.removeAllViews(); label.text = ""
            h.postDelayed(close, 6000)
            return
        }
        sub.text = "Fala agora"
        Hey.listenNow()
        Speaker.say(this, "Sim?")
    }

    private fun listening() {
        h.removeCallbacks(close); h.removeCallbacks(run); pending = null
        title.text = "Sim? Estou a ouvir…"
        sub.text = "Disseste \"Oi Mercedes\""
        showChips("Podes dizer:", listOf("\"Liga à Mãe\"", "\"Manda mensagem ao João a dizer estou a chegar\"",
            "\"Próxima música\"  ·  \"Pausa\"  ·  \"Tema Mínimo\"  ·  \"Siri\""))
    }

    private fun showChips(lab: String, items: List<String>) {
        label.text = lab
        chips.removeAllViews()
        items.forEach { t ->
            chips.addView(TextView(this).apply {
                text = t; textSize = Ui.M; typeface = Typeface.DEFAULT_BOLD; setTextColor(getColor(R.color.ink))
                setBackgroundResource(R.drawable.btn_text)
                setPadding(dp(16), dp(10), dp(16), dp(10))
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
        }
    }

    private val listener: (Hey.Event) -> Unit = { e ->
        when (e) {
            is Hey.Event.Woke -> listening()
            is Hey.Event.Partial -> { title.text = "\"${e.text}\"" }
            is Hey.Event.Heard -> heard(e.text)
            is Hey.Event.Nothing -> { title.text = "Não ouvi nada"; sub.text = "Diz \"Oi Mercedes\" quando precisares."; chips.removeAllViews(); label.text = ""; h.postDelayed(close, 2500) }
            is Hey.Event.Cancel -> cancel()
        }
    }

    private fun heard(text: String) {
        val a = Commands.parse(this, text)
        title.text = "\"$text\""
        when {
            a is Commands.Action.Unknown -> {
                sub.text = a.title
                showChips("Experimenta:", listOf("\"Liga à Mãe\"", "\"Siri\" para pedir ao iPhone"))
                Speaker.say(this, a.title)
                h.postDelayed(close, 5000)
            }
            a.confirm -> {
                pending = a
                sub.text = "A fazer em 2 s… diz \"Cancelar\" para parar"
                showChips("Vou fazer:", listOf(a.title))
                Hey.listenForCancel(2500)
                h.postDelayed(run, 2500)
            }
            else -> {
                showChips("Vou fazer:", listOf(a.title))
                sub.text = ""
                execute(a)
            }
        }
    }

    private fun execute(a: Commands.Action) {
        Hey.backToWake()
        when (a) {
            is Commands.Action.Call -> {
                Speaker.say(this, "A ligar a ${a.name}")
                BtPhone.dial(this, a.number) { err ->
                    runOnUiThread {
                        if (err == null) startActivity(Intent(this, CallActivity::class.java).putExtra("number", a.number).putExtra("name", a.name))
                        else { sub.text = err; Speaker.say(this, "Não deu para ligar.") }
                    }
                }
                h.postDelayed(close, 1500)
            }
            is Commands.Action.Message -> {
                val err = BtMessages.reply(this, a.number, a.text)
                sub.text = err ?: "Mensagem enviada."
                Speaker.say(this, if (err == null) "Mensagem enviada" else "Não deu para enviar a mensagem.")
                h.postDelayed(close, if (err == null) 1500 else 5000)
            }
            is Commands.Action.ReadMessages -> {
                val m = BtMessages.recent.lastOrNull()
                if (m == null) { sub.text = "Não há mensagens novas."; Speaker.say(this, "Não há mensagens novas.") }
                else BtMessages.speak(this, m)
                h.postDelayed(close, 3000)
            }
            is Commands.Action.Next -> { MediaHub.next(this); h.postDelayed(close, 1000) }
            is Commands.Action.Prev -> { MediaHub.prev(this); h.postDelayed(close, 1000) }
            is Commands.Action.PlayPause -> { MediaHub.playPause(this); h.postDelayed(close, 1000) }
            is Commands.Action.Map -> {
                val pkg = Prefs.mapApp.ifEmpty {
                    listOf("com.google.android.apps.maps", "com.waze", "com.here.app.maps", "net.osmand")
                        .firstOrNull { packageManager.getLaunchIntentForPackage(it) != null } ?: ""
                }
                if (pkg.isEmpty() || !Apps.open(this, pkg)) home()
                finish()
            }
            is Commands.Action.Home -> { home(); finish() }
            is Commands.Action.Theme -> { Prefs.theme = a.id; home(); finish() }
            is Commands.Action.Siri -> {
                Hey.pause(30_000)
                Voice.siri(this)
                h.postDelayed(close, 1000)
            }
            is Commands.Action.Unknown -> finish()
        }
    }

    private fun home() = startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK))

    private fun cancel() {
        h.removeCallbacks(run); pending = null
        Hey.backToWake()
        finish()
    }

    override fun onNewIntent(intent: Intent?) { super.onNewIntent(intent); start(intent) }
    override fun onStart() { super.onStart(); Hey.ui = listener }
    override fun onDestroy() {
        if (Hey.ui === listener) Hey.ui = null
        h.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
