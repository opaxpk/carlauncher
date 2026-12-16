package pt.hugo.carlauncher

/** Temas do ecrã inicial. A ordem é a do deslizar do dedo e a das Definições. */
object Themes {
    class Theme(val id: String, val label: String, val layout: Int, val about: String)

    val all = listOf(
        Theme("mapa", "Mapa", R.layout.activity_main, "Carro, mapa ao centro e atalhos"),
        Theme("musica", "Música", R.layout.main_musica, "Sem mapa: música em grande ao centro"),
        Theme("instrumentos", "Instrumentos", R.layout.main_instrumentos, "Sem mapa: velocidade e rotações como num quadrante"),
        Theme("minimo", "Mínimo", R.layout.main_minimo, "Sem mapa: velocidade e relógio enormes, bom para a noite"),
    )

    fun current() = all.firstOrNull { it.id == Prefs.theme } ?: all[0]
}
