package pt.hugo.carlauncher

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.os.Handler
import android.os.Looper

class App : Application() {
    private var ownResumed = 0
    private val h = Handler(Looper.getMainLooper())
    private val showOverlay = Runnable { if (ownResumed == 0) OverlayService.show(this, true) }

    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        // Versões antigas guardavam "demo"; a partir da 0.1.7 o padrão é ler o carro.
        if (!Prefs.bool("mcu_default_v1")) { Prefs.source = "mcu"; Prefs.put("mcu_default_v1", true) }
        CarHub.start(this)
        MediaHub.start(this)
        // A barra flutuante só aparece quando nenhum ecrã do launcher está à frente.
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityResumed(a: Activity) {
                ownResumed++
                h.removeCallbacks(showOverlay)
                OverlayService.show(this@App, false)
            }
            override fun onActivityPaused(a: Activity) {
                ownResumed = (ownResumed - 1).coerceAtLeast(0)
                h.removeCallbacks(showOverlay)
                h.postDelayed(showOverlay, 400)
            }
            override fun onActivityCreated(a: Activity, b: Bundle?) {}
            override fun onActivityStarted(a: Activity) {}
            override fun onActivityStopped(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        })
    }
}
