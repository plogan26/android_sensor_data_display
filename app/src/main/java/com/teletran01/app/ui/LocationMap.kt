package com.teletran01.app.ui

import android.annotation.SuppressLint
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Point
import android.net.Uri
import android.view.MotionEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.teletran01.app.sensors.LocationReading
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay

/** Map position, kept while other tabs are showing. */
class MapState {
    /** True until the user drags the map. */
    var following by mutableStateOf(true)
    var zoom = 13.0
    var center: GeoPoint? = null
}

/**
 * CARTO Voyager tiles. Without a valid key CARTO still answers 200 OK, but with a picture that says
 * a key is required. Tiles are cached by source name, so each key gets its own name: otherwise those
 * pictures would stay on the map after the right key is entered.
 */
class CartoTiles(private val key: String) : OnlineTileSourceBase(
    "carto-voyager-%08x".format(key.hashCode()), 1, 19, 512, "@2x.png",
    arrayOf("https://basemaps.cartocdn.com/rastertiles/voyager/"),
) {
    override fun getTileURLString(index: Long) = baseUrl +
        "${MapTileIndex.getZoom(index)}/${MapTileIndex.getX(index)}/${MapTileIndex.getY(index)}" +
        mImageFilenameEnding + "?key=" + Uri.encode(key)
}

@SuppressLint("ClickableViewAccessibility") // only watches touches, never consumes them
@Composable
fun LocationMap(
    fix: LocationReading?, state: MapState, mapKey: String, modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxSize().clipToBounds()) {
        AndroidView(
            factory = { context ->
                MapView(context).apply {
                    setTileSource(CartoTiles(mapKey))
                    isTilesScaledToDpi = true
                    setMultiTouchControls(true)
                    zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
                    minZoomLevel = 2.0
                    overlays.add(PositionDot(resources.displayMetrics.density))
                    controller.setZoom(if (state.center == null) 2.0 else state.zoom)
                    state.center?.let(controller::setCenter)
                    setOnTouchListener { _, event ->
                        if (event.actionMasked == MotionEvent.ACTION_MOVE) state.following = false
                        false
                    }
                    onResume()
                }
            },
            update = { map ->
                val position = fix?.let { GeoPoint(it.latitude, it.longitude) }
                map.overlays.filterIsInstance<PositionDot>().first().position = position
                if (position != null && state.following) {
                    if (state.center == null) map.controller.setZoom(state.zoom)
                    map.controller.setCenter(position)
                    state.center = position
                }
                map.invalidate()
            },
            onRelease = { map ->
                if (state.center != null) {
                    state.zoom = map.zoomLevelDouble
                    state.center = GeoPoint(map.mapCenter)
                }
                map.onPause()
                map.onDetach()
            },
            modifier = Modifier.fillMaxSize(),
        )
        Text(
            "© OpenStreetMap contributors © CARTO",
            Modifier.align(Alignment.BottomEnd).background(Color(0xCCFFFFFF)).padding(horizontal = 4.dp),
            style = TextStyle(color = Color.Black, fontSize = 10.sp),
        )
        if (!state.following && fix != null) {
            BoxButton(
                "Recenter", { state.following = true },
                Modifier.align(Alignment.TopEnd).padding(8.dp),
            )
        }
    }
}

private class PositionDot(private val density: Float) : Overlay() {
    var position: GeoPoint? = null
    private val point = Point()
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1A73E8.toInt() }

    override fun draw(canvas: Canvas, map: MapView, shadow: Boolean) {
        if (shadow) return
        map.projection.toPixels(position ?: return, point)
        canvas.drawCircle(point.x.toFloat(), point.y.toFloat(), 9 * density, ring)
        canvas.drawCircle(point.x.toFloat(), point.y.toFloat(), 6.5f * density, dot)
    }
}
