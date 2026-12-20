package pt.hugo.carlauncher

import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import org.vosk.LibVosk
import org.vosk.LogLevel
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.Normalizer
import java.util.zip.ZipInputStream
import kotlin.concurrent.thread

/**
 * "Oi Mercedes": ouve o microfone do rádio sem internet (Vosk, modelo pequeno de português)
 * e, quando ouve a frase, passa o pedido seguinte ao painel de voz.
 */
object Hey {
    // Primeiro do GitHub (o mesmo sítio do APK); se falhar, do site do Vosk.
    private val MODEL_URLS = listOf(
        "https://github.com/opaxpk/carlauncher/releases/download/latest/vosk-pt.zip",
        "https://alphacephei.com/vosk/models/vosk-model-small-pt-0.3.zip",
    )
    private val MODEL_PARTS = setOf("am", "conf", "graph", "ivector", "rescore", "rnnlm")
    private const val RATE = 16000

    sealed class Event {
        object Woke : Event()
        class Partial(val text: String) : Event()
        class Heard(val text: String) : Event()
        object Nothing : Event()
        object Cancel : Event()
    }

    private enum class Mode { WAKE, COMMAND, CONFIRM }

    private val main = Handler(Looper.getMainLooper())
    @Volatile private var mode = Mode.WAKE
    @Volatile private var modeUntil = 0L
    @Volatile var running = false
        private set
    @Volatile private var pausedUntil = 0L
    private var worker: Thread? = null

    /** O painel de voz regista-se aqui para receber o que se ouve. */
    @Volatile var ui: ((Event) -> Unit)? = null

    /** Estado para as Definições. */
    @Volatile var status = "Desligado."
    /** Última frase ouvida (ajuda a perceber como o rádio ouve "Oi Mercedes"). */
    @Volatile var lastHeard = ""
    /** Último erro ao descarregar a voz (fica visível nas Definições). */
    @Volatile var downloadError = ""
    /** O que está a ouvir agora e o volume do microfone (0 a 20), para as Definições. */
    @Volatile var live = ""
    /** Último botão físico que chegou ao Carlauncher (para descobrir o botão de voz do volante). */
    @Volatile var lastKey = ""
    @Volatile var level = 0
    @Volatile var frames = 0L

    fun modelDir(ctx: Context) = File(ctx.filesDir, "vosk-pt")
    /** O modelo pequeno de português usa o formato antigo (final.mdl na raiz); os novos têm am/final.mdl. */
    private fun isModel(dir: File) = File(dir, "final.mdl").isFile || File(dir, "am/final.mdl").isFile
    fun hasModel(ctx: Context) = isModel(modelDir(ctx))

    /** Descarrega e descomprime o modelo de português (cerca de 30 MB), uma só vez. */
    fun download(ctx: Context, progress: (String) -> Unit, done: (String?) -> Unit) = thread(name = "vosk-download") {
        val errors = ArrayList<String>()
        for (u in MODEL_URLS) {
            val err = fetch(ctx, u, progress)
            if (err == null) { downloadError = ""; main.post { done(null) }; return@thread }
            errors.add(err)
        }
        downloadError = "Não deu para descarregar a voz: " + errors.joinToString("; ") + ". Liga o hotspot do iPhone e tenta outra vez."
        main.post { done(downloadError) }
    }

    private fun fetch(ctx: Context, from: String, progress: (String) -> Unit): String? {
        val tmp = File(ctx.filesDir, "vosk-tmp")
        try {
            tmp.deleteRecursively(); tmp.mkdirs()
            var url = URL(from)
            var conn: HttpURLConnection
            var hops = 0
            while (true) {
                conn = url.openConnection() as HttpURLConnection
                conn.instanceFollowRedirects = false
                conn.connectTimeout = 15000; conn.readTimeout = 30000
                val code = conn.responseCode
                if (code in 300..399 && hops++ < 5) { url = URL(url, conn.getHeaderField("Location")); conn.disconnect(); continue }
                if (code != 200) throw Exception("o servidor respondeu $code")
                break
            }
            val total = conn.contentLengthLong.coerceAtLeast(1)
            var read = 0L
            var lastPct = -1
            val counting = object : java.io.FilterInputStream(conn.inputStream) {
                override fun read(b: ByteArray, off: Int, len: Int): Int {
                    val n = super.read(b, off, len)
                    if (n > 0) {
                        read += n
                        val pct = (read * 100 / total).toInt()
                        if (pct != lastPct) { lastPct = pct; main.post { progress("A descarregar a voz portuguesa: $pct %") } }
                    }
                    return n
                }
            }
            ZipInputStream(counting.buffered()).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    // Tira a pasta de cima do zip (vosk-model-small-pt-0.3/...), se houver.
                    val name = e.name.trimStart('/')
                    val first = name.substringBefore('/')
                    val rel = if (first in MODEL_PARTS || !name.contains('/')) name else name.substringAfter('/')
                    if (rel.isEmpty() || rel.contains("..")) continue
                    val out = File(tmp, rel)
                    if (e.isDirectory) { out.mkdirs(); continue }
                    out.parentFile?.mkdirs()
                    out.outputStream().use { zip.copyTo(it) }
                }
            }
            if (!isModel(tmp))
                throw Exception("o ficheiro descarregado não tem o modelo (${tmp.list()?.joinToString() ?: "vazio"})")
            val dir = modelDir(ctx)
            dir.deleteRecursively()
            if (!tmp.renameTo(dir)) throw Exception("não deu para guardar o modelo")
            return null
        } catch (t: Throwable) {
            tmp.deleteRecursively()
            return "${URL(from).host}: ${t.message}"
        }
    }

    const val STARTING = "vosk_starting"

    /** A última vez que a voz arrancou, a app fechou-se? Então desliga o "Oi Mercedes". */
    fun crashedLastTime(): Boolean {
        if (!Prefs.bool(STARTING)) return false
        Prefs.putNow(STARTING, false)
        Prefs.wakeWord = false
        downloadError = "Na última vez o rádio fechou a app ao arrancar a voz, por isso desliguei o \"Oi Mercedes\". Experimenta outro microfone antes de o voltar a ligar."
        return true
    }

    fun start(ctx: Context) {
        if (running) return
        if (!hasModel(ctx)) { status = "Falta descarregar a voz portuguesa."; return }
        running = true
        val app = ctx.applicationContext
        worker = thread(name = "oi-mercedes") { loop(app) }
    }

    fun stop() { running = false; worker?.interrupt(); worker = null; status = "Desligado." }

    /** Pára de ouvir durante algum tempo (por exemplo enquanto a Siri ou uma chamada usam o microfone). */
    fun pause(ms: Long) { pausedUntil = System.currentTimeMillis() + ms }

    /** Depois de perceber um pedido, ouve só "cancelar" durante uns segundos. */
    fun listenForCancel(ms: Long) { mode = Mode.CONFIRM; modeUntil = System.currentTimeMillis() + ms }

    /** Volta a esperar por "Oi Mercedes". */
    fun backToWake() { mode = Mode.WAKE }

    /** Para o botão do painel: começa logo a ouvir um pedido, sem precisar da frase. */
    fun listenNow() { mode = Mode.COMMAND; modeUntil = System.currentTimeMillis() + 8000 }

    private fun emit(e: Event) { main.post { ui?.invoke(e) } }

    private fun loop(ctx: Context) {
        var model: Model? = null
        var rec: Recognizer? = null
        var audio: AudioRecord? = null
        try {
            status = "A preparar a voz…"
            LibVosk.setLogLevel(LogLevel.WARNINGS)
            // Marca de segurança: se a app fechar a meio de arrancar a voz, no arranque seguinte
            // o "Oi Mercedes" desliga-se sozinho em vez de fechar a app outra vez.
            Prefs.putNow(STARTING, true)
            model = Model(modelDir(ctx).absolutePath)
            rec = Recognizer(model, RATE.toFloat())
            val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val buf = ShortArray(RATE / 10)
            var lastCallCheck = 0L
            var busy = false
            var source = Prefs.micSource
            var effects: List<android.media.audiofx.AudioEffect> = emptyList()
            while (running) {
                val now = System.currentTimeMillis()
                if (now - lastCallCheck > 2000) { lastCallCheck = now; busy = BtPhone.inCall() }
                if (audio != null && source != Prefs.micSource) {
                    // Mudou o microfone nas Definições: abre outra vez com o novo.
                    effects.forEach { it.release() }; effects = emptyList()
                    audio.stop(); audio.release(); audio = null
                }
                if (busy || now < pausedUntil) {
                    // Liberta o microfone para a chamada ou para a Siri.
                    audio?.let { it.stop(); it.release() }; audio = null
                    status = if (busy) "Em pausa durante a chamada." else "Em pausa."
                    Thread.sleep(500); continue
                }
                if (audio == null) {
                    source = Prefs.micSource
                    audio = AudioRecord(source, RATE,
                        AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, RATE))
                    if (audio.state != AudioRecord.STATE_INITIALIZED) {
                        audio.release(); audio = null
                        status = "O microfone está ocupado por outra app. Tento outra vez daqui a pouco."
                        Thread.sleep(3000); continue
                    }
                    // Redução de ruído e ganho automático, se o rádio os tiver.
                    val sid = audio.audioSessionId
                    effects = listOfNotNull(
                        if (android.media.audiofx.NoiseSuppressor.isAvailable()) android.media.audiofx.NoiseSuppressor.create(sid) else null,
                        if (android.media.audiofx.AutomaticGainControl.isAvailable()) android.media.audiofx.AutomaticGainControl.create(sid) else null,
                    ).onEach { it.enabled = true }
                    audio.startRecording()
                    rec.reset()
                    status = "A ouvir. Diz \"Oi Mercedes\"."
                }
                val n = audio.read(buf, 0, buf.size)
                if (n <= 0) { status = "O microfone não está a dar som (read=$n)."; Thread.sleep(200); continue }
                var peak = 0
                for (i in 0 until n) { val v = kotlin.math.abs(buf[i].toInt()); if (v > peak) peak = v }
                level = (peak * 20 / 32767).coerceIn(0, 20)
                frames++
                if (frames == 100L) Prefs.putNow(STARTING, false)
                // Não se ouve a si próprio enquanto fala.
                if (Speaker.speaking || System.currentTimeMillis() - Speaker.lastEnd < 300) { rec.reset(); continue }
                val m = mode
                if ((m == Mode.COMMAND || m == Mode.CONFIRM) && now > modeUntil) {
                    if (m == Mode.COMMAND) emit(Event.Nothing)
                    mode = Mode.WAKE; rec.reset(); continue
                }
                val final = rec.acceptWaveForm(buf, n)
                val text = norm(if (final) JSONObject(rec.result).optString("text") else JSONObject(rec.partialResult).optString("partial"))
                if (text.isEmpty()) continue
                live = text
                when (m) {
                    Mode.WAKE -> {
                        if (final) lastHeard = text
                        val rest = afterWake(text)
                        if (rest != null) {
                            lastHeard = text
                            rec.reset()
                            if (Prefs.wakeSiri) {
                                // A Siri percebe melhor e também manda mensagens: passa-lhe o pedido.
                                pausedUntil = System.currentTimeMillis() + 30_000
                                BtPhone.voiceAssistant(ctx) { err -> if (err != null) Speaker.say(ctx, "Não deu para abrir a Siri.") }
                                continue
                            }
                            mode = Mode.COMMAND; modeUntil = System.currentTimeMillis() + 8000
                            emit(Event.Woke)
                            ctx.startActivity(Intent(ctx, VoicePanelActivity::class.java)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
                            Speaker.say(ctx, "Sim?")
                        }
                    }
                    Mode.COMMAND -> {
                        modeUntil = maxOf(modeUntil, System.currentTimeMillis() + 2500)
                        if (final) { lastHeard = text; mode = Mode.WAKE; rec.reset(); emit(Event.Heard(text)) }
                        else emit(Event.Partial(text))
                    }
                    Mode.CONFIRM -> {
                        if (Regex("\\b(cancel\\w*|para|parar|nao|esquece)\\b").containsMatchIn(text)) {
                            mode = Mode.WAKE; rec.reset(); emit(Event.Cancel)
                        } else if (final) rec.reset()
                    }
                }
            }
        } catch (_: InterruptedException) {
        } catch (t: Throwable) {
            status = "A voz parou: ${t.message}"
        } finally {
            audio?.let { try { it.stop() } catch (_: Throwable) {}; it.release() }
            rec?.close(); model?.close()
            running = false
        }
    }

    /**
     * Encontra "Oi Mercedes" (ou "Olá Mercedes") na frase. O modelo pequeno pode escrever a palavra
     * de várias formas, por isso aceita qualquer palavra começada por "merce" ou "merse".
     * Devolve o resto da frase (vazio se não houver), ou null se não for a frase de chamada.
     */
    fun afterWake(text: String): String? {
        val w = text.split(' ').filter { it.isNotBlank() }
        for (i in w.indices) {
            val word = w[i]
            val strong = word.startsWith("merced") || word.startsWith("mersed") || word.startsWith("mercez")
            val afterGreet = i > 0 && w[i - 1] in greet && (word.startsWith("merc") || word.startsWith("mers") || word.startsWith("merz"))
            if (strong || afterGreet) {
                return w.drop(i + 1).joinToString(" ")
            }
        }
        return null
    }

    private val greet = setOf("oi", "ola", "hey", "ei", "o", "e", "hoje")

    /** Minúsculas e sem acentos, para comparar com mais facilidade. */
    fun norm(s: String): String = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "").replace(Regex("[^a-z0-9 ]"), " ").replace(Regex(" +"), " ").trim()
}
