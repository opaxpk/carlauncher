package pt.hugo.carlauncher

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.SeekBar
import android.widget.TextView
import android.view.GestureDetector
import android.view.MotionEvent
import kotlin.math.abs
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    // Peças que existem em todos os temas.
    private lateinit var doors: DoorsView
    private lateinit var doorText: TextView
    private lateinit var art: ImageView
    private lateinit var title: TextView
    private lateinit var artist: TextView
    private lateinit var access: TextView
    private lateinit var progress: SeekBar
    private lateinit var play: ImageButton
    private lateinit var clock: TextView

    // Peças que só alguns temas têm (ficam a null nos outros).
    private var gauge: GaugeView? = null
    private var rpmGauge: GaugeView? = null
    private var odo: TextView? = null
    private var source: TextView? = null
    private var pos: TextView? = null
    private var dur: TextView? = null
    private var date: TextView? = null
    private var carplaySub: TextView? = null
    private var gear: TextView? = null
    private var carStatus: TextView? = null
    private var sigLeft: ImageView? = null
    private var sigRight: ImageView? = null
    private var bigSpeed: TextView? = null
    private var bigRpm: TextView? = null
    private var navText: TextView? = null

    // Só no tema Mapa.
    private var mapPanel: MapPanel? = null
    private var mapInfo: View? = null
    private var mapSpeed: TextView? = null
    private var mapRpm: TextView? = null
    private var mapDoors: TextView? = null
    private var mapLeft: ImageView? = null
    private var mapRight: ImageView? = null
    private var expand: TextView? = null

    private val h = Handler(Looper.getMainLooper())
    private val pt = Locale("pt", "PT")
    private var dragging = false
    private var layoutId = 0
    private lateinit var swipe: GestureDetector

    private val carListener: (CarData) -> Unit = { d ->
        gauge?.set(d)
        rpmGauge?.set(d)
        doors.set(d.doors)
        doorText.text = d.doors.describe()
        doorText.setTextColor(getColor(if (d.doors.any) R.color.warn else R.color.mute))
        odo?.text = listOfNotNull(
            if (d.odometerKm >= 0) "Total %,d km".format(pt, d.odometerKm) else null,
            if (d.fuelL >= 0) "${d.fuelL} L" else null,
            d.outTemp?.let { "%.1f °C lá fora".format(pt, it) },
            if (gear == null) d.gear.ifEmpty { null } else null,
        ).joinToString(" · ")
        gear?.text = d.gear
        carStatus?.let { renderStatus(it, d) }
        signal(sigLeft, d.left); signal(sigRight, d.right)
        signal(mapLeft, d.left); signal(mapRight, d.right)
        bigSpeed?.text = d.speed.toString()
        bigRpm?.text = android.text.SpannableString("km/h · " + "%,d rpm".format(pt, d.rpm)).apply {
            setSpan(android.text.style.ForegroundColorSpan(getColor(R.color.mute)), 0, 6, 0)
        }
        mapSpeed?.text = d.speed.toString()
        mapRpm?.text = "%,d rpm".format(pt, d.rpm)
        mapDoors?.let { it.text = d.doors.describe(); Ui.hide(it, !d.doors.any) }
        source?.let {
            // No tema Mínimo não há mostrador: aí o aviso DEMO aparece neste texto.
            if (bigSpeed != null) { it.text = if (d.live) "" else "DEMO · dados inventados"; Ui.hide(it, d.live) }
            else { it.text = if (d.live) CarHub.sourceLabel else ""; Ui.hide(it, !d.live) }
        }
    }

    /** Travões, faróis e cinto numa linha; desaparece quando não há nada a dizer. */
    private fun renderStatus(v: TextView, d: CarData) {
        val parts = listOfNotNull(
            if (d.belt == false) "Cinto por apertar" to R.color.warn else null,
            if (d.handbrake) "Travão de mão" to R.color.warn else null,
            if (d.brake) "Travão" to R.color.mute else null,
            if (d.highBeam) "Máximos" to R.color.acc else if (d.lowBeam) "Faróis ligados" to R.color.ok else null,
        )
        val sb = android.text.SpannableStringBuilder()
        parts.forEachIndexed { i, (t, c) ->
            if (i > 0) sb.append("  ·  ")
            val s = sb.length
            sb.append(t)
            sb.setSpan(android.text.style.ForegroundColorSpan(getColor(c)), s, sb.length, 0)
        }
        v.text = sb
        Ui.hide(v, parts.isEmpty())
    }

    private fun signal(v: ImageView?, on: Boolean) = v?.setColorFilter(getColor(if (on) R.color.ok else R.color.off))

    private val mediaListener: (MediaHub.Now) -> Unit = { n -> renderMedia(n) }

    private val ticker = object : Runnable {
        override fun run() {
            val now = Date()
            clock.text = SimpleDateFormat("HH:mm", pt).format(now)
            date?.text = SimpleDateFormat("EEEE, d MMM", pt).format(now)
            updateProgress()
            h.postDelayed(this, 500)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val theme = Themes.current()
        setContentView(theme.layout)
        layoutId = theme.layout
        doors = findViewById(R.id.doors)
        doorText = findViewById(R.id.doorText)
        art = findViewById(R.id.art)
        title = findViewById(R.id.title)
        artist = findViewById(R.id.artist)
        access = findViewById(R.id.access)
        progress = findViewById(R.id.progress)
        play = findViewById(R.id.play)
        clock = findViewById(R.id.clock)

        gauge = findViewById(R.id.gauge)
        rpmGauge = findViewById(R.id.rpmGauge)
        odo = findViewById(R.id.odo)
        source = findViewById(R.id.source)
        pos = findViewById(R.id.pos)
        dur = findViewById(R.id.dur)
        date = findViewById(R.id.date)
        carplaySub = findViewById(R.id.carplaySub)
        gear = findViewById(R.id.gear)
        carStatus = findViewById(R.id.carStatus)
        sigLeft = findViewById(R.id.sigLeft)
        sigRight = findViewById(R.id.sigRight)
        bigSpeed = findViewById(R.id.bigSpeed)
        bigRpm = findViewById(R.id.bigRpm)
        navText = findViewById<View>(R.id.map) as? TextView

        findViewById<android.widget.FrameLayout>(R.id.mapHolder)?.let { holder ->
            mapInfo = findViewById(R.id.mapInfo)
            mapSpeed = findViewById(R.id.mapSpeed)
            mapRpm = findViewById(R.id.mapRpm)
            mapDoors = findViewById(R.id.mapDoors)
            mapLeft = findViewById(R.id.mapLeft)
            mapRight = findViewById(R.id.mapRight)
            expand = findViewById(R.id.expand)
            (holder.parent as View).clipToOutline = true
            val mp = MapPanel(this, holder)
            mapPanel = mp
            if (mp.hasPermission()) mp.enableLocation()
            findViewById<View>(R.id.recenter).setOnClickListener { mp.recenter() }
            expand?.setOnClickListener { setFullMap(!Prefs.bool("map_full")) }
            setFullMap(Prefs.bool("map_full"))
        }

        play.setOnClickListener { MediaHub.playPause(this) }
        findViewById<View>(R.id.next).setOnClickListener { MediaHub.next(this) }
        findViewById<View>(R.id.prev).setOnClickListener { MediaHub.prev(this) }
        scanButton(findViewById(R.id.fwd15), true)
        scanButton(findViewById(R.id.back15), false)
        access.setOnClickListener { SysScreens.openNotificationAccess(this) }

        progress.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) {
                if (fromUser) pos?.text = fmt(p.toLong())
            }
            override fun onStartTrackingTouch(s: SeekBar) { dragging = true }
            override fun onStopTrackingTouch(s: SeekBar) {
                dragging = false
                MediaHub.seekTo(s.progress.toLong())
            }
        })

        findViewById<View>(R.id.carplay)?.apply {
            setOnClickListener {
                if (Prefs.carplayApp.isEmpty()) pick("carplay")
                else Apps.open(this@MainActivity, Prefs.carplayApp)
            }
            setOnLongClickListener { pick("carplay"); true }
        }
        findViewById<View>(R.id.map)?.apply {
            setOnClickListener {
                val pkg = mapPackage()
                if (pkg == null) pick("map") else Apps.open(this@MainActivity, pkg)
            }
            setOnLongClickListener { pick("map"); true }
        }
        findViewById<View>(R.id.bt)?.apply {
            setOnClickListener {
                if (Prefs.bluetoothApp.isEmpty()) pick("bt")
                else Apps.open(this@MainActivity, Prefs.bluetoothApp)
            }
            setOnLongClickListener { pick("bt"); true }
        }
        findViewById<View>(R.id.mediaCard)?.setOnLongClickListener {
            if (Prefs.bluetoothApp.isNotEmpty()) Apps.open(this, Prefs.bluetoothApp); true
        }
        findViewById<View>(R.id.siri)?.apply {
            setOnClickListener { Voice.panel(this@MainActivity) }
            setOnLongClickListener { Voice.siri(this@MainActivity); true }
        }
        findViewById<View>(R.id.phone).setOnClickListener { startActivity(Intent(this, PhoneActivity::class.java)) }
        findViewById<View>(R.id.apps).setOnClickListener { startActivity(Intent(this, AppsActivity::class.java)) }
        findViewById<View>(R.id.settings).setOnClickListener { startActivity(Intent(this, SettingsActivity::class.java)) }

        // Permissões em falta: localização (mapa) e mensagens (ler e responder pelo Bluetooth).
        val need = listOf(
            android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION,
            android.Manifest.permission.RECEIVE_SMS, android.Manifest.permission.SEND_SMS,
        ).filter { checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED }
        if (need.isNotEmpty()) requestPermissions(need.toTypedArray(), 2)

        // Deslizar o dedo para o lado troca de tema (no tema Mapa, fora do mapa, que se arrasta).
        swipe = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                val start = e1 ?: return false
                if (overMap(start)) return false
                val dx = e2.x - start.x; val dy = e2.y - start.y
                if (abs(dx) < Ui.dp(this@MainActivity, 120) || abs(dx) < abs(dy) * 2 || abs(vx) < 600) return false
                switchTheme(if (dx < 0) 1 else -1)
                return true
            }
        })
    }

    /** Botões de voz (volante ou teclado do rádio, se chegarem ao Android) abrem a Siri. */
    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent): Boolean {
        Hey.lastKey = android.view.KeyEvent.keyCodeToString(keyCode)
        if (keyCode == android.view.KeyEvent.KEYCODE_VOICE_ASSIST || keyCode == android.view.KeyEvent.KEYCODE_ASSIST ||
            keyCode == android.view.KeyEvent.KEYCODE_SEARCH) { Voice.panel(this); return true }
        return super.onKeyDown(keyCode, event)
    }

    // ----- mensagens -----

    private var banner: View? = null
    private val hideBanner = Runnable { banner?.let { (it.parent as? android.view.ViewGroup)?.removeView(it) }; banner = null }
    private val messageListener: (BtMessages.Msg) -> Unit = { m -> showMessage(m) }

    /** Faixa por cima do ecrã com a mensagem nova, botão para ouvir e respostas rápidas. */
    private fun showMessage(m: BtMessages.Msg) {
        hideBanner.run()
        if (Prefs.readMessages) BtMessages.speak(this, m)
        val d = { v: Int -> Ui.dp(this, v) }
        val card = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.scrim)
            setPadding(d(20), d(14), d(20), d(14))
            elevation = d(8).toFloat()
        }
        card.addView(TextView(this).apply {
            text = m.name; textSize = Ui.L; typeface = android.graphics.Typeface.DEFAULT_BOLD; setTextColor(getColor(R.color.ink))
        })
        card.addView(TextView(this).apply {
            text = m.text; textSize = Ui.M; setTextColor(getColor(R.color.mute)); maxLines = 3
            ellipsize = android.text.TextUtils.TruncateAt.END
        })
        val row = android.widget.LinearLayout(this).apply { setPadding(0, d(10), 0, 0) }
        fun chip(t: String, accent: Boolean = false, onClick: () -> Unit) = row.addView(TextView(this).apply {
            text = t; textSize = Ui.M; typeface = android.graphics.Typeface.DEFAULT_BOLD; setTextColor(getColor(R.color.ink))
            gravity = android.view.Gravity.CENTER
            setBackgroundResource(if (accent) R.drawable.tile_accent else R.drawable.btn_text)
            setPadding(d(16), 0, d(16), 0)
            setOnClickListener { onClick() }
        }, android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.WRAP_CONTENT, d(56)).apply { marginEnd = d(8) })
        fun send(t: String) {
            val err = BtMessages.reply(this, m.number, t)
            android.widget.Toast.makeText(this, err ?: "Resposta enviada", android.widget.Toast.LENGTH_SHORT).show()
            hideBanner.run()
        }
        chip("Ouvir", true) { BtMessages.speak(this, m) }
        Prefs.quickReplies.forEach { r -> chip(r) { send(r) } }
        chip("Fechar") { hideBanner.run() }
        card.addView(row)
        val root = findViewById<android.widget.FrameLayout>(android.R.id.content)
        root.addView(card, android.widget.FrameLayout.LayoutParams(
            android.view.ViewGroup.LayoutParams.WRAP_CONTENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
            android.view.Gravity.TOP or android.view.Gravity.CENTER_HORIZONTAL).apply { topMargin = d(16) })
        banner = card
        h.removeCallbacks(hideBanner)
        h.postDelayed(hideBanner, 25_000)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (::swipe.isInitialized && swipe.onTouchEvent(ev)) {
            ev.action = MotionEvent.ACTION_CANCEL
            super.dispatchTouchEvent(ev)
            return true
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun overMap(e: MotionEvent): Boolean {
        val holder = findViewById<View>(R.id.mapHolder) ?: return false
        val loc = IntArray(2); holder.getLocationOnScreen(loc)
        return e.rawX >= loc[0] && e.rawX <= loc[0] + holder.width && e.rawY >= loc[1] && e.rawY <= loc[1] + holder.height
    }

    private fun switchTheme(step: Int) {
        val all = Themes.all
        val i = all.indexOf(Themes.current())
        val next = all[(i + step + all.size) % all.size]
        Prefs.theme = next.id
        android.widget.Toast.makeText(this, "Tema " + next.label, android.widget.Toast.LENGTH_SHORT).show()
        recreate()
    }

    /**
     * Se a sessão deixar saltar (ex.: Spotify no próprio rádio), um toque salta 15 s.
     * Por Bluetooth não deixa: aí o botão funciona como avanço rápido enquanto estiver premido,
     * e um toque curto avança durante 2 s.
     */
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private fun scanButton(b: View, forward: Boolean) {
        var downAt = 0L
        val stop = Runnable { MediaHub.scanStop(this) }
        b.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    v.isPressed = true
                    h.removeCallbacks(stop)
                    if (MediaHub.canSeek()) MediaHub.skipBy(this, if (forward) 15_000 else -15_000)
                    else { downAt = android.os.SystemClock.uptimeMillis(); MediaHub.scanStart(this, forward) }
                }
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    if (downAt != 0L) {
                        val held = android.os.SystemClock.uptimeMillis() - downAt
                        downAt = 0L
                        if (held < 400) h.postDelayed(stop, 2000) else stop.run()
                    }
                }
            }
            true
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        if (requestCode == 2) mapPanel?.enableLocation()
    }

    /** Mapa no seu canto ou em ecrã inteiro (com velocidade e rotações por cima). */
    private fun setFullMap(full: Boolean) {
        Prefs.put("map_full", full)
        findViewById<View>(R.id.carPanel).visibility = if (full) View.GONE else View.VISIBLE
        findViewById<View>(R.id.sideCol).visibility = if (full) View.GONE else View.VISIBLE
        mapInfo?.visibility = if (full) View.VISIBLE else View.GONE
        expand?.text = if (full) "Reduzir" else "Ecrã inteiro"
        expand?.setCompoundDrawablesRelativeWithIntrinsicBounds(
            if (full) R.drawable.ic_fullscreen_exit else R.drawable.ic_fullscreen, 0, 0, 0)
    }

    /** App de mapa escolhida, ou o Google Maps / Waze se estiverem instalados. */
    private fun mapPackage(): String? {
        if (Prefs.mapApp.isNotEmpty()) return Prefs.mapApp
        return listOf("com.google.android.apps.maps", "com.waze", "com.here.app.maps", "net.osmand")
            .firstOrNull { packageManager.getLaunchIntentForPackage(it) != null }
    }

    private fun pick(target: String) {
        startActivity(Intent(this, AppsActivity::class.java).putExtra(AppsActivity.PICK, target))
    }

    override fun onResume() {
        super.onResume()
        if (Themes.current().layout != layoutId) { recreate(); return }
        mapPanel?.onResume()
        MediaHub.refresh(this)
        CarHub.add(carListener)
        MediaHub.add(mediaListener)
        BtMessages.add(messageListener)
        navText?.text = if (mapPackage() == null) "Escolher app de mapas" else "Navegar"
        // O atalho do CarPlay só aparece se houver uma app escolhida e se estiver ligado nas Definições.
        findViewById<View>(R.id.carplay)?.let { Ui.hide(it, Prefs.carplayApp.isEmpty() || !Prefs.carplayHome) }
        carplaySub?.text = if (Prefs.carplayApp.isEmpty()) "" else Apps.label(this, Prefs.carplayApp)
        mapPanel?.headingUp = Prefs.mapHeadingUp
        h.post(ticker)
    }

    override fun onPause() {
        mapPanel?.onPause()
        CarHub.remove(carListener)
        MediaHub.remove(mediaListener)
        BtMessages.remove(messageListener)
        h.removeCallbacks(ticker)
        super.onPause()
    }

    // Um launcher não fecha com o botão de voltar.
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {}

    private fun renderMedia(n: MediaHub.Now) {
        access.visibility = if (MediaHub.hasAccess) View.GONE else View.VISIBLE
        title.text = n.title ?: if (n.app != null) "A tocar" else "Nada a tocar"
        artist.text = n.artist ?: if (n.app != null) Apps.label(this, n.app) else "Liga o iPhone por Bluetooth"
        if (n.art != null) {
            art.setImageBitmap(n.art); art.setPadding(0, 0, 0, 0)
        } else {
            art.setImageResource(R.drawable.ic_music)
            val p = art.layoutParams.width * 2 / 9 // ícone a meio da capa, em qualquer tamanho
            art.setPadding(p, p, p, p)
        }
        play.setImageResource(if (n.playing) R.drawable.ic_pause else R.drawable.ic_play)
        updateProgress()
    }

    private fun updateProgress() {
        if (dragging) return
        val d = MediaHub.now.duration
        val p = MediaHub.position()
        if (d > 0 && p >= 0) {
            progress.visibility = View.VISIBLE
            progress.isEnabled = MediaHub.canSeek()
            progress.max = d.toInt()
            progress.progress = p.coerceAtMost(d).toInt()
            pos?.text = fmt(p)
            dur?.text = fmt(d)
        } else {
            progress.visibility = View.INVISIBLE
            pos?.text = ""; dur?.text = ""
        }
    }

    private fun fmt(ms: Long): String {
        val s = ms / 1000
        return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60)
        else "%d:%02d".format(s / 60, s % 60)
    }
}
