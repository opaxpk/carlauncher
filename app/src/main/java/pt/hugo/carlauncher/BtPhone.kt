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
}
