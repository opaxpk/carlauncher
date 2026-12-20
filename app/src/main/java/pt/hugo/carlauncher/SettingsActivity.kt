package pt.hugo.carlauncher

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

class SettingsActivity : Activity() {
    private lateinit var box: LinearLayout
    private lateinit var colLeft: LinearLayout
    private lateinit var colRight: LinearLayout
    private lateinit var status: LinearLayout
    private var statusKey = ""
    private lateinit var raw: TextView
    private lateinit var fieldsView: TextView
    private val h = Handler(Looper.getMainLooper())
    private val fields = mutableMapOf<String, EditText>()
    private var msgStatus: TextView? = null
    private var heyNote: TextView? = null
    private var downloading = false

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    /** Começa um cartão novo na coluna dada, com o título a 20 sp. */
    private fun heading(t: String, col: LinearLayout) {
        box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.card)
            setPadding(dp(20), dp(16), dp(20), dp(16))
        }
        col.addView(box, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })
        box.addView(TextView(this).apply {
            text = t; textSize = Ui.L; setTextColor(getColor(R.color.ink))
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dp(6))
        })
    }

    private fun note(t: String) = TextView(this).apply {
        text = t; textSize = Ui.S; setTextColor(getColor(R.color.mute))
        setPadding(0, dp(2), 0, dp(6))
    }.also { box.addView(it) }

    private fun button(t: String, onClick: () -> Unit) = box.addView(Button(this).apply {
        text = t; isAllCaps = false; textSize = Ui.M
        setTextColor(getColor(R.color.ink))
        setBackgroundResource(R.drawable.btn_text)
        minHeight = dp(48)
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        setPadding(dp(16), 0, dp(16), 0)
        setOnClickListener { onClick() }
    }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
        topMargin = dp(6)
    })

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Duas colunas de cartões, cada uma com no máximo 640 dp, centradas no ecrã largo do rádio.
        val colW = minOf(dp(640), (resources.displayMetrics.widthPixels - dp(24 + 12)) / 2)
        colLeft = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        colRight = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val cols = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_HORIZONTAL
            setPadding(0, dp(8), 0, dp(40))
            addView(colLeft, LinearLayout.LayoutParams(colW, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(colRight, LinearLayout.LayoutParams(colW, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(12) })
        }
        // O próprio ScrollView fica com o foco, para o Android não saltar para um campo de texto lá em cima.
        val scroll = ScrollView(this).apply {
            isFocusableInTouchMode = true
            descendantFocusability = ViewGroup.FOCUS_BEFORE_DESCENDANTS
            addView(cols)
        }
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(getColor(R.color.bg))
            setPadding(dp(12), dp(8), dp(12), 0)
            addView(Ui.header(this@SettingsActivity, "Definições"))
            addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        }
        setContentView(page)
        scroll.requestFocus()

        heading("Tema do ecrã inicial", colLeft)
        note("Também podes trocar a deslizar o dedo para o lado no ecrã inicial.")
        val themes = RadioGroup(this)
        Themes.all.forEachIndexed { i, t ->
            themes.addView(RadioButton(this).apply {
                id = 100 + i
                text = t.label + "  ·  " + t.about
                textSize = Ui.M; setTextColor(getColor(R.color.ink))
                minHeight = dp(48)
            })
        }
        themes.check(100 + Themes.all.indexOf(Themes.current()))
        themes.setOnCheckedChangeListener { _, id -> Prefs.theme = Themes.all[id - 100].id }
        box.addView(themes)

        heading("Estado", colLeft)
        status = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(status)

        heading("Atualizações", colLeft)
        val upd = note("Versão instalada: " + Updater.current(this) + ". Procura e instala versões novas sem precisares do link.")
        button("Procurar atualização") { checkUpdate(upd) }
        button("Autorizar o Carlauncher a instalar atualizações") { Updater.askPermission(this) }

        heading("Launcher", colLeft)
        note("Para o rádio abrir sempre este ecrã ao ligar, escolhe o Carlauncher como ecrã principal.")
        button("Escolher launcher predefinido") { SysScreens.openHomeChooser(this) }

        heading("Música por Bluetooth", colLeft)
        note("Para ver o nome da música e usar os botões, dá ao Carlauncher acesso às notificações.")
        button("Dar acesso às notificações") { SysScreens.openNotificationAccess(this) }
        button("Escolher a app de Bluetooth do rádio") { pick("bt") }
        note("Os botões −15 s e +15 s tentam por esta ordem: salto exato, avanço rápido, tecla de multimédia por Bluetooth. Diz-me qual funciona com o Spotify no iPhone.")

        heading("Mapa", colLeft)
        note("O mapa do ecrã inicial é o OpenStreetMap e precisa de internet (hotspot do iPhone). As zonas já vistas ficam guardadas no rádio. O botão Navegar abre o Google Maps (ou outra app) com a barra do carro por cima.")
        box.addView(Switch(this).apply {
            text = "Mapa roda com o carro (direção para cima, como no Waze)"
            textSize = Ui.M; setTextColor(getColor(R.color.ink))
            isChecked = Prefs.mapHeadingUp
            minHeight = dp(48)
            setOnCheckedChangeListener { _, on -> Prefs.mapHeadingUp = on }
        })
        button("Escolher a app de mapas") { pick("map") }

        heading("CarPlay (experimental)", colLeft)
        button("Abrir o CarPlay") { if (Prefs.carplayApp.isEmpty()) pick("carplay") else Apps.open(this, Prefs.carplayApp) }
        button("Escolher a app de CarPlay") { pick("carplay") }
        box.addView(Switch(this).apply {
            text = "Mostrar o atalho do CarPlay no ecrã inicial"
            textSize = Ui.M; setTextColor(getColor(R.color.ink))
            isChecked = Prefs.carplayHome
            minHeight = dp(48)
            setOnCheckedChangeListener { _, on -> Prefs.carplayHome = on }
        })
        box.addView(Switch(this).apply {
            text = "Mostrar a barra do carro por cima de outras apps"
            textSize = Ui.M; setTextColor(getColor(R.color.ink))
            isChecked = Prefs.overlay
            minHeight = dp(48)
            setOnCheckedChangeListener { _, on -> Prefs.overlay = on }
        })
        button("Dar permissão para mostrar por cima") { SysScreens.openOverlayPermission(this) }

        heading("Telefone, mensagens e voz", colRight)
        fun toggle(t: String, on: Boolean, set: (Boolean) -> Unit) = box.addView(Switch(this).apply {
            text = t; textSize = Ui.M; setTextColor(getColor(R.color.ink))
            isChecked = on; minHeight = dp(48)
            setOnCheckedChangeListener { _, v -> set(v) }
        })
        toggle("Usar o ecrã de chamadas do Carlauncher (atender e rejeitar)", Prefs.callScreen) { Prefs.callScreen = it }
        note("Desligado por defeito: o rádio já tem o seu ecrã de chamadas, que passa por cima de tudo. Liga para experimentar o nosso.")
        toggle("Ler mensagens novas em voz alta", Prefs.readMessages) { Prefs.readMessages = it }
        msgStatus = note("")
        note("Para as mensagens chegarem: no iPhone, Definições › Bluetooth › (i) do rádio › ligar \"Mostrar notificações\".")
        button("Abrir a Siri") { Voice.siri(this) }
        box.addView(TextView(this).apply {
            text = "Oi Mercedes"; textSize = Ui.M; typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(getColor(R.color.ink)); setPadding(0, dp(16), 0, dp(2))
        })
        val wakeNote = note("")
        heyNote = wakeNote
        toggle("Ouvir sempre \"Oi Mercedes\" (funciona sem internet)", Prefs.wakeWord) { on ->
            Prefs.wakeWord = on
            if (on) enableWake(wakeNote) else VoiceService.sync(this)
        }
        toggle("Depois de \"Oi Mercedes\", passar à Siri do iPhone (percebe melhor e manda mensagens)", Prefs.wakeSiri) { Prefs.wakeSiri = it }
        note("Microfone do rádio a usar (experimenta qual percebe melhor; o texto \"A ouvir agora\" muda ao vivo):")
        val mics = listOf(
            android.media.MediaRecorder.AudioSource.VOICE_RECOGNITION to "Reconhecimento de voz (normal)",
            android.media.MediaRecorder.AudioSource.VOICE_COMMUNICATION to "Chamadas (com redução de ruído)",
            android.media.MediaRecorder.AudioSource.MIC to "Microfone simples",
            android.media.MediaRecorder.AudioSource.CAMCORDER to "Vídeo",
        )
        box.addView(RadioGroup(this).apply {
            mics.forEach { (src, label) ->
                addView(RadioButton(this@SettingsActivity).apply {
                    text = label; id = 200 + src; textSize = Ui.M; setTextColor(getColor(R.color.ink))
                })
            }
            check(200 + Prefs.micSource)
            setOnCheckedChangeListener { _, id -> Prefs.micSource = id - 200 }
        })
        button("Descarregar a voz outra vez") { Prefs.wakeWord = true; enableWake(wakeNote) }
        note("Depois de \"Oi Mercedes\" podes dizer: \"Liga à Mãe\", \"Manda mensagem ao João a dizer estou a chegar\", \"Lê as mensagens\", \"Próxima música\", \"Pausa\", \"Abre o mapa\", \"Tema Mínimo\" ou \"Siri\".")
        val mic = note("Teste para o \"Oi Mercedes\": carrega e fala durante 3 segundos.")
        button("Testar microfone") {
            if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), 7)
                mic.text = "Autoriza o microfone e carrega outra vez."
            } else Thread { Hey.pause(5000); Thread.sleep(700); MicTest.run { r -> runOnUiThread { mic.text = r } } }.start()
        }

        heading("Dados do carro", colRight)
        val group = RadioGroup(this)
        val mcu = RadioButton(this).apply { text = "Dados reais do carro (MCU do rádio)"; id = 3; textSize = Ui.M; setTextColor(getColor(R.color.ink)) }
        val demo = RadioButton(this).apply { text = "Demonstração (dados inventados)"; id = 1; textSize = Ui.M; setTextColor(getColor(R.color.ink)) }
        val bc = RadioButton(this).apply { text = "Broadcast do rádio (experimental)"; id = 2; textSize = Ui.M; setTextColor(getColor(R.color.ink)) }
        group.addView(mcu); group.addView(demo); group.addView(bc)
        group.check(when (Prefs.source) { "broadcast" -> 2; "demo" -> 1; else -> 3 })
        box.addView(group)
        box.addView(Switch(this).apply {
            text = "Caixa automática (mostrar P, N, D). Desligado: caixa manual, só aparece o R."
            textSize = Ui.M; setTextColor(getColor(R.color.ink))
            isChecked = Prefs.automatic
            minHeight = dp(48)
            setOnCheckedChangeListener { _, on -> Prefs.automatic = on }
        })
        note("Quando descobrirmos como a app CAN do rádio partilha os dados, preenche aqui os nomes. Fica em branco o que não souberes.")
        for ((key, label) in Prefs.broadcastKeys) {
            box.addView(TextView(this).apply { text = label; textSize = Ui.S; setTextColor(getColor(R.color.mute)); setPadding(0, dp(8), 0, 0) })
            val e = EditText(this).apply {
                setText(Prefs.str(key)); textSize = Ui.M; setSingleLine(); inputType = InputType.TYPE_CLASS_TEXT
                setTextColor(getColor(R.color.ink))
            }
            fields[key] = e
            box.addView(e)
        }
        button("Guardar e aplicar") {
            Prefs.source = when (group.checkedRadioButtonId) { 2 -> "broadcast"; 1 -> "demo"; else -> "mcu" }
            fields.forEach { (k, e) -> Prefs.put(k, e.text.toString().trim()) }
            CarHub.start(this)
            refresh()
        }
        box.addView(TextView(this).apply { text = "Últimos dados recebidos"; textSize = Ui.S; setTextColor(getColor(R.color.mute)); setPadding(0, dp(12), 0, 0) })
        raw = note("")

        heading("Avançado", colRight)
        note("Ferramentas usadas para descobrir os dados do carro. Não são precisas no dia a dia.")
        button("Investigar CAN") { startActivity(Intent(this, ProbeActivity::class.java)) }
        box.addView(TextView(this).apply {
            text = "Todos os campos do rádio (ao vivo)"; textSize = Ui.M; typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(getColor(R.color.ink)); setPadding(0, dp(16), 0, dp(2))
        })
        note("Liga e desliga os faróis, o travão de mão e o cinto e tira fotos a esta lista: os valores que mudam dizem-nos o que o rádio sabe.")
        fieldsView = note("")
        box.addView(TextView(this).apply {
            text = "Diagnóstico"; textSize = Ui.M; typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(getColor(R.color.ink)); setPadding(0, dp(16), 0, dp(2))
        })
        note("Apps do rádio que parecem tratar do CAN, Bluetooth ou CarPlay, com as peças que expõem.")
        note(diagnostics())
        note("Carlauncher " + packageManager.getPackageInfo(packageName, 0).versionName)
    }

    private fun checkUpdate(info: TextView) {
        info.text = "A procurar…"
        Thread {
            val latest = Updater.latest()
            val cur = Updater.current(this)
            runOnUiThread {
                when {
                    latest == null -> info.text = "Não deu para ver a última versão. O rádio tem internet?"
                    latest.version <= cur -> info.text = "Já tens a versão mais recente ($cur)."
                    !Updater.canInstall(this) -> {
                        info.text = "Há a versão ${latest.version}. Primeiro autoriza o Carlauncher a instalar apps (abre já), depois carrega outra vez em Procurar atualização."
                        Updater.askPermission(this)
                    }
                    else -> {
                        info.text = "A descarregar a versão ${latest.version}…"
                        Thread {
                            val f = Updater.download(this) { pc -> runOnUiThread { info.text = "A descarregar a versão ${latest.version}… $pc %" } }
                            runOnUiThread {
                                if (f == null) info.text = "A descarga falhou. Tenta outra vez."
                                else { info.text = "Descarregada. Carrega em Instalar no ecrã do Android."; Updater.install(this) }
                            }
                        }.start()
                    }
                }
            }
        }.start()
    }

    private fun pick(target: String) =
        startActivity(Intent(this, AppsActivity::class.java).putExtra(AppsActivity.PICK, target))

    private val tick = object : Runnable {
        override fun run() { refresh(); h.postDelayed(this, 1000) }
    }

    override fun onResume() { super.onResume(); MediaHub.refresh(this); h.post(tick) }
    override fun onPause() { h.removeCallbacks(tick); super.onPause() }

    private fun refresh() {
        if (!downloading) heyNote?.text = when {
            !Prefs.wakeWord -> Hey.downloadError.ifEmpty { "Desligado." }
            !Hey.hasModel(this) && Hey.downloadError.isNotEmpty() -> Hey.downloadError
            !Hey.hasModel(this) -> "Falta descarregar a voz portuguesa (cerca de 30 MB). Liga o hotspot do iPhone e volta a ligar o interruptor."
            else -> Hey.status +
                "\nMicrofone: " + "█".repeat(Hey.level).ifEmpty { "(silêncio)" } + "  · blocos de som: ${Hey.frames}" +
                "\nA ouvir agora: \"${Hey.live}\"" +
                (if (Hey.lastHeard.isNotEmpty()) "\nÚltima frase completa: \"${Hey.lastHeard}\"" else "") +
                "\nÚltimo botão recebido no ecrã inicial: " + Hey.lastKey.ifEmpty { "nenhum" }
        }
        msgStatus?.text = "Mensagens: " + BtMessages.status
        val chips = listOf(
            "Acesso às notificações" to MediaHub.accessGranted(this),
            "Mostrar por cima de apps" to OverlayService.allowed(this),
            "Dados reais do carro" to CarHub.data.live,
        )
        val lines = listOf(
            "App de Bluetooth: " + Prefs.bluetoothApp.ifEmpty { "nenhuma" },
            "App de mapas: " + Prefs.mapApp.ifEmpty { "automática" },
            "A tocar: " + (MediaHub.now.app ?: "nada"),
            "Fonte dos dados: " + CarHub.sourceLabel,
        )
        // Só refazer quando muda: cada mudança refaz o ecrã e fazia o scroll voltar ao topo.
        val key = chips.toString() + lines
        if (key != statusKey) {
            statusKey = key
            status.removeAllViews()
            chips.forEach { (label, ok) ->
                status.addView(Ui.chip(this, label, ok), LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
            }
            lines.forEach {
                status.addView(TextView(this).apply {
                    text = it; textSize = Ui.S; setTextColor(getColor(R.color.mute)); setPadding(0, dp(2), 0, dp(2))
                })
            }
        }
        val r = CarHub.lastRaw.ifEmpty { "Nada recebido ainda." }
        if (raw.text.toString() != r) raw.text = r
        val f = CarHub.fields.ifEmpty { "Só aparece com a fonte \"Dados reais do carro (MCU do rádio)\"." }
        if (fieldsView.text.toString() != f) fieldsView.text = f
    }

    /** Pede o microfone, descarrega a voz se faltar e liga o serviço. */
    private fun enableWake(info: TextView) {
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), 8)
            return
        }
        if (!Hey.hasModel(this)) {
            if (downloading) return
            downloading = true
            info.text = "A descarregar a voz portuguesa…"
            Hey.download(this, { info.text = it }) { err ->
                downloading = false
                if (err != null) info.text = err else { info.text = "Voz pronta."; VoiceService.sync(this) }
            }
            return
        }
        VoiceService.sync(this)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        if (requestCode == 8 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) heyNote?.let { enableWake(it) }
    }

    private fun diagnostics(): String {
        val words = listOf("can", "car", "bt", "blue", "link", "play", "mcu", "obd", "auto", "music", "media")
        val flags = PackageManager.GET_RECEIVERS or PackageManager.GET_SERVICES or PackageManager.GET_PROVIDERS
        val pkgs = packageManager.getInstalledPackages(0)
            .map { it.packageName }
            .filter { p -> p != packageName && words.any { p.lowercase().contains(it) } }
            .filter { !it.startsWith("com.google.") }
            .sorted()
        if (pkgs.isEmpty()) return "Nenhuma app encontrada."
        return pkgs.joinToString("\n\n") { p ->
            val info = try { packageManager.getPackageInfo(p, flags) } catch (_: Exception) { null }
            buildString {
                append(p)
                info?.receivers?.take(8)?.forEach { append("\n  receiver ").append(it.name.removePrefix(p)) }
                info?.services?.take(8)?.forEach { append("\n  service ").append(it.name.removePrefix(p)) }
                info?.providers?.take(4)?.forEach { append("\n  provider ").append(it.authority) }
            }
        }
    }
}
