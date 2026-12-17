package pt.hugo.carlauncher

import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import java.lang.reflect.Method

/**
 * Lê os dados do carro do serviço "mcu" do rádio (android.mcu.McuManager), tal como a app
 * com.can.activity faz no ecrã "CarInfo":
 *  - RPC_GetMcuBaseInfo().getDeviceStatusInfo() dá velocidade, rotações, km, combustível, luzes, portas, mudança;
 *  - de 2 em 2 s envia o comando 152 [0x95, flags|4, 0, 0] para o microcontrolador manter os dados OBD a chegar.
 * Estas classes não fazem parte do Android normal, por isso tudo é feito por reflexão.
 */
class McuSource(private val ctx: Context) : CarSource {
    override val label = "Dados reais (MCU do rádio)"
    private val thread = HandlerThread("mcu").apply { start() }
    private val h = Handler(thread.looper)
    private var mgr: Any? = null
    private var getBase: Method? = null
    private var sendExt: Method? = null
    private var lastKeep = 0L
    private var errors = 0
    private var running = false

    companion object {
        /** Liberta o acesso às classes internas do sistema (funciona até ao Android 10). */
        fun unlockHiddenApi() {
            try {
                val forName = Class::class.java.getDeclaredMethod("forName", String::class.java)
                val getDeclared = Class::class.java.getDeclaredMethod(
                    "getDeclaredMethod", String::class.java, arrayOf<Class<*>>()::class.java
                )
                val vm = forName.invoke(null, "dalvik.system.VMRuntime") as Class<*>
                val getRuntime = getDeclared.invoke(vm, "getRuntime", null) as Method
                val setExempt = getDeclared.invoke(vm, "setHiddenApiExemptions", arrayOf(Array<String>::class.java)) as Method
                setExempt.invoke(getRuntime.invoke(null), arrayOf("L") as Any)
            } catch (_: Throwable) {}
        }

        private fun prop(key: String): Int = try {
            val c = Class.forName("android.os.SystemProperties")
            c.getMethod("getInt", String::class.java, Int::class.javaPrimitiveType).invoke(null, key, 0) as Int
        } catch (_: Throwable) { 0 }

        private fun num(o: Any?, name: String): Int? = try {
            when (val v = o!!.javaClass.getMethod(name).invoke(o)) {
                is Number -> v.toInt()
                is Boolean -> if (v) 1 else 0
                else -> null
            }
        } catch (_: Throwable) { null }
    }

    override fun start() {
        running = true
        h.post {
            try {
                unlockHiddenApi()
                val m = ctx.getSystemService("mcu") ?: throw IllegalStateException("serviço mcu não existe")
                mgr = m
                getBase = m.javaClass.getMethod("RPC_GetMcuBaseInfo")
                sendExt = m.javaClass.methods.firstOrNull { it.name == "RPC_SendExtendCmd" && it.parameterTypes.size == 3 }
                CarHub.raw("MCU ligado (${m.javaClass.name}).")
                h.post(poll)
            } catch (t: Throwable) {
                CarHub.raw("MCU falhou ao ligar: ${t.javaClass.simpleName}: ${t.message}")
                CarHub.fallbackToDemo(ctx)
            }
        }
    }

    override fun stop() {
        running = false
        h.removeCallbacksAndMessages(null)
        h.post { keepObd(false) }
        thread.quitSafely()
    }

    /** O mesmo byte que a app CarInfo envia: definições da câmara de marcha-atrás + bit 4 (OBD ligado). */
    private fun keepObd(on: Boolean) {
        val send = sendExt ?: return
        try {
            var b = 0
            if (prop("persist.sys.backcar_type") > 0) b = b or 1
            if (prop("persist.sys.backcar_mirror") > 0) b = b or 2
            when (prop("persist.sys.360_type")) { 1 -> b = b or 8; 2 -> b = b or 16 }
            if (prop("persist.sys.360_auto_show") == 1) b = b or 32
            if (prop("persist.sys.dyntrace_enable") == 0) b = b or 64
            if (prop("persist.sys.auto_front_cam") == 1) b = b or 128
            if (on) b = b or 4
            val data = byteArrayOf(0x95.toByte(), b.toByte(), 0, 0)
            send.invoke(mgr, 152, data, data.size)
        } catch (_: Throwable) {}
    }

    private var beltSeen = false
    private var lastDump = 0L

    /** Todos os campos do pacote de estado do rádio, para descobrir dados que ainda não usamos. */
    private fun dump(o: Any): String = try {
        o.javaClass.methods
            .filter { it.parameterCount == 0 && (it.name.startsWith("get") || it.name.startsWith("is")) && it.name != "getClass" }
            .sortedBy { it.name }
            .joinToString("\n") { m ->
                val v = try { m.invoke(o) } catch (t: Throwable) { "erro" }
                val text = when (v) {
                    is ByteArray -> v.joinToString(" ") { "%02X".format(it.toInt() and 0xff) }
                    is IntArray -> v.joinToString(" ")
                    is Byte -> "%d (0x%02X)".format(v.toInt(), v.toInt() and 0xff)
                    is Int -> "%d (0x%X)".format(v, v)
                    else -> v.toString()
                }
                m.name.removePrefix("get").removePrefix("m") + " = " + text
            }
    } catch (t: Throwable) { "Não deu para ler: ${t.message}" }

    private val poll = object : Runnable {
        override fun run() {
            if (!running) return
            val now = System.currentTimeMillis()
            if (now - lastKeep > 2000) { keepObd(true); lastKeep = now }
            try {
                val base = getBase!!.invoke(mgr)
                val st = base?.javaClass?.getMethod("getDeviceStatusInfo")?.invoke(base)
                if (st != null) {
                    val speed = num(st, "getmCarRate") ?: 0
                    val rpm = num(st, "getmEngineRate") ?: 0
                    val km = num(st, "getmMileage") ?: -1
                    val light = num(st, "getmLightStatus") ?: 0
                    val door = num(st, "getmDoorStatus") ?: 0
                    val io = num(st, "getmIOStatus") ?: 0
                    val gear = num(st, "getmGearStatus") ?: -1
                    val fuel = num(st, "getmGasLiter") ?: -1
                    // No carro do Hugo veio 104 numa garagem em dezembro: meio grau por unidade, a partir de −40 °C (= 12 °C; o quadrante dizia 12,5).
                    val tempRaw = num(st, "getmOutTemp")?.and(0xff) ?: 255
                    val lightValid = light and 0x80 == 0
                    // Só se confia no sinal do cinto depois de o ver ligado uma vez; se o rádio não o tiver,
                    // ficava sempre "por apertar".
                    if (io and 4 != 0) beltSeen = true
                    CarHub.post(
                        CarData(
                            speed = speed.coerceIn(0, 400),
                            rpm = rpm.coerceIn(0, 9999),
                            odometerKm = km,
                            left = lightValid && light and 4 != 0,
                            right = lightValid && light and 2 != 0,
                            doors = Doors(
                                fl = door and 0x80 != 0,
                                fr = door and 0x40 != 0,
                                rl = door and 0x20 != 0,
                                rr = door and 0x10 != 0,
                                trunk = door and 0x08 != 0,
                            ),
                            fuelL = if (fuel in 0..99) fuel else -1,
                            gear = gearName(gear),
                            brake = io and 2 != 0,
                            handbrake = io and 1 != 0,
                            // O rádio manda 0x40 com os faróis em automático e médios ligados; não separa médios de máximos.
                            lowBeam = light and (32 or 64) != 0,
                            highBeam = false,
                            outTemp = if (tempRaw in 1..254) tempRaw / 2f - 40f else null,
                            belt = if (beltSeen) io and 4 != 0 else null,
                            live = true,
                        )
                    )
                    CarHub.raw(
                        "MCU: velocidade=$speed rpm=$rpm km=$km luzes=0x%02X portas=0x%02X io=0x%02X mudança=$gear combustível=$fuel"
                            .format(light and 0xff, door and 0xff, io and 0xff)
                    )
                    if (now - lastDump > 1000) { CarHub.fields = dump(st); lastDump = now }
                    errors = 0
                }
            } catch (t: Throwable) {
                val cause = (t as? java.lang.reflect.InvocationTargetException)?.targetException ?: t
                CarHub.raw("MCU erro: ${cause.javaClass.simpleName}: ${cause.message}")
                if (++errors > 20) { CarHub.fallbackToDemo(ctx); return }
            }
            h.postDelayed(this, 250)
        }
    }

    /**
     * Mudança vinda do MCU. Numa caixa manual o MCU não sabe a mudança e manda sempre 0 ("P"),
     * por isso aí só se mostra a marcha-atrás (que o rádio conhece por causa da câmara).
     */
    private fun gearName(g: Int) =
        if (!Prefs.automatic) (if (g == 1) "R" else "")
        else when (g) { 0 -> "P"; 1 -> "R"; 2 -> "N"; 4 -> "D"; 5 -> "S"; 6 -> "M"; else -> "" }
}
