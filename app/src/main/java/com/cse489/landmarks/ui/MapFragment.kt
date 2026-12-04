package com.cse489.landmarks.ui

import android.app.AlertDialog
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import com.cse489.landmarks.R
import com.cse489.landmarks.data.LandmarkEntity
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker

class MapFragment : Fragment(R.layout.fragment_map) {

    private val vm: LandmarkViewModel by activityViewModels()
    private lateinit var map: MapView

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        map = view.findViewById(R.id.map)
        map.setTileSource(TileSourceFactory.MAPNIK)
        map.setMultiTouchControls(true)
        map.controller.setZoom(7.0)
        map.controller.setCenter(GeoPoint(23.685, 90.356)) // centre of Bangladesh

        collectFlow(vm.landmarks) { drawMarkers(it) }
        observeMessages(vm)
    }

    override fun onResume() {
        super.onResume()
        if (::map.isInitialized) map.onResume()
    }

    override fun onPause() {
        if (::map.isInitialized) map.onPause()
        super.onPause()
    }

    private fun drawMarkers(landmarks: List<LandmarkEntity>) {
        map.overlays.clear()
        val min = landmarks.minOfOrNull { it.score } ?: 0.0
        val max = landmarks.maxOfOrNull { it.score } ?: 0.0

        for (landmark in landmarks) {
            val marker = Marker(map)
            marker.position = GeoPoint(landmark.lat, landmark.lon)
            marker.title = landmark.title
            marker.icon = dot(scoreColor(landmark.score, min, max))
            marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            marker.relatedObject = landmark
            marker.setOnMarkerClickListener { m, _ ->
                showDetails(m.relatedObject as LandmarkEntity)
                true
            }
            map.overlays.add(marker)
        }
        map.invalidate()
    }

    private fun showDetails(landmark: LandmarkEntity) {
        val distance = landmark.avgDistance?.let { "%.1f m".format(it) } ?: "n/a"
        AlertDialog.Builder(requireContext())
            .setTitle(landmark.title)
            .setMessage("Score: %.1f\nVisits: %d\nAverage distance: %s".format(landmark.score, landmark.visitCount, distance))
            .setPositiveButton("Visit") { _, _ -> visitWithGps(vm, landmark) }
            .setNeutralButton("Close", null)
            .show()
    }

    private fun dot(color: Int) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
        setStroke(4, Color.WHITE)
        setSize(48, 48)
    }

    /** Low score is red (hue 0), high score is green (hue 120). */
    private fun scoreColor(score: Double, min: Double, max: Double): Int {
        val t = if (max > min) ((score - min) / (max - min)).coerceIn(0.0, 1.0) else 1.0
        return Color.HSVToColor(floatArrayOf((120.0 * t).toFloat(), 0.85f, 0.95f))
    }
}
