package pt.hugo.carlauncher

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Lê o que está a tocar (Bluetooth do iPhone ou outra app) através das sessões de multimédia do Android
 * e envia os comandos. Sem acesso às notificações, os botões continuam a funcionar por teclas de multimédia.
 */
object MediaHub {
    data class Now(
        val title: String? = null,
        val artist: String? = null,
        val art: Bitmap? = null,
        val playing: Boolean = false,
        val duration: Long = 0,
        val app: String? = null,
    )

    var now = Now(); private set
    var hasAccess = false; private set
    private var controller: MediaController? = null
    private var appCtx: Context? = null
    private val listeners = CopyOnWriteArraySet<(Now) -> Unit>()
    private val main = Handler(Looper.getMainLooper())

    fun add(l: (Now) -> Unit) { listeners.add(l); l(now) }
    fun remove(l: (Now) -> Unit) { listeners.remove(l) }

    private val sessionsChanged = MediaSessionManager.OnActiveSessionsChangedListener { list ->
        pick(list ?: emptyList())
    }

    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = update()
        override fun onPlaybackStateChanged(state: PlaybackState?) = update()
        override fun onSessionDestroyed() {
            controller = null
            appCtx?.let { refresh(it) }
        }
    }

    fun accessGranted(ctx: Context): Boolean {
        val flat = Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners") ?: return false
        return flat.contains(ctx.packageName)
    }

    fun start(ctx: Context) {
        appCtx = ctx.applicationContext
        refresh(ctx)
    }

    fun refresh(ctx: Context) {
        val c = ctx.applicationContext
        appCtx = c
        hasAccess = accessGranted(c)
        if (!hasAccess) { emit(); return }
        val msm = c.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
        val cn = ComponentName(c, MediaListener::class.java)
        try {
            msm.removeOnActiveSessionsChangedListener(sessionsChanged)
            msm.addOnActiveSessionsChangedListener(sessionsChanged, cn)
            pick(msm.getActiveSessions(cn))
        } catch (e: SecurityException) {
            hasAccess = false
            emit()
        }
    }

    private fun pick(list: List<MediaController>) {
        main.post {
            val chosen = list.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
                ?: list.firstOrNull { it.packageName == controller?.packageName }
                ?: list.firstOrNull()
            if (chosen?.sessionToken != controller?.sessionToken) {
                controller?.unregisterCallback(callback)
                controller = chosen
                chosen?.registerCallback(callback, main)
            }
            update()
        }
    }

    private fun update() {
        val c = controller
        val m = c?.metadata
        now = if (c == null) Now() else Now(
            title = m?.getString(MediaMetadata.METADATA_KEY_TITLE)
                ?: m?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE),
            artist = m?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?: m?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                ?: m?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE),
            art = m?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: m?.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: m?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON),
            playing = c.playbackState?.state == PlaybackState.STATE_PLAYING,
            duration = m?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0,
            app = c.packageName,
        )
        emit()
    }

    private fun emit() { main.post { listeners.forEach { it(now) } } }

    /** Posição atual estimada a partir do último estado recebido. */
    fun position(): Long {
        val st = controller?.playbackState ?: return -1
        if (st.position < 0) return -1
        if (st.state != PlaybackState.STATE_PLAYING) return st.position
        val elapsed = SystemClock.elapsedRealtime() - st.lastPositionUpdateTime
        return st.position + (elapsed * st.playbackSpeed).toLong()
    }

    fun playPause(ctx: Context) {
        val c = controller
        if (c != null) {
            if (c.playbackState?.state == PlaybackState.STATE_PLAYING) c.transportControls.pause()
            else c.transportControls.play()
        } else key(ctx, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
    }

    fun next(ctx: Context) = controller?.transportControls?.skipToNext() ?: key(ctx, KeyEvent.KEYCODE_MEDIA_NEXT)
    fun prev(ctx: Context) = controller?.transportControls?.skipToPrevious() ?: key(ctx, KeyEvent.KEYCODE_MEDIA_PREVIOUS)

    fun seekTo(ms: Long) {
        val c = controller ?: return
        if ((c.playbackState?.actions ?: 0L) and PlaybackState.ACTION_SEEK_TO != 0L) c.transportControls.seekTo(ms)
    }

    fun canSeek(): Boolean = (controller?.playbackState?.actions ?: 0L) and PlaybackState.ACTION_SEEK_TO != 0L

    /**
     * Avançar ou recuar uns segundos (podcasts).
     * 1) salto exato se a sessão deixar; 2) avanço rápido da sessão; 3) tecla de multimédia, que o Bluetooth
     * envia ao iPhone. O que funciona depende do rádio e do Spotify, por isso há três tentativas.
     */
    fun skipBy(ctx: Context, ms: Long) {
        val c = controller
        val st = c?.playbackState
        val actions = st?.actions ?: 0L
        if (c != null && actions and PlaybackState.ACTION_SEEK_TO != 0L && position() >= 0) {
            var target = (position() + ms).coerceAtLeast(0)
            if (now.duration > 0) target = target.coerceAtMost(now.duration - 1000)
            c.transportControls.seekTo(target)
            return
        }
        if (c != null && ms > 0 && actions and PlaybackState.ACTION_FAST_FORWARD != 0L) {
            c.transportControls.fastForward(); return
        }
        if (c != null && ms < 0 && actions and PlaybackState.ACTION_REWIND != 0L) {
            c.transportControls.rewind(); return
        }
        key(ctx, if (ms > 0) KeyEvent.KEYCODE_MEDIA_FAST_FORWARD else KeyEvent.KEYCODE_MEDIA_REWIND)
    }

    private var scanKey = 0

    /** Começa o avanço/recuo rápido (no Bluetooth corresponde a manter premido o botão no iPhone). */
    fun scanStart(ctx: Context, forward: Boolean) {
        val c = controller
        if (c != null) {
            if (forward) c.transportControls.fastForward() else c.transportControls.rewind()
            scanKey = 0
        } else {
            scanKey = if (forward) KeyEvent.KEYCODE_MEDIA_FAST_FORWARD else KeyEvent.KEYCODE_MEDIA_REWIND
            val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, scanKey))
        }
    }

    /** Larga o avanço rápido e volta a tocar normalmente. */
    fun scanStop(ctx: Context) {
        if (scanKey != 0) {
            val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, scanKey))
            scanKey = 0
        } else controller?.transportControls?.play()
    }

    private fun key(ctx: Context, code: Int) {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }
}
