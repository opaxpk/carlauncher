package pt.hugo.carlauncher

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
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
    private lateinit var status: TextView
    private lateinit var raw: TextView
    private val h = Handler(Looper.getMainLooper())
    private val fields = mutableMapOf<String, EditText>()

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun heading(t: String) = box.addView(TextView(this).apply {
        text = t; textSize = 22f; setTextColor(Color.parseColor("#E9EDF1"))
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        setPadding(0, dp(24), 0, dp(6))
    })

    private fun note(t: String) = TextView(this).apply {
        text = t; textSize = 15f; setTextColor(Color.parseColor("#9AA4AE"))
        setPadding(0, dp(2), 0, dp(6))
    }.also { box.addView(it) }

    private fun button(t: String, onClick: () -> Unit) = box.addView(Button(this).apply {
        text = t; isAllCaps = false; textSize = 16f
        setTextColor(Color.parseColor("#E9EDF1"))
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
        box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(8), dp(24), dp(40))
        }
        // O próprio ScrollView fica com o foco, para o Android não saltar para um campo de texto lá em cima.
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#0B0D10"))
            isFocusableInTouchMode = true
            descendantFocusability = ViewGroup.FOCUS_BEFORE_DESCENDANTS
            addView(box)
        }
        setContentView(scroll)
        scroll.requestFocus()

        box.addView(TextView(this).apply {
            text = "‹ Voltar"; textSize = 18f; setTextColor(Color.parseColor("#5CC8FF"))
            minHeight = dp(48); gravity = Gravity.CENTER_VERTICAL
            setOnClickListener { finish() }
        })

        heading("Estado")
        status = note("")

        heading("Launcher")
        note("Para o rádio abrir sempre este ecrã ao ligar, escolhe o Carlauncher como ecrã principal.")
        button("Escolher launcher predefinido") { SysScreens.openHomeChooser(this) }

        heading("Música por Bluetooth")
        note("Para ver o nome da música e usar os botões, dá ao Carlauncher acesso às notificações.")
        button("Dar acesso às notificações") { SysScreens.openNotificationAccess(this) }
        button("Escolher a app de Bluetooth do rádio") { pick("bt") }
        note("Os botões −15 s e +15 s tentam por esta ordem: salto exato, avanço rápido, tecla de multimédia por Bluetooth. Diz-me qual funciona com o Spotify no iPhone.")

        heading("Mapa")
        note("O botão Mapa abre o Google Maps (ou outra app) no próprio rádio, e a barra do carro fica por cima. Precisa de internet: liga o rádio ao hotspot do iPhone.")
        button("Escolher a app de mapas") { pick("map") }

        heading("CarPlay (experimental)")
        button("Escolher a app de CarPlay") { pick("carplay") }
        box.addView(Switch(this).apply {
            text = "Mostrar a barra do carro por cima de outras apps"
            textSize = 16f; setTextColor(Color.parseColor("#E9EDF1"))
            isChecked = Prefs.overlay
            minHeight = dp(48)
            setOnCheckedChangeListener { _, on -> Prefs.overlay = on }
        })
        button("Dar permissão para mostrar por cima") { SysScreens.openOverlayPermission(this) }

        heading("Dados do carro")
        val group = RadioGroup(this)
        val mcu = RadioButton(this).apply { text = "Dados reais do carro (MCU do rádio)"; id = 3; textSize = 16f; setTextColor(Color.WHITE) }
        val demo = RadioButton(this).apply { text = "Demonstração (dados inventados)"; id = 1; textSize = 16f; setTextColor(Color.WHITE) }
        val bc = RadioButton(this).apply { text = "Broadcast do rádio (experimental)"; id = 2; textSize = 16f; setTextColor(Color.WHITE) }
        group.addView(mcu); group.addView(demo); group.addView(bc)
        group.check(when (Prefs.source) { "broadcast" -> 2; "demo" -> 1; else -> 3 })
        box.addView(group)
        note("Quando descobrirmos como a app CAN do rádio partilha os dados, preenche aqui os nomes. Fica em branco o que não souberes.")
        for ((key, label) in Prefs.broadcastKeys) {
            box.addView(TextView(this).apply { text = label; textSize = 14f; setTextColor(Color.parseColor("#9AA4AE")); setPadding(0, dp(8), 0, 0) })
            val e = EditText(this).apply {
                setText(Prefs.str(key)); textSize = 16f; setSingleLine(); inputType = InputType.TYPE_CLASS_TEXT
                setTextColor(Color.parseColor("#E9EDF1"))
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
        box.addView(TextView(this).apply { text = "Últimos dados recebidos"; textSize = 14f; setTextColor(Color.parseColor("#9AA4AE")); setPadding(0, dp(12), 0, 0) })
        raw = note("")

        heading("Investigar CAN")
        note("Lê a app CAN do rádio (com.can.activity) à procura dos nomes das mensagens e escuta-as ao vivo.")
        button("Abrir Investigar CAN") { startActivity(Intent(this, ProbeActivity::class.java)) }

        heading("Diagnóstico")
        note("Apps do rádio que parecem tratar do CAN, Bluetooth ou CarPlay, com as peças que expõem. Tira uma foto a esta lista e manda-ma.")
        note(diagnostics())
        note("Carlauncher " + packageManager.getPackageInfo(packageName, 0).versionName)
    }

    private fun pick(target: String) =
        startActivity(Intent(this, AppsActivity::class.java).putExtra(AppsActivity.PICK, target))

    private val tick = object : Runnable {
        override fun run() { refresh(); h.postDelayed(this, 1000) }
    }

    override fun onResume() { super.onResume(); MediaHub.refresh(this); h.post(tick) }
    override fun onPause() { h.removeCallbacks(tick); super.onPause() }

    private fun refresh() {
        val yes = "sim"; val no = "não"
        val st = buildString {
            appendLine("Acesso às notificações: " + if (MediaHub.accessGranted(this@SettingsActivity)) yes else no)
            appendLine("Mostrar por cima de apps: " + if (OverlayService.allowed(this@SettingsActivity)) yes else no)
            appendLine("App de CarPlay: " + Prefs.carplayApp.ifEmpty { "nenhuma" })
            appendLine("App de Bluetooth: " + Prefs.bluetoothApp.ifEmpty { "nenhuma" })
            appendLine("A tocar: " + (MediaHub.now.app ?: "nada"))
            append("Fonte dos dados: " + CarHub.sourceLabel)
        }
        // Só mexer no texto quando muda: cada mudança refaz o ecrã e fazia o scroll voltar ao topo.
        if (status.text.toString() != st) status.text = st
        val r = CarHub.lastRaw.ifEmpty { "Nada recebido ainda." }
        if (raw.text.toString() != r) raw.text = r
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
