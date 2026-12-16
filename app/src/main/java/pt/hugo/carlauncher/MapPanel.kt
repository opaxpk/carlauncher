package pt.hugo.carlauncher

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.view.ViewGroup
import android.widget.FrameLayout
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay
import java.io.File

/**
 * Mapa OpenStreetMap dentro do launcher, escurecido para a noite, a seguir a posição do GPS do rádio.
 * Precisa de internet para descarregar o mapa; as zonas já vistas ficam guardadas no rádio.
 */
class MapPanel(private val act: Activity, holder: FrameLayout) {
    private val map: MapView
    private var me: MyLocationNewOverlay? = null

    init {
        val cfg = Configuration.getInstance()
        cfg.userAgentValue = act.packageName
        cfg.osmdroidBasePath = File(act.filesDir, "osmdroid")
        cfg.osmdroidTileCache = File(act.cacheDir, "tiles")
        cfg.tileFileSystemCacheMaxBytes = 300L * 1024 * 1024
        cfg.load(act, act.getSharedPreferences("osmdroid", 0))

        map = MapView(act).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            isTilesScaledToDpi = true
            controller.setZoom(16.0)
            controller.setCenter(GeoPoint(38.7223, -9.1393))
            setBackgroundColor(act.getColor(R.color.panel))
            overlayManager.tilesOverlay.setColorFilter(nightFilter())
            // O filtro noturno também inverte o fundo das zonas por carregar: estas cores claras ficam escuras.
            overlayManager.tilesOverlay.loadingBackgroundColor = Color.parseColor("#EAE6E1")
            overlayManager.tilesOverlay.loadingLineColor = Color.parseColor("#D9D3CC")
            addOnLayoutChangeListener { _, _, top, _, bottom, _, _, _, _ -> applyOffset(bottom - top) }
        }
        holder.addView(map, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        map.clipToOutline = true
        holder.clipToOutline = true
    }

    /** Inverte as cores e puxa para azul-acinzentado, como os mapas noturnos dos carros. */
    private fun nightFilter(): ColorMatrixColorFilter {
        val invert = ColorMatrix(floatArrayOf(
            -1f, 0f, 0f, 0f, 255f,
            0f, -1f, 0f, 0f, 255f,
            0f, 0f, -1f, 0f, 255f,
            0f, 0f, 0f, 1f, 0f,
        ))
        val tint = ColorMatrix(floatArrayOf(
            0.75f, 0f, 0f, 0f, 0f,
            0f, 0.82f, 0f, 0f, 6f,
            0f, 0f, 0.95f, 0f, 14f,
            0f, 0f, 0f, 1f, 0f,
        ))
        invert.postConcat(tint)
        return ColorMatrixColorFilter(invert)
    }

    /** Mapa a rodar com o carro (direção para cima). Com o mapa a norte, a seta é que roda. */
    var headingUp = true
        set(v) {
            field = v
            if (!v) map.mapOrientation = 0f
            applyOffset(map.height)
        }

    /** Ao seguir com direção para cima, o carro fica no terço de baixo para se ver mais estrada à frente. */
    private fun applyOffset(h: Int) {
        map.setMapCenterOffset(0, if (headingUp) h / 4 else 0)
    }

    fun hasPermission() = act.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun enableLocation() {
        if (me != null || !hasPermission()) return
        val provider = GpsMyLocationProvider(act).apply {
            addLocationSource(android.location.LocationManager.NETWORK_PROVIDER)
            locationUpdateMinTime = 1000
            locationUpdateMinDistance = 0f
        }
        val o = Follow(provider)
        o.enableMyLocation()
        o.enableFollowLocation()
        o.isDrawAccuracyEnabled = false
        val arrow = arrowBitmap()
        o.setPersonIcon(arrow)
        o.setDirectionIcon(arrow)
        o.setPersonAnchor(0.5f, 0.5f)
        o.setDirectionAnchor(0.5f, 0.5f)
        o.runOnFirstFix { act.runOnUiThread { map.controller.setZoom(17.0); o.myLocation?.let { map.controller.animateTo(it) } } }
        map.overlays.add(o)
        me = o
    }

    /**
     * Segue o carro como o Waze: centra a cada posição, roda o mapa para a direção em que vai
     * e afasta o zoom com a velocidade. Arrastar o mapa pára o seguimento; o botão Seguir retoma.
     */
    private inner class Follow(p: GpsMyLocationProvider) : MyLocationNewOverlay(p, map) {
        private var lastBearing = 0f

        override fun setLocation(location: android.location.Location) {
            super.setLocation(location)
            if (!isFollowLocationEnabled) return
            val kmh = location.speed * 3.6f
            if (headingUp && location.hasBearing() && kmh > 5) lastBearing = location.bearing
            if (headingUp) map.mapOrientation = -lastBearing
            if (location.hasSpeed()) {
                val target = when {
                    kmh < 40 -> 17.0
                    kmh < 80 -> 16.0
                    kmh < 110 -> 15.0
                    else -> 14.0
                }
                if (kotlin.math.abs(map.zoomLevelDouble - target) > 0.4) map.controller.zoomTo(target)
            }
        }
    }

    /** Seta azul com contorno branco, apontada para cima. */
    private fun arrowBitmap(): android.graphics.Bitmap {
        val size = (44 * act.resources.displayMetrics.density).toInt()
        val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val s = size.toFloat()
        val path = android.graphics.Path().apply {
            moveTo(s * 0.5f, s * 0.1f)
            lineTo(s * 0.84f, s * 0.88f)
            lineTo(s * 0.5f, s * 0.7f)
            lineTo(s * 0.16f, s * 0.88f)
            close()
        }
        val fill = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = act.getColor(R.color.acc) }
        val edge = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; style = android.graphics.Paint.Style.STROKE; strokeWidth = s * 0.06f
            strokeJoin = android.graphics.Paint.Join.ROUND
        }
        c.drawPath(path, fill)
        c.drawPath(path, edge)
        return bmp
    }

    /** Retoma o seguimento depois de o mapa ter sido arrastado. */
    fun recenter() {
        val o = me ?: return
        o.enableFollowLocation()
        o.myLocation?.let { map.controller.animateTo(it) }
    }

    fun onResume() { map.onResume(); me?.enableMyLocation() }
    fun onPause() { me?.disableMyLocation(); map.onPause() }
}
