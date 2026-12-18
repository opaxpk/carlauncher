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
        Voice.siri(this)
        finish()
    }
}

object Voice {
    fun siri(a: Activity) {
        Hey.pause(30_000) // a Siri usa o microfone do carro pelo Bluetooth
        BtPhone.voiceAssistant(a) { err ->
            a.runOnUiThread { Toast.makeText(a.applicationContext, err ?: "Siri a ouvir…", Toast.LENGTH_SHORT).show() }
        }
    }
}
