package pt.hugo.carlauncher

import android.content.Context
import android.content.SharedPreferences

/** Definições guardadas no rádio. */
object Prefs {
    private lateinit var sp: SharedPreferences

    fun init(c: Context) {
        if (!::sp.isInitialized) sp = c.applicationContext.getSharedPreferences("carlauncher", Context.MODE_PRIVATE)
    }

    fun str(key: String, def: String = ""): String = sp.getString(key, def) ?: def
    fun put(key: String, value: String) = sp.edit().putString(key, value).apply()
    fun bool(key: String, def: Boolean = false): Boolean = sp.getBoolean(key, def)
    /** Grava já no disco (para marcas que têm de sobreviver a um fecho brusco da app). */
    fun putNow(key: String, value: Boolean) { sp.edit().putBoolean(key, value).commit() }
    fun put(key: String, value: Boolean) = sp.edit().putBoolean(key, value).apply()

    /** "mcu" (dados reais), "demo" ou "broadcast". */
    var source: String
        get() = str("source", "mcu")
        set(v) = put("source", v)

    var carplayApp: String
        get() = str("carplay_app")
        set(v) = put("carplay_app", v)

    var mapApp: String
        get() = str("map_app")
        set(v) = put("map_app", v)

    var bluetoothApp: String
        get() = str("bt_app")
        set(v) = put("bt_app", v)

    /** Caixa automática. O carro do Hugo é manual: aí não se mostra P/N/D, só R. */
    var automatic: Boolean
        get() = bool("automatic", false)
        set(v) = put("automatic", v)

    /** Ecrã do Carlauncher para chamadas a entrar (por defeito usa-se o do rádio). */
    var callScreen: Boolean
        get() = bool("call_screen", false)
        set(v) = put("call_screen", v)

    /** Ler as mensagens em voz alta quando chegam. */
    var readMessages: Boolean
        get() = bool("read_messages", false)
        set(v) = put("read_messages", v)

    /** "Oi Mercedes" ligado (ouve sempre o microfone). */
    var wakeWord: Boolean
        get() = bool("wake_word")
        set(v) = put("wake_word", v)

    /** Microfone usado pelo "Oi Mercedes" (constante de MediaRecorder.AudioSource). */
    var micSource: Int
        get() = sp.getInt("mic_source", android.media.MediaRecorder.AudioSource.VOICE_RECOGNITION)
        set(v) = sp.edit().putInt("mic_source", v).apply()

    /** Depois de "Oi Mercedes", passar logo à Siri do iPhone em vez de usar os comandos do Carlauncher. */
    var wakeSiri: Boolean
        get() = bool("wake_siri")
        set(v) = put("wake_siri", v)

    /** Mostrar o atalho do CarPlay no ecrã inicial (o Hugo para já não o usa). */
    var carplayHome: Boolean
        get() = bool("carplay_home")
        set(v) = put("carplay_home", v)

    /** Respostas rápidas às mensagens, uma por linha. */
    var quickReplies: List<String>
        get() = str("quick_replies", "Estou a conduzir, ligo já\nOk 👍\nJá estou a chegar").split('\n').filter { it.isNotBlank() }
        set(v) = put("quick_replies", v.joinToString("\n"))

    /** Tema do ecrã inicial (ver Themes). */
    var theme: String
        get() = str("theme", "mapa")
        set(v) = put("theme", v)

    /** Mapa a rodar com o carro (direção para cima), como no Waze. */
    var mapHeadingUp: Boolean
        get() = bool("map_heading", true)
        set(v) = put("map_heading", v)

    var overlay: Boolean
        get() = bool("overlay", true)
        set(v) = put("overlay", v)

    /** Campos que a fonte "broadcast" procura nos extras de cada mensagem. */
    val broadcastKeys = listOf(
        "bc_action" to "Ações (separadas por vírgula)",
        "bc_speed" to "Chave da velocidade",
        "bc_rpm" to "Chave das rotações",
        "bc_odo" to "Chave dos km totais",
        "bc_left" to "Chave do pisca esquerdo",
        "bc_right" to "Chave do pisca direito",
        "bc_door_fl" to "Chave porta frente esq.",
        "bc_door_fr" to "Chave porta frente dir.",
        "bc_door_rl" to "Chave porta trás esq.",
        "bc_door_rr" to "Chave porta trás dir.",
        "bc_trunk" to "Chave da mala",
    )
}
