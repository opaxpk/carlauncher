package pt.hugo.carlauncher

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.provider.CallLog
import android.provider.ContactsContract
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Telefone pelo Bluetooth do iPhone: favoritos, contactos, recentes e teclado.
 * Os contactos vêm da agenda que o rádio sincroniza do iPhone; as chamadas saem pelo telefone ligado.
 */
class PhoneActivity : Activity() {
    data class Entry(val name: String, val number: String, val extra: String = "")

    private lateinit var content: LinearLayout
    private val tabs = mutableListOf<TextView>()
    private var contacts: List<Entry> = emptyList()
    private val pt = Locale("pt", "PT")

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(getColor(R.color.bg))
            setPadding(dp(12), dp(8), dp(12), dp(12))
        }
        page.addView(Ui.header(this, "Telefone"))
        val root = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        page.addView(root, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply { topMargin = dp(8) })
        val side = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        listOf("Favoritos", "Contactos", "Recentes", "Teclado").forEachIndexed { i, t ->
            val b = sideButton(t) { show(i) }
            tabs += b
            side.addView(b)
        }
        root.addView(side, LinearLayout.LayoutParams(dp(170), ViewGroup.LayoutParams.MATCH_PARENT))
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.card)
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        root.addView(content, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { marginStart = dp(12) })
        setContentView(page)

        val need = listOf(Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE, Manifest.permission.READ_CALL_LOG)
            .filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (need.isNotEmpty()) requestPermissions(need.toTypedArray(), 1) else start()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        start()
    }

    private fun start() {
        Thread {
            val (list, _) = loadContacts()
            runOnUiThread {
                contacts = list
                show(if (Favorites.all().isEmpty()) 1 else 0)
            }
        }.start()
    }

    private fun sideButton(t: String, onClick: () -> Unit) = TextView(this).apply {
        text = t; textSize = Ui.L; setTextColor(getColor(R.color.ink))
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(16), 0, dp(12), 0)
        minHeight = dp(60)
        setBackgroundResource(R.drawable.tile)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(64)).apply { bottomMargin = dp(8) }
        setOnClickListener { onClick() }
    }

    private fun show(tab: Int) {
        tabs.forEachIndexed { i, t -> t.setBackgroundResource(if (i == tab) R.drawable.tile_accent else R.drawable.tile) }
        content.removeAllViews()
        when (tab) {
            0 -> showList(Favorites.all(), "Sem favoritos. Em Contactos, toca na estrela de quem quiseres ter aqui.")
            1 -> showContacts()
            2 -> showList(loadRecents(), "Sem chamadas recentes (ou o rádio não partilha o registo de chamadas).", star = true)
            3 -> showKeypad()
        }
    }

    private fun msg(t: String) = TextView(this).apply {
        text = t; textSize = Ui.M; setTextColor(getColor(R.color.mute)); setPadding(0, dp(8), 0, dp(8))
    }

    private fun showContacts() {
        if (contacts.isEmpty()) {
            content.addView(msg(
                "Sem contactos.\n\n" +
                    "1. No iPhone: Definições › Bluetooth › (i) ao lado do rádio › ativa \"Sincronizar contactos\".\n" +
                    "2. Na app Bluetooth do rádio, abre a agenda para descarregar os contactos.\n" +
                    "3. Volta aqui." +
                    (if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED)
                        "\n\nFalta a permissão de contactos: abre outra vez este ecrã e aceita." else "")
            ))
            content.addView(TextView(this).apply {
                text = "Abrir Bluetooth do rádio"; textSize = Ui.M; typeface = Typeface.DEFAULT_BOLD
                setTextColor(getColor(R.color.ink)); gravity = Gravity.CENTER_VERTICAL
                setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_bluetooth, 0, 0, 0)
                compoundDrawablePadding = dp(8)
                setBackgroundResource(R.drawable.tile_accent)
                setPadding(dp(16), 0, dp(20), 0)
                setOnClickListener { openBluetooth() }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(56)).apply { topMargin = dp(8) })
            return
        }
        val search = EditText(this).apply {
            hint = "Procurar (${contacts.size} contactos)"
            textSize = Ui.L; setSingleLine()
            setTextColor(getColor(R.color.ink)); setHintTextColor(getColor(R.color.hint))
            setBackgroundResource(R.drawable.field)
            setPadding(dp(16), 0, dp(16), 0)
        }
        content.addView(search, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56)).apply { bottomMargin = dp(8) })
        val adapter = EntryAdapter(contacts, star = true)
        val lv = listView(adapter)
        search.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                val q = s.toString().trim().lowercase(pt)
                adapter.items = if (q.isEmpty()) contacts else contacts.filter {
                    it.name.lowercase(pt).contains(q) || it.number.replace(" ", "").contains(q)
                }
                adapter.notifyDataSetChanged()
            }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        content.addView(lv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
    }

    private fun showList(list: List<Entry>, empty: String, star: Boolean = false) {
        if (list.isEmpty()) { content.addView(msg(empty)); return }
        content.addView(listView(EntryAdapter(list, star)), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
    }

    private fun listView(a: EntryAdapter) = ListView(this).apply {
        adapter = a
        divider = null
        dividerHeight = dp(6)
        setOnItemClickListener { _, _, pos, _ -> call(a.items[pos].number, a.items[pos].name) }
    }

    private fun showKeypad() {
        // Campo do número sempre à vista, com o botão de apagar dentro.
        val field = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.field)
            setPadding(dp(16), 0, dp(4), 0)
        }
        val display = TextView(this).apply {
            textSize = Ui.XL; setTextColor(getColor(R.color.ink)); typeface = Typeface.DEFAULT_BOLD
            hint = "Número"; setHintTextColor(getColor(R.color.hint)); maxLines = 1
            gravity = Gravity.CENTER_VERTICAL
        }
        field.addView(display, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        field.addView(android.widget.ImageView(this).apply {
            setImageResource(R.drawable.ic_backspace)
            setBackgroundResource(R.drawable.btn_round)
            scaleType = android.widget.ImageView.ScaleType.CENTER
            contentDescription = "Apagar"
            setOnClickListener { display.text = display.text.dropLast(1) }
            setOnLongClickListener { display.text = ""; true }
        }, LinearLayout.LayoutParams(dp(48), dp(48)))

        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
        col.addView(field, LinearLayout.LayoutParams(dp(3 * 104 + 24 + 72), dp(56)).apply { bottomMargin = dp(8) })
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER }
        val grid = GridLayout(this).apply { columnCount = 3 }
        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "*", "0", "#").forEach { k ->
            grid.addView(Button(this).apply {
                text = k; textSize = Ui.XL; setTextColor(getColor(R.color.ink))
                setBackgroundResource(R.drawable.btn_text)
                setOnClickListener { display.append(k) }
                if (k == "0") setOnLongClickListener { display.append("+"); true }
            }, GridLayout.LayoutParams().apply { width = dp(96); height = dp(56); setMargins(dp(4), dp(4), dp(4), dp(4)) })
        }
        row.addView(grid)
        row.addView(callButton(72) { if (display.text.isNotEmpty()) call(display.text.toString()) },
            LinearLayout.LayoutParams(dp(72), dp(72)).apply { marginStart = dp(24) })
        col.addView(row)
        content.addView(col, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    /** Botão verde redondo com um telefone, igual em todo o lado. */
    private fun callButton(size: Int, onClick: () -> Unit) = android.widget.ImageView(this).apply {
        setImageResource(R.drawable.ic_phone)
        setColorFilter(getColor(R.color.onAcc))
        setBackgroundResource(R.drawable.btn_call)
        scaleType = android.widget.ImageView.ScaleType.CENTER
        contentDescription = "Ligar"
        isFocusable = false
        minimumWidth = dp(size); minimumHeight = dp(size)
        setOnClickListener { onClick() }
    }

    private fun openBluetooth() {
        if (Prefs.bluetoothApp.isNotEmpty()) { Apps.open(this, Prefs.bluetoothApp); return }
        try { startActivity(Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)) } catch (_: Exception) {}
    }

    /**
     * Liga pelo mãos-livres Bluetooth do rádio. Se não der, tenta uma app de telefone do Android
     * (que este rádio não tem: era daí que vinha o erro "No Activity found").
     */
    private fun call(number: String, name: String = "") {
        BtPhone.dial(this, number) { err ->
            runOnUiThread {
                if (err == null) {
                    startActivity(Intent(this, CallActivity::class.java).putExtra("number", number).putExtra("name", name))
                    return@runOnUiThread
                }
                val uri = Uri.fromParts("tel", number, null)
                try { startActivity(Intent(Intent.ACTION_DIAL, uri)) } catch (_: Exception) {
                    android.widget.Toast.makeText(this, err, android.widget.Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    // ----- dados -----

    private fun loadContacts(): Pair<List<Entry>, String> {
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
            val list = mutableListOf<Entry>()
            try {
                contentResolver.query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
                    null, null, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " COLLATE LOCALIZED ASC"
                )?.use { c -> while (c.moveToNext()) list += Entry(c.getString(0) ?: "", c.getString(1) ?: "") }
            } catch (_: Exception) {}
            if (list.isNotEmpty()) return dedupe(list) to "agenda do Android"
        }
        // Alguns rádios guardam a agenda do Bluetooth num fornecedor próprio. Tenta os caminhos mais comuns.
        val base = "content://com.autochips.bluetooth.contacts"
        for (path in listOf("", "/contacts", "/contact", "/phonebook", "/pbap", "/people")) {
            try {
                contentResolver.query(Uri.parse(base + path), null, null, null, null)?.use { c ->
                    val cols = c.columnNames.map { it.lowercase() }
                    val ni = cols.indexOfFirst { it.contains("name") }
                    val pi = cols.indexOfFirst { it.contains("number") || it.contains("phone") || it.contains("tel") }
                    if (ni >= 0 && pi >= 0) {
                        val list = mutableListOf<Entry>()
                        while (c.moveToNext()) list += Entry(c.getString(ni) ?: "", c.getString(pi) ?: "")
                        if (list.isNotEmpty()) return dedupe(list).sortedBy { it.name.lowercase(pt) } to base + path
                    }
                }
            } catch (_: Exception) {}
        }
        return emptyList<Entry>() to "agenda do Android e $base"
    }

    private fun dedupe(l: List<Entry>) = l.filter { it.number.isNotBlank() }
        .distinctBy { it.name + "|" + it.number.replace(" ", "") }

    private fun loadRecents(): List<Entry> {
        if (checkSelfPermission(Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) return emptyList()
        val out = mutableListOf<Entry>()
        val fmt = SimpleDateFormat("d MMM, HH:mm", pt)
        try {
            contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(CallLog.Calls.CACHED_NAME, CallLog.Calls.NUMBER, CallLog.Calls.TYPE, CallLog.Calls.DATE),
                null, null, CallLog.Calls.DATE + " DESC"
            )?.use { c ->
                while (c.moveToNext() && out.size < 100) {
                    val type = when (c.getInt(2)) {
                        CallLog.Calls.INCOMING_TYPE -> "Recebida"
                        CallLog.Calls.OUTGOING_TYPE -> "Feita"
                        CallLog.Calls.MISSED_TYPE -> "Perdida"
                        else -> "Chamada"
                    }
                    val number = c.getString(1) ?: ""
                    out += Entry(c.getString(0)?.ifBlank { null } ?: number, number, type + " · " + fmt.format(Date(c.getLong(3))))
                }
            }
        } catch (_: Exception) {}
        return out
    }

    private inner class EntryAdapter(var items: List<Entry>, val star: Boolean) : BaseAdapter() {
        override fun getCount() = items.size
        override fun getItem(p: Int) = items[p]
        override fun getItemId(p: Int) = p.toLong()
        override fun getView(p: Int, convert: View?, parent: ViewGroup?): View {
            val row = (convert as? LinearLayout) ?: LinearLayout(this@PhoneActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundResource(R.drawable.btn_text)
                setPadding(dp(16), dp(6), dp(6), dp(6))
                minimumHeight = dp(64)
                val texts = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
                texts.addView(TextView(context).apply { textSize = Ui.L; setTextColor(getColor(R.color.ink)); typeface = Typeface.DEFAULT_BOLD; maxLines = 1 })
                texts.addView(TextView(context).apply { textSize = Ui.S; setTextColor(getColor(R.color.mute)); maxLines = 1 })
                addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(TextView(context).apply {
                    textSize = Ui.XL; gravity = Gravity.CENTER
                    isFocusable = false
                }, LinearLayout.LayoutParams(dp(64), dp(56)))
                addView(callButton(52) {}, LinearLayout.LayoutParams(dp(52), dp(52)).apply { marginStart = dp(4) })
            }
            val e = items[p]
            val texts = row.getChildAt(0) as LinearLayout
            (texts.getChildAt(0) as TextView).text = e.name.ifBlank { e.number }
            (texts.getChildAt(1) as TextView).text = listOf(e.number, e.extra).filter { it.isNotBlank() }.joinToString(" · ")
            row.getChildAt(2).setOnClickListener { call(e.number, e.name) }
            val st = row.getChildAt(1) as TextView
            fun paint() {
                val fav = Favorites.has(e)
                st.text = if (fav) "★" else "☆"
                st.setTextColor(getColor(if (fav) R.color.star else R.color.hint))
            }
            paint()
            st.visibility = if (star) View.VISIBLE else View.GONE
            st.setOnClickListener { Favorites.toggle(e); paint() }
            return row
        }
    }
}

/** Favoritos guardados no próprio rádio (nome e número). */
object Favorites {
    private const val KEY = "favorites"
    fun all(): List<PhoneActivity.Entry> = Prefs.str(KEY).split('\n').filter { it.contains('\t') }.map {
        val (n, num) = it.split('\t', limit = 2); PhoneActivity.Entry(n, num)
    }
    fun has(e: PhoneActivity.Entry) = all().any { it.number.replace(" ", "") == e.number.replace(" ", "") }
    fun toggle(e: PhoneActivity.Entry) {
        val cur = all().toMutableList()
        if (!cur.removeAll { it.number.replace(" ", "") == e.number.replace(" ", "") }) cur += PhoneActivity.Entry(e.name, e.number)
        Prefs.put(KEY, cur.joinToString("\n") { it.name.replace('\t', ' ') + "\t" + it.number })
    }
}
