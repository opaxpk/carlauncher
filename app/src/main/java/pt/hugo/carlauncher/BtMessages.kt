package pt.hugo.carlauncher

import android.app.PendingIntent
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import java.util.Locale
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Mensagens do telemóvel pelo perfil de mensagens do Bluetooth (MAP), como no ecrã da Mercedes.
 * No iPhone tem de estar ligado "Mostrar notificações" nas definições Bluetooth do rádio.
 * Usa a classe interna BluetoothMapClient do Android (perfil 18).
 */
object BtMessages {
    data class Msg(val name: String, val number: String, val text: String, val at: Long = System.currentTimeMillis())

    private const val MAP_CLIENT = 18
    private const val ACTION_RECEIVED = "android.bluetooth.mapmce.profile.action.MESSAGE_RECEIVED"
    private const val EXTRA_NAME = "android.bluetooth.mapmce.profile.extra.SENDER_CONTACT_NAME"
    private const val EXTRA_URI = "android.bluetooth.mapmce.profile.extra.SENDER_CONTACT_URI"

    @Volatile private var proxy: BluetoothProfile? = null
    private val listeners = CopyOnWriteArraySet<(Msg) -> Unit>()
    private val main = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    /** Últimas mensagens recebidas, a mais recente primeiro (só enquanto o rádio estiver ligado). */
    val recent = ArrayDeque<Msg>()
    /** Estado do perfil para o Diagnóstico. */
    @Volatile var status = "Ainda não verificado."

    fun add(l: (Msg) -> Unit) { listeners.add(l) }
    fun remove(l: (Msg) -> Unit) { listeners.remove(l) }

    fun start(ctx: Context) {
        val app = ctx.applicationContext
        McuSource.unlockHiddenApi()
        app.registerReceiver(object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                val number = (i.getStringExtra(EXTRA_URI) ?: "").removePrefix("tel:")
                val name = i.getStringExtra(EXTRA_NAME)?.ifBlank { null } ?: number.ifBlank { "Mensagem" }
                val text = i.getStringExtra(Intent.EXTRA_TEXT) ?: ""
                val m = Msg(name, number, text)
                recent.addFirst(m); while (recent.size > 20) recent.removeLast()
                status = "A funcionar: última mensagem de $name."
                main.post { listeners.forEach { it(m) } }
            }
        }, IntentFilter(ACTION_RECEIVED))
        try {
            BluetoothAdapter.getDefaultAdapter()?.getProfileProxy(app, object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(profile: Int, p: BluetoothProfile) {
                    proxy = p
                    val devs = try { p.connectedDevices } catch (_: Throwable) { emptyList<BluetoothDevice>() }
                    status = if (devs.isEmpty()) "O rádio tem o perfil de mensagens, mas o telemóvel não está ligado a ele. No iPhone: Bluetooth › (i) do rádio › Mostrar notificações."
                    else "Ligado ao telemóvel. À espera de mensagens."
                }
                override fun onServiceDisconnected(profile: Int) { proxy = null }
            }, MAP_CLIENT).let { ok -> if (ok != true) status = "Este rádio não tem o perfil de mensagens (MAP) ligado." }
        } catch (t: Throwable) { status = "Este rádio não deixa usar o perfil de mensagens: ${t.message}" }
    }

    /** Envia uma resposta curta pelo telemóvel. Devolve null se correu bem, ou o motivo da falha. */
    fun reply(ctx: Context, number: String, text: String): String? {
        val p = proxy ?: return "O perfil de mensagens não está ligado."
        val dev = try { p.connectedDevices.firstOrNull() } catch (_: Throwable) { null } ?: return "Nenhum telemóvel ligado."
        if (number.isBlank()) return "Não sei o número de quem mandou."
        return try {
            val m = p.javaClass.methods.first { it.name == "sendMessage" && it.parameterTypes.size == 5 }
            val ok = m.invoke(p, dev, arrayOf(Uri.parse("tel:$number")), text, null as PendingIntent?, null as PendingIntent?)
            if (ok == false) "O telemóvel não aceitou a resposta." else null
        } catch (t: Throwable) { "Não deu para responder: ${t.message}" }
    }

    /** Lê a mensagem em voz alta com a voz portuguesa do rádio (se houver uma instalada). */
    fun speak(ctx: Context, m: Msg) {
        val say = "Mensagem de ${m.name}. ${m.text}"
        val t = tts
        if (t != null && ttsReady) { t.speak(say, TextToSpeech.QUEUE_FLUSH, null, "msg"); return }
        tts = TextToSpeech(ctx.applicationContext) { st ->
            ttsReady = st == TextToSpeech.SUCCESS
            if (ttsReady) {
                tts?.language = Locale("pt", "PT")
                tts?.speak(say, TextToSpeech.QUEUE_FLUSH, null, "msg")
            }
        }
    }
}
