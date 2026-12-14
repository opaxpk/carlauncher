package pt.hugo.carlauncher

import android.app.Application

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        CarHub.start(this)
        MediaHub.start(this)
    }
}
