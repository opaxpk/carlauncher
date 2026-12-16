package pt.hugo.carlauncher

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * "Investigar CAN": mostra os nomes encontrados dentro da app CAN do rádio e escuta ao vivo
 * todas as mensagens com esses nomes. Liga o pisca ou abre uma porta com este ecrã aberto.
 */
class ProbeActivity : Activity() {
    private lateinit var live: TextView
    private val log = ArrayDeque<String>()
    private var receiver: BroadcastReceiver? = null
    private val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun text(t: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = t; textSize = size; setTextColor(getColor(color))
        if (bold) typeface = Typeface.DEFAULT_BOLD
        setPadding(0, dp(4), 0, dp(4))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(4), dp(8), dp(4), dp(8))
        }
        val leftCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val rightCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val leftScroll = ScrollView(this).apply {
            isFocusableInTouchMode = true; descendantFocusability = ViewGroup.FOCUS_BEFORE_DESCENDANTS
            addView(leftCol)
        }
        val rightScroll = ScrollView(this).apply {
            isFocusableInTouchMode = true; descendantFocusability = ViewGroup.FOCUS_BEFORE_DESCENDANTS
            addView(rightCol)
        }
        row.addView(leftScroll, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        row.addView(rightScroll, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { marginStart = dp(16) })
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(getColor(R.color.bg))
            setPadding(dp(12), dp(8), dp(12), 0)
            addView(Ui.header(this@ProbeActivity, "Investigar CAN"))
            addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        }
        setContentView(page)

        leftCol.addView(text("Dados do MCU (fonte principal)", 20f, R.color.ink, true))
        mcuLine = text(CarHub.lastRaw, 16f, R.color.acc)
        leftCol.addView(mcuLine)
        leftCol.post(object : Runnable {
            override fun run() {
                if (isFinishing) return
                mcuLine.text = CarHub.sourceLabel + "\n" + CarHub.lastRaw
                leftCol.postDelayed(this, 500)
            }
        })
        leftCol.addView(text("Mensagens ao vivo", 20f, R.color.ink, true))
        leftCol.addView(text("Deixa este ecrã aberto, liga o pisca, abre uma porta ou acelera parado. Tira foto ao que aparecer aqui.", 14f, R.color.mute))
        val shareInfo = text("", 20f, R.color.acc, true).apply { visibility = View.GONE }
        leftCol.addView(btn("Partilhar por Wi-Fi para o iPhone") { startShare(shareInfo) })
        leftCol.addView(shareInfo)
        qr = android.widget.ImageView(this).apply { visibility = View.GONE }
        leftCol.addView(qr, LinearLayout.LayoutParams(dp(220), dp(220)).apply { topMargin = dp(6) })
        leftCol.addView(btn("Exportar a app CAN (.apk) para me enviares") { export("apk") })
        leftCol.addView(btn("Exportar a lista de nomes (.txt)") { export("txt") })
        leftCol.addView(btn("Limpar mensagens guardadas") {
            log.clear(); Prefs.put("probe_log", ""); live.text = "Limpo."
        })
        live = text("A preparar…", 14f, R.color.ok)
        leftCol.addView(live)
        // Mensagens de sessões anteriores (ficam guardadas mesmo depois de desligar o carro).
        Prefs.str("probe_log").split("\n\u0000").filter { it.isNotBlank() }.forEach { log.addLast(it) }

        rightCol.addView(text("Nomes encontrados nas apps do rádio", 20f, R.color.ink, true))
        val found = text("A ler as apps…", 14f, R.color.mute)
        rightCol.addView(found)

        Thread {
            val results = CanProbe.targets.map { CanProbe.scan(this, it) }
            val all = results.flatMap { it.strings }
            val actions = CanProbe.candidateActions(all)
            val report = buildString {
                for (r in results) {
                    append("■ ").append(r.pkg).append('\n')
                    r.error?.let { append("  erro: ").append(it).append('\n') }
                    append("  ficheiros: ").append(r.files.joinToString(", ") { it.substringAfterLast('/') }).append('\n')
                    append("  ").append(r.strings.size).append(" nomes\n\n")
                    r.strings.take(400).forEach { append(it).append('\n') }
                    append('\n')
                }
            }
            this.report = report
            runOnUiThread {
                found.text = report
                listen(actions)
            }
        }.start()
    }

    private fun listen(actions: List<String>) {
        if (actions.isEmpty()) {
            live.text = "Não encontrei nomes de mensagens para escutar. Manda-me foto da coluna da direita."
            return
        }
        val f = IntentFilter()
        actions.forEach { f.addAction(it) }
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                val ex = i.extras
                val line = buildString {
                    append(fmt.format(Date())).append("  ").append(i.action)
                    ex?.keySet()?.forEach { k ->
                        @Suppress("DEPRECATION")
                        val v = ex.get(k)
                        val s = when (v) {
                            is ByteArray -> v.joinToString(" ") { b -> "%02X".format(b) }
                            is IntArray -> v.joinToString(",")
                            else -> v.toString()
                        }
                        append("\n   ").append(k).append(" = ").append(s.take(120))
                    }
                }
                log.addFirst(line)
                while (log.size > 60) log.removeLast()
                Prefs.put("probe_log", log.joinToString("\n\u0000"))
                live.text = log.joinToString("\n")
            }
        }
        registerReceiver(r, f)
        receiver = r
        live.text = "A escutar ${actions.size} mensagens possíveis." +
            if (log.isEmpty()) " Ainda nada recebido." else "\nGuardadas antes:\n" + log.joinToString("\n")
    }

    private var share: WifiShare? = null
    private lateinit var mcuLine: TextView
    private lateinit var qr: android.widget.ImageView

    private fun qrBitmap(text: String): android.graphics.Bitmap? = try {
        val m = com.google.zxing.qrcode.QRCodeWriter().encode(text, com.google.zxing.BarcodeFormat.QR_CODE, 440, 440,
            mapOf(com.google.zxing.EncodeHintType.MARGIN to 2))
        val bmp = android.graphics.Bitmap.createBitmap(m.width, m.height, android.graphics.Bitmap.Config.RGB_565)
        for (x in 0 until m.width) for (y in 0 until m.height) bmp.setPixel(x, y, if (m.get(x, y)) Color.BLACK else Color.WHITE)
        bmp
    } catch (_: Exception) { null }

    private fun startShare(info: TextView) {
        val src = try { packageManager.getApplicationInfo(CanProbe.targets[0], 0).sourceDir } catch (_: Exception) { null }
        val files = linkedMapOf<String, () -> ByteArray>()
        if (src != null) files["can-activity.apk"] = { WifiShare.apkBytes(src) }
        try {
            val src2 = packageManager.getApplicationInfo(CanProbe.targets[1], 0).sourceDir
            files["carsetting.apk"] = { WifiShare.apkBytes(src2) }
        } catch (_: Exception) {}
        files["can-nomes.txt"] = { (report + "\n\nMensagens:\n" + log.joinToString("\n")).toByteArray() }
        val s = share ?: WifiShare(files).also { share = it }
        Thread {
            val txt = try {
                s.start()
                val urls = s.addresses()
                if (urls.isEmpty()) "O rádio não está ligado a nenhuma rede Wi-Fi. Liga-o ao hotspot do iPhone e tenta outra vez."
                else "No iPhone (na mesma rede Wi-Fi ou hotspot), abre no Safari:\n" + urls.joinToString("\n") +
                    "\nDeixa este ecrã aberto enquanto descarregas."
            } catch (e: Exception) { "Não deu para partilhar: ${e.message}" }
            val first = try { s.addresses().firstOrNull() } catch (_: Exception) { null }
            val bmp = first?.let { qrBitmap(it) }
            runOnUiThread {
                info.visibility = View.VISIBLE
                info.text = if (bmp != null) "Aponta a câmara do iPhone a este código:\n" + txt else txt
                if (bmp != null) { qr.setImageBitmap(bmp); qr.visibility = View.VISIBLE }
            }
        }.start()
    }

    @Volatile private var report = ""
    private var pending = ""

    private fun btn(t: String, onClick: () -> Unit) = android.widget.Button(this).apply {
        text = t; isAllCaps = false; textSize = 16f
        setTextColor(getColor(R.color.ink))
        setBackgroundResource(R.drawable.btn_text)
        minHeight = dp(48)
        setPadding(dp(14), 0, dp(14), 0)
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) }
    }

    /** Guarda um ficheiro onde o Hugo escolher (pen USB, Transferências…), sem precisar de permissões. */
    private fun export(kind: String) {
        pending = kind
        val i = Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
        if (kind == "apk") i.setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE, "can-activity.apk")
        else i.setType("text/plain").putExtra(Intent.EXTRA_TITLE, "can-nomes.txt")
        try { startActivityForResult(i, 7) } catch (e: Exception) {
            android.widget.Toast.makeText(this, "Este rádio não tem o ecrã para guardar ficheiros", android.widget.Toast.LENGTH_LONG).show()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data ?: return
        if (requestCode != 7 || resultCode != RESULT_OK) return
        Thread {
            val msg = try {
                contentResolver.openOutputStream(uri)!!.use { out ->
                    if (pending == "apk") {
                        val src = packageManager.getApplicationInfo(CanProbe.targets[0], 0).sourceDir
                        java.io.File(src).inputStream().use { it.copyTo(out) }
                    } else {
                        out.write((report + "\n\nMensagens:\n" + log.joinToString("\n")).toByteArray())
                    }
                }
                "Ficheiro guardado"
            } catch (e: Exception) { "Erro ao guardar: ${e.message}" }
            runOnUiThread { android.widget.Toast.makeText(this, msg, android.widget.Toast.LENGTH_LONG).show() }
        }.start()
    }

    override fun onDestroy() {
        share?.stop()
        receiver?.let { try { unregisterReceiver(it) } catch (_: Exception) {} }
        super.onDestroy()
    }
}
