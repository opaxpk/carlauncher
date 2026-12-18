package pt.hugo.carlauncher

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlin.math.abs
import kotlin.math.max

/**
 * Teste para o "Oi Mercedes": grava 3 segundos do microfone que o Android do rádio vê e mede o volume.
 * Se ficar perto de zero enquanto falas, o microfone do carro só funciona nas chamadas.
 */
object MicTest {
    fun run(report: (String) -> Unit) {
        val rate = 16000
        val min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (min <= 0) { report("O rádio não tem nenhum microfone disponível para apps."); return }
        val rec = try {
            AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, max(min, rate))
        } catch (t: Throwable) { report("Não deu para abrir o microfone: ${t.message}"); return }
        if (rec.state != AudioRecord.STATE_INITIALIZED) { report("Não deu para abrir o microfone (falta a permissão?)."); rec.release(); return }
        val buf = ShortArray(rate / 10)
        var peak = 0; var sum = 0L; var n = 0L
        rec.startRecording()
        val end = System.currentTimeMillis() + 3000
        while (System.currentTimeMillis() < end) {
            val r = rec.read(buf, 0, buf.size)
            for (i in 0 until max(r, 0)) { val v = abs(buf[i].toInt()); peak = max(peak, v); sum += v; n++ }
            report("A ouvir… fala agora. Volume: " + "█".repeat((peak * 20 / 32767).coerceIn(0, 20)))
        }
        rec.stop(); rec.release()
        val avg = if (n > 0) sum / n else 0
        report(when {
            peak < 300 -> "Microfone em silêncio (pico $peak). O microfone do carro parece só funcionar nas chamadas: o \"Oi Mercedes\" não vai dar com ele."
            peak < 3000 -> "Microfone fraco (pico $peak, média $avg). Talvez dê, mas com falhas. Experimenta falar mais alto e repete."
            else -> "Microfone a funcionar (pico $peak, média $avg). O \"Oi Mercedes\" deve dar com este rádio."
        })
    }
}
