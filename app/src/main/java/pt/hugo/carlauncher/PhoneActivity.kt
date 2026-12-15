package pt.hugo.carlauncher

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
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
    private var contactsSource = ""
    private val pt = Locale("pt", "PT")

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#0B0D10"))
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        val side = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        side.addView(sideButton("‹ Início", "#5CC8FF") { finish() })
        listOf("Favoritos", "Contactos", "Recentes", "Teclado").forEachIndexed { i, t ->
            val b = sideButton(t, "#E9EDF1") { show(i) }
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
        setContentView(root)

        val need = listOf(Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE, Manifest.permission.READ_CALL_LOG)
            .filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (need.isNotEmpty()) requestPermissions(need.toTypedArray(), 1) else start()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        start()
    }

    private fun start() {
        Thread {
            val (list, src) = loadContacts()
            runOnUiThread {
                contacts = list; contactsSource = src
                show(if (Favorites.all().isEmpty()) 1 else 0)
            }
        }.start()
    }

    private fun sideButton(t: String, color: String, onClick: () -> Unit) = TextView(this).apply {
        text = t; textSize = 19f; setTextColor(Color.parseColor(color))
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
            2 -> showList(loadRecents(), "Sem chamadas recentes (ou o rádio não partilha o registo de chamadas).")
            3 -> showKeypad()
        }
    }

    private fun msg(t: String) = TextView(this).apply {
        text = t; textSize = 16f; setTextColor(Color.parseColor("#9AA4AE")); setPadding(0, dp(8), 0, dp(8))
    }

    private fun showContacts() {
        if (contacts.isEmpty()) {
            content.addView(msg(
                "Sem contactos.\n\n" +
                    "1. No iPhone: Definições › Bluetooth › (i) ao lado do rádio › ativa \"Sincronizar contactos\".\n" +
                    "2. Na app Bluetooth do rádio, abre a agenda para descarregar os contactos.\n" +
                    "3. Volta aqui.\n\n" +
                    (if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED)
                        "Falta a permissão de contactos: abre outra vez este ecrã e aceita." else "Fonte testada: $contactsSource")
            ))
            return
        }
        val search = EditText(this).apply {
            hint = "Procurar (${contacts.size} contactos)"
            textSize = 18f; setSingleLine()
            setTextColor(Color.parseColor("#E9EDF1")); setHintTextColor(Color.parseColor("#6B7580"))
        }
        content.addView(search)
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

    private fun showList(list: List<Entry>, empty: String) {
        if (list.isEmpty()) { content.addView(msg(empty)); return }
        content.addView(listView(EntryAdapter(list, star = true)), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
    }

    private fun listView(a: EntryAdapter) = ListView(this).apply {
        adapter = a
        divider = null
        dividerHeight = dp(6)
        setOnItemClickListener { _, _, pos, _ -> call(a.items[pos].number) }
    }

    private fun showKeypad() {
        val display = TextView(this).apply {
            textSize = 34f; setTextColor(Color.parseColor("#E9EDF1")); gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD; minHeight = dp(56)
        }
        content.addView(display)
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER }
        val grid = GridLayout(this).apply { columnCount = 3 }
        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "*", "0", "#").forEach { k ->
            grid.addView(Button(this).apply {
                text = k; textSize = 24f; setTextColor(Color.parseColor("#E9EDF1"))
                setBackgroundResource(R.drawable.btn_text)
                setOnClickListener { display.append(k) }
                if (k == "0") setOnLongClickListener { display.append("+"); true }
            }, GridLayout.LayoutParams().apply { width = dp(96); height = dp(56); setMargins(dp(4), dp(4), dp(4), dp(4)) })
        }
        row.addView(grid)
        val actions = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), 0, 0, 0) }
        actions.addView(Button(this).apply {
            text = "Ligar"; textSize = 20f; setTextColor(Color.parseColor("#04121B")); isAllCaps = false
            setBackgroundColor(Color.parseColor("#3DDC84"))
            setOnClickListener { if (display.text.isNotEmpty()) call(display.text.toString()) }
        }, LinearLayout.LayoutParams(dp(120), dp(72)))
        actions.addView(Button(this).apply {
            text = "Apagar"; textSize = 16f; setTextColor(Color.parseColor("#E9EDF1")); isAllCaps = false
            setBackgroundResource(R.drawable.btn_text)
            setOnClickListener { display.text = display.text.dropLast(1) }
            setOnLongClickListener { display.text = ""; true }
        }, LinearLayout.LayoutParams(dp(120), dp(56)).apply { topMargin = dp(10) })
        row.addView(actions)
        content.addView(row)
    }

    private fun call(number: String) {
        val uri = Uri.fromParts("tel", number, null)
        val granted = checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
        try {
            startActivity(Intent(if (granted) Intent.ACTION_CALL else Intent.ACTION_DIAL, uri))
        } catch (e: Exception) {
            try { startActivity(Intent(Intent.ACTION_DIAL, uri)) } catch (_: Exception) {
                android.widget.Toast.makeText(this, "O rádio não deixou ligar: ${e.message}", android.widget.Toast.LENGTH_LONG).show()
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
                texts.addView(TextView(context).apply { textSize = 19f; setTextColor(Color.parseColor("#E9EDF1")); typeface = Typeface.DEFAULT_BOLD; maxLines = 1 })
                texts.addView(TextView(context).apply { textSize = 15f; setTextColor(Color.parseColor("#9AA4AE")); maxLines = 1 })
                addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(TextView(context).apply {
                    textSize = 28f; gravity = Gravity.CENTER
                    isFocusable = false
                }, LinearLayout.LayoutParams(dp(64), dp(56)))
            }
            val e = items[p]
            val texts = row.getChildAt(0) as LinearLayout
            (texts.getChildAt(0) as TextView).text = e.name.ifBlank { e.number }
            (texts.getChildAt(1) as TextView).text = listOf(e.number, e.extra).filter { it.isNotBlank() }.joinToString(" · ")
            val st = row.getChildAt(1) as TextView
            fun paint() {
                val fav = Favorites.has(e)
                st.text = if (fav) "★" else "☆"
                st.setTextColor(Color.parseColor(if (fav) "#FFD54A" else "#6B7580"))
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
