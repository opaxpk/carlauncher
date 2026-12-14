package pt.hugo.carlauncher

import android.service.notification.NotificationListenerService

/** Só existe para o Android nos deixar ver quem está a tocar música (sessões de multimédia). */
class MediaListener : NotificationListenerService() {
    override fun onListenerConnected() {
        MediaHub.refresh(this)
    }
}
