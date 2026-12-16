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
            setBackgroundColor(Color.parseColor("#15191E"))
            overlayManager.tilesOverlay.setColorFilter(nightFilter())
            overlayManager.tilesOverlay.loadingBackgroundColor = Color.parseColor("#15191E")
            overlayManager.tilesOverlay.loadingLineColor = Color.parseColor("#262C33")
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

    fun hasPermission() = act.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun enableLocation() {
        if (me != null || !hasPermission()) return
        val o = MyLocationNewOverlay(GpsMyLocationProvider(act).apply {
            addLocationSource(android.location.LocationManager.NETWORK_PROVIDER)
        }, map)
        o.enableMyLocation()
        o.enableFollowLocation()
        o.isDrawAccuracyEnabled = false
        o.runOnFirstFix { act.runOnUiThread { map.controller.animateTo(o.myLocation); map.controller.setZoom(17.0) } }
        map.overlays.add(o)
        me = o
    }

    fun recenter() {
        val o = me ?: return
        o.enableFollowLocation()
        o.myLocation?.let { map.controller.animateTo(it) }
    }

    fun onResume() { map.onResume(); me?.enableMyLocation() }
    fun onPause() { me?.disableMyLocation(); map.onPause() }
}
