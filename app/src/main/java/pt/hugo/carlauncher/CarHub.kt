package pt.hugo.carlauncher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import java.util.concurrent.CopyOnWriteArraySet
import kotlin.math.sin

interface CarSource {
    val label: String
    fun start()
    fun stop()
}

/** Ponto único de onde o ecrã e a barra flutuante leem os dados do carro. */
object CarHub {
    var data = CarData(); private set
    var sourceLabel = ""; private set
    /** Últimos extras recebidos pela fonte broadcast, para ajudar a descobrir as chaves. */
    var lastRaw = ""; private set
    /** Todos os campos que o rádio envia (só com a fonte MCU), para o Diagnóstico. */
    @Volatile var fields = ""

    private val listeners = CopyOnWriteArraySet<(CarData) -> Unit>()
    private val main = Handler(Looper.getMainLooper())
    private var source: CarSource? = null

    fun add(l: (CarData) -> Unit) { listeners.add(l); l(data) }
    fun remove(l: (CarData) -> Unit) { listeners.remove(l) }

    fun post(d: CarData) {
        main.post {
            data = d
            listeners.forEach { it(d) }
        }
    }

    fun raw(text: String) { lastRaw = text }

    /** Se a fonte real falhar, mostra dados de demonstração mas mantém a mensagem de erro. */
    fun fallbackToDemo(ctx: Context) {
        main.post {
            source?.stop()
            val s = DemoSource()
            source = s
            sourceLabel = "DEMO (MCU falhou, ver Definições)"
            s.start()
        }
    }

    fun start(ctx: Context) {
        source?.stop()
        val s: CarSource = when (Prefs.source) {
            "broadcast" -> BroadcastSource(ctx.applicationContext)
            "demo" -> DemoSource()
            else -> McuSource(ctx.applicationContext)
        }
        source = s
        sourceLabel = s.label
        data = CarData()
        s.start()
    }
}

/** Dados inventados para ver o ecrã a mexer enquanto não lemos o CAN. */
class DemoSource : CarSource {
    override val label = "Modo demonstração"
    private val h = Handler(Looper.getMainLooper())
    private var t = 0
    private val tick = object : Runnable {
        override fun run() {
            t++
            val sec = t / 10.0
            val speed = (60 + 45 * sin(sec / 6)).toInt().coerceAtLeast(0)
            val rpm = 900 + speed * 22 + ((sec * 3) % 1 * 300).toInt()
            val blinkOn = (t / 4) % 2 == 0
            val phase = (t / 100) % 4
            CarHub.post(
                CarData(
                    speed = speed,
                    rpm = rpm,
                    odometerKm = 184312 + t / 600,
                    left = phase == 1 && blinkOn,
                    right = phase == 3 && blinkOn,
                    doors = Doors(rr = phase == 2),
                    live = false,
                )
            )
            h.postDelayed(this, 100)
        }
    }

    override fun start() { h.post(tick) }
    override fun stop() { h.removeCallbacks(tick) }
}

/**
 * Ouve mensagens (broadcasts) que a app CAN do fabricante possa enviar.
 * As ações e as chaves dos extras escrevem-se nas definições, depois de as descobrirmos no rádio.
 */
class BroadcastSource(private val ctx: Context) : CarSource {
    override val label = "Broadcast do rádio"
    private var cur = CarData(live = true)

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val ex = i.extras ?: Bundle()
            CarHub.raw(i.action + "\n" + ex.keySet().joinToString("\n") { "$it = ${ex.get(it)}" })
            fun num(key: String): Number? {
                val k = Prefs.str(key)
                if (k.isEmpty() || !ex.containsKey(k)) return null
                return when (val v = ex.get(k)) {
                    is Number -> v
                    is Boolean -> if (v) 1 else 0
                    is String -> v.trim().toDoubleOrNull()
                    else -> null
                }
            }
            fun flag(key: String, old: Boolean) = num(key)?.let { it.toDouble() != 0.0 } ?: old
            val d = cur.doors
            cur = cur.copy(
                speed = num("bc_speed")?.toInt() ?: cur.speed,
                rpm = num("bc_rpm")?.toInt() ?: cur.rpm,
                odometerKm = num("bc_odo")?.toInt() ?: cur.odometerKm,
                left = flag("bc_left", cur.left),
                right = flag("bc_right", cur.right),
                doors = Doors(
                    fl = flag("bc_door_fl", d.fl),
                    fr = flag("bc_door_fr", d.fr),
                    rl = flag("bc_door_rl", d.rl),
                    rr = flag("bc_door_rr", d.rr),
                    trunk = flag("bc_trunk", d.trunk),
                ),
                live = true,
            )
            CarHub.post(cur)
        }
    }

    override fun start() {
        val actions = Prefs.str("bc_action").split(',').map { it.trim() }.filter { it.isNotEmpty() }
        if (actions.isEmpty()) return
        val f = IntentFilter()
        actions.forEach { f.addAction(it) }
        ctx.registerReceiver(receiver, f)
    }

    override fun stop() {
        try { ctx.unregisterReceiver(receiver) } catch (_: IllegalArgumentException) {}
    }
}
