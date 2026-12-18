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
        BtMessages.start(this)
        BtPhone.warmUp(this)
        VoiceService.sync(this)
        // Chamadas a entrar: o ecrã do Carlauncher só aparece se estiver ligado nas Definições
        // (por defeito fica o ecrã de chamadas do próprio rádio).
        registerReceiver(object : android.content.BroadcastReceiver() {
            override fun onReceive(c: android.content.Context, i: android.content.Intent) {
                if (!Prefs.callScreen) return
                @Suppress("DEPRECATION") val info = BtPhone.callInfo(i.getParcelableExtra<android.os.Parcelable>(BtPhone.EXTRA_CALL)) ?: return
                if (info.first == BtPhone.STATE_INCOMING || info.first == BtPhone.STATE_WAITING) {
                    startActivity(android.content.Intent(c, CallActivity::class.java)
                        .putExtra("incoming", true).putExtra("number", info.second).putExtra("name", "A ligar…")
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP))
                }
            }
        }, android.content.IntentFilter(BtPhone.ACTION_CALL_CHANGED))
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
