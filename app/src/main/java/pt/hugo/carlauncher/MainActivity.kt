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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var gauge: GaugeView
    private lateinit var doors: DoorsView
    private lateinit var doorText: TextView
    private lateinit var odo: TextView
    private lateinit var source: TextView
    private lateinit var art: ImageView
    private lateinit var title: TextView
    private lateinit var artist: TextView
    private lateinit var access: TextView
    private lateinit var progress: SeekBar
    private lateinit var pos: TextView
    private lateinit var dur: TextView
    private lateinit var play: ImageButton
    private lateinit var clock: TextView
    private lateinit var date: TextView
    private lateinit var carplaySub: TextView

    private lateinit var mapPanel: MapPanel
    private lateinit var mapInfo: View
    private lateinit var mapSpeed: TextView
    private lateinit var mapRpm: TextView
    private lateinit var mapDoors: TextView
    private lateinit var mapLeft: ImageView
    private lateinit var mapRight: ImageView
    private lateinit var expand: TextView
    private lateinit var navText: TextView
    private val h = Handler(Looper.getMainLooper())
    private val pt = Locale("pt", "PT")
    private var dragging = false

    private val carListener: (CarData) -> Unit = { d ->
        gauge.set(d)
        doors.set(d.doors)
        doorText.text = d.doors.describe()
        doorText.setTextColor(getColor(if (d.doors.any) R.color.warn else R.color.mute))
        odo.text = listOfNotNull(
            if (d.odometerKm >= 0) "Total %,d km".format(pt, d.odometerKm) else null,
            if (d.fuelL >= 0) "${d.fuelL} L" else null,
            d.gear.ifEmpty { null },
            if (d.handbrake) "Travão de mão" else null,
        ).joinToString(" · ")
        if (::mapInfo.isInitialized) {
            mapSpeed.text = d.speed.toString()
            mapRpm.text = "%,d rpm".format(pt, d.rpm)
            mapLeft.setColorFilter(getColor(if (d.left) R.color.ok else R.color.off))
            mapRight.setColorFilter(getColor(if (d.right) R.color.ok else R.color.off))
            mapDoors.text = d.doors.describe()
            Ui.hide(mapDoors, !d.doors.any)
        }
        // Com dados reais diz de onde vêm; em demonstração o aviso "DEMO" aparece no próprio mostrador.
        source.text = if (d.live) CarHub.sourceLabel else ""
        Ui.hide(source, !d.live)
    }

    private val mediaListener: (MediaHub.Now) -> Unit = { n -> renderMedia(n) }

    private val ticker = object : Runnable {
        override fun run() {
            val now = Date()
            clock.text = SimpleDateFormat("HH:mm", pt).format(now)
            date.text = SimpleDateFormat("EEE, d MMM", pt).format(now)
            updateProgress()
            h.postDelayed(this, 500)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        gauge = findViewById(R.id.gauge)
        doors = findViewById(R.id.doors)
        doorText = findViewById(R.id.doorText)
        odo = findViewById(R.id.odo)
        source = findViewById(R.id.source)
        art = findViewById(R.id.art)
        title = findViewById(R.id.title)
        artist = findViewById(R.id.artist)
        access = findViewById(R.id.access)
        progress = findViewById(R.id.progress)
        pos = findViewById(R.id.pos)
        dur = findViewById(R.id.dur)
        play = findViewById(R.id.play)
        clock = findViewById(R.id.clock)
        date = findViewById(R.id.date)
        carplaySub = findViewById(R.id.carplaySub)

        mapInfo = findViewById(R.id.mapInfo)
        mapSpeed = findViewById(R.id.mapSpeed)
        mapRpm = findViewById(R.id.mapRpm)
        mapDoors = findViewById(R.id.mapDoors)
        mapLeft = findViewById(R.id.mapLeft)
        mapRight = findViewById(R.id.mapRight)
        expand = findViewById(R.id.expand)
        navText = findViewById(R.id.map)
        (findViewById<View>(R.id.mapHolder).parent as View).clipToOutline = true
        mapPanel = MapPanel(this, findViewById(R.id.mapHolder))
        if (mapPanel.hasPermission()) mapPanel.enableLocation()
        else requestPermissions(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION), 2)
        findViewById<View>(R.id.recenter).setOnClickListener { mapPanel.recenter() }
        expand.setOnClickListener { setFullMap(!Prefs.bool("map_full")) }
        setFullMap(Prefs.bool("map_full"))

        play.setOnClickListener { MediaHub.playPause(this) }
        findViewById<View>(R.id.next).setOnClickListener { MediaHub.next(this) }
        findViewById<View>(R.id.prev).setOnClickListener { MediaHub.prev(this) }
        scanButton(findViewById(R.id.fwd15), true)
        scanButton(findViewById(R.id.back15), false)
        access.setOnClickListener { SysScreens.openNotificationAccess(this) }

        progress.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) {
                if (fromUser) pos.text = fmt(p.toLong())
            }
            override fun onStartTrackingTouch(s: SeekBar) { dragging = true }
            override fun onStopTrackingTouch(s: SeekBar) {
                dragging = false
                MediaHub.seekTo(s.progress.toLong())
            }
        })

        findViewById<View>(R.id.carplay).apply {
            setOnClickListener {
                if (Prefs.carplayApp.isEmpty()) pick("carplay")
                else Apps.open(this@MainActivity, Prefs.carplayApp)
            }
            setOnLongClickListener { pick("carplay"); true }
        }
        findViewById<View>(R.id.map).apply {
            setOnClickListener {
                val pkg = mapPackage()
                if (pkg == null) pick("map") else Apps.open(this@MainActivity, pkg)
            }
            setOnLongClickListener { pick("map"); true }
        }
        findViewById<View>(R.id.bt).apply {
            setOnClickListener {
                if (Prefs.bluetoothApp.isEmpty()) pick("bt")
                else Apps.open(this@MainActivity, Prefs.bluetoothApp)
            }
            setOnLongClickListener { pick("bt"); true }
        }
        findViewById<View>(R.id.mediaCard).setOnLongClickListener {
            if (Prefs.bluetoothApp.isNotEmpty()) Apps.open(this, Prefs.bluetoothApp); true
        }
        findViewById<View>(R.id.phone).setOnClickListener { startActivity(Intent(this, PhoneActivity::class.java)) }
        findViewById<View>(R.id.apps).setOnClickListener { startActivity(Intent(this, AppsActivity::class.java)) }
        findViewById<View>(R.id.settings).setOnClickListener { startActivity(Intent(this, SettingsActivity::class.java)) }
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
        if (requestCode == 2) mapPanel.enableLocation()
    }

    /** Mapa no seu canto ou em ecrã inteiro (com velocidade e rotações por cima). */
    private fun setFullMap(full: Boolean) {
        Prefs.put("map_full", full)
        findViewById<View>(R.id.carPanel).visibility = if (full) View.GONE else View.VISIBLE
        findViewById<View>(R.id.sideCol).visibility = if (full) View.GONE else View.VISIBLE
        mapInfo.visibility = if (full) View.VISIBLE else View.GONE
        expand.text = if (full) "Reduzir" else "Ecrã inteiro"
        expand.setCompoundDrawablesRelativeWithIntrinsicBounds(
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
        mapPanel.onResume()
        MediaHub.refresh(this)
        CarHub.add(carListener)
        MediaHub.add(mediaListener)
        navText.text = if (mapPackage() == null) "Escolher app de mapas" else "Navegar"
        // O carro não tem CarPlay de origem: o atalho só aparece se houver uma app escolhida nas Definições.
        Ui.hide(findViewById(R.id.carplay), Prefs.carplayApp.isEmpty())
        carplaySub.text = if (Prefs.carplayApp.isEmpty()) "" else Apps.label(this, Prefs.carplayApp)
        mapPanel.headingUp = Prefs.mapHeadingUp
        h.post(ticker)
    }

    override fun onPause() {
        mapPanel.onPause()
        CarHub.remove(carListener)
        MediaHub.remove(mediaListener)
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
            val p = (14 * resources.displayMetrics.density).toInt()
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
            pos.text = fmt(p)
            dur.text = fmt(d)
        } else {
            progress.visibility = View.INVISIBLE
            pos.text = ""; dur.text = ""
        }
    }

    private fun fmt(ms: Long): String {
        val s = ms / 1000
        return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60)
        else "%d:%02d".format(s / 60, s % 60)
    }
}
