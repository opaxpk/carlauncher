package pt.hugo.carlauncher

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/** Voz portuguesa do rádio, partilhada pelas mensagens e pelo "Oi Mercedes". */
object Speaker {
    private var tts: TextToSpeech? = null
    private var ready = false
    private val pending = ArrayList<String>()

    /** Enquanto fala, o "Oi Mercedes" ignora o microfone para não se ouvir a si próprio. */
    @Volatile var speaking = false
        private set
    @Volatile var lastEnd = 0L
        private set

    fun say(ctx: Context, text: String) {
        val t = tts
        if (t != null && ready) { speakNow(t, text); return }
        pending.add(text)
        if (t != null) return
        tts = TextToSpeech(ctx.applicationContext) { st ->
            ready = st == TextToSpeech.SUCCESS
            val e = tts ?: return@TextToSpeech
            if (!ready) { pending.clear(); return@TextToSpeech }
            e.language = Locale("pt", "PT")
            e.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) { speaking = true }
                override fun onDone(id: String?) { speaking = false; lastEnd = System.currentTimeMillis() }
                @Deprecated("Deprecated in Java")
                override fun onError(id: String?) { speaking = false; lastEnd = System.currentTimeMillis() }
            })
            pending.forEach { speakNow(e, it) }
            pending.clear()
        }
    }

    private fun speakNow(t: TextToSpeech, text: String) {
        speaking = true
        t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "say")
    }
}
