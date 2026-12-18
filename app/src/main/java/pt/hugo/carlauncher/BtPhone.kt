package pt.hugo.carlauncher

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import android.content.Context

/**
 * Chamadas pelo telemóvel ligado por Bluetooth (perfil mãos-livres, HFP).
 * O rádio não tem app de telefone para o Android, por isso falamos diretamente com o
 * serviço de mãos-livres do sistema (classe interna BluetoothHeadsetClient).
 */
object BtPhone {
    private const val HEADSET_CLIENT = 16 // BluetoothProfile.HEADSET_CLIENT (interno)
    @Volatile private var proxy: BluetoothProfile? = null

    /** Liga ao serviço de mãos-livres e corre [then] quando estiver pronto (ou com null se falhar). */
    private fun withProxy(ctx: Context, then: (BluetoothProfile?) -> Unit) {
        proxy?.let { then(it); return }
        McuSource.unlockHiddenApi()
        val adapter = BluetoothAdapter.getDefaultAdapter() ?: return then(null)
        val ok = try {
            adapter.getProfileProxy(ctx.applicationContext, object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(profile: Int, p: BluetoothProfile) { proxy = p; then(p) }
                override fun onServiceDisconnected(profile: Int) { proxy = null }
            }, HEADSET_CLIENT)
        } catch (_: Throwable) { false }
        if (!ok) then(null)
    }

    private fun device(p: BluetoothProfile): BluetoothDevice? = try { p.connectedDevices.firstOrNull() } catch (_: Throwable) { null }

    private fun method(p: Any, name: String) = p.javaClass.methods.firstOrNull { it.name == name }

    /** Liga para [number]. Responde com null se correu bem, ou com o motivo da falha. */
    fun dial(ctx: Context, number: String, done: (String?) -> Unit) = withProxy(ctx) { p ->
        if (p == null) return@withProxy done("O serviço de mãos-livres do rádio não respondeu.")
        val dev = device(p) ?: return@withProxy done("Nenhum telemóvel ligado ao rádio por Bluetooth.")
        try {
            val r = method(p, "dial")!!.invoke(p, dev, number)
            done(if (r == null || r == false) "O telemóvel recusou a chamada." else null)
        } catch (t: Throwable) {
            done("Não deu para ligar: " + ((t as? java.lang.reflect.InvocationTargetException)?.targetException ?: t).message)
        }
    }

    /** Desliga todas as chamadas em curso. */
    fun hangUp(ctx: Context) = withProxy(ctx) { p ->
        if (p == null) return@withProxy
        val dev = device(p) ?: return@withProxy
        try {
            val calls = method(p, "getCurrentCalls")?.invoke(p, dev) as? List<*>
            val term = method(p, "terminateCall") ?: return@withProxy
            if (calls.isNullOrEmpty()) term.invoke(p, dev, null)
            else calls.forEach { term.invoke(p, dev, it) }
        } catch (_: Throwable) {}
    }

    /** Há alguma chamada em curso no telemóvel ligado? */
    fun inCall(): Boolean {
        val p = proxy ?: return false
        val dev = device(p) ?: return false
        return try { !(method(p, "getCurrentCalls")?.invoke(p, dev) as? List<*>).isNullOrEmpty() } catch (_: Throwable) { false }
    }

    /** Pede ao telemóvel para abrir o assistente de voz (a Siri, no iPhone). */
    fun voiceAssistant(ctx: Context, done: (String?) -> Unit) = withProxy(ctx) { p ->
        if (p == null) return@withProxy done("O serviço de mãos-livres do rádio não respondeu.")
        val dev = device(p) ?: return@withProxy done("Nenhum telemóvel ligado ao rádio por Bluetooth.")
        try {
            val r = method(p, "startVoiceRecognition")!!.invoke(p, dev)
            done(if (r == false) "O telemóvel não abriu o assistente." else null)
        } catch (t: Throwable) { done("Não deu: " + t.message) }
    }

    /** Atende a chamada que está a tocar. */
    fun accept(ctx: Context) = withProxy(ctx) { p ->
        val dev = p?.let { device(it) } ?: return@withProxy
        try { method(p, "acceptCall")?.invoke(p, dev, 0) } catch (_: Throwable) {}
    }

    /** Rejeita a chamada que está a tocar. */
    fun reject(ctx: Context) = withProxy(ctx) { p ->
        val dev = p?.let { device(it) } ?: return@withProxy
        try { method(p, "rejectCall")?.invoke(p, dev) } catch (_: Throwable) {}
    }

    /** Liga já ao serviço, para as chamadas a entrar serem vistas desde o arranque. */
    fun warmUp(ctx: Context) = withProxy(ctx) {}

    // Avisos do sistema sobre chamadas (constantes internas de BluetoothHeadsetClient).
    const val ACTION_CALL_CHANGED = "android.bluetooth.headsetclient.profile.action.AG_CALL_CHANGED"
    const val EXTRA_CALL = "android.bluetooth.headsetclient.extra.CALL"
    const val STATE_INCOMING = 4
    const val STATE_WAITING = 5
    const val STATE_TERMINATED = 7

    /** Estado e número de uma chamada vinda num aviso do sistema. */
    fun callInfo(call: Any?): Pair<Int, String>? = try {
        val c = call ?: return null
        val st = c.javaClass.getMethod("getState").invoke(c) as Int
        val num = c.javaClass.getMethod("getNumber").invoke(c) as? String ?: ""
        st to num
    } catch (_: Throwable) { null }
}
