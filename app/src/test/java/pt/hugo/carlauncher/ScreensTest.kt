package pt.hugo.carlauncher

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.ScrollView
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/** Capturas de ecrã para rever o design. Corre só no ramo ui-shots. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w1280dp-h480dp-land-hdpi")
class ScreensTest {
    private val out = File("build/shots").apply { mkdirs() }

    private fun idle(ms: Long = 800) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    private fun draw(v: View, name: String) {
        val bmp = Bitmap.createBitmap(v.width.coerceAtLeast(1), v.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bmp))
        File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun snap(a: Activity, name: String) { idle(); draw(a.window.decorView, name) }

    private fun find(v: View, text: String): View? {
        if (v is TextView && v.text.toString() == text) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) find(v.getChildAt(i), text)?.let { return it }
        return null
    }

    private fun fakeApps() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val pm = shadowOf(app.packageManager)
        listOf("com.spotify.music", "com.google.android.apps.maps", "com.autochips.carplay", "com.android.settings",
            "com.android.bluetooth", "com.android.chrome", "com.yecon.carsetting", "com.can.activity").forEach { p ->
            val c = ComponentName(p, "$p.Main")
            pm.addActivityIfNotPresent(c)
            pm.addIntentFilterForActivity(c, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
        }
    }

    private fun grant() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        shadowOf(app).grantPermissions(
            android.Manifest.permission.READ_CONTACTS, android.Manifest.permission.CALL_PHONE,
            android.Manifest.permission.READ_CALL_LOG, android.Manifest.permission.ACCESS_FINE_LOCATION,
        )
    }

    @Test fun main() {
        grant(); Prefs.source = "demo"; Prefs.put("map_full", false)
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        snap(a, "01-inicio")
    }

    @Test fun mainFull() {
        grant(); Prefs.source = "demo"; Prefs.put("map_full", true)
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        snap(a, "02-mapa-ecra-inteiro")
        Prefs.put("map_full", false)
    }

    @Test fun phone() {
        grant()
        Prefs.put("favorites", "Mãe\t912 345 678\nTrabalho\t213 000 000\nJoão Silva\t936 111 222\nOficina Mercedes\t219 876 543")
        val a = Robolectric.buildActivity(PhoneActivity::class.java).setup().get()
        snap(a, "03-telefone-favoritos")
        find(a.window.decorView, "Contactos")?.performClick(); snap(a, "04-telefone-contactos")
        find(a.window.decorView, "Teclado")?.performClick(); snap(a, "05-telefone-teclado")
    }

    @Test fun apps() {
        fakeApps()
        val a = Robolectric.buildActivity(AppsActivity::class.java).setup().get()
        snap(a, "06-apps")
    }

    @Test fun settings() {
        val a = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        snap(a, "07-definicoes")
        idle()
        fun scrollOf(v: View): ScrollView? = v as? ScrollView ?: (v as? ViewGroup)?.let { g ->
            (0 until g.childCount).firstNotNullOfOrNull { scrollOf(g.getChildAt(it)) }
        }
        val scroll = scrollOf(a.window.decorView)!!
        val child = scroll.getChildAt(0)
        child.measure(View.MeasureSpec.makeMeasureSpec(scroll.width, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED)
        child.layout(0, 0, child.measuredWidth, child.measuredHeight)
        val bmp = Bitmap.createBitmap(child.width, child.height.coerceAtMost(6000), Bitmap.Config.ARGB_8888)
        Canvas(bmp).apply { drawColor(0xFF0B0D10.toInt()) }.let { child.draw(it) }
        File(out, "08-definicoes-completo.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun probe() {
        val a = Robolectric.buildActivity(ProbeActivity::class.java).setup().get()
        idle(2000)
        snap(a, "09-investigar-can")
    }

    private val realData = CarData(
        speed = 87, rpm = 2300, odometerKm = 148230, left = true,
        doors = Doors(rl = true, trunk = true), fuelL = 31, gear = "D", live = true, handbrake = true, lowBeam = true, belt = false,
    )

    @Test fun mainLive() {
        grant(); Prefs.source = "broadcast"; Prefs.put("map_full", false)
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        CarHub.start(a); idle(100); CarHub.post(realData); idle()
        snap(a, "10-inicio-portas-abertas")
    }

    @Test fun mainFullLive() {
        grant(); Prefs.source = "broadcast"; Prefs.put("map_full", true)
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        CarHub.start(a); idle(100); CarHub.post(realData); idle()
        snap(a, "11-mapa-ecra-inteiro-real")
        Prefs.put("map_full", false)
    }

    private fun themeShot(id: String, name: String) {
        grant(); Prefs.source = "broadcast"; Prefs.put("map_full", false); Prefs.theme = id
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        CarHub.start(a); idle(100); CarHub.post(realData); idle()
        snap(a, name)
        Prefs.theme = "mapa"
    }

    @Test fun temaMusica() = themeShot("musica", "12-tema-musica")
    @Test fun temaInstrumentos() = themeShot("instrumentos", "13-tema-instrumentos")
    @Test fun temaMinimo() = themeShot("minimo", "14-tema-minimo")

    @Test fun vozOuvir() {
        grant()
        val a = Robolectric.buildActivity(VoicePanelActivity::class.java).setup().get()
        snap(a, "15-voz-a-ouvir")
    }

    @Test fun vozLigar() {
        grant()
        val a = Robolectric.buildActivity(VoicePanelActivity::class.java).setup().get()
        Hey.ui?.invoke(Hey.Event.Heard("liga ao nove um dois tres quatro cinco seis sete oito"))
        idle(500); draw(a.window.decorView, "16-voz-a-ligar")
    }
}
