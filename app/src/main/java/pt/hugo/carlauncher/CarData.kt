package pt.hugo.carlauncher

data class Doors(
    val fl: Boolean = false,
    val fr: Boolean = false,
    val rl: Boolean = false,
    val rr: Boolean = false,
    val trunk: Boolean = false,
) {
    val any get() = fl || fr || rl || rr || trunk

    fun describe(): String {
        val open = buildList {
            if (fl) add("frente esq.")
            if (fr) add("frente dir.")
            if (rl) add("trás esq.")
            if (rr) add("trás dir.")
            if (trunk) add("mala")
        }
        return when {
            open.isEmpty() -> "Portas fechadas"
            open.size == 1 && trunk -> "Mala aberta"
            else -> "Aberta: " + open.joinToString(", ")
        }
    }
}

data class CarData(
    val speed: Int = 0,
    val rpm: Int = 0,
    val odometerKm: Int = -1,
    val left: Boolean = false,
    val right: Boolean = false,
    val doors: Doors = Doors(),
    val fuelL: Int = -1,
    val gear: String = "",
    val brake: Boolean = false,
    val handbrake: Boolean = false,
    val lowBeam: Boolean = false,
    val highBeam: Boolean = false,
    /** Temperatura exterior em °C; null se o rádio não a mandar. */
    val outTemp: Float? = null,
    /** Cinto apertado; null enquanto o rádio nunca tiver mostrado que tem este sinal. */
    val belt: Boolean? = null,
    val live: Boolean = false,
)
