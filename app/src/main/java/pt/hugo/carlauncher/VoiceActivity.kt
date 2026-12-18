package pt.hugo.carlauncher

import android.app.Activity
import android.os.Bundle
import android.widget.Toast

/**
 * Recebe o pedido de "assistente de voz" do Android (por exemplo o botão de voz do volante,
 * se o rádio o passar ao Android) e abre a Siri do iPhone pelo mãos-livres. Não mostra nada.
 */
class VoiceActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Voice.panel(this)
        finish()
    }
}

object Voice {
    /** Abre o painel do "Oi Mercedes" já a ouvir (botão do ecrã inicial ou botão de voz). */
    fun panel(a: Activity) {
        a.startActivity(android.content.Intent(a, VoicePanelActivity::class.java).putExtra("manual", true)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP))
    }

    fun siri(a: Activity) {
        Hey.pause(30_000) // a Siri usa o microfone do carro pelo Bluetooth
        BtPhone.voiceAssistant(a) { err ->
            a.runOnUiThread { Toast.makeText(a.applicationContext, err ?: "Siri a ouvir…", Toast.LENGTH_SHORT).show() }
        }
    }
}
