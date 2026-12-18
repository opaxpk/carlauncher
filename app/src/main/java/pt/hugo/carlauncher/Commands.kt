package pt.hugo.carlauncher

import android.content.Context
import android.provider.ContactsContract

/** Percebe o que se disse depois do "Oi Mercedes". O texto já vem sem acentos e em minúsculas. */
object Commands {
    sealed class Action(val title: String, val confirm: Boolean) {
        class Call(val name: String, val number: String) : Action("Ligar a $name", true)
        class Message(val name: String, val number: String, val text: String) : Action("Mensagem a $name: \"$text\"", true)
        object ReadMessages : Action("Ler as mensagens", false)
        object Next : Action("Próxima música", false)
        object Prev : Action("Música anterior", false)
        object PlayPause : Action("Pausa / continuar", false)
        object Map : Action("Abrir o mapa", false)
        object Home : Action("Ecrã inicial", false)
        class Theme(val id: String, label: String) : Action("Tema $label", false)
        object Siri : Action("Abrir a Siri", false)
        class Unknown(val why: String) : Action(why, false)
    }

    class Contact(val name: String, val number: String, val key: String)

    fun parse(ctx: Context, raw: String): Action {
        val t = Hey.norm(raw)
        val w = t.split(' ').filter { it.isNotBlank() }
        if (w.isEmpty()) return Action.Unknown("Não ouvi nada.")

        if (w.any { it == "siri" || it == "ciri" }) return Action.Siri

        // Mensagens: "manda mensagem ao João a dizer estou a chegar", "lê as mensagens".
        val isMsg = w.any { it.startsWith("mensage") || it == "sms" }
        if (isMsg && w.any { it in setOf("le", "ler", "leia", "lê", "ouvir", "ouve", "quais", "tenho", "ultima", "ultimas") })
            return Action.ReadMessages
        if (isMsg && w.any { it in setOf("manda", "mandar", "envia", "enviar", "mande", "envie", "escreve") }) {
            val after = w.dropWhile { !(it.startsWith("mensage") || it == "sms") }.drop(1).dropWhile { it in joiners }
            if (after.isEmpty()) return Action.Unknown("A quem mando a mensagem? Diz por exemplo \"manda mensagem ao João a dizer estou a chegar\".")
            val sep = after.indices.firstOrNull { after[it] in setOf("dizer", "diz", "que") || (after[it] == "a" && after.getOrNull(it + 1) == "dizer") }
            val (who, text) = if (sep != null && sep > 0) {
                val skip = if (after[sep] == "a") 2 else 1
                after.take(sep) to after.drop(sep + skip)
            } else {
                // Sem "a dizer": procura o nome mais comprido (até 3 palavras) que bata com um contacto.
                val k = (minOf(3, after.size - 1) downTo 1).firstOrNull { match(ctx, after.take(it).joinToString(" ")) != null } ?: 1
                after.take(k) to after.drop(k)
            }
            val c = match(ctx, who.joinToString(" ")) ?: return Action.Unknown("Não encontrei \"${who.joinToString(" ")}\" nos contactos.")
            if (text.isEmpty()) return Action.Unknown("O que queres dizer a ${c.name}? Tenta outra vez com \"a dizer\".")
            return Action.Message(c.name, c.number, text.joinToString(" ").replaceFirstChar { it.uppercase() })
        }

        // Chamadas: "liga à mãe", "liga para o João", "telefona ao 912345678".
        val callAt = w.indexOfFirst { it in setOf("liga", "ligar", "ligue", "telefona", "telefonar", "chama", "chamar") }
        if (callAt >= 0) {
            val who = w.drop(callAt + 1).dropWhile { it in joiners }
            if (who.isEmpty()) return Action.Unknown("A quem ligo?")
            val digits = digits(who)
            if (digits.length >= 3) return Action.Call(digits, digits)
            val c = match(ctx, who.joinToString(" ")) ?: return Action.Unknown("Não encontrei \"${who.joinToString(" ")}\" nos contactos.")
            return Action.Call(c.name, c.number)
        }

        // Música.
        if (w.any { it in setOf("proxima", "seguinte", "passa", "avanca", "salta") }) return Action.Next
        if (w.any { it in setOf("anterior", "atras", "volta", "recua") }) return Action.Prev
        if (w.any { it in setOf("pausa", "pausar", "parar", "para", "continua", "continuar", "toca", "tocar", "retoma", "play") }) return Action.PlayPause

        // Ecrãs e temas.
        if (w.any { it.startsWith("tema") }) {
            val th = Themes.all.firstOrNull { th -> w.any { Hey.norm(th.label).startsWith(it) && it.length >= 3 } }
                ?: return Action.Unknown("Que tema? Mapa, Música, Instrumentos ou Mínimo.")
            return Action.Theme(th.id, th.label)
        }
        if (w.any { it == "mapa" || it == "navegacao" || it == "gps" || it == "waze" }) return Action.Map
        if (w.any { it in setOf("inicio", "casa", "inicial") }) return Action.Home

        return Action.Unknown("Não percebi \"$raw\".")
    }

    private val joiners = setOf("a", "ao", "aos", "as", "o", "os", "para", "pra", "pro", "com", "uma", "um", "e")

    private val digitWords = mapOf(
        "zero" to "0", "um" to "1", "uma" to "1", "dois" to "2", "duas" to "2", "tres" to "3", "quatro" to "4",
        "cinco" to "5", "seis" to "6", "meia" to "6", "sete" to "7", "oito" to "8", "nove" to "9",
    )

    private fun digits(words: List<String>): String = words.joinToString("") { w ->
        when { w.all { it.isDigit() } -> w; else -> digitWords[w] ?: "" }
    }

    /** O contacto cujo nome mais se parece com o que se disse. */
    fun match(ctx: Context, spoken: String): Contact? {
        val s = Hey.norm(spoken)
        if (s.isEmpty()) return null
        var best: Contact? = null
        var bestScore = 0.0
        for (c in contacts(ctx)) {
            val tokens = c.key.split(' ')
            val score = when {
                c.key == s -> 1.0
                tokens.firstOrNull() == s -> 0.95
                c.key.startsWith("$s ") -> 0.93
                tokens.contains(s) -> 0.9
                else -> maxOf(sim(s, c.key), sim(s, tokens.first()),
                    if (tokens.size > 1) sim(s, tokens.take(2).joinToString(" ")) else 0.0)
            }
            if (score > bestScore) { bestScore = score; best = c }
        }
        return if (bestScore >= 0.72) best else null
    }

    private fun sim(a: String, b: String): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val d = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) d[i][0] = i
        for (j in 0..b.length) d[0][j] = j
        for (i in 1..a.length) for (j in 1..b.length)
            d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
        return 1.0 - d[a.length][b.length].toDouble() / maxOf(a.length, b.length)
    }

    private var cache: List<Contact>? = null
    private var cacheAt = 0L

    private fun contacts(ctx: Context): List<Contact> {
        val now = System.currentTimeMillis()
        cache?.let { if (now - cacheAt < 60_000) return it }
        val list = ArrayList<Contact>()
        try {
            ctx.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
                null, null, null
            )?.use { cur ->
                while (cur.moveToNext()) {
                    val name = cur.getString(0) ?: continue
                    val num = cur.getString(1) ?: continue
                    if (list.none { it.name == name }) list.add(Contact(name, num, Hey.norm(name)))
                }
            }
        } catch (_: Throwable) {}
        cache = list; cacheAt = now
        return list
    }
}
